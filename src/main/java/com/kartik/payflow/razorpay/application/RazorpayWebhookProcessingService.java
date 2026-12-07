package com.kartik.payflow.razorpay.application;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.razorpay.infrastructure.persistence.RazorpayWebhookEventRepository;
import com.kartik.payflow.razorpay.security.RazorpayWebhookSignatureVerificationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.Optional;

@Service
public class RazorpayWebhookProcessingService {

    private static final String PAYMENT_AUTHORIZED = "payment.authorized";
    private static final String PAYMENT_CAPTURED = "payment.captured";
    private static final String PAYMENT_FAILED = "payment.failed";

    private static final String PROCESSED = "PROCESSED";
    private static final String IGNORED = "IGNORED";

    private final RazorpayWebhookSignatureVerificationService signatureService;
    private final RazorpayWebhookEventRepository webhookEventRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final ObjectMapper objectMapper;
    private final OutboxEventService outboxEventService;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    public RazorpayWebhookProcessingService(
            RazorpayWebhookSignatureVerificationService signatureService,
            RazorpayWebhookEventRepository webhookEventRepository,
            PaymentRepository paymentRepository,
            PaymentAttemptRepository attemptRepository,
            ObjectMapper objectMapper,
            OutboxEventService outboxEventService,
            Clock clock,
            ApplicationEventPublisher eventPublisher) {

        this.signatureService = signatureService;
        this.webhookEventRepository = webhookEventRepository;
        this.paymentRepository = paymentRepository;
        this.attemptRepository = attemptRepository;
        this.objectMapper = objectMapper;
        this.outboxEventService = outboxEventService;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void processWebhook(
            String rawBody,
            String signature,
            String eventId) {

        // 1. Verify the signature before trusting the payload.
        if (!signatureService.isValidSignature(rawBody, signature)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid Razorpay webhook signature"
            );
        }

        if (eventId == null || eventId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Missing Razorpay event ID"
            );
        }

        // 2. Parse the verified payload.
        JsonNode root;

        try {
            root = objectMapper.readTree(rawBody);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid webhook JSON payload"
            );
        }
        String eventType = root.path("event").asText("");

        JsonNode paymentEntity = root
                .path("payload")
                .path("payment")
                .path("entity");

        String razorpayOrderId = paymentEntity
                .path("order_id")
                .asText(null);

        String razorpayPaymentId = paymentEntity
                .path("id")
                .asText(null);

        // 3. Insert the event atomically.
        Instant receivedAt = Instant.now(clock);

        int inserted = webhookEventRepository.insertIfEventAbsent(
                UUID.randomUUID(),
                eventId,
                eventType,
                razorpayOrderId,
                razorpayPaymentId,
                receivedAt,
                receivedAt
        );

        // 4. A duplicate event has already been handled.
        if (inserted == 0) {
            return;
        }

        // Successful payment events must contain a Razorpay payment ID.
        if ((PAYMENT_AUTHORIZED.equals(eventType)
                || PAYMENT_CAPTURED.equals(eventType)
                || PAYMENT_FAILED.equals(eventType))
                && (razorpayPaymentId == null || razorpayPaymentId.isBlank())) {
            markIgnored(eventId);
            return;
        }

        // 5. Ignore events without a usable order ID.
        if (razorpayOrderId == null || razorpayOrderId.isBlank()) {
            markIgnored(eventId);
            return;
        }

        // 6. Find the local payment associated with this Razorpay order.
        Payment payment = paymentRepository
                .findByRazorpayOrderId(razorpayOrderId)
                .orElse(null);

        if (payment == null) {
            markIgnored(eventId);
            return;
        }

        // 7. Lock the payment before changing its state.
        payment = paymentRepository
                .findByIdForUpdate(payment.getId())
                .orElse(null);

        if (payment == null) {
            markIgnored(eventId);
            return;
        }

        // Validate provider amount and currency before accepting payment events.
        if ((PAYMENT_AUTHORIZED.equals(eventType)
                || PAYMENT_CAPTURED.equals(eventType)
                || PAYMENT_FAILED.equals(eventType))
                && !matchesPaymentAmountAndCurrency(paymentEntity, payment)) {
            markIgnored(eventId);
            return;
        }

        // Remember the original status to detect actual changes.
        PaymentStatus previousStatus = payment.getStatus();

        // 8. Apply only supported and safe state transitions.
        boolean processed = switch (eventType) {
            case PAYMENT_AUTHORIZED -> handleAuthorized(payment, razorpayPaymentId);
            case PAYMENT_CAPTURED -> handleCaptured(payment, razorpayPaymentId);
            case PAYMENT_FAILED -> handleFailed(payment, razorpayPaymentId,
                    paymentEntity.path("error_description").asText("Razorpay payment attempt failed"));

            default -> false;
        };

        // 9. Record the Outbox event and publish cache eviction
        // only when the payment status actually changes.
        if (payment.getStatus() != previousStatus) {
            outboxEventService.recordPaymentUpdated(payment);

            eventPublisher.publishEvent(
                    new PaymentUpdatedEvent(payment.getUser().getId(), payment.getId())
            );
        }

        // 10. Update webhook event processing status.
        webhookEventRepository.updateProcessingStatus(
                eventId,
                processed ? PROCESSED : IGNORED,
                Instant.now(clock)
        );
    }

    private boolean matchesPaymentAmountAndCurrency(
            JsonNode paymentEntity,
            Payment payment
    ) {
        long webhookAmount = paymentEntity.path("amount").asLong(Long.MIN_VALUE);
        String webhookCurrency = paymentEntity.path("currency").asText(null);

        if (webhookAmount == Long.MIN_VALUE
                || webhookCurrency == null
                || !payment.getCurrency().equals(webhookCurrency)) {
            return false;
        }

        try {
            long expectedAmount = payment.getAmount()
                    .movePointRight(2)
                    .longValueExact();

            return webhookAmount == expectedAmount;
        } catch (ArithmeticException exception) {
            return false;
        }
    }

    private boolean handleAuthorized(Payment payment, String providerPaymentId) {
        if (payment.getStatus() != PaymentStatus.CREATED
                && payment.getStatus() != PaymentStatus.PROCESSING) {
            return false;
        }

        if (!recordAttempt(payment, providerPaymentId, "PROCESSING", null)) {
            return false;
        }

        if (payment.getStatus() == PaymentStatus.CREATED) {
            payment.transitionTo(PaymentStatus.PROCESSING);
        }
        return true;
    }

    private boolean handleCaptured(Payment payment, String providerPaymentId) {
        if (payment.getStatus() == PaymentStatus.COMPLETED) {
            return attemptRepository
                    .findByPaymentIdAndProviderReference(payment.getId(), providerPaymentId)
                    .map(attempt -> "SUCCEEDED".equals(attempt.getStatus()))
                    .orElse(false);
        }

        if (payment.getStatus() != PaymentStatus.CREATED
                && payment.getStatus() != PaymentStatus.PROCESSING) {
            return false;
        }

        if (!recordAttempt(payment, providerPaymentId, "SUCCEEDED",
                "Payment captured by Razorpay")) {
            return false;
        }

        if (payment.getStatus() == PaymentStatus.CREATED) {
            payment.transitionTo(PaymentStatus.PROCESSING);
        }

        payment.transitionTo(PaymentStatus.COMPLETED);
        return true;
    }

    private boolean handleFailed(
            Payment payment,
            String providerPaymentId,
            String reason
    ) {
        if (payment.getStatus() != PaymentStatus.CREATED
                && payment.getStatus() != PaymentStatus.PROCESSING) {
            return false;
        }

        boolean wasActiveAttempt = attemptRepository
                .findByPaymentIdAndProviderReference(payment.getId(), providerPaymentId)
                .map(attempt -> "PROCESSING".equals(attempt.getStatus()))
                .orElse(false);
        if (!recordAttempt(payment, providerPaymentId, "DECLINED", reason)) {
            return false;
        }

        // A declined provider attempt is not a failed PayFlow payment. Only
        // reopen PROCESSING when this exact attempt had been authorized.
        if (wasActiveAttempt && payment.getStatus() == PaymentStatus.PROCESSING) {
            payment.returnToCreatedForRetry();
        }
        return true;
    }

    private boolean recordAttempt(
            Payment payment,
            String providerPaymentId,
            String status,
            String message
    ) {
        Optional<PaymentAttempt> existingAttempt = attemptRepository
                .findByPaymentIdAndProviderReference(payment.getId(), providerPaymentId);

        if (existingAttempt.isPresent()) {
            PaymentAttempt attempt = existingAttempt.get();
            String currentStatus = attempt.getStatus();

            // A successful attempt is final: delayed authorization/failure
            // events must never downgrade it.
            if ("SUCCEEDED".equals(currentStatus)) {
                return "SUCCEEDED".equals(status);
            }

            // A declined attempt cannot become active again. A later captured
            // event is authoritative and may resolve it to SUCCEEDED.
            if ("DECLINED".equals(currentStatus)) {
                if ("PROCESSING".equals(status) || "DECLINED".equals(status)) {
                    return "DECLINED".equals(status);
                }
            }

            attempt.complete(status, providerPaymentId, message);
            attemptRepository.save(attempt);
            return true;
        }

        int nextNumber = attemptRepository
                .findTopByPaymentIdOrderByAttemptNumberDesc(payment.getId())
                .map(existing -> existing.getAttemptNumber() + 1)
                .orElse(1);

        PaymentAttempt attempt = new PaymentAttempt(payment, nextNumber);
        attempt.complete(status, providerPaymentId, message);
        attemptRepository.save(attempt);
        return true;
    }

    private void markIgnored(String eventId) {
        webhookEventRepository.updateProcessingStatus(
                eventId,
                IGNORED,
                Instant.now(clock)
        );
    }
}
