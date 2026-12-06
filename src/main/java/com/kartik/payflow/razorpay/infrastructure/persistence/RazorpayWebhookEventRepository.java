
package com.kartik.payflow.razorpay.infrastructure.persistence;

import com.kartik.payflow.razorpay.infrastructure.persistence.RazorpayWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface RazorpayWebhookEventRepository
        extends JpaRepository<RazorpayWebhookEvent, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO razorpay_webhook_events (
                id,
                event_id,
                event_type,
                razorpay_order_id,
                razorpay_payment_id,
                processing_status,
                received_at,
                processed_at
            )
            VALUES (
                :id,
                :eventId,
                :eventType,
                :razorpayOrderId,
                :razorpayPaymentId,
                'IGNORED',
                :receivedAt,
                :processedAt
            )
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfEventAbsent(
            @Param("id") UUID id,
            @Param("eventId") String eventId,
            @Param("eventType") String eventType,
            @Param("razorpayOrderId") String razorpayOrderId,
            @Param("razorpayPaymentId") String razorpayPaymentId,
            @Param("receivedAt") Instant receivedAt,
            @Param("processedAt") Instant processedAt
    );

    @Modifying
    @Query(value = """
            UPDATE razorpay_webhook_events
            SET processing_status = :status,
                processed_at = :processedAt
            WHERE event_id = :eventId
            """, nativeQuery = true)
    int updateProcessingStatus(
            @Param("eventId") String eventId,
            @Param("status") String status,
            @Param("processedAt") Instant processedAt
    );
}
