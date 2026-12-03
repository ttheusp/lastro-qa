package com.example.payments.initiation.domain;

public class InvalidPaymentTransitionException extends RuntimeException {

    public InvalidPaymentTransitionException(String paymentId, PaymentStatus from, PaymentStatus to) {
        super("Pagamento %s não pode passar de %s para %s".formatted(paymentId, from, to));
    }
}
