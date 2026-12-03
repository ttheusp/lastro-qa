package com.example.payments.consent.api;

import com.example.payments.consent.domain.Consent;
import com.example.payments.consent.domain.ConsentStatus;
import com.example.payments.consent.domain.ConsentType;

import java.time.Instant;
import java.time.ZoneOffset;

public record ConsentResponse(
        String consentId,
        ConsentType type,
        ConsentStatus status,
        String maxAmountPerPayment,
        Instant expirationDateTime,
        Instant createdAt,
        Instant updatedAt) {

    public static ConsentResponse from(Consent consent) {
        return new ConsentResponse(
                consent.getId(),
                consent.getType(),
                consent.getStatus(),
                consent.getMaxAmountPerPayment().setScale(2).toPlainString(),
                consent.getExpirationDateTime().toInstant(ZoneOffset.UTC),
                consent.getCreatedAt(),
                consent.getUpdatedAt());
    }
}
