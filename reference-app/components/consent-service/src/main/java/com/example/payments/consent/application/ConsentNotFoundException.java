package com.example.payments.consent.application;

public class ConsentNotFoundException extends RuntimeException {

    public ConsentNotFoundException(String consentId) {
        super("Consentimento %s não encontrado".formatted(consentId));
    }
}
