package com.example.payments.e2e.jornadas;

import com.example.payments.e2e.suporte.Acoes;
import com.example.payments.e2e.suporte.Acoes.PagamentoCriado;
import com.example.payments.e2e.suporte.ApiDoAmbiente;
import com.example.payments.e2e.suporte.Ambiente;
import com.example.payments.e2e.suporte.Dado;
import com.example.payments.e2e.suporte.Dado.ConsentimentoAutorizado;
import com.example.payments.e2e.suporte.Esperados;
import com.example.payments.e2e.suporte.Eventos;
import com.example.payments.e2e.suporte.PedidoDePagamento;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.time.Duration;
import java.time.Instant;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * JOR-001 – Pagamento com consentimento único (E2E). Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-101/plano.md (CEN-38 e CEN-39).
 *
 * <p><b>APROVAÇÃO PROVISÓRIA:</b> o plano da PAG-101 está em {@code em-aprovacao}, com aprovação provisória dada na validação
 * da orquestração de 01/12/2026 (sem aprovador humano). O usuário pediu para automatizar assim. Revisar no MR de plano.
 *
 * <p>Fora do que é verificado, por estar "a confirmar": P-12 (se a criação publica {@code PENDING_SETTLEMENT}: o evento de
 * criação não é lido nem exigido nem proibido aqui).
 */
@Tag("jornada-pagamento-consentimento-unico")
class JornadaPagamentoConsentimentoUnicoE2ETest {

    /**
     * Janela para provar que o consentimento NÃO foi consumido: o consent-service consome o mesmo tópico em milissegundos no
     * ambiente local. 5 s cobre a latência do consumidor com folga, e a janela só começa depois de o evento REJECTED existir.
     */
    private static final Duration JANELA_SEM_CONSUMO = Duration.ofSeconds(5);

    EventStreamTestSupport eventos;

    @BeforeEach
    void prepara() {
        eventos = new KafkaEventStreamTestSupport(Ambiente.atual().kafkaBootstrapServers());
    }

    @AfterEach
    void encerra() {
        eventos.close();
    }

    @Test
    @Tag("PAG-101")
    @DisplayName("CA-1: pagamento com consentimento único é liquidado pelo arranjo e o consentimento fica consumido")
    void deveLiquidarPagamentoEConsumirConsentimentoQuandoConsentimentoUnicoAutorizado() {
        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado();

        // quando: a empresa inicia o pagamento (o arranjo liquida em seguida, sem outra ação do teste)
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(PedidoDePagamento.de(consentimento.consentId(), "500.00"));

        // então: o pagamento é liquidado
        Response pagamento = Acoes.aguardarPagamentoComStatus(criado.paymentId(), "SETTLED");
        assertThatJson(pagamento.asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "SETTLED", "500.00",
                        Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.AGORA,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));

        // então: o consentimento único é consumido
        Response consentimentoFinal = Acoes.aguardarConsentimentoComStatus(consentimento.consentId(), "CONSUMED");
        assertThatJson(consentimentoFinal.asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentimento.consentId()), "SINGLE", "CONSUMED",
                        Dado.VALOR_MAXIMO, consentimento.expiracao(), Esperados.texto(consentimento.criadoEm()), Esperados.AGORA));
        assertThat(Dado.campo(consentimentoFinal.asString(), "updatedAt")).isGreaterThan(consentimento.atualizadoEm());

        // então: a mudança para SETTLED é publicada com a chave do pagamento
        ReceivedEvent evento = eventos.awaitOne(Eventos.STATUS_CHANGED,
                Eventos.doPagamentoComStatus(criado.paymentId(), "SETTLED"), Ambiente.atual().esperaMaxima());
        assertThat(evento.key()).isEqualTo(criado.paymentId());
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1")
                .containsKey("eventId");
        assertThatJson(evento.payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.mudancaDeStatus(evento.headers().get("eventId"), Esperados.AGORA, criado.paymentId(),
                        consentimento.consentId(), "SETTLED", "500.00", Esperados.NULO));
    }

    @Test
    @Tag("PAG-101")
    @DisplayName("REGRA-4, REGRA-6: pagamento rejeitado pelo arranjo fica rejeitado com o motivo e o consentimento continua autorizado")
    void deveRejeitarPagamentoEManterConsentimentoAutorizadoQuandoArranjoRejeita() {
        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado();

        // quando
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(PedidoDePagamento.de(consentimento.consentId(), "500.99"));

        // então: o pagamento é rejeitado, com o motivo
        Response pagamento = Acoes.aguardarPagamentoComStatus(criado.paymentId(), "REJECTED");
        assertThatJson(pagamento.asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "REJECTED", "500.99",
                        Esperados.texto(criado.endToEndId()), Esperados.texto("Saldo insuficiente"), Esperados.NULO,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));

        // então: a mudança para REJECTED é publicada com a chave do pagamento
        ReceivedEvent evento = eventos.awaitOne(Eventos.STATUS_CHANGED,
                Eventos.doPagamentoComStatus(criado.paymentId(), "REJECTED"), Ambiente.atual().esperaMaxima());
        assertThat(evento.key()).isEqualTo(criado.paymentId());
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1")
                .containsKey("eventId");
        assertThatJson(evento.payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.mudancaDeStatus(evento.headers().get("eventId"), Esperados.AGORA, criado.paymentId(),
                        consentimento.consentId(), "REJECTED", "500.99", Esperados.texto("Saldo insuficiente")));

        // então: o consentimento continua autorizado (o mapa só consome com SETTLED); "não aconteceu" tem janela (T-16)
        await().during(JANELA_SEM_CONSUMO).atMost(JANELA_SEM_CONSUMO.plusSeconds(10))
                .pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
                    Response consentimentoFinal = ApiDoAmbiente.consultarConsentimento(consentimento.consentId());
                    assertThat(consentimentoFinal.statusCode()).isEqualTo(200);
                    assertThatJson(consentimentoFinal.asString())
                            .isEqualTo(Esperados.consentimento(Esperados.texto(consentimento.consentId()), "SINGLE",
                                    "AUTHORISED", Dado.VALOR_MAXIMO, consentimento.expiracao(),
                                    Esperados.texto(consentimento.criadoEm()), Esperados.texto(consentimento.atualizadoEm())));
                });
    }
}
