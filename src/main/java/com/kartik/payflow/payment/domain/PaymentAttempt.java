package com.kartik.payflow.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "payment_attempts",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_payment_attempt_number",
        columnNames = {"payment_id", "attempt_number"}
    )
)
public class PaymentAttempt {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "provider_reference", length = 255)
    private String providerReference;

    @Column(length = 1000)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PaymentAttempt() {
    }

    public PaymentAttempt(Payment payment, int attemptNumber) {
        this.id = UUID.randomUUID();
        this.payment = payment;
        this.attemptNumber = attemptNumber;
        this.status = "PROCESSING";
        this.createdAt = Instant.now();
    }

    public void complete(
            String status,
            String providerReference,
            String message
    ) {
        this.status = status;
        this.providerReference = providerReference;
        this.message = message;
        this.completedAt = "PROCESSING".equals(status) ? null : Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Payment getPayment() {
        return payment;
    }

    public Integer getAttemptNumber() {
        return attemptNumber;
    }

    public String getStatus() {
        return status;
    }

    public String getProviderReference() {
        return providerReference;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
