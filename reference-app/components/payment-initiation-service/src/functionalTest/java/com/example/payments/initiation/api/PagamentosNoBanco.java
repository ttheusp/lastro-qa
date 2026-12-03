package com.example.payments.initiation.api;

import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Fixture: grava e lê pagamentos direto no banco do componente (massa por estado de negócio + evidência do estado). */
final class PagamentosNoBanco {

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

    /**
     * Registro inteiro (todas as colunas da tabela payment), lido do banco real, para a evidência do estado (T-20).
     * Valores e instantes vêm como texto do PostgreSQL, para a evidência mostrar exatamente o que está gravado.
     */
    Map<String, Object> registro(String id) {
        return jdbc.queryForMap("""
                SELECT id, consent_id, amount::text AS amount, currency, creditor_name, creditor_account, status, status_reason,
                       end_to_end_id, idempotency_key, settled_at::text AS settled_at,
                       created_at::text AS created_at, updated_at::text AS updated_at
                  FROM payment WHERE id = ?""", id);
    }

    // ---- PAG-101 (criação): leitura do que a solicitação do teste gravou ----

    private static final String REGISTROS = """
            SELECT id, consent_id, amount::text AS amount, currency, creditor_name, creditor_account, status, status_reason,
                   end_to_end_id, idempotency_key, settled_at::text AS settled_at,
                   created_at::text AS created_at, updated_at::text AS updated_at
              FROM payment""";
    private static final Pattern DECIMAL = Pattern.compile("^-?\\d{1,16}(\\.\\d{1,2})?$");

    /** Pagamentos gravados com a chave de idempotência, inteiros, do mais antigo para o mais novo. */
    List<Map<String, Object>> registrosComChave(String chave) {
        return jdbc.queryForList(REGISTROS + " WHERE idempotency_key = ? ORDER BY created_at, id", chave);
    }

    /**
     * Pagamentos que a solicitação do teste pode ter gerado: mesma chave, mesmo consentimento, mesma conta do credor ou
     * mesmo valor. Serve para provar "nenhum efeito" quando o corpo enviado não tem um desses campos. Os quatro precisam
     * ser únicos por teste: use {@code PedidosDePagamento.validoComValorUnico} (o valor padrão, 500.00, não é único).
     */
    List<Map<String, Object>> registrosDaSolicitacao(PedidoDePagamentoTeste pedido) {
        String valor = pedido.valor() != null && DECIMAL.matcher(pedido.valor()).matches() ? pedido.valor() : null;
        return jdbc.queryForList(REGISTROS
                + " WHERE idempotency_key = ? OR consent_id = ? OR creditor_account = ? OR amount = CAST(? AS numeric)"
                + " ORDER BY created_at, id", pedido.chaveIdempotencia(), pedido.consentId(), pedido.contaCredor(), valor);
    }

    boolean existe(String id) {
        return jdbc.queryForObject("SELECT count(*) FROM payment WHERE id = ?", Integer.class, id) > 0;
    }

    /** Pagamento lido do banco como massa tipada, para a comparação recursiva com o esperado (T-06). */
    PagamentoTeste lido(String id) {
        return jdbc.queryForObject("""
                SELECT id, consent_id, amount::text AS amount, currency, creditor_name, creditor_account, status, status_reason,
                       end_to_end_id, idempotency_key, settled_at, created_at, updated_at
                  FROM payment WHERE id = ?""", (rs, linha) -> new PagamentoTeste(
                rs.getString("id"), rs.getString("consent_id"), rs.getString("amount"), rs.getString("currency"),
                rs.getString("creditor_name"), rs.getString("creditor_account"), rs.getString("status"),
                rs.getString("status_reason"), rs.getString("end_to_end_id"), rs.getString("idempotency_key"),
                instante(rs.getObject("settled_at", OffsetDateTime.class)), instante(rs.getObject("created_at", OffsetDateTime.class)),
                instante(rs.getObject("updated_at", OffsetDateTime.class))), id);
    }

    private static Instant instante(OffsetDateTime valor) {
        return valor == null ? null : valor.toInstant();
    }
}
