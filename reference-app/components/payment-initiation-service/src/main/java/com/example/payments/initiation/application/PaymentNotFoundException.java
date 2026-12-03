package com.example.payments.initiation.application;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(String paymentId) {
        super("Pagamento %s não encontrado".formatted(paymentId));
    }
}
