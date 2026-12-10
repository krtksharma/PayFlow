package com.kartik.payflow.payment.application;

import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.provider.PaymentProvider;
import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import org.springframework.context.ApplicationEventPublisher;

import com.kartik.payflow.payment.api.dto.CreatePaymentRequest;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.api.dto.PaymentDetailResponse;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.application.exception.IdempotencyKeyConflictException;
import com.kartik.payflow.payment.application.exception.InvalidPaginationRequestException;
import com.kartik.payflow.payment.application.exception.PaymentNotFoundException;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.payment.application.util.RequestFingerprint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import com.kartik.payflow.user.domain.User;
import com.kartik.payflow.user.infrastructure.persistence.UserRepository;

@Service
public class PaymentService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final Clock clock;
    private final PaymentProvider paymentProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final OutboxEventService outboxEventService;

    private final UserRepository userRepository;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAttemptRepository attemptRepository,
            Clock clock,
            PaymentProvider paymentProvider,
            ApplicationEventPublisher eventPublisher,
            OutboxEventService outboxEventService,
            UserRepository userRepository
        ) {
        this.userRepository = userRepository;
        this.paymentRepository = paymentRepository;
        this.attemptRepository = attemptRepository;
        this.clock = clock;
        this.paymentProvider = paymentProvider;
        this.eventPublisher = eventPublisher;
        this.outboxEventService = outboxEventService;
    }

    @Transactional
    public PaymentResponse createPayment(
            UUID userId,
            CreatePaymentRequest request,
            String idempotencyKey
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user not found"));

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return createAndSavePayment(user, request, null, null);
        }

        String fingerprint = RequestFingerprint.payment(
                request.amount(),
                request.currency()
        );

        String currency = request.currency().toUpperCase(Locale.ROOT);

        paymentRepository.insertIfIdempotencyKeyAbsent(
                UUID.randomUUID(),
                userId,
                request.amount(),
                currency,
                PaymentStatus.CREATED.name(),
                Instant.now(clock),
                idempotencyKey,
                fingerprint
        );

        Payment payment = paymentRepository
                .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Payment was not found after idempotency insert"
                ));

        if (!fingerprint.equals(payment.getRequestFingerprint())) {
            throw new IdempotencyKeyConflictException(
                    "Idempotency key was already used with different request data"
            );
        }

        return PaymentResponse.from(payment);
    }

    private PaymentResponse createAndSavePayment(
            User user,
            CreatePaymentRequest request,
            String idempotencyKey,
            String fingerprint
    ) {
        Payment payment = new Payment(
                UUID.randomUUID(),
                user,
                request.amount(),
                request.currency().toUpperCase(Locale.ROOT),
                PaymentStatus.CREATED,
                Instant.now(clock)
        );

        payment.setIdempotencyKey(idempotencyKey);
        payment.setRequestFingerprint(fingerprint);

        Payment savedPayment = paymentRepository.save(payment);

        return PaymentResponse.from(savedPayment);
    }

    @Transactional(readOnly = true)
    public PaymentDetailResponse getPayment(UUID userId, UUID paymentId) {
        Payment payment = findPaymentOrThrow(userId, paymentId);
        return PaymentDetailResponse.from(
                payment,
                attemptRepository.findAllByPaymentIdOrderByAttemptNumberAsc(paymentId)
        );
    }

    @Transactional(readOnly = true)
    public Page<PaymentResponse> getPayments(
            UUID userId,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new InvalidPaginationRequestException(
                    "Page number must not be negative"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPaginationRequestException(
                    "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }

        Sort sort = Sort.by(
                Sort.Order.desc("createdAt"),
                Sort.Order.desc("id")
        );

        Pageable pageable = PageRequest.of(page, size, sort);

        return paymentRepository.findAllByUserId(userId, pageable)
                .map(PaymentResponse::from);
    }

    private Payment findPaymentOrThrow(UUID userId, UUID paymentId) {
        return paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}