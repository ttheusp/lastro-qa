package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import com.example.payments.initiation.testsupport.factories.Pagamentos;
import io.restassured.response.Response;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-103 – Cancelar pagamento pendente. Gerado pela skill qa-automacao a partir de qa/historias/PAG-103/plano.md
 * (aprovação PROVISÓRIA na validação noturna de 01/12/2026 – revisar). Cenários "a confirmar" (CEN-04, CEN-05, CEN-13)
 * não foram automatizados.
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class PaymentCancellationFunctionalTest {

    private static final String TOPICO = "payments.status-changed.v1";
    private static final Duration ESPERA_EVENTO = Duration.ofSeconds(15);
    /** Janela para provar que nenhum evento saiu: o publisher envia de forma síncrona na requisição; 3 s cobre a latência local. */
    private static final Duration JANELA_SEM_EVENTO = Duration.ofSeconds(3);

    @LocalServerPort
    int porta;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    PagamentosNoBanco banco;
    EventStreamTestSupport eventos;

    @BeforeEach
    void prepara() {
        banco = new PagamentosNoBanco(jdbc);
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
    }

    @AfterEach
    void encerra() {
        eventos.close();
    }

    @Test
    @Tag("expoe-bug-plantado")
    @Tag("PAG-103")
    @DisplayName("CA-1: pagamento pendente de liquidação fica cancelado e a mudança é publicada")
    void deveCancelarPagamentoPendente() {
        // dado
        PagamentoTeste pagamento = Pagamentos.pendenteDeLiquidacao();
        banco.gravar(pagamento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = cancelar(pagamento.id());

        // então: resposta inteira
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "paymentId": "%s",
                          "consentId": "%s",
                          "status": "CANCELLED",
                          "amount": "150.00",
                          "currency": "BRL",
                          "creditor": { "name": "Loja Exemplo", "account": "0001-12345-6" },
                          "endToEndId": "%s",
                          "statusReason": null,
                          "settledAt": null,
                          "createdAt": "%s",
                          "updatedAt": "${json-unit.matches:instanteDoTeste}"
                        }
                        """.formatted(pagamento.id(), pagamento.consentId(), pagamento.endToEndId(), pagamento.criadoEm()));
        assertThat(banco.status(pagamento.id())).isEqualTo("CANCELLED");

        // então: evento inteiro (contrato payments.status-changed.v1)
        ReceivedEvent evento = eventos.awaitOne(TOPICO, e -> pagamento.id().equals(e.key()), ESPERA_EVENTO);
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1");
        assertThatJson(evento.payload())
                .withMatcher("instanteDoTeste", instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "eventId": "%s",
                          "occurredAt": "${json-unit.matches:instanteDoTeste}",
                          "payment": {
                            "paymentId": "%s",
                            "consentId": "%s",
                            "status": "CANCELLED",
                            "amount": "150.00",
                            "currency": "BRL",
                            "statusReason": null
                          }
                        }
                        """.formatted(evento.headers().get("eventId"), pagamento.id(), pagamento.consentId()));
    }

    static Stream<Named<PagamentoTeste>> pagamentosFinalizados() {
        return Stream.of(Named.of("liquidado", Pagamentos.liquidado()), Named.of("rejeitado", Pagamentos.rejeitado()));
    }

    @ParameterizedTest(name = "{index}: pagamento {0}")
    @MethodSource("pagamentosFinalizados")
    @Tag("PAG-103")
    @DisplayName("CA-2: cancelamento é recusado para pagamento já finalizado, sem alterar o pagamento nem publicar evento")
    void deveRecusarCancelamentoDePagamentoFinalizado(PagamentoTeste finalizado) {
        // dado
        PagamentoTeste pagamento = finalizado;
        banco.gravar(pagamento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = cancelar(pagamento.id());

        // então
        assertThat(resposta.statusCode()).isEqualTo(409);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "timestamp": "${json-unit.matches:instanteDoTeste}",
                          "code": "INVALID_STATUS_TRANSITION",
                          "message": "Pagamento %s não pode passar de %s para CANCELLED",
                          "error": "Conflict",
                          "details": []
                        }
                        """.formatted(pagamento.id(), pagamento.status()));
        assertThat(banco.status(pagamento.id())).isEqualTo(pagamento.status());
        eventos.assertNone(TOPICO, e -> pagamento.id().equals(e.key()), JANELA_SEM_EVENTO);
    }

    @Test
    @Tag("PAG-103")
    @DisplayName("REGRA-1: cancelar pagamento inexistente devolve não encontrado")
    void deveRetornarNaoEncontradoQuandoPagamentoNaoExiste() {
        // dado
        String inexistente = UUID.randomUUID().toString();
        Instant inicio = Instant.now();

        // quando
        Response resposta = cancelar(inexistente);

        // então
        assertThat(resposta.statusCode()).isEqualTo(404);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "timestamp": "${json-unit.matches:instanteDoTeste}",
                          "code": "PAYMENT_NOT_FOUND",
                          "message": "Pagamento %s não encontrado",
                          "error": "Not Found",
                          "details": []
                        }
                        """.formatted(inexistente));
    }

    private Response cancelar(String paymentId) {
        return given().port(porta).when().post("/payments/{id}/cancel", paymentId);
    }

    /** Data-hora ISO-8601 em UTC dentro da janela do teste (T-06: campo dinâmico verificado, não ignorado). */
    static Matcher<Object> instanteEntre(Instant inicio) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(Object valor) {
                String texto = valor.toString();
                if (!texto.endsWith("Z")) {
                    return false;
                }
                Instant instante = Instant.parse(texto);
                return !instante.isBefore(inicio.minusMillis(1)) && !instante.isAfter(Instant.now());
            }

            @Override
            public void describeTo(Description d) {
                d.appendText("instante UTC entre " + inicio + " e agora");
            }
        };
    }
}
