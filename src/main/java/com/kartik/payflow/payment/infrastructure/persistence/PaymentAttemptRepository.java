package com.kartik.payflow.payment.infrastructure.persistence;

import com.kartik.payflow.payment.domain.PaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentAttemptRepository
        extends JpaRepository<PaymentAttempt, UUID> {

    Optional<PaymentAttempt>
    findTopByPaymentIdOrderByAttemptNumberDesc(UUID paymentId);

    Optional<PaymentAttempt> findByPaymentIdAndProviderReference(UUID paymentId, String providerReference);

    List<PaymentAttempt> findAllByPaymentIdOrderByAttemptNumberAsc(UUID paymentId);

    Optional<PaymentAttempt> findByIdAndPaymentId(UUID attemptId, UUID paymentId);
}
