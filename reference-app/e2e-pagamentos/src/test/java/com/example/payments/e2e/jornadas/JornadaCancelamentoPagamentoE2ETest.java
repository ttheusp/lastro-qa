package com.example.payments.e2e.jornadas;

import com.example.payments.e2e.suporte.Acoes;
import com.example.payments.e2e.suporte.Acoes.PagamentoCriado;
import com.example.payments.e2e.suporte.Ambiente;
import com.example.payments.e2e.suporte.ApiDoAmbiente;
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
import static org.assertj.core.api.Assumptions.assumeThat;
import static org.awaitility.Awaitility.await;

/**
 * JOR-002 – Cancelamento de pagamento pendente (E2E). Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-103/plano.md (CEN-16).
 *
 * <p><b>APROVAÇÃO PROVISÓRIA:</b> o plano da PAG-103 está em {@code em-aprovacao}, com aprovação provisória do agente na
 * validação noturna de 01/12/2026 (sem aprovador humano). O usuário pediu para automatizar assim. Revisar no MR de plano.
 *
 * <p>Só a parte com resultado definido é verificada: o pagamento termina CANCELLED. O que o plano deixa "a confirmar" NÃO é
 * verificado: o estado do consentimento (P-7) e a reação do arranjo ao cancelamento (P-2). O evento de cancelamento
 * também não é lido aqui (ele é do CEN-06 e do CEN-10, no funcional e no contrato do componente).
 */
@Tag("jornada-cancelamento-pagamento")
class JornadaCancelamentoPagamentoE2ETest {

    /** Atraso mínimo do arranjo para dar tempo de cancelar antes do resultado (criar + cancelar levam poucos segundos). */
    private static final Duration ATRASO_MINIMO_DO_ARRANJO = Duration.ofSeconds(5);
    /**
     * Janela para provar que o pagamento CONTINUA cancelado depois de o resultado do arranjo chegar: o payment-status-processor
     * aplica o resultado em milissegundos no ambiente local; 5 s cobre a latência do consumidor, e a janela só começa depois
     * de o resultado do arranjo existir no tópico.
     */
    private static final Duration JANELA_APOS_RESULTADO = Duration.ofSeconds(5);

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
    // Defeito D-2 (relatório da PAG-103): o UPDATE de PaymentStatusUpdater.apply (payment-status-processor, linha ~42) não
    // verifica o status atual, então o resultado do arranjo sobrescreve CANCELLED por SETTLED. Convenção desta aplicação de
    // referência: fora da execução padrão; entra com -PincluirBugsPlantados.
    @Tag("defeito-PAG-103-D2")
    @Tag("expoe-bug-plantado")
    @DisplayName("Pagamento cancelado antes do resultado do arranjo termina cancelado mesmo com a liquidação posterior")
    @QaEvidence(historia = "PAG-103", regras = {"REGRA-1", "REGRA-4"}, riscos = {"RISCO-1", "RISCO-2"}, tecnica = "risco",
            camada = "e2e",
            objetivo = "Provar na jornada crítica JOR-002 que um pagamento cancelado enquanto o arranjo ainda não respondeu "
                    + "termina CANCELLED depois que o resultado do arranjo (SETTLED) chega (CEN-16, RISCO-1: cancelado não vira "
                    + "liquidado). O estado do consentimento (P-7) e a reação do arranjo (P-2) não são verificados.")
    void deveTerminarCanceladoQuandoResultadoDoArranjoChegaDepoisDoCancelamento(EvidenceRecorder evidence) {
        // pré-condição do ambiente: o cancelamento só chega antes do resultado se o atraso do arranjo for controlável
        Duration atraso = Ambiente.atual().atrasoDoArranjo().orElse(Duration.ZERO);
        assumeThat(atraso)
                .as("PULADO: o ambiente '%s' não tem atraso controlável do arranjo (>= %s s). Sem ele, o cancelamento não "
                        + "chega antes do resultado e o teste não provaria nada. Rode no ambiente local com "
                        + "SIMULATOR_RESULT_DELAY=8s.", Ambiente.atual().nome(), ATRASO_MINIMO_DO_ARRANJO.toSeconds())
                .isGreaterThanOrEqualTo(ATRASO_MINIMO_DO_ARRANJO);

        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado(evidence);
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(evidence, "E um pagamento de R$ 500,00 iniciado com esse consentimento",
                PedidoDePagamento.de(consentimento.consentId(), "500.00"));

        // quando: a empresa cancela antes do resultado do arranjo
        Response[] cancelamento = new Response[1];
        evidence.step("Quando a empresa cancela o pagamento antes do resultado do arranjo",
                        () -> cancelamento[0] = ApiDoAmbiente.cancelarPagamento(criado.paymentId()))
                .state("payment-initiation-service: resposta de POST /payments/{id}/cancel", ComoEvidencia.resposta(cancelamento[0]));
        Duration decorrido = Duration.between(inicio, Instant.now());
        assumeThat(decorrido)
                .as("INCONCLUSIVO: o cancelamento levou %s desde a criação, sem folga para o atraso do arranjo (%s).",
                        decorrido, atraso)
                .isLessThan(atraso.minusSeconds(1));
        assertThat(cancelamento[0].statusCode()).isEqualTo(200);
        assertThatJson(cancelamento[0].asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "CANCELLED", "500.00",
                        Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.NULO,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));
        String atualizadoNoCancelamento = Acoes.emMicrossegundos(Dado.campo(cancelamento[0].asString(), "updatedAt"));
        evidence.verified("A API cancelou o pagamento (HTTP 200) " + decorrido.toMillis() + " ms depois da criação, antes do "
                + "atraso do arranjo (" + atraso.toSeconds() + " s), com o corpo inteiro esperado: CANCELLED, mesmos dados e "
                + "endToEndId, createdAt preservado, updatedAt na janela do teste");

        // então: o arranjo responde (o resultado chega depois do cancelamento)
        ReceivedEvent[] resultado = new ReceivedEvent[1];
        evidence.step("E o arranjo informa o resultado da liquidação em " + Eventos.SETTLEMENT_RESULT,
                        () -> resultado[0] = eventos.awaitOne(Eventos.SETTLEMENT_RESULT, Eventos.doPagamento(criado.paymentId()),
                                Ambiente.atual().esperaMaxima()))
                .state("tópico " + Eventos.SETTLEMENT_RESULT + ": payload", ComoEvidencia.payload(resultado[0]))
                .state("tópico " + Eventos.SETTLEMENT_RESULT + ": chave, headers e posição", ComoEvidencia.metadados(resultado[0]));
        assertThat(resultado[0].headers()).containsKey("eventId");
        assertThatJson(resultado[0].payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.resultadoDoArranjo(resultado[0].headers().get("eventId"), criado.paymentId(), "SETTLED",
                        Esperados.NULO, Esperados.AGORA));
        evidence.verified("O arranjo publicou o resultado SETTLED do pagamento " + criado.paymentId() + " (chave = paymentId, "
                + "payload inteiro esperado, eventId igual ao header), depois do cancelamento");

        // então: o pagamento termina cancelado (o resultado já chegou; "continua" tem janela, T-16)
        Response[] pagamento = new Response[1];
        evidence.step("Então o pagamento termina CANCELLED, sem mudar durante " + JANELA_APOS_RESULTADO.toSeconds()
                                + " s depois do resultado do arranjo",
                        () -> await().during(JANELA_APOS_RESULTADO).atMost(JANELA_APOS_RESULTADO.plusSeconds(10))
                                .pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
                                    pagamento[0] = ApiDoAmbiente.consultarPagamento(criado.paymentId());
                                    assertThat(pagamento[0].statusCode()).isEqualTo(200);
                                    assertThatJson(pagamento[0].asString())
                                            .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()),
                                                    consentimento.consentId(), "CANCELLED", "500.00",
                                                    Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.NULO,
                                                    Esperados.texto(criado.criadoEm()), Esperados.texto(atualizadoNoCancelamento)));
                                }))
                .state("payment-initiation-service: payment (GET /payments/{id})", ComoEvidencia.resposta(pagamento[0]));
        evidence.verified("O pagamento " + criado.paymentId() + " continua CANCELLED, com o corpo inteiro igual ao do cancelamento "
                + "(settledAt e statusReason nulos, updatedAt inalterado), em todas as consultas durante "
                + JANELA_APOS_RESULTADO.toSeconds() + " s depois de o resultado do arranjo ter sido publicado");

        evidence.finalState("payment-initiation-service: payment", ComoEvidencia.resposta(pagamento[0]));
    }
}
