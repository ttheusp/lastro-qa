package com.example.payments.consent.domain;

public class InvalidConsentTransitionException extends RuntimeException {

    public InvalidConsentTransitionException(String consentId, ConsentStatus from, ConsentStatus to) {
        super("Consentimento %s não pode passar de %s para %s".formatted(consentId, from, to));
    }
}
