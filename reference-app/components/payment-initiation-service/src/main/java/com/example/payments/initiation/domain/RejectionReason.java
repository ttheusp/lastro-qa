package com.example.payments.initiation.domain;

public enum RejectionReason {
    CONSENT_NOT_AUTHORISED,
    CONSENT_EXPIRED,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_ABOVE_CONSENT_LIMIT,
    CURRENCY_NOT_SUPPORTED
}
