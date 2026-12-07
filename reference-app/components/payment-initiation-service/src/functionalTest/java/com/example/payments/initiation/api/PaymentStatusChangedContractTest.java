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
    @Tag("PAG-103")
    @DisplayName("REGRA-4: evento de cancelamento respeita integralmente o contrato payments.status-changed.v1")
    void deveSerializarEventoDeCancelamentoConformeContrato() throws IOException {
        // dado
        PagamentoTeste pagamento = new PagamentosNoBanco(jdbc).gravar(Pagamentos.pendenteDeLiquidacao());

        // quando
        given().port(porta).when().post("/payments/{id}/cancel", pagamento.id()).then().statusCode(200);
        ReceivedEvent evento = eventos.awaitOne("payments.status-changed.v1", e -> pagamento.id().equals(e.key()), Duration.ofSeconds(15));

        // então
        List<Error> violacoes = schema().validate(evento.payload(), com.networknt.schema.InputFormat.JSON,
                ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
        assertThat(violacoes).as("violações do contrato payments.status-changed.v1").isEmpty();
        assertThat(evento.headers()).containsEntry("eventId", JsonMapper.builder().build().readTree(evento.payload()).path("eventId").asString())
                .containsEntry("eventType", "PaymentStatusChanged")
                .containsEntry("eventVersion", "1");
    }

    @Test
    @Tag("defeito-PAG-103-D1") // mesmo defeito do cancelamento: amount numérico no evento (PaymentEventPublisher.java:21)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("CA-1: evento de criação do pagamento respeita integralmente o contrato payments.status-changed.v1")
    void deveSerializarEventoDeCriacaoConformeContrato() throws IOException {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        ServicosSimulados.consentService().responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = new ApiDePagamentos(porta).criar(pedido);
        assertThat(resposta.statusCode()).as("pré-condição: pagamento criado").isEqualTo(201);
        String paymentId = JsonMapper.builder().build().readTree(resposta.asString()).path("paymentId").asString();
        ReceivedEvent evento = eventos.awaitOne("payments.status-changed.v1", e -> paymentId.equals(e.key()), Duration.ofSeconds(15));

        // então: schema estrito (estrutura, tipos, formatos) + documento inteiro + headers
        List<Error> violacoes = schema().validate(evento.payload(), com.networknt.schema.InputFormat.JSON,
                ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
        assertThat(violacoes).as("violações do contrato payments.status-changed.v1").isEmpty();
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
    }

    private static Schema schema() throws IOException {
        try (InputStream in = Files.newInputStream(SCHEMA)) {
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(in);
        }
    }
}
