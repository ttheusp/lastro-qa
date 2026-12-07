package com.example.payments.e2e.jornadas;

import com.example.payments.e2e.suporte.Acoes;
import com.example.payments.e2e.suporte.Acoes.PagamentoCriado;
import com.example.payments.e2e.suporte.Ambiente;
import com.example.payments.e2e.suporte.ApiDoAmbiente;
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
    @Tag("PAG-103")
    @DisplayName("REGRA-1, REGRA-4: pagamento cancelado antes do resultado do arranjo termina cancelado mesmo com a liquidação posterior")
    void deveTerminarCanceladoQuandoResultadoDoArranjoChegaDepoisDoCancelamento() {
        // pré-condição do ambiente: o cancelamento só chega antes do resultado se o atraso do arranjo for controlável
        Duration atraso = Ambiente.atual().atrasoDoArranjo().orElse(Duration.ZERO);
        assumeThat(atraso)
                .as("PULADO: o ambiente '%s' não tem atraso controlável do arranjo (>= %s s). Sem ele, o cancelamento não "
                        + "chega antes do resultado e o teste não provaria nada. Rode no ambiente local com "
                        + "SIMULATOR_RESULT_DELAY=8s.", Ambiente.atual().nome(), ATRASO_MINIMO_DO_ARRANJO.toSeconds())
                .isGreaterThanOrEqualTo(ATRASO_MINIMO_DO_ARRANJO);

        // dado
        ConsentimentoAutorizado consentimento = Dado.consentimentoUnicoAutorizado();
        Instant inicio = Instant.now();
        PagamentoCriado criado = Acoes.iniciarPagamento(PedidoDePagamento.de(consentimento.consentId(), "500.00"));

        // quando: a empresa cancela antes do resultado do arranjo
        Response cancelamento = ApiDoAmbiente.cancelarPagamento(criado.paymentId());
        Duration decorrido = Duration.between(inicio, Instant.now());
        assumeThat(decorrido)
                .as("INCONCLUSIVO: o cancelamento levou %s desde a criação, sem folga para o atraso do arranjo (%s).",
                        decorrido, atraso)
                .isLessThan(atraso.minusSeconds(1));
        assertThat(cancelamento.statusCode()).isEqualTo(200);
        assertThatJson(cancelamento.asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()), consentimento.consentId(), "CANCELLED", "500.00",
                        Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.NULO,
                        Esperados.texto(criado.criadoEm()), Esperados.AGORA));
        String atualizadoNoCancelamento = Acoes.emMicrossegundos(Dado.campo(cancelamento.asString(), "updatedAt"));

        // então: o arranjo responde (o resultado chega depois do cancelamento)
        ReceivedEvent resultado = eventos.awaitOne(Eventos.SETTLEMENT_RESULT, Eventos.doPagamento(criado.paymentId()),
                Ambiente.atual().esperaMaxima());
        assertThat(resultado.headers()).containsKey("eventId");
        assertThatJson(resultado.payload())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.resultadoDoArranjo(resultado.headers().get("eventId"), criado.paymentId(), "SETTLED",
                        Esperados.NULO, Esperados.AGORA));

        // então: o pagamento termina cancelado (o resultado já chegou; "continua" tem janela, T-16)
        await().during(JANELA_APOS_RESULTADO).atMost(JANELA_APOS_RESULTADO.plusSeconds(10))
                .pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
                    Response pagamento = ApiDoAmbiente.consultarPagamento(criado.paymentId());
                    assertThat(pagamento.statusCode()).isEqualTo(200);
                    assertThatJson(pagamento.asString())
                            .isEqualTo(Esperados.pagamento(Esperados.texto(criado.paymentId()),
                                    consentimento.consentId(), "CANCELLED", "500.00",
                                    Esperados.texto(criado.endToEndId()), Esperados.NULO, Esperados.NULO,
                                    Esperados.texto(criado.criadoEm()), Esperados.texto(atualizadoNoCancelamento)));
                });
    }
}
