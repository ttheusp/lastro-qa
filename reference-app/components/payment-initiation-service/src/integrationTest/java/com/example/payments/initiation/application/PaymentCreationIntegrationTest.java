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
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    @DisplayName("Falha no commit do pagamento não deixa evento nem pedido de liquidação de pagamento inexistente")
    @QaEvidence(historia = "PAG-101", regras = "REGRA-4", riscos = "RISCO-5", tecnica = "risco", camada = "integrado",
            objetivo = "Provar que, se o commit do pagamento falha no banco, não sai mudança de status PENDING_SETTLEMENT nem "
                    + "pedido de liquidação para o pagamento que não existe (REGRA-4: só o pagamento criado é enviado; "
                    + "RISCO-5). O mecanismo (depois do commit ou outbox) aguarda a P-21.")
    void deveNaoPublicarEventoNemPedirLiquidacaoQuandoCommitDoPagamentoFalha(EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento)
                .input("solicitação (chave de idempotência + dados do pagamento)", pedido);
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}",
                        ServicosSimulados.consentService().responde(consentimento));
        try (FalhaNoCommit falha = FalhaNoCommit.aoInserirPagamentoComChave(jdbc, pedido.chaveIdempotencia())) {
            evidence.step("E o payments-db rejeita, no commit, o pagamento com a chave da solicitação")
                    .state("payments-db: gatilho de teste", falha.descricao());

            // quando
            Throwable[] erro = new Throwable[1];
            evidence.step("Quando o serviço cria o pagamento de R$ 500,00",
                            () -> erro[0] = catchThrowable(() -> service.create(pedido.chaveIdempotencia(), novoPagamento(pedido))))
                    .state("resultado da criação", resultado(erro[0]))
                    .state("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()))
                    .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                            corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

            // então: o commit falhou de fato (a falha forçada funcionou)
            assertThat(banco.registrosComChave(pedido.chaveIdempotencia())).as("pagamentos gravados com a chave").isEmpty();
            evidence.verified("O commit falhou: não há pagamento com a chave no payments-db");

            // então: nada saiu para o pagamento que não existe (as duas verificações são reportadas juntas)
            SoftAssertions efeitos = new SoftAssertions();
            evidence.step("E o tópico " + TOPICO + " é observado por " + JANELA_SEM_EVENTO.toSeconds() + " s",
                            () -> efeitos.check(() -> eventos.assertNone(TOPICO, EventosDoTopico.doConsentimento(pedido.consentId()),
                                    JANELA_SEM_EVENTO)))
                    .state("tópico " + TOPICO + ": eventos do consentimento",
                            EventosDoTopico.recebidos(eventos, EventosDoTopico.doConsentimento(pedido.consentId())))
                    .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                            corpos(arranjo.pedidosDaConta(pedido.contaCredor())));
            efeitos.assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
            evidence.step("Então nem o arranjo nem o tópico recebem nada do pagamento que não existe", efeitos::assertAll)
                    .verified("O arranjo não recebeu pedido de liquidação para a solicitação")
                    .verified("Nenhum evento do consentimento foi publicado em " + JANELA_SEM_EVENTO.toSeconds() + " s");
            evidence.finalState("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()));
        }
    }

    @Test
    @Tag("defeito-PAG-101-D6") // V1__create_payment.sql não cria índice em idempotency_key (busca de PaymentService.java:41)
    @Tag("expoe-bug-plantado")
    @DisplayName("A busca do pagamento pela chave de idempotência usa índice")
    @QaEvidence(historia = "PAG-101", riscos = "RISCO-11", tecnica = "risco", camada = "integrado",
            objetivo = "Provar que a busca pela chave de idempotência, feita em toda criação de pagamento "
                    + "(PaymentRepository.findByIdempotencyKey), usa índice no PostgreSQL real com volume de dados "
                    + "(RISCO-11, PF-01). Cenário opcional do plano.")
    void deveUsarIndiceQuandoBuscaPagamentoPelaChaveDeIdempotencia(EvidenceRecorder evidence) {
        // dado: volume de pagamentos com chaves únicas, estatísticas atualizadas
        String prefixo = "qa-cen34-" + UUID.randomUUID() + "-";
        String chaveBuscada = prefixo + (PAGAMENTOS_DE_MASSA / 2);
        evidence.input("massa", Map.of("pagamentos", PAGAMENTOS_DE_MASSA, "prefixo das chaves", prefixo, "chave buscada", chaveBuscada));
        try {
            evidence.step("Dado " + PAGAMENTOS_DE_MASSA + " pagamentos no payments-db, com estatísticas atualizadas (ANALYZE)",
                            () -> gravarMassa(prefixo))
                    .state("payments-db: pagamentos da massa", jdbc.queryForObject(
                            "SELECT count(*) FROM payment WHERE idempotency_key LIKE ?", Integer.class, prefixo + "%"))
                    .state("payments-db: índices da tabela payment", indices());

            // quando
            JsonNode[] plano = new JsonNode[1];
            evidence.step("Quando o PostgreSQL planeja a busca de um pagamento pela chave de idempotência",
                            () -> plano[0] = planoDaBusca(chaveBuscada))
                    .state("payments-db: plano de execução (EXPLAIN FORMAT JSON)", plano[0]);

            // então
            List<String> nos = tiposDeNo(plano[0].path(0).path("Plan"), new ArrayList<>());
            assertThat(nos).as("nós do plano da busca pela chave").doesNotContain("Seq Scan").anyMatch(t -> t.contains("Index"));
            evidence.verified("O plano usa índice (" + nos + ") e não lê a tabela inteira (Seq Scan)");
            evidence.finalState("payments-db: plano de execução da busca", plano[0]);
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

    private List<Map<String, Object>> indices() {
        return jdbc.queryForList("SELECT indexname, indexdef FROM pg_indexes WHERE tablename = 'payment' ORDER BY indexname");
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

    private static Map<String, Object> resultado(Throwable erro) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("terminou com erro", erro != null);
        if (erro != null) {
            resultado.put("exceção", erro.getClass().getName());
            resultado.put("mensagem", String.valueOf(erro.getMessage()).lines().findFirst().orElse(""));
        }
        return resultado;
    }

    private static List<Object> corpos(List<String> corpos) {
        return corpos.stream().<Object>map(JSON::readTree).toList();
    }
}
