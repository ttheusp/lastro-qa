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
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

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
    @Tag("PAG-103")
    @DisplayName("REGRA-4: falha no commit do cancelamento não publica evento de cancelamento")
    void deveNaoPublicarCancelamentoQuandoCommitDoCancelamentoFalha() {
        // dado
        PagamentoTeste pagamento = Pagamentos.pendenteDeLiquidacao();
        banco.gravar(pagamento);
        try (FalhaNoCommit falha = FalhaNoCommit.aoAtualizarPagamento(jdbc, pagamento.id())) {
            // quando: a exceção da falha no commit não é o que se verifica, e sim o efeito (banco e tópico)
            catchThrowable(() -> service.cancel(pagamento.id()));

            // então: o commit falhou de fato e o cancelamento não foi efetivado
            assertThat(banco.status(pagamento.id())).as("status no payments-db depois da falha no commit").isEqualTo("PENDING_SETTLEMENT");

            // então: nenhum evento de cancelamento
            eventos.assertNone(TOPICO, EventosDoTopico.doPagamento(pagamento.id()), JANELA_SEM_EVENTO);
        }
    }
}
