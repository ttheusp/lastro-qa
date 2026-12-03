package com.example.payments.consent.domain;

public enum ConsentStatus {
    AWAITING_AUTHORISATION,
    AUTHORISED,
    REJECTED,
    REVOKED,
    EXPIRED,
    CONSUMED
}
