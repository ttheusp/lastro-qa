package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import com.example.payments.initiation.testsupport.factories.Pagamentos;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.dependencias.ServicosSimulados;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.example.payments.initiation.testsupport.factories.Consentimentos;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidosDePagamento;
import com.networknt.schema.Error;
import io.restassured.response.Response;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static io.restassured.RestAssured.given;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-103 · CEN-10 (contrato do produtor, ADR-0008): o evento publicado no cancelamento respeita integralmente
 * contracts/events/payments.status-changed.v1.schema.json, com asserção de format ligada.
 * Gerado pela skill qa-automacao (aprovação PROVISÓRIA do plano – revisar).
 *
 * <p>PAG-101 · CEN-30: o mesmo para o evento publicado na criação. Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-101/plano.md, com aprovação PROVISÓRIA (validação da orquestração de 01/12/2026, a revisar pelo
 * mantenedor no MR de plano); o usuário pediu para seguir assim. A criação precisa do consent-service e do arranjo,
 * por isso a classe usa {@link DependenciasHttpSimuladas} (não muda o teste do cancelamento).
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentStatusChangedContractTest {

    private static final Path SCHEMA = Path.of("contracts/events/payments.status-changed.v1.schema.json");

    @LocalServerPort
    int porta;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    KafkaEventStreamTestSupport eventos;

    @BeforeEach
    void prepara() {
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
    }

    @AfterEach
    void encerra() {
        eventos.close();
    }

    @Test
    @Tag("expoe-bug-plantado")
    @DisplayName("Evento de cancelamento respeita integralmente o contrato payments.status-changed.v1")
    @QaEvidence(historia = "PAG-103", regras = "REGRA-4", riscos = "RISCO-6", tecnica = "contrato", camada = "contrato",
            objetivo = "Provar que o evento publicado no cancelamento respeita integralmente o contrato "
                    + "payments.status-changed.v1, inclusive o valor do pagamento como texto (REGRA-4, RISCO-6).")
    void deveSerializarEventoDeCancelamentoConformeContrato(EvidenceRecorder evidence) throws IOException {
        // dado
        PagamentoTeste pagamento = new PagamentosNoBanco(jdbc).gravar(Pagamentos.pendenteDeLiquidacao());
        evidence.input("massa: pagamento pendente de liquidação", pagamento)
                .input("requisição", ComoEvidencia.requisicao("POST", "/payments/" + pagamento.id() + "/cancel"))
                .attach("contrato payments.status-changed.v1 (JSON Schema usado na validação)", SCHEMA, "application/schema+json");

        // quando
        evidence.step("Quando a empresa cancela o pagamento",
                        () -> given().port(porta).when().post("/payments/{id}/cancel", pagamento.id()).then().statusCode(200))
                .verified("A API aceitou o cancelamento (HTTP 200)");
        ReceivedEvent[] recebido = new ReceivedEvent[1];
        evidence.step("Então o evento publicado em payments.status-changed.v1 é validado contra o contrato",
                        () -> recebido[0] = eventos.awaitOne("payments.status-changed.v1", e -> pagamento.id().equals(e.key()), Duration.ofSeconds(15)))
                .state("tópico payments.status-changed.v1: payload", ComoEvidencia.payload(recebido[0]))
                .state("tópico payments.status-changed.v1: chave, headers e posição", ComoEvidencia.metadados(recebido[0]));
        ReceivedEvent evento = recebido[0];

        // então
        List<Error> violacoes = schema().validate(evento.payload(), com.networknt.schema.InputFormat.JSON,
                ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
        assertThat(violacoes).as("violações do contrato payments.status-changed.v1").isEmpty();
        evidence.verified("O payload é válido contra contracts/events/payments.status-changed.v1.schema.json "
                + "(JSON Schema 2020-12, com validação de format): nenhuma violação");
        assertThat(evento.headers()).containsEntry("eventId", JsonMapper.builder().build().readTree(evento.payload()).path("eventId").asString())
                .containsEntry("eventType", "PaymentStatusChanged")
                .containsEntry("eventVersion", "1");
        evidence.verified("Os headers trazem eventId igual ao eventId do payload, eventType = PaymentStatusChanged e eventVersion = 1");
    }

    @Test
    @Tag("defeito-PAG-103-D1") // mesmo defeito do cancelamento: amount numérico no evento (PaymentEventPublisher.java:21)
    @Tag("expoe-bug-plantado")
    @DisplayName("Evento de criação do pagamento respeita integralmente o contrato payments.status-changed.v1")
    @QaEvidence(historia = "PAG-101", criterios = "CA-1", regras = "REGRA-6", riscos = "RISCO-3", tecnica = "risco",
            camada = "contrato",
            objetivo = "Provar que o evento publicado na criação de um pagamento de R$ 500,00 é válido contra o contrato "
                    + "payments.status-changed.v1 (com asserção de format) e igual ao esperado, com o valor como texto "
                    + "\"500.00\", a chave igual ao paymentId e os headers obrigatórios (REGRA-6, RISCO-3). Se a criação "
                    + "deve publicar é a P-12; o plano usa este evento enquanto ela não é respondida.")
    void deveSerializarEventoDeCriacaoConformeContrato(EvidenceRecorder evidence) throws IOException {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento)
                .input("requisição", ComoEvidencia.requisicao("POST", ApiDePagamentos.CAMINHO, pedido.chaveIdempotencia(), pedido.comoJson()))
                .attach("contrato payments.status-changed.v1 (JSON Schema usado na validação)", SCHEMA, "application/schema+json");
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", ServicosSimulados.consentService().responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa inicia um pagamento de R$ 500,00", () -> resposta[0] = new ApiDePagamentos(porta).criar(pedido))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]));
        assertThat(resposta[0].statusCode()).as("pré-condição: pagamento criado").isEqualTo(201);
        String paymentId = JsonMapper.builder().build().readTree(resposta[0].asString()).path("paymentId").asString();
        evidence.verified("A API criou o pagamento " + paymentId + " (HTTP 201)");
        ReceivedEvent[] recebido = new ReceivedEvent[1];
        evidence.step("Então o evento publicado em payments.status-changed.v1 com a chave do pagamento é validado contra o contrato",
                        () -> recebido[0] = eventos.awaitOne("payments.status-changed.v1", e -> paymentId.equals(e.key()), Duration.ofSeconds(15)))
                .state("tópico payments.status-changed.v1: payload", ComoEvidencia.payload(recebido[0]))
                .state("tópico payments.status-changed.v1: chave, headers e posição", ComoEvidencia.metadados(recebido[0]));
        ReceivedEvent evento = recebido[0];

        // então: schema estrito (estrutura, tipos, formatos) + documento inteiro + headers
        List<Error> violacoes = schema().validate(evento.payload(), com.networknt.schema.InputFormat.JSON,
                ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
        assertThat(violacoes).as("violações do contrato payments.status-changed.v1").isEmpty();
        evidence.verified("O payload é válido contra contracts/events/payments.status-changed.v1.schema.json "
                + "(JSON Schema 2020-12, com validação de format): nenhuma violação");
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1");
        assertThatJson(evento.payload())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "eventId": "%s",
                          "occurredAt": "${json-unit.matches:instanteDoTeste}",
                          "payment": {
                            "paymentId": "%s",
                            "consentId": "%s",
                            "status": "PENDING_SETTLEMENT",
                            "amount": "500.00",
                            "currency": "BRL",
                            "statusReason": null
                          }
                        }
                        """.formatted(evento.headers().get("eventId"), paymentId, pedido.consentId()));
        evidence.verified("O payload inteiro confere: eventId igual ao header eventId, occurredAt na janela do teste, "
                + "PENDING_SETTLEMENT, amount \"500.00\" como texto, BRL e statusReason nulo; headers eventType e eventVersion; "
                + "chave = paymentId");
    }

    private static Schema schema() throws IOException {
        try (InputStream in = Files.newInputStream(SCHEMA)) {
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(in);
        }
    }
}
