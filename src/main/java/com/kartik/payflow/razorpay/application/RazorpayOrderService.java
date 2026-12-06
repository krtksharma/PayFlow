package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.razorpay.config.RazorpayProperties;
import com.kartik.payflow.razorpay.api.dto.RazorpayOrderCheckoutResponse;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.exception.InvalidPaymentTransitionException;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.razorpay.client.RazorpayOrderApiResponse;
import com.kartik.payflow.razorpay.client.RazorpayOrderRequest;
import com.kartik.payflow.razorpay.client.RazorpayOrderPaymentsApiResponse;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class RazorpayOrderService {

    private final PaymentRepository paymentRepository;
    private final RestClient razorpayRestClient;
    private final RazorpayProperties razorpayProperties;

    public RazorpayOrderService(
            PaymentRepository paymentRepository,
            RestClient razorpayRestClient,
            RazorpayProperties razorpayProperties) {

        this.paymentRepository = paymentRepository;
        this.razorpayRestClient = razorpayRestClient;
        this.razorpayProperties = razorpayProperties;
    }

    @Transactional
    public RazorpayOrderCheckoutResponse createOrder(UUID userId, UUID paymentId) {

        Payment payment = paymentRepository
                .findByIdAndUserIdForUpdate(paymentId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Payment not found"
                ));

        if (payment.getStatus() != PaymentStatus.CREATED) {
            throw new InvalidPaymentTransitionException(
                    "A Razorpay order can only be created for a payment "
                            + "in CREATED status"
            );
        }

        long amountInPaise = convertToPaise(payment.getAmount());

        if (!"INR".equals(payment.getCurrency())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Razorpay integration currently supports INR only"
            );
        }

        // Reuse an order if one was already created.
        if (payment.getRazorpayOrderId() != null
                && !payment.getRazorpayOrderId().isBlank()) {

            return buildCheckoutResponse(
                    payment,
                    payment.getRazorpayOrderId(),
                    amountInPaise,
                    true
            );
        }

        if (razorpayProperties.getKeyId() == null
                || razorpayProperties.getKeyId().isBlank()
                || razorpayProperties.getKeySecret() == null
                || razorpayProperties.getKeySecret().isBlank()) {

            throw new RazorpayProviderException(
                    "Razorpay credentials are not configured"
            );
        }

        RazorpayOrderRequest request = new RazorpayOrderRequest(
                amountInPaise,
                payment.getCurrency(),
                payment.getId().toString()
        );

        RazorpayOrderApiResponse providerResponse;

        try {
            providerResponse = razorpayRestClient.post()
                    .uri("/orders")
                    .headers(headers -> headers.setBasicAuth(
                            razorpayProperties.getKeyId(),
                            razorpayProperties.getKeySecret()
                    ))
                    .body(request)
                    .retrieve()
                    .body(RazorpayOrderApiResponse.class);

        } catch (RestClientException exception) {
            throw new RazorpayProviderException(
                    "Unable to create Razorpay order",
                    exception
            );
        }

        if (providerResponse == null
                || providerResponse.id() == null
                || providerResponse.id().isBlank()) {

            throw new RazorpayProviderException(
                    "Razorpay returned an invalid order response"
            );
        }

        if (!Long.valueOf(amountInPaise).equals(providerResponse.amount())
                || !payment.getCurrency().equals(providerResponse.currency())) {

            throw new RazorpayProviderException(
                    "Razorpay order details do not match the payment"
            );
        }

        payment.setRazorpayOrderId(providerResponse.id());

        paymentRepository.save(payment);

        return buildCheckoutResponse(
                payment,
                providerResponse.id(),
                amountInPaise,
                false
        );
    }

    public RazorpayOrderPaymentsApiResponse fetchOrderPayments(String orderId) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("Razorpay order ID is required");
        }

        if (razorpayProperties.getKeyId() == null
                || razorpayProperties.getKeyId().isBlank()
                || razorpayProperties.getKeySecret() == null
                || razorpayProperties.getKeySecret().isBlank()) {
            throw new RazorpayProviderException(
                    "Razorpay credentials are not configured"
            );
        }

        try {
            RazorpayOrderPaymentsApiResponse response = razorpayRestClient.get()
                    .uri("/orders/{orderId}/payments", orderId)
                    .headers(headers -> headers.setBasicAuth(
                            razorpayProperties.getKeyId(),
                            razorpayProperties.getKeySecret()
                    ))
                    .retrieve()
                    .body(RazorpayOrderPaymentsApiResponse.class);

            if (response == null || response.items() == null) {
                throw new RazorpayProviderException(
                        "Razorpay returned an invalid order payments response"
                );
            }

            return response;

        } catch (RestClientException exception) {
            throw new RazorpayProviderException(
                    "Unable to fetch Razorpay order payments",
                    exception
            );
        }
    }

    private long convertToPaise(BigDecimal amount) {

        if (amount == null
                || amount.compareTo(new BigDecimal("1.00")) < 0
                || amount.stripTrailingZeros().scale() > 2) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "INR payment amount must be at least 1.00 "
                            + "and have at most two decimal places"
            );
        }

        try {
            return amount.movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment amount"
            );
        }
    }

    private RazorpayOrderCheckoutResponse buildCheckoutResponse(
            Payment payment,
            String razorpayOrderId,
            long amountInPaise,
            boolean reused) {

        return new RazorpayOrderCheckoutResponse(
                payment.getId().toString(),
                razorpayOrderId,
                razorpayProperties.getKeyId(),
                amountInPaise,
                payment.getCurrency(),
                "created",
                reused
        );
    }
}