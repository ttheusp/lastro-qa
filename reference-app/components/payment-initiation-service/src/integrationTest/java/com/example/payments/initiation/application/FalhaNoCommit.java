package com.example.payments.initiation.application;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Faz o COMMIT de uma transação falhar no PostgreSQL real, sem mexer no código de produção: uma constraint trigger
 * {@code DEFERRABLE INITIALLY DEFERRED} que lança exceção só para a linha do teste (cláusula WHEN). Como é adiada, o
 * INSERT/UPDATE passa e a exceção acontece no COMMIT, depois de tudo o que o serviço faz dentro da transação.
 *
 * <p>Criada e removida pelo próprio teste (try-with-resources). O nome é único por execução (T-11), e a condição filtra
 * pela linha do teste, então os outros testes que usam o mesmo banco não são afetados (T-13).
 */
final class FalhaNoCommit implements AutoCloseable {

    private final JdbcTemplate jdbc;
    private final String nome;
    private final Map<String, Object> descricao = new LinkedHashMap<>();

    private FalhaNoCommit(JdbcTemplate jdbc, String operacao, String condicao) {
        this.jdbc = jdbc;
        this.nome = "qa_falha_commit_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE FUNCTION " + nome + "() RETURNS trigger LANGUAGE plpgsql AS $$ "
                + "BEGIN RAISE EXCEPTION 'qa: falha forçada no commit (%)', TG_NAME; END $$");
        jdbc.execute("CREATE CONSTRAINT TRIGGER " + nome + " AFTER " + operacao + " ON payment "
                + "DEFERRABLE INITIALLY DEFERRED FOR EACH ROW WHEN (" + condicao + ") EXECUTE FUNCTION " + nome + "()");
        descricao.put("gatilho", nome);
        descricao.put("tabela", "payment");
        descricao.put("operação", operacao);
        descricao.put("só para a linha", condicao);
        descricao.put("efeito", "DEFERRABLE INITIALLY DEFERRED: o " + operacao + " passa e o COMMIT falha");
    }

    /** O COMMIT falha quando a transação insere o pagamento com esta chave de idempotência. */
    static FalhaNoCommit aoInserirPagamentoComChave(JdbcTemplate jdbc, String chaveIdempotencia) {
        return new FalhaNoCommit(jdbc, "INSERT", "NEW.idempotency_key = '" + literal(chaveIdempotencia) + "'");
    }

    /** O COMMIT falha quando a transação atualiza o pagamento com este id. */
    static FalhaNoCommit aoAtualizarPagamento(JdbcTemplate jdbc, String paymentId) {
        return new FalhaNoCommit(jdbc, "UPDATE", "NEW.id = '" + literal(paymentId) + "'");
    }

    /** O que foi instalado no banco, para a evidência. */
    Map<String, Object> descricao() {
        return descricao;
    }

    @Override
    public void close() {
        jdbc.execute("DROP TRIGGER IF EXISTS " + nome + " ON payment");
        jdbc.execute("DROP FUNCTION IF EXISTS " + nome + "()");
    }

    private static String literal(String valor) {
        return valor.replace("'", "''");
    }
}
