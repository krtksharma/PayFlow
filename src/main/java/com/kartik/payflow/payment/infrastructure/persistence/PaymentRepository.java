
package com.kartik.payflow.payment.infrastructure.persistence;

import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;


import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByUserIdAndIdempotencyKey(
            UUID userId,
            String idempotencyKey
    );

    @Modifying
    @Query(value = """
        INSERT INTO payments (
            id,
            user_id,
            amount,
            currency,
            status,
            created_at,
            version,
            idempotency_key,
            request_fingerprint
        )
        VALUES (
            :id,
            :userId,
            :amount,
            :currency,
            :status,
            :createdAt,
            0,
            :idempotencyKey,
            :fingerprint
        )
        ON CONFLICT (user_id, idempotency_key) DO NOTHING
        """, nativeQuery = true)
    int insertIfIdempotencyKeyAbsent(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("amount") BigDecimal amount,
            @Param("currency") String currency,
            @Param("status") String status,
            @Param("createdAt") Instant createdAt,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("fingerprint") String fingerprint
    );

    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);

    Page<Payment> findByStatusAndProcessingStartedAtBefore(
            PaymentStatus status,
            Instant cutoff,
            Pageable pageable
    );

    Page<Payment> findByStatusAndRazorpayOrderIdIsNotNullAndCreatedAtBefore(
            PaymentStatus status,
            Instant cutoff,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :paymentId")
    Optional<Payment> findByIdForUpdate(
            @Param("paymentId") UUID paymentId
    );

    Optional<Payment> findByIdAndUserId(UUID paymentId, UUID userId);

    Page<Payment> findAllByUserId(UUID userId, Pageable pageable);

    Optional<Payment> findByRazorpayOrderIdAndUserId(
            String razorpayOrderId,
            UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
       SELECT p FROM Payment p
       WHERE p.id = :paymentId
       AND p.user.id = :userId
       """)
    Optional<Payment> findByIdAndUserIdForUpdate(
            @Param("paymentId") UUID paymentId,
            @Param("userId") UUID userId
    );
}
