package com.example.payments.e2e.jornadas;

import com.example.payments.e2e.suporte.Acoes;
import com.example.payments.e2e.suporte.Acoes.PagamentoCriado;
import com.example.payments.e2e.suporte.ApiDoAmbiente;
import com.example.payments.e2e.suporte.Ambiente;
import com.example.payments.e2e.suporte.ComoEvidencia;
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
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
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
    @DisplayName("Pagamento com consentimento único é liquidado pelo arranjo e o consentimento fica consumido")
    @QaEvidence(historia = "PAG-101", criterios = "CA-1", regras = {"REGRA-4", "REGRA-6"}, tecnica = "risco", camada = "e2e",
            objetivo = "Provar a jornada crítica JOR-001 de ponta a ponta, pelos quatro componentes: consentimento único "
                    + "criado e autorizado, pagamento de R$ 500,00 iniciado (PENDING_SETTLEMENT), liquidado pelo arranjo "
                    + "(SETTLED, com a data de liquidação), consentimento CONSUMED e mudança para SETTLED publicada com a "
                    + "chave do pagamento (CEN-38).")
    void deveLiquidarPagamentoEConsumirConsentimentoQuandoConsentimentoUnicoAutorizado(EvidenceRecorder evidence) {
        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado(evidence);

        // quando: a empresa inicia o pagamento (o arranjo liquida em seguida, sem outra ação do teste)
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(evidence, "Quando a empresa inicia um pagamento de R$ 500,00",
                PedidoDePagamento.de(consentimento.consentId(), "500.00"));

        // então: o pagamento é liquidado
        Response[] pagamento = new Response[1];
        evidence.step("Então o arranjo liquida o pagamento e ele passa a SETTLED, com a data de liquidação",
                        () -> pagamento[0] = Acoes.aguardarPagamentoComStatus(criado.paymentId(), "SETTLED"))
                .state("payment-initiation-service: payment (GET /payments/{id})", ComoEvidencia.resposta(pagamento[0]));
        assertThatJson(pagamento[0].asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "SETTLED", "500.00",
                        Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.AGORA,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));
        evidence.verified("O pagamento " + criado.paymentId() + " está SETTLED, com o corpo inteiro esperado: mesmos dados e "
                + "endToEndId do pagamento criado, createdAt preservado, settledAt e updatedAt na janela do teste, statusReason nulo");

        // então: o consentimento único é consumido
        Response[] consentimentoFinal = new Response[1];
        evidence.step("E o consentimento único passa a CONSUMED",
                        () -> consentimentoFinal[0] = Acoes.aguardarConsentimentoComStatus(consentimento.consentId(), "CONSUMED"))
                .state("consent-service: consent (GET /consents/{id})", ComoEvidencia.resposta(consentimentoFinal[0]));
        assertThatJson(consentimentoFinal[0].asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentimento.consentId()), "SINGLE", "CONSUMED",
                        Dado.VALOR_MAXIMO, consentimento.expiracao(), Esperados.texto(consentimento.criadoEm()), Esperados.AGORA));
        assertThat(Dado.campo(consentimentoFinal[0].asString(), "updatedAt")).isGreaterThan(consentimento.atualizadoEm());
        evidence.verified("O consentimento " + consentimento.consentId() + " está CONSUMED, com o corpo inteiro esperado "
                + "(mesmos dados, createdAt preservado) e updatedAt depois da autorização");

        // então: a mudança para SETTLED é publicada com a chave do pagamento
        ReceivedEvent[] recebido = new ReceivedEvent[1];
        evidence.step("E a mudança para SETTLED é publicada em " + Eventos.STATUS_CHANGED + " com a chave do pagamento",
                        () -> recebido[0] = eventos.awaitOne(Eventos.STATUS_CHANGED,
                                Eventos.doPagamentoComStatus(criado.paymentId(), "SETTLED"), Ambiente.atual().esperaMaxima()))
                .state("tópico " + Eventos.STATUS_CHANGED + ": payload", ComoEvidencia.payload(recebido[0]))
                .state("tópico " + Eventos.STATUS_CHANGED + ": chave, headers e posição", ComoEvidencia.metadados(recebido[0]));
        ReceivedEvent evento = recebido[0];
        assertThat(evento.key()).isEqualTo(criado.paymentId());
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1")
                .containsKey("eventId");
        assertThatJson(evento.payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.mudancaDeStatus(evento.headers().get("eventId"), Esperados.AGORA, criado.paymentId(),
                        consentimento.consentId(), "SETTLED", "500.00", Esperados.NULO));
        evidence.verified("O evento SETTLED tem a chave = paymentId, os headers eventType = PaymentStatusChanged e eventVersion = 1, "
                + "e o payload inteiro esperado (eventId igual ao header, occurredAt na janela, amount \"500.00\" como texto, "
                + "statusReason nulo)");

        evidence.finalState("payment-initiation-service: payment", ComoEvidencia.resposta(pagamento[0]));
        evidence.finalState("consent-service: consent", ComoEvidencia.resposta(consentimentoFinal[0]));
    }

    @Test
    @DisplayName("Pagamento rejeitado pelo arranjo fica rejeitado com o motivo e o consentimento continua autorizado")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-4", "REGRA-6"}, tecnica = "risco", camada = "e2e",
            objetivo = "Provar a variação de maior risco da jornada crítica JOR-001: o arranjo rejeita o pagamento "
                    + "(valor com centavos ,99, regra do simulador: saldo insuficiente). O pagamento fica REJECTED com o "
                    + "motivo, o consentimento único continua AUTHORISED e a mudança para REJECTED é publicada com a chave "
                    + "do pagamento (CEN-39).")
    void deveRejeitarPagamentoEManterConsentimentoAutorizadoQuandoArranjoRejeita(EvidenceRecorder evidence) {
        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado(evidence);

        // quando
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(evidence,
                "Quando a empresa inicia um pagamento de R$ 500,99 (que o arranjo rejeita por saldo insuficiente)",
                PedidoDePagamento.de(consentimento.consentId(), "500.99"));

        // então: o pagamento é rejeitado, com o motivo
        Response[] pagamento = new Response[1];
        evidence.step("Então o arranjo rejeita o pagamento e ele passa a REJECTED, com o motivo da rejeição",
                        () -> pagamento[0] = Acoes.aguardarPagamentoComStatus(criado.paymentId(), "REJECTED"))
                .state("payment-initiation-service: payment (GET /payments/{id})", ComoEvidencia.resposta(pagamento[0]));
        assertThatJson(pagamento[0].asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "REJECTED", "500.99",
                        Esperados.texto(criado.endToEndId()), Esperados.texto("Saldo insuficiente"), Esperados.NULO,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));
        evidence.verified("O pagamento " + criado.paymentId() + " está REJECTED com statusReason \"Saldo insuficiente\", settledAt "
                + "nulo, mesmos dados e endToEndId do pagamento criado, createdAt preservado e updatedAt na janela do teste");

        // então: a mudança para REJECTED é publicada com a chave do pagamento
        ReceivedEvent[] recebido = new ReceivedEvent[1];
        evidence.step("E a mudança para REJECTED é publicada em " + Eventos.STATUS_CHANGED + " com a chave do pagamento",
                        () -> recebido[0] = eventos.awaitOne(Eventos.STATUS_CHANGED,
                                Eventos.doPagamentoComStatus(criado.paymentId(), "REJECTED"), Ambiente.atual().esperaMaxima()))
                .state("tópico " + Eventos.STATUS_CHANGED + ": payload", ComoEvidencia.payload(recebido[0]))
                .state("tópico " + Eventos.STATUS_CHANGED + ": chave, headers e posição", ComoEvidencia.metadados(recebido[0]));
        ReceivedEvent evento = recebido[0];
        assertThat(evento.key()).isEqualTo(criado.paymentId());
        assertThat(evento.headers()).containsEntry("eventType", "PaymentStatusChanged").containsEntry("eventVersion", "1")
                .containsKey("eventId");
        assertThatJson(evento.payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.mudancaDeStatus(evento.headers().get("eventId"), Esperados.AGORA, criado.paymentId(),
                        consentimento.consentId(), "REJECTED", "500.99", Esperados.texto("Saldo insuficiente")));
        evidence.verified("O evento REJECTED tem a chave = paymentId, os headers eventType e eventVersion e o payload inteiro "
                + "esperado (eventId igual ao header, occurredAt na janela, amount \"500.99\" como texto, statusReason \"Saldo insuficiente\")");

        // então: o consentimento continua autorizado (o mapa só consome com SETTLED); "não aconteceu" tem janela (T-16)
        Response[] consentimentoFinal = new Response[1];
        evidence.step("E o consentimento continua AUTHORISED, sem ser consumido, durante " + JANELA_SEM_CONSUMO.toSeconds() + " s",
                        () -> await().during(JANELA_SEM_CONSUMO).atMost(JANELA_SEM_CONSUMO.plusSeconds(10))
                                .pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
                                    consentimentoFinal[0] = ApiDoAmbiente.consultarConsentimento(consentimento.consentId());
                                    assertThat(consentimentoFinal[0].statusCode()).isEqualTo(200);
                                    assertThatJson(consentimentoFinal[0].asString())
                                            .isEqualTo(Esperados.consentimento(Esperados.texto(consentimento.consentId()), "SINGLE",
                                                    "AUTHORISED", Dado.VALOR_MAXIMO, consentimento.expiracao(),
                                                    Esperados.texto(consentimento.criadoEm()), Esperados.texto(consentimento.atualizadoEm())));
                                }))
                .state("consent-service: consent (GET /consents/{id})", ComoEvidencia.resposta(consentimentoFinal[0]));
        evidence.verified("O consentimento " + consentimento.consentId() + " continua AUTHORISED, com o corpo inteiro igual ao da "
                + "autorização (updatedAt inalterado), em todas as consultas durante " + JANELA_SEM_CONSUMO.toSeconds() + " s "
                + "depois de a mudança para REJECTED ter sido publicada");

        evidence.finalState("payment-initiation-service: payment", ComoEvidencia.resposta(pagamento[0]));
        evidence.finalState("consent-service: consent", ComoEvidencia.resposta(consentimentoFinal[0]));
    }
}
