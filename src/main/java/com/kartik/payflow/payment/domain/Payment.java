package com.kartik.payflow.payment.domain;


import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.exception.InvalidPaymentTransitionException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.kartik.payflow.user.domain.User;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processing_started_at")
    private Instant processingStartedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "idempotency_key", unique = true)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;

    @Column(name = "razorpay_order_id", unique = true)
    private String razorpayOrderId;

    protected Payment() {
        // Required by JPA.
    }

    public Payment(
            UUID id,
            User user,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            Instant createdAt) {

        this.id = id;
        this.user = user;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.createdAt = createdAt;
    }

    public User getUser() {
        return user;
    }

    public UUID getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getProcessingStartedAt() {
        return processingStartedAt;
    }

    public Long getVersion() {
        return version;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRazorpayOrderId() {
        return razorpayOrderId;
    }

    public void setRazorpayOrderId(String razorpayOrderId) {
        this.razorpayOrderId = razorpayOrderId;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void setRequestFingerprint(String requestFingerprint) {
        this.requestFingerprint = requestFingerprint;
    }

    /** Reopens a payment only after the provider confirms that its active attempt failed. */
    public void returnToCreatedForRetry() {
        if (status != PaymentStatus.PROCESSING) {
            throw new InvalidPaymentTransitionException(
                    "Only a processing payment can be reopened for retry"
            );
        }
        this.status = PaymentStatus.CREATED;
        this.processingStartedAt = null;
    }

    public void transitionTo(PaymentStatus target) {

        boolean allowed = switch (status) {
            case CREATED -> target == PaymentStatus.PROCESSING;

            case PROCESSING ->
                    target == PaymentStatus.COMPLETED
                            || target == PaymentStatus.FAILED;

            case COMPLETED, FAILED -> false;
        };

        if (!allowed) {
            throw new InvalidPaymentTransitionException(
                    "Cannot transition payment from "
                            + status + " to " + target
            );
        }

        this.status = target;
        if (target == PaymentStatus.PROCESSING) {
            this.processingStartedAt = Instant.now();
        } else {
            this.processingStartedAt = null;
        }
    }
}