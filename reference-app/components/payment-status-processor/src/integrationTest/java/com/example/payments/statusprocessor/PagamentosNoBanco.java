package com.example.payments.statusprocessor;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Fixture: grava e lê pagamentos no payments-db (store compartilhado com o payment-initiation-service). */
final class PagamentosNoBanco {

    private final JdbcTemplate jdbc;

    PagamentosNoBanco(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Pagamento que a empresa já cancelou pela API (IDs únicos por execução, T-11). */
    void gravarCancelado(String paymentId) {
        Timestamp agora = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO payment (id, consent_id, amount, currency, creditor_name, creditor_account, status, status_reason,
                                             end_to_end_id, idempotency_key, settled_at, created_at, updated_at)
                        VALUES (?, ?, 150.00, 'BRL', 'Loja Exemplo', '0001-12345-6', 'CANCELLED', NULL, ?, ?, NULL, ?, ?)
                        """,
                paymentId, UUID.randomUUID().toString(), "E99999999202612010000" + paymentId.substring(0, 11).toUpperCase(),
                UUID.randomUUID().toString(), agora, agora);
    }

    String status(String paymentId) {
        return jdbc.queryForObject("SELECT status FROM payment WHERE id = ?", String.class, paymentId);
    }
}
