package com.example.payments.statusprocessor;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Fixture: grava e lê pagamentos no payments-db (store compartilhado com o payment-initiation-service), para a massa
 * por estado de negócio e para a evidência do estado real (T-20, ADR-0011).
 */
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

    /**
     * Registro inteiro (todas as colunas da tabela payment), lido do banco real, para a evidência do estado.
     * Valores e instantes vêm como texto do PostgreSQL, para a evidência mostrar exatamente o que está gravado.
     */
    Map<String, Object> registro(String paymentId) {
        return jdbc.queryForMap("""
                SELECT id, consent_id, amount::text AS amount, currency, creditor_name, creditor_account, status, status_reason,
                       end_to_end_id, idempotency_key, settled_at::text AS settled_at,
                       created_at::text AS created_at, updated_at::text AS updated_at
                  FROM payment WHERE id = ?""", paymentId);
    }
}
