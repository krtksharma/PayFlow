package com.kartik.payflow.common;


import com.kartik.payflow.payment.application.exception.IdempotencyKeyConflictException;
import com.kartik.payflow.payment.application.exception.InvalidPaginationRequestException;
import com.kartik.payflow.payment.domain.exception.InvalidPaymentTransitionException;
import com.kartik.payflow.payment.application.exception.PaymentNotFoundException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(
            MethodArgumentNotValidException exception) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage()
                ));

        return errorResponse(
                HttpStatus.BAD_REQUEST,
                "Request validation failed",
                fieldErrors
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableRequest(
            HttpMessageNotReadableException exception) {

        return errorResponse(
                HttpStatus.BAD_REQUEST,
                "Request body is malformed or contains invalid values",
                Map.of()
        );
    }

    private ResponseEntity<ApiError> errorResponse(
            HttpStatus status,
            String message,
            Map<String, String> fieldErrors) {

        ApiError error = new ApiError(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                fieldErrors
        );

        return ResponseEntity.status(status).body(error);
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ApiError> handlePaymentNotFound(
            PaymentNotFoundException exception) {

        return errorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage(),
                Map.of()
        );
    }

    @ExceptionHandler(InvalidPaymentTransitionException.class)
    public ResponseEntity<ApiError> handleInvalidTransition(
            InvalidPaymentTransitionException exception) {

        return errorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage(),
                Map.of()
        );
    }

    @ExceptionHandler(InvalidPaginationRequestException.class)
    public ResponseEntity<ApiError> handleInvalidPagination(
            InvalidPaginationRequestException exception) {

        return errorResponse(
                HttpStatus.BAD_REQUEST,
                exception.getMessage(),
                Map.of()
        );
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLockingFailure(
            OptimisticLockingFailureException exception) {

        return errorResponse(
                HttpStatus.CONFLICT,
                "The payment was modified by another request. "
                        + "Please retrieve its latest state and retry "
                        + "if the operation is still appropriate.",
                Map.of()
        );
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ResponseEntity<ApiError> handleIdempotencyConflict(
            IdempotencyKeyConflictException exception
    ) {
        return errorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage(),
                Map.of()
        );
    }
}