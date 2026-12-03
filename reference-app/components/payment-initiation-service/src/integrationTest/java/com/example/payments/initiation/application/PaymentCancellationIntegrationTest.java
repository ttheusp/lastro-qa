package com.example.payments.initiation.application;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import com.example.payments.initiation.testsupport.factories.Pagamentos;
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

import java.util.LinkedHashMap;
import java.util.Map;

import static com.example.payments.initiation.application.EventosDoTopico.JANELA_SEM_EVENTO;
import static com.example.payments.initiation.application.EventosDoTopico.TOPICO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * PAG-103 – Cancelar pagamento pendente · CEN-12 (integrado: payment-initiation-service + PostgreSQL + Kafka): falha no
 * commit depois do envio do evento → nenhum evento de cancelamento publicado (REGRA-4, RISCO-3). Gerado pela skill
 * qa-automacao a partir de qa/historias/PAG-103/plano.md.
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano da PAG-103 está {@code em-aprovacao}, com aprovação provisória dada pelo
 * agente na validação noturna de 01/12/2026, a revisar pelo mantenedor no MR de plano. O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>A falha no commit é forçada no PostgreSQL real por {@link FalhaNoCommit} (constraint trigger adiada, criada e
 * removida pelo teste), sem mudar o código de produção. A classe usa {@link DependenciasHttpSimuladas} só para
 * reaproveitar o contexto do Spring dos outros integrados (T-22); o cancelamento não chama dependência HTTP.
 */
@IntegrationTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentCancellationIntegrationTest {

    @Autowired
    PaymentService service;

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
    @Tag("defeito-PAG-103-D3") // o evento é publicado dentro da transação, antes do commit (PaymentService.java:75)
    @Tag("expoe-bug-plantado")
    @DisplayName("Falha no commit do cancelamento não publica evento de cancelamento")
    @QaEvidence(historia = "PAG-103", regras = "REGRA-4", riscos = "RISCO-3", tecnica = "risco", camada = "integrado",
            objetivo = "Provar que, se o commit do cancelamento falha no banco depois de o serviço preparar o evento, nenhuma "
                    + "mudança de status CANCELLED é publicada para um cancelamento que não aconteceu (REGRA-4, RISCO-3).")
    void deveNaoPublicarCancelamentoQuandoCommitDoCancelamentoFalha(EvidenceRecorder evidence) {
        // dado
        PagamentoTeste pagamento = Pagamentos.pendenteDeLiquidacao();
        evidence.input("massa: pagamento pendente de liquidação", pagamento);
        evidence.step("Dado um pagamento pendente de liquidação no payments-db", () -> banco.gravar(pagamento))
                .state("payments-db: payment", banco.registro(pagamento.id()));
        try (FalhaNoCommit falha = FalhaNoCommit.aoAtualizarPagamento(jdbc, pagamento.id())) {
            evidence.step("E o payments-db rejeita, no commit, a atualização desse pagamento")
                    .state("payments-db: gatilho de teste", falha.descricao());

            // quando
            Throwable[] erro = new Throwable[1];
            evidence.step("Quando o serviço cancela o pagamento", () -> erro[0] = catchThrowable(() -> service.cancel(pagamento.id())))
                    .state("resultado do cancelamento", resultado(erro[0]))
                    .state("payments-db: payment", banco.registro(pagamento.id()));

            // então: o commit falhou de fato e o cancelamento não foi efetivado
            assertThat(banco.status(pagamento.id())).as("status no payments-db depois da falha no commit").isEqualTo("PENDING_SETTLEMENT");
            evidence.verified("O commit falhou: no payments-db o pagamento continua PENDING_SETTLEMENT");

            // então: nenhum evento de cancelamento
            evidence.step("Então nenhuma mudança de status do pagamento é publicada em " + TOPICO,
                            () -> eventos.assertNone(TOPICO, EventosDoTopico.doPagamento(pagamento.id()), JANELA_SEM_EVENTO))
                    .state("tópico " + TOPICO + ": eventos do pagamento",
                            EventosDoTopico.recebidos(eventos, EventosDoTopico.doPagamento(pagamento.id())))
                    .verified("Nenhum evento com a chave do pagamento foi publicado em " + JANELA_SEM_EVENTO.toSeconds() + " s");
            evidence.finalState("payments-db: payment", banco.registro(pagamento.id()));
        }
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
}
