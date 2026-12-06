package com.kartik.payflow.payment.application.exception;

public class InvalidPaginationRequestException
        extends RuntimeException {

    public InvalidPaginationRequestException(String message) {
        super(message);
    }
}