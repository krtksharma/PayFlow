package com.kartik.payflow.razorpay.application.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_GATEWAY)
public class RazorpayProviderException extends RuntimeException {

    public RazorpayProviderException(String message) {
        super(message);
    }

    public RazorpayProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}