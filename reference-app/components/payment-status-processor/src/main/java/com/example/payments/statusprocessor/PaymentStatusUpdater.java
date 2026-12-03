package com.example.payments.statusprocessor;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;

/** Aplica o resultado da liquidação no payments-db (tabela do payment-initiation-service). */
@Component
public class PaymentStatusUpdater {

    public record UpdatedPayment(String paymentId, String consentId, String status, String amount, String currency, String statusReason) { }

    public static class UnknownPaymentException extends RuntimeException {
        public UnknownPaymentException(String paymentId) {
            super("Pagamento %s não encontrado".formatted(paymentId));
        }
    }

    private static final Map<String, String> REASONS = Map.of(
            "INSUFFICIENT_FUNDS", "Saldo insuficiente",
            "ACCOUNT_BLOCKED", "Conta bloqueada",
            "INVALID_ACCOUNT", "Conta inválida");

    private final JdbcClient jdbc;
    private final Clock clock;

    public PaymentStatusUpdater(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public UpdatedPayment apply(SettlementResult result) {
        String status = "SETTLED".equals(result.result()) ? "SETTLED" : "REJECTED";
        String reason = "REJECTED".equals(status) ? REASONS.getOrDefault(result.reason(), result.reason()) : null;

        int updated = jdbc.sql("""
                        UPDATE payment
                           SET status = :status, status_reason = :reason, settled_at = :settledAt, updated_at = :now
                         WHERE id = :id
                        """)
                .param("status", status)
                .param("reason", reason)
                .param("settledAt", "SETTLED".equals(status) ? Timestamp.from(result.settledAt()) : null)
                .param("now", Timestamp.from(clock.instant()))
                .param("id", result.paymentId())
                .update();
        if (updated == 0) {
            throw new UnknownPaymentException(result.paymentId());
        }

        return jdbc.sql("SELECT id, consent_id, status, amount, currency, status_reason FROM payment WHERE id = :id")
                .param("id", result.paymentId())
                .query((rs, row) -> new UpdatedPayment(rs.getString("id"), rs.getString("consent_id"), rs.getString("status"),
                        rs.getBigDecimal("amount").setScale(2).toPlainString(), rs.getString("currency"), rs.getString("status_reason")))
                .single();
    }
}
