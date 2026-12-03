package com.example.payments.initiation.application;

import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

/** Fixture do integrado: grava e lê pagamentos direto no payments-db (massa por estado de negócio + estado da evidência). */
final class PagamentosNoBanco {

    private static final String REGISTROS = """
            SELECT id, consent_id, amount::text AS amount, currency, creditor_name, creditor_account, status, status_reason,
                   end_to_end_id, idempotency_key, settled_at::text AS settled_at,
                   created_at::text AS created_at, updated_at::text AS updated_at
              FROM payment""";

    private final JdbcTemplate jdbc;

    PagamentosNoBanco(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    PagamentoTeste gravar(PagamentoTeste p) {
        jdbc.update("""
                        INSERT INTO payment (id, consent_id, amount, currency, creditor_name, creditor_account, status, status_reason,
                                             end_to_end_id, idempotency_key, settled_at, created_at, updated_at)
                        VALUES (?, ?, ?::numeric, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                p.id(), p.consentId(), p.valor(), p.moeda(), p.nomeCredor(), p.contaCredor(), p.status(), p.motivoStatus(),
                p.endToEndId(), p.chaveIdempotencia(), p.liquidadoEm() == null ? null : Timestamp.from(p.liquidadoEm()),
                Timestamp.from(p.criadoEm()), Timestamp.from(p.atualizadoEm()));
        return p;
    }

    String status(String id) {
        return jdbc.queryForObject("SELECT status FROM payment WHERE id = ?", String.class, id);
    }

    /** Registro inteiro (todas as colunas), lido do banco real, para a evidência do estado (T-20). */
    Map<String, Object> registro(String id) {
        return jdbc.queryForMap(REGISTROS + " WHERE id = ?", id);
    }

    /** Pagamentos gravados com a chave de idempotência, inteiros. */
    List<Map<String, Object>> registrosComChave(String chave) {
        return jdbc.queryForList(REGISTROS + " WHERE idempotency_key = ? ORDER BY created_at, id", chave);
    }
}
