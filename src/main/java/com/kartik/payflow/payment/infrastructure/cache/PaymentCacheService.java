package com.kartik.payflow.payment.infrastructure.cache;

import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class PaymentCacheService {

    private final CacheManager cacheManager;

    public PaymentCacheService(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void evictPaymentCache(PaymentUpdatedEvent event) {
        Cache cache = cacheManager.getCache("payments");

        if (cache != null) {
            cache.evictIfPresent(event.userId() + ":" + event.paymentId());
        }
    }
}