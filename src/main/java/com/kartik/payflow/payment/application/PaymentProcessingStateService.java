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
    public Payment markAsProcessing(UUID userId, UUID paymentId) {
        Payment payment = paymentRepository.findByIdAndUserIdForUpdate(
                paymentId, userId
        ).orElseThrow(() -> new PaymentNotFoundException(paymentId));

        PaymentStatus previousStatus = payment.getStatus();

        payment.transitionTo(PaymentStatus.PROCESSING);

        int attemptNumber = attemptRepository
                .findTopByPaymentIdOrderByAttemptNumberDesc(paymentId)
                .map(attempt -> attempt.getAttemptNumber() + 1)
                .orElse(1);

        attemptRepository.save(
                new PaymentAttempt(payment, attemptNumber)
        );

        if (payment.getStatus() != previousStatus) {
            outboxEventService.recordPaymentUpdated(payment);

            eventPublisher.publishEvent(
                    new PaymentUpdatedEvent(
                            payment.getUser().getId(),
                            payment.getId()
                    )
            );
        }

        return payment;
    }

    @Transactional
    public PaymentResponse markProviderResult(
            UUID userId,
            UUID paymentId,
            ProviderPaymentResult result
    ) {
        Payment payment = paymentRepository.findByIdAndUserIdForUpdate(
                paymentId, userId
        ).orElseThrow(() -> new PaymentNotFoundException(paymentId));

        PaymentStatus previousStatus = payment.getStatus();

        PaymentStatus targetStatus =
                result.status() == ProviderPaymentStatus.SUCCEEDED
                        ? PaymentStatus.COMPLETED
                        : PaymentStatus.FAILED;

        payment.transitionTo(targetStatus);

        PaymentAttempt attempt = findLatestAttempt(paymentId);
        attempt.complete(
                result.status().name(),
                result.providerReference(),
                result.message()
        );

        if (payment.getStatus() != previousStatus) {
            outboxEventService.recordPaymentUpdated(payment);

            eventPublisher.publishEvent(
                    new PaymentUpdatedEvent(
                            payment.getUser().getId(),
                            payment.getId()
                    )
            );
        }

        return PaymentResponse.from(payment);
    }

    @Transactional
    public void markAttemptUnknown(UUID paymentId, String message) {
        PaymentAttempt attempt = findLatestAttempt(paymentId);
        attempt.complete("UNKNOWN", null, message);
    }

    private PaymentAttempt findLatestAttempt(UUID paymentId) {
        return attemptRepository
                .findTopByPaymentIdOrderByAttemptNumberDesc(paymentId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Payment attempt not found: " + paymentId
                        )
                );
    }

    @Transactional
    public boolean markRazorpayPaymentCaptured(
            UUID paymentId,
            String expectedOrderId
    ) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElse(null);

        if (payment == null
                || payment.getStatus() != PaymentStatus.PROCESSING
                || !expectedOrderId.equals(payment.getRazorpayOrderId())) {
            return false;
        }

        payment.transitionTo(PaymentStatus.COMPLETED);
        outboxEventService.recordPaymentUpdated(payment);

        eventPublisher.publishEvent(
                new PaymentUpdatedEvent(
                        payment.getUser().getId(),
                        payment.getId()
                )
        );

        return true;
    }

}
