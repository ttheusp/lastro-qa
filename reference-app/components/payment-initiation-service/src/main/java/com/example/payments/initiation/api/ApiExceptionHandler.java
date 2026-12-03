package com.example.payments.initiation.api;

import com.example.payments.initiation.application.PaymentNotFoundException;
import com.example.payments.initiation.application.PaymentRejectedException;
import com.example.payments.initiation.clients.ConsentClient.ConsentNotFoundException;
import com.example.payments.initiation.domain.InvalidPaymentTransitionException;
import com.example.payments.initiation.domain.RejectionReason;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;

/** Corpo de erro no formato mais comum da empresa: timestamp, code, message, error, details[reference, message]. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record Detail(String reference, String message) { }

    public record ErrorResponse(Instant timestamp, String code, String message, String error, List<Detail> details) { }

    @ExceptionHandler(PaymentRejectedException.class)
    ResponseEntity<ErrorResponse> rejected(PaymentRejectedException e) {
        return error(HttpStatus.UNPROCESSABLE_CONTENT, e.getReason().name(), e.getMessage(),
                List.of(new Detail(referenceOf(e.getReason()), describe(e.getReason()))));
    }

    @ExceptionHandler(ConsentNotFoundException.class)
    ResponseEntity<ErrorResponse> consentNotFound(ConsentNotFoundException e) {
        return error(HttpStatus.UNPROCESSABLE_CONTENT, "CONSENT_NOT_FOUND", e.getMessage(),
                List.of(new Detail("consentId", "Consentimento não encontrado")));
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(PaymentNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", e.getMessage(), List.of());
    }

    @ExceptionHandler(InvalidPaymentTransitionException.class)
    ResponseEntity<ErrorResponse> invalidTransition(InvalidPaymentTransitionException e) {
        return error(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", e.getMessage(), List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> invalidBody(MethodArgumentNotValidException e) {
        var details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new Detail(f.getField(), f.getDefaultMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Requisição inválida", details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingRequestHeaderException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorResponse> badRequest(Exception e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Requisição inválida", List.of());
    }

    private static String referenceOf(RejectionReason reason) {
        return switch (reason) {
            case CONSENT_NOT_AUTHORISED, CONSENT_EXPIRED -> "consentId";
            case AMOUNT_NOT_POSITIVE, AMOUNT_ABOVE_CONSENT_LIMIT -> "amount";
            case CURRENCY_NOT_SUPPORTED -> "currency";
        };
    }

    private static String describe(RejectionReason reason) {
        return switch (reason) {
            case CONSENT_NOT_AUTHORISED -> "Consentimento não está autorizado";
            case CONSENT_EXPIRED -> "Consentimento expirado";
            case AMOUNT_NOT_POSITIVE -> "Valor deve ser maior que zero";
            case AMOUNT_ABOVE_CONSENT_LIMIT -> "Valor acima do limite do consentimento";
            case CURRENCY_NOT_SUPPORTED -> "Moeda não suportada";
        };
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message, List<Detail> details) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), code, message, status.getReasonPhrase(), details));
    }
}
