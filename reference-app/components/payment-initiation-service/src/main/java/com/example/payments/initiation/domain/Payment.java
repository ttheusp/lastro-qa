package com.example.payments.initiation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment")
public class Payment {

    @Id
    private String id;

    @Column(name = "consent_id", nullable = false)
    private String consentId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "creditor_name", nullable = false)
    private String creditorName;

    @Column(name = "creditor_account", nullable = false)
    private String creditorAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "status_reason")
    private String statusReason;

    @Column(name = "end_to_end_id", nullable = false)
    private String endToEndId;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Payment() {
        // JPA
    }

    public static Payment pending(String idempotencyKey, String consentId, BigDecimal amount, String currency,
                                  String creditorName, String creditorAccount, Instant now) {
        var payment = new Payment();
        payment.id = UUID.randomUUID().toString();
        payment.idempotencyKey = idempotencyKey;
        payment.consentId = consentId;
        payment.amount = amount;
        payment.currency = currency;
        payment.creditorName = creditorName;
        payment.creditorAccount = creditorAccount;
        payment.status = PaymentStatus.PENDING_SETTLEMENT;
        payment.endToEndId = EndToEndId.generate(now);
        payment.createdAt = now;
        payment.updatedAt = now;
        return payment;
    }

    public void cancel(Instant now) {
        if (status != PaymentStatus.PENDING_SETTLEMENT) {
            throw new InvalidPaymentTransitionException(id, status, PaymentStatus.CANCELLED);
        }
        status = PaymentStatus.CANCELLED;
        updatedAt = now;
    }

    public String getId() { return id; }
    public String getConsentId() { return consentId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getCreditorName() { return creditorName; }
    public String getCreditorAccount() { return creditorAccount; }
    public PaymentStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public String getEndToEndId() { return endToEndId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getSettledAt() { return settledAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
