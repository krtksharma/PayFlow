package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.payment.application.PaymentProcessingStateService;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.razorpay.client.RazorpayOrderPaymentsApiResponse;
import com.kartik.payflow.razorpay.client.RazorpayPaymentApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class RazorpayPaymentRecoveryService {

    private static final Logger log =
            LoggerFactory.getLogger(RazorpayPaymentRecoveryService.class);

    private static final int BATCH_SIZE = 50;

    private final PaymentRepository paymentRepository;
    private final RazorpayOrderService razorpayOrderService;
    private final PaymentProcessingStateService stateService;
    private final Duration staleAfter;

    public RazorpayPaymentRecoveryService(
            PaymentRepository paymentRepository,
            RazorpayOrderService razorpayOrderService,
            PaymentProcessingStateService stateService,
            @Value("${payflow.payment-recovery.stale-after:PT10M}")
            Duration staleAfter
    ) {
        this.paymentRepository = paymentRepository;
        this.razorpayOrderService = razorpayOrderService;
        this.stateService = stateService;
        this.staleAfter = staleAfter;
    }

    @Scheduled(fixedDelayString =
            "${payflow.payment-recovery.poll-interval:60000}")
    public void recoverStalePayments() {

        Instant cutoff = Instant.now().minus(staleAfter);
        List<PaymentCandidate> candidates = new ArrayList<>();

        int pageNumber = 0;
        Page<Payment> page;

        // Reconcile both stale PROCESSING payments and CREATED payments whose
        // captured webhook may have been missed by the provider/network.
        do {
            page = paymentRepository.findByStatusAndProcessingStartedAtBefore(
                    PaymentStatus.PROCESSING,
                    cutoff,
                    PageRequest.of(pageNumber, BATCH_SIZE,
                            Sort.by(Sort.Direction.ASC, "processingStartedAt"))
            );
            addCandidates(page.getContent(), candidates);
            pageNumber++;
        } while (page.hasNext());

        pageNumber = 0;
        do {
            page = paymentRepository.findByStatusAndRazorpayOrderIdIsNotNullAndCreatedAtBefore(
                    PaymentStatus.CREATED,
                    cutoff,
                    PageRequest.of(pageNumber, BATCH_SIZE,
                            Sort.by(Sort.Direction.ASC, "createdAt"))
            );
            addCandidates(page.getContent(), candidates);
            pageNumber++;
        } while (page.hasNext());

        for (PaymentCandidate candidate : candidates) {
            reconcile(candidate);
        }
    }

    private void addCandidates(List<Payment> payments, List<PaymentCandidate> candidates) {
        for (Payment payment : payments) {
            candidates.add(new PaymentCandidate(
                    payment.getId(), payment.getRazorpayOrderId(),
                    payment.getAmount(), payment.getCurrency()
            ));
        }
    }

    private void reconcile(PaymentCandidate candidate) {

        if (candidate.orderId() == null
                || candidate.orderId().isBlank()
                || !"INR".equals(candidate.currency())) {
            return;
        }

        long expectedAmount;

        try {
            expectedAmount = candidate.amount()
                    .movePointRight(2)
                    .longValueExact();
        } catch (ArithmeticException exception) {
            log.warn(
                    "Skipping recovery for payment {} due to invalid amount",
                    candidate.paymentId()
            );
            return;
        }

        try {
            RazorpayOrderPaymentsApiResponse response =
                    razorpayOrderService.fetchOrderPayments(
                            candidate.orderId()
                    );

            RazorpayPaymentApiResponse capturedPayment = response.items().stream()
                    .filter(item -> item != null)
                    .filter(item -> matchesCapturedPayment(
                            item,
                            candidate,
                            expectedAmount
                    ))
                    .filter(item -> item.id() != null && !item.id().isBlank())
                    .findFirst()
                    .orElse(null);

            if (capturedPayment != null) {
                boolean completed = stateService.markRazorpayPaymentCaptured(
                        candidate.paymentId(),
                        candidate.orderId(),
                        capturedPayment.id()
                );

                if (completed) {
                    log.info(
                            "Recovered captured Razorpay payment {}",
                            candidate.paymentId()
                    );
                }
            }

        } catch (RazorpayProviderException exception) {
            log.warn(
                    "Could not reconcile Razorpay payment {}: {}",
                    candidate.paymentId(),
                    exception.getMessage()
            );
        }
    }

    private boolean matchesCapturedPayment(
            RazorpayPaymentApiResponse item,
            PaymentCandidate candidate,
            long expectedAmount
    ) {
        return "captured".equalsIgnoreCase(item.status())
                && candidate.orderId().equals(item.order_id())
                && item.amount() != null
                && item.amount() == expectedAmount
                && candidate.currency().equals(item.currency());
    }

    private record PaymentCandidate(
            UUID paymentId,
            String orderId,
            BigDecimal amount,
            String currency
    ) {
    }
}
