package com.example.payments.initiation.api;

import com.example.payments.initiation.domain.Payment;
import com.example.payments.initiation.domain.PaymentStatus;

import java.time.Instant;

public record PaymentResponse(
        String paymentId,
        String consentId,
        PaymentStatus status,
        String amount,
        String currency,
        Creditor creditor,
        String endToEndId,
        String statusReason,
        Instant settledAt,
        Instant createdAt,
        Instant updatedAt) {

    public record Creditor(String name, String account) { }

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getConsentId(),
                payment.getStatus(),
                payment.getAmount().setScale(2).toPlainString(),
                payment.getCurrency(),
                new Creditor(payment.getCreditorName(), payment.getCreditorAccount()),
                payment.getEndToEndId(),
                payment.getStatusReason(),
                payment.getSettledAt(),
                payment.getCreatedAt(),
                payment.getUpdatedAt());
    }
}
