package com.kartik.payflow.payment.application;

import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import com.kartik.payflow.payment.application.exception.PaymentNotFoundException;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.payment.provider.ProviderPaymentResult;
import com.kartik.payflow.payment.provider.ProviderPaymentStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentProcessingStateService {

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final OutboxEventService outboxEventService;

    public PaymentProcessingStateService(
            PaymentRepository paymentRepository,
            PaymentAttemptRepository attemptRepository,
            ApplicationEventPublisher eventPublisher,
            OutboxEventService outboxEventService) {
        this.paymentRepository = paymentRepository;
        this.attemptRepository = attemptRepository;
        this.eventPublisher = eventPublisher;
        this.outboxEventService = outboxEventService;
    }

    @Transactional
    public ProcessingContext markAsProcessing(UUID userId, UUID paymentId) {
        Payment payment = paymentRepository.findByIdAndUserIdForUpdate(
                paymentId, userId
        ).orElseThrow(() -> new PaymentNotFoundException(paymentId));

        PaymentStatus previousStatus = payment.getStatus();
        payment.transitionTo(PaymentStatus.PROCESSING);

        int attemptNumber = attemptRepository
                .findTopByPaymentIdOrderByAttemptNumberDesc(paymentId)
                .map(attempt -> attempt.getAttemptNumber() + 1)
                .orElse(1);

        PaymentAttempt attempt = new PaymentAttempt(payment, attemptNumber);
        attemptRepository.save(attempt);

        if (payment.getStatus() != previousStatus) {
            outboxEventService.recordPaymentUpdated(payment);

            eventPublisher.publishEvent(
                    new PaymentUpdatedEvent(
                            payment.getUser().getId(),
                            payment.getId()
                    )
            );
        }

        return new ProcessingContext(payment, attempt.getId());
    }

    @Transactional
    public PaymentResponse markProviderResult(
            UUID userId,
            UUID paymentId,
            UUID attemptId,
            ProviderPaymentResult result
    ) {
        Payment payment = paymentRepository.findByIdAndUserIdForUpdate(
                paymentId, userId
        ).orElseThrow(() -> new PaymentNotFoundException(paymentId));

        PaymentAttempt attempt = attemptRepository
                .findByIdAndPaymentId(attemptId, paymentId)
                .orElse(null);

        // A webhook or another operation may already have resolved this attempt.
        if (payment.getStatus() != PaymentStatus.PROCESSING
                || attempt == null
                || !"PROCESSING".equals(attempt.getStatus())) {
            return PaymentResponse.from(payment);
        }

        PaymentStatus targetStatus =
                result.status() == ProviderPaymentStatus.SUCCEEDED
                        ? PaymentStatus.COMPLETED
                        : PaymentStatus.FAILED;

        payment.transitionTo(targetStatus);
        attempt.complete(
                result.status().name(),
                result.providerReference(),
                result.message()
        );

        outboxEventService.recordPaymentUpdated(payment);

        eventPublisher.publishEvent(
                new PaymentUpdatedEvent(
                        payment.getUser().getId(),
                        payment.getId()
                )
        );

        return PaymentResponse.from(payment);
    }

    @Transactional
    public void markAttemptUnknown(UUID paymentId, UUID attemptId, String message) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElse(null);

        if (payment == null || payment.getStatus() != PaymentStatus.PROCESSING) {
            return;
        }

        PaymentAttempt attempt = attemptRepository
                .findByIdAndPaymentId(attemptId, paymentId)
                .orElse(null);

        if (attempt != null && "PROCESSING".equals(attempt.getStatus())) {
            attempt.complete("UNKNOWN", null, message);
        }
    }

    @Transactional
    public boolean markRazorpayPaymentCaptured(
            UUID paymentId,
            String expectedOrderId,
            String providerPaymentId
    ) {
        if (paymentId == null
                || expectedOrderId == null || expectedOrderId.isBlank()
                || providerPaymentId == null || providerPaymentId.isBlank()) {
            return false;
        }

        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElse(null);

        if (payment == null
                || (payment.getStatus() != PaymentStatus.PROCESSING
                    && payment.getStatus() != PaymentStatus.CREATED)
                || !expectedOrderId.equals(payment.getRazorpayOrderId())) {
            return false;
        }

        if (payment.getStatus() == PaymentStatus.CREATED) {
            payment.transitionTo(PaymentStatus.PROCESSING);
        }
        payment.transitionTo(PaymentStatus.COMPLETED);

        PaymentAttempt attempt = attemptRepository
                .findByPaymentIdAndProviderReference(paymentId, providerPaymentId)
                .orElseGet(() -> {
                    int attemptNumber = attemptRepository
                            .findTopByPaymentIdOrderByAttemptNumberDesc(paymentId)
                            .map(existing -> existing.getAttemptNumber() + 1)
                            .orElse(1);
                    return new PaymentAttempt(payment, attemptNumber);
                });

        attempt.complete(
                "SUCCEEDED",
                providerPaymentId,
                "Payment captured by Razorpay"
        );
        attemptRepository.save(attempt);

        outboxEventService.recordPaymentUpdated(payment);

        eventPublisher.publishEvent(
                new PaymentUpdatedEvent(
                        payment.getUser().getId(),
                        payment.getId()
                )
        );

        return true;
    }

    public record ProcessingContext(Payment payment, UUID attemptId) {
    }
}
