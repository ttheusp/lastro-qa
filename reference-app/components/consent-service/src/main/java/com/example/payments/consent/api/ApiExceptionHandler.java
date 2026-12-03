package com.example.payments.consent.api;

import com.example.payments.consent.application.ConsentNotFoundException;
import com.example.payments.consent.domain.InvalidConsentTransitionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.List;

/** Corpo de erro no formato mais comum da empresa: timestamp, code, message, error, details[reference, message]. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record Detail(String reference, String message) { }

    public record ErrorResponse(Instant timestamp, String code, String message, String error, List<Detail> details) { }

    @ExceptionHandler(ConsentNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(ConsentNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "CONSENT_NOT_FOUND", e.getMessage(), List.of());
    }

    @ExceptionHandler(InvalidConsentTransitionException.class)
    ResponseEntity<ErrorResponse> invalidTransition(InvalidConsentTransitionException e) {
        return error(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", e.getMessage(), List.of(new Detail("status", e.getMessage())));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> invalidBody(MethodArgumentNotValidException e) {
        var details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new Detail(f.getField(), f.getDefaultMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Requisição inválida", details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadable(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Requisição inválida", List.of());
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message, List<Detail> details) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), code, message, status.getReasonPhrase(), details));
    }
}
