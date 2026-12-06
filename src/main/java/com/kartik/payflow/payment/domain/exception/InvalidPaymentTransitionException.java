package com.kartik.payflow.payment.domain.exception;

public class InvalidPaymentTransitionException
        extends RuntimeException {

    public InvalidPaymentTransitionException(String message) {
        super(message);
    }
}