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
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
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
    @DisplayName("Pagamento pendente de liquidação fica cancelado e a mudança é publicada")
    @QaEvidence(historia = "PAG-103", criterios = "CA-1", regras = {"REGRA-1", "REGRA-4"},
            tecnica = "transicao-estados", camada = "funcional",
            objetivo = "Provar que um pagamento pendente de liquidação pode ser cancelado pela API (REGRA-1, CA-1) e que o "
                    + "cancelamento é comunicado pelo evento payments.status-changed.v1 (REGRA-4).")
    void deveCancelarPagamentoPendente(EvidenceRecorder evidence) {
        // dado
        PagamentoTeste pagamento = Pagamentos.pendenteDeLiquidacao();
        evidence.input("massa: pagamento pendente de liquidação", pagamento)
                .input("requisição", ComoEvidencia.requisicao("POST", "/payments/" + pagamento.id() + "/cancel"));
        evidence.step("Dado um pagamento pendente de liquidação no payments-db", () -> banco.gravar(pagamento))
                .state("payments-db: payment", banco.registro(pagamento.id()));
        Instant inicio = Instant.now();

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa cancela o pagamento", () -> resposta[0] = cancelar(pagamento.id()))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: payment", banco.registro(pagamento.id()));

        // então: resposta inteira
        assertThat(resposta[0].statusCode()).isEqualTo(200);
        assertThatJson(resposta[0].asString())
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
        evidence.verified("A API respondeu 200 com o pagamento inteiro: status CANCELLED, os demais campos iguais aos do "
                + "pagamento original e updatedAt dentro da janela do teste");
        assertThat(banco.status(pagamento.id())).isEqualTo("CANCELLED");
        evidence.verified("No payments-db, o pagamento ficou CANCELLED");

        // então: evento inteiro (contrato payments.status-changed.v1)
        ReceivedEvent[] recebido = new ReceivedEvent[1];
        evidence.step("Então a mudança de status é publicada em " + TOPICO + " com a chave do pagamento",
                        () -> recebido[0] = eventos.awaitOne(TOPICO, e -> pagamento.id().equals(e.key()), ESPERA_EVENTO))
                .state("tópico " + TOPICO + ": payload", ComoEvidencia.payload(recebido[0]))
                .state("tópico " + TOPICO + ": chave, headers e posição", ComoEvidencia.metadados(recebido[0]));
        ReceivedEvent evento = recebido[0];
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1");
        evidence.verified("O evento traz os headers eventType = PaymentStatusChanged e eventVersion = 1");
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
        evidence.verified("O payload inteiro do evento confere: eventId igual ao header eventId, occurredAt dentro da janela "
                + "do teste, pagamento com status CANCELLED, amount \"150.00\" como texto, currency BRL e statusReason nulo");
        evidence.finalState("payments-db: payment", banco.registro(pagamento.id()));
    }

    static Stream<Named<PagamentoTeste>> pagamentosFinalizados() {
        return Stream.of(Named.of("liquidado", Pagamentos.liquidado()), Named.of("rejeitado", Pagamentos.rejeitado()));
    }

    @ParameterizedTest(name = "{index}: pagamento {0}")
    @MethodSource("pagamentosFinalizados")
    @DisplayName("Cancelamento é recusado para pagamento já finalizado, sem alterar o pagamento nem publicar evento")
    @QaEvidence(historia = "PAG-103", criterios = "CA-2", regras = "REGRA-3",
            tecnica = "transicao-estados", camada = "funcional",
            objetivo = "Provar que um pagamento já liquidado ou rejeitado não pode ser cancelado (REGRA-3, CA-2): a API "
                    + "recusa, o pagamento não muda e nenhuma mudança de status é publicada.")
    void deveRecusarCancelamentoDePagamentoFinalizado(PagamentoTeste finalizado, EvidenceRecorder evidence) {
        // dado
        PagamentoTeste pagamento = finalizado;
        evidence.input("massa: pagamento " + pagamento.status(), pagamento)
                .input("requisição", ComoEvidencia.requisicao("POST", "/payments/" + pagamento.id() + "/cancel"));
        evidence.step("Dado um pagamento com status " + pagamento.status() + " no payments-db", () -> banco.gravar(pagamento))
                .state("payments-db: payment", banco.registro(pagamento.id()));
        Instant inicio = Instant.now();

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa tenta cancelar o pagamento", () -> resposta[0] = cancelar(pagamento.id()))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: payment", banco.registro(pagamento.id()));

        // então
        assertThat(resposta[0].statusCode()).isEqualTo(409);
        assertThatJson(resposta[0].asString())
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
        evidence.verified("A API recusou com 409 e o corpo de erro inteiro: code INVALID_STATUS_TRANSITION, mensagem com o id "
                + "do pagamento e a transição " + pagamento.status() + " → CANCELLED, timestamp dentro da janela do teste");
        assertThat(banco.status(pagamento.id())).isEqualTo(pagamento.status());
        evidence.verified("No payments-db, o pagamento continua " + pagamento.status());
        eventos.assertNone(TOPICO, e -> pagamento.id().equals(e.key()), JANELA_SEM_EVENTO);
        evidence.verified("Nenhum evento " + TOPICO + " com a chave do pagamento foi publicado em "
                + JANELA_SEM_EVENTO.toSeconds() + " s");
        evidence.finalState("payments-db: payment", banco.registro(pagamento.id()));
    }

    @Test
    @DisplayName("Cancelar pagamento inexistente devolve não encontrado")
    @QaEvidence(historia = "PAG-103", regras = "REGRA-1", tecnica = "negativo-robustez", camada = "funcional",
            objetivo = "Provar que o cancelamento de um pagamento que não existe é recusado com 404 PAYMENT_NOT_FOUND "
                    + "(cenário CEN-07, da lacuna LAC-3 da análise).")
    void deveRetornarNaoEncontradoQuandoPagamentoNaoExiste(EvidenceRecorder evidence) {
        // dado
        String inexistente = UUID.randomUUID().toString();
        evidence.input("identificador de pagamento que não existe (UUID novo)", inexistente)
                .input("requisição", ComoEvidencia.requisicao("POST", "/payments/" + inexistente + "/cancel"));
        Instant inicio = Instant.now();

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa tenta cancelar um pagamento que não existe", () -> resposta[0] = cancelar(inexistente))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]));

        // então
        assertThat(resposta[0].statusCode()).isEqualTo(404);
        assertThatJson(resposta[0].asString())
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
        evidence.verified("A API respondeu 404 com o corpo de erro inteiro: code PAYMENT_NOT_FOUND, mensagem com o id pedido "
                + "e timestamp dentro da janela do teste");
        // sem evidence.finalState: não há entidade envolvida (o pagamento não existe), por isso o AVISO EV-08 é esperado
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
