package com.example.payments.initiation.application;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.application.PaymentService.NewPayment;
import com.example.payments.initiation.testsupport.dependencias.ArranjoSimulado;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.dependencias.ServicosSimulados;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.example.payments.initiation.testsupport.factories.Consentimentos;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidosDePagamento;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.example.payments.initiation.application.EventosDoTopico.JANELA_SEM_EVENTO;
import static com.example.payments.initiation.application.EventosDoTopico.TOPICO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * PAG-101 – integrado (payment-initiation-service + PostgreSQL + Kafka + WireMock): CEN-32 (falha no commit do
 * pagamento) e CEN-34 (a busca pela chave de idempotência usa índice). Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-101/plano.md.
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>Fora daqui: CEN-33 (o pagamento já está visível quando o arranjo recebe o pedido) aguarda a P-21; CEN-35 (Kafka
 * indisponível) aguarda a P-13 e exige Toxiproxy, que o kit não tem.
 */
@IntegrationTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentCreationIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** Volume que faz o PostgreSQL preferir um índice, se ele existir, a ler a tabela inteira. */
    private static final int PAGAMENTOS_DE_MASSA = 10_000;

    @Autowired
    PaymentService service;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    PagamentosNoBanco banco;
    ArranjoSimulado arranjo;
    EventStreamTestSupport eventos;

    @BeforeEach
    void prepara() {
        banco = new PagamentosNoBanco(jdbc);
        arranjo = ServicosSimulados.arranjo();
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
    }

    @AfterEach
    void encerra() {
        eventos.close();
    }

    @Test
    @Tag("defeito-PAG-101-D5") // evento e pedido ao arranjo saem antes do commit (PaymentService.java:53-54)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("REGRA-4: falha no commit do pagamento não deixa evento nem pedido de liquidação de pagamento inexistente")
    void deveNaoPublicarEventoNemPedirLiquidacaoQuandoCommitDoPagamentoFalha() {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        ServicosSimulados.consentService().responde(consentimento);
        try (FalhaNoCommit falha = FalhaNoCommit.aoInserirPagamentoComChave(jdbc, pedido.chaveIdempotencia())) {
            // quando: a exceção da falha no commit não é o que se verifica, e sim o efeito (banco, tópico e arranjo)
            catchThrowable(() -> service.create(pedido.chaveIdempotencia(), novoPagamento(pedido)));

            // então: o commit falhou de fato (a falha forçada funcionou)
            assertThat(banco.registrosComChave(pedido.chaveIdempotencia())).as("pagamentos gravados com a chave").isEmpty();

            // então: nada saiu para o pagamento que não existe (as duas verificações são reportadas juntas)
            SoftAssertions efeitos = new SoftAssertions();
            efeitos.check(() -> eventos.assertNone(TOPICO, EventosDoTopico.doConsentimento(pedido.consentId()), JANELA_SEM_EVENTO));
            efeitos.assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
            efeitos.assertAll();
        }
    }

    @Test
    @Tag("defeito-PAG-101-D6") // V1__create_payment.sql não cria índice em idempotency_key (busca de PaymentService.java:41)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("RISCO-11: a busca do pagamento pela chave de idempotência usa índice")
    void deveUsarIndiceQuandoBuscaPagamentoPelaChaveDeIdempotencia() {
        // dado: volume de pagamentos com chaves únicas, estatísticas atualizadas
        String prefixo = "qa-cen34-" + UUID.randomUUID() + "-";
        String chaveBuscada = prefixo + (PAGAMENTOS_DE_MASSA / 2);
        try {
            gravarMassa(prefixo);

            // quando
            JsonNode plano = planoDaBusca(chaveBuscada);

            // então
            List<String> nos = tiposDeNo(plano.path(0).path("Plan"), new ArrayList<>());
            assertThat(nos).as("nós do plano da busca pela chave").doesNotContain("Seq Scan").anyMatch(t -> t.contains("Index"));
        } finally {
            jdbc.update("DELETE FROM payment WHERE idempotency_key LIKE ?", prefixo + "%");
        }
    }

    private void gravarMassa(String prefixo) {
        jdbc.update("""
                INSERT INTO payment (id, consent_id, amount, currency, creditor_name, creditor_account, status, status_reason,
                                     end_to_end_id, idempotency_key, settled_at, created_at, updated_at)
                SELECT gen_random_uuid()::text, gen_random_uuid()::text, 150.00, 'BRL', 'Loja Exemplo', '0001-12345-6',
                       'PENDING_SETTLEMENT', NULL, 'E99999999202612010000' || lpad(g::text, 11, '0'), ? || g, NULL, now(), now()
                  FROM generate_series(1, ?) AS g
                """, prefixo, PAGAMENTOS_DE_MASSA);
        jdbc.execute("ANALYZE payment");
    }

    /** EXPLAIN da mesma busca que o repositório faz (WHERE idempotency_key = ?), com a chave como literal. */
    private JsonNode planoDaBusca(String chave) {
        String plano = jdbc.queryForObject("EXPLAIN (FORMAT JSON) SELECT * FROM payment WHERE idempotency_key = '"
                + chave.replace("'", "''") + "'", String.class);
        return JSON.readTree(plano);
    }

    private static List<String> tiposDeNo(JsonNode no, List<String> acumulado) {
        acumulado.add(no.path("Node Type").asString());
        no.path("Plans").forEach(filho -> tiposDeNo(filho, acumulado));
        return acumulado;
    }

    private static NewPayment novoPagamento(PedidoDePagamentoTeste pedido) {
        return new NewPayment(pedido.consentId(), new BigDecimal(pedido.valor()), pedido.moeda(), pedido.nomeCredor(),
                pedido.contaCredor());
    }
}
