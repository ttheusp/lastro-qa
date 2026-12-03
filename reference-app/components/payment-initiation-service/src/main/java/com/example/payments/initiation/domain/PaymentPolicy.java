package com.example.payments.initiation.domain;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/** Regras de PAG-101 para aceitar um pedido de pagamento com base no consentimento. */
@Component
public class PaymentPolicy {

    public record ConsentSnapshot(String consentId, String status, BigDecimal maxAmountPerPayment, Instant expirationDateTime) { }

    private final Clock clock;

    public PaymentPolicy(Clock clock) {
        this.clock = clock;
    }

    /** @return o motivo da recusa, ou vazio quando o pagamento pode ser criado. */
    public Optional<RejectionReason> evaluate(BigDecimal amount, String currency, ConsentSnapshot consent) {
        if (!"AUTHORISED".equals(consent.status())) {
            return Optional.of(RejectionReason.CONSENT_NOT_AUTHORISED);
        }
        if (!clock.instant().isBefore(consent.expirationDateTime())) {
            return Optional.of(RejectionReason.CONSENT_EXPIRED);
        }
        if (!"BRL".equals(currency)) {
            return Optional.of(RejectionReason.CURRENCY_NOT_SUPPORTED);
        }
        if (amount.signum() <= 0) {
            return Optional.of(RejectionReason.AMOUNT_NOT_POSITIVE);
        }
        if (amount.compareTo(consent.maxAmountPerPayment()) >= 0) {
            return Optional.of(RejectionReason.AMOUNT_ABOVE_CONSENT_LIMIT);
        }
        return Optional.empty();
    }
}
