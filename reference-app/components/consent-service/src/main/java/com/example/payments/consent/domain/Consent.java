package com.example.payments.consent.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "consent")
public class Consent {

    @Id
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConsentType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConsentStatus status;

    @Column(name = "max_amount_per_payment", nullable = false, precision = 18, scale = 2)
    private BigDecimal maxAmountPerPayment;

    @Column(name = "expiration_date_time", nullable = false)
    private LocalDateTime expirationDateTime;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Consent() {
        // JPA
    }

    public static Consent create(ConsentType type, BigDecimal maxAmountPerPayment, LocalDateTime expirationDateTime, Instant now) {
        var consent = new Consent();
        consent.id = UUID.randomUUID().toString();
        consent.type = type;
        consent.status = ConsentStatus.AWAITING_AUTHORISATION;
        consent.maxAmountPerPayment = maxAmountPerPayment;
        consent.expirationDateTime = expirationDateTime;
        consent.createdAt = now;
        consent.updatedAt = now;
        return consent;
    }

    public void authorise(Instant now) {
        transition(ConsentStatus.AWAITING_AUTHORISATION, ConsentStatus.AUTHORISED, now);
    }

    public void reject(Instant now) {
        transition(ConsentStatus.AWAITING_AUTHORISATION, ConsentStatus.REJECTED, now);
    }

    public void revoke(Instant now) {
        transition(ConsentStatus.AUTHORISED, ConsentStatus.REVOKED, now);
    }

    public void expire(Instant now) {
        if (status != ConsentStatus.AWAITING_AUTHORISATION && status != ConsentStatus.AUTHORISED) {
            throw new InvalidConsentTransitionException(id, status, ConsentStatus.EXPIRED);
        }
        status = ConsentStatus.EXPIRED;
        updatedAt = now;
    }

    /** Pagamento liquidado com este consentimento. Só consentimentos únicos são consumidos. */
    public void consume(Instant now) {
        if (type != ConsentType.SINGLE) {
            return;
        }
        status = ConsentStatus.CONSUMED;
        updatedAt = now;
    }

    public boolean isExpired() {
        return LocalDateTime.now().isAfter(expirationDateTime);
    }

    private void transition(ConsentStatus expected, ConsentStatus target, Instant now) {
        if (status != expected) {
            throw new InvalidConsentTransitionException(id, status, target);
        }
        status = target;
        updatedAt = now;
    }

    public String getId() { return id; }
    public ConsentType getType() { return type; }
    public ConsentStatus getStatus() { return status; }
    public BigDecimal getMaxAmountPerPayment() { return maxAmountPerPayment; }
    public LocalDateTime getExpirationDateTime() { return expirationDateTime; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
