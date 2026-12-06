package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.dependencias.ArranjoSimulado;
import com.example.payments.initiation.testsupport.dependencias.ConsentServiceSimulado;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.dependencias.ServicosSimulados;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.example.payments.initiation.testsupport.factories.Consentimentos;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidosDePagamento;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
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
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.util.function.BiConsumer;
import java.util.stream.Stream;

import static com.example.payments.initiation.api.EventosDePagamento.JANELA_SEM_EVENTO;
import static com.example.payments.initiation.api.EventosDePagamento.TOPICO;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-101 – Falhas das dependências na criação: CEN-27 (consent-service indisponível) e CEN-28 (arranjo com falha).
 * Gerado pela skill qa-automacao a partir de qa/historias/PAG-101/plano.md e casos.md (casos 18 e 19).
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>Só a parte definida foi automatizada (N-07):
 * <ul>
 *   <li>CEN-27: "nenhum efeito" (REGRA-1: sem consentimento verificado não há pagamento). O status HTTP, o código e o
 *       tempo máximo de resposta aguardam a P-11 e NÃO são verificados. A variação "atraso
 *       maior que o timeout" ficou de fora: o timeout é a própria P-11;</li>
 *   <li>CEN-28: o resultado (pagamento não criado, ou criado pendente) aguarda a P-10. O invariante definido "em
 *       qualquer resultado" é verificado só no sentido que não depende da P-12: nenhum evento de pagamento que não está
 *       gravado.</li>
 * </ul>
 * "Conexão recusada" é simulada por requisição com o reset da conexão (a URL da dependência vale para o contexto todo).
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentDependenciesFunctionalTest {

    @LocalServerPort
    int porta;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    ApiDePagamentos api;
    PagamentosNoBanco banco;
    ConsentServiceSimulado consentService;
    ArranjoSimulado arranjo;
    EventStreamTestSupport eventos;

    @BeforeEach
    void prepara() {
        api = new ApiDePagamentos(porta);
        banco = new PagamentosNoBanco(jdbc);
        consentService = ServicosSimulados.consentService();
        arranjo = ServicosSimulados.arranjo();
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
    }

    @AfterEach
    void encerra() {
        eventos.close();
    }

    static Stream<Named<BiConsumer<ConsentServiceSimulado, String>>> falhasDoConsentService() {
        return Stream.of(
                falhaDoConsent("responde com erro 503", ConsentServiceSimulado::respondeErroDoServidor),
                falhaDoConsent("recusa a conexão (reset)", ConsentServiceSimulado::encerraConexao),
                falhaDoConsent("responde um consentimento sem o valor máximo (fora do contrato)", (c, id) -> {
                    var autorizado = Consentimentos.autorizado().toBuilder().consentId(id).build();
                    c.respondeForaDoContrato(id, autorizado.comoJson().replace(",\"maxAmountPerPayment\":\"1000.00\"", ""));
                }));
    }

    @ParameterizedTest(name = "{index}: o consent-service {0}")
    @MethodSource("falhasDoConsentService")
    @Tag("PAG-101")
    @DisplayName("REGRA-1: pagamento não é criado quando o consent-service falha")
    void deveTerminarSemEfeitoQuandoConsentServiceFalha(BiConsumer<ConsentServiceSimulado, String> falha) {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.validoComValorUnico(Consentimentos.autorizado().consentId());
        falha.accept(consentService, pedido.consentId());

        // quando: o status HTTP, o código e o tempo máximo da resposta aguardam a P-11 e não são verificados
        api.criar(pedido);

        // então: nenhum efeito
        assertThat(banco.registrosDaSolicitacao(pedido)).as("pagamentos gravados para a solicitação").isEmpty();
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
        eventos.assertNone(TOPICO, EventosDePagamento.daSolicitacao(pedido), JANELA_SEM_EVENTO);
    }

    static Stream<Named<BiConsumer<ArranjoSimulado, String>>> falhasDoArranjo() {
        return Stream.of(
                falhaDoArranjo("responde com erro 503", (a, conta) -> a.respondeComStatus(conta, 503)),
                falhaDoArranjo("recusa o pedido (400)", (a, conta) -> a.respondeComStatus(conta, 400)),
                falhaDoArranjo("recusa a conexão (reset)", ArranjoSimulado::encerraConexao));
    }

    @ParameterizedTest(name = "{index}: o arranjo {0}")
    @MethodSource("falhasDoArranjo")
    @Tag("defeito-PAG-101-D5") // o evento sai antes do pedido ao arranjo e do commit (PaymentService.java:51-55)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("REGRA-4, REGRA-6: falha do arranjo não deixa aviso de pagamento inexistente")
    void deveNaoAvisarPagamentoInexistenteQuandoArranjoFalha(BiConsumer<ArranjoSimulado, String> falha) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.validoComValorUnico(consentimento.consentId());
        consentService.responde(consentimento);
        falha.accept(arranjo, pedido.contaCredor());

        // quando: o resultado da criação aguarda a P-10 e não é verificado
        api.criar(pedido);

        // então: todo evento da solicitação é de um pagamento gravado
        eventos.assertNone(TOPICO,
                EventosDePagamento.doConsentimento(pedido.consentId()).and(e -> !banco.existe(e.key())),
                JANELA_SEM_EVENTO);
    }

    private static Named<BiConsumer<ConsentServiceSimulado, String>> falhaDoConsent(
            String nome, BiConsumer<ConsentServiceSimulado, String> falha) {
        return Named.of(nome, falha);
    }

    private static Named<BiConsumer<ArranjoSimulado, String>> falhaDoArranjo(
            String nome, BiConsumer<ArranjoSimulado, String> falha) {
        return Named.of(nome, falha);
    }
}
