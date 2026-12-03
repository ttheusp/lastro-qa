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
import io.restassured.response.Response;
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
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.util.Map;
import java.util.function.BiFunction;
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
 *       tempo máximo de resposta aguardam a P-11 e NÃO são verificados (a resposta fica na evidência). A variação "atraso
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

    static Stream<Named<BiFunction<ConsentServiceSimulado, String, Map<String, Object>>>> falhasDoConsentService() {
        return Stream.of(
                falhaDoConsent("responde com erro 503", ConsentServiceSimulado::respondeErroDoServidor),
                falhaDoConsent("recusa a conexão (reset)", ConsentServiceSimulado::encerraConexao),
                falhaDoConsent("responde um consentimento sem o valor máximo (fora do contrato)", (c, id) -> {
                    var autorizado = Consentimentos.autorizado().toBuilder().consentId(id).build();
                    return c.respondeForaDoContrato(id, autorizado.comoJson().replace(",\"maxAmountPerPayment\":\"1000.00\"", ""));
                }));
    }

    @ParameterizedTest(name = "{index}: o consent-service {0}")
    @MethodSource("falhasDoConsentService")
    @DisplayName("Pagamento não é criado quando o consent-service falha")
    @QaEvidence(historia = "PAG-101", regras = "REGRA-1", riscos = {"RISCO-9", "RISCO-10"}, tecnica = "negativo-robustez",
            camada = "funcional",
            objetivo = "Provar que, se o consent-service falha (5xx, conexão recusada ou corpo inválido), nenhum pagamento é "
                    + "gravado, nenhum pedido de liquidação é enviado e nenhuma mudança de status é publicada (REGRA-1: sem "
                    + "consentimento verificado não há pagamento). O status HTTP, o código e o tempo máximo aguardam a P-11.")
    void deveTerminarSemEfeitoQuandoConsentServiceFalha(BiFunction<ConsentServiceSimulado, String, Map<String, Object>> falha,
                                                        EvidenceRecorder evidence) {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.validoComValorUnico(Consentimentos.autorizado().consentId());
        evidence.input("requisição", requisicao(pedido));
        evidence.step("Dado que o consent-service falha ao consultar o consentimento")
                .state("consent-service (simulado): resposta de GET /consents/{id}", falha.apply(consentService, pedido.consentId()));

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa inicia o pagamento de " + pedido.valor() + " BRL", () -> resposta[0] = api.criar(pedido))
                .state("resposta da API (status, código e tempo a confirmar, P-11; não verificados)", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(pedido))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

        // então: nenhum efeito
        assertThat(banco.registrosDaSolicitacao(pedido)).as("pagamentos gravados para a solicitação").isEmpty();
        evidence.verified("Nenhum pagamento foi gravado no payments-db para a solicitação");
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
        evidence.verified("O arranjo não recebeu pedido de liquidação para a solicitação");
        evidence.step("Então nenhuma mudança de status da solicitação é publicada em " + TOPICO,
                        () -> eventos.assertNone(TOPICO, EventosDePagamento.daSolicitacao(pedido), JANELA_SEM_EVENTO))
                .verified("Nenhum evento com o consentimento ou o valor da solicitação foi publicado em "
                        + JANELA_SEM_EVENTO.toSeconds() + " s");
        evidence.finalState("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(pedido));
    }

    static Stream<Named<BiFunction<ArranjoSimulado, String, Map<String, Object>>>> falhasDoArranjo() {
        return Stream.of(
                falhaDoArranjo("responde com erro 503", (a, conta) -> a.respondeComStatus(conta, 503)),
                falhaDoArranjo("recusa o pedido (400)", (a, conta) -> a.respondeComStatus(conta, 400)),
                falhaDoArranjo("recusa a conexão (reset)", ArranjoSimulado::encerraConexao));
    }

    @ParameterizedTest(name = "{index}: o arranjo {0}")
    @MethodSource("falhasDoArranjo")
    @Tag("defeito-PAG-101-D5") // o evento sai antes do pedido ao arranjo e do commit (PaymentService.java:51-55)
    @Tag("expoe-bug-plantado")
    @DisplayName("Falha do arranjo não deixa aviso de pagamento inexistente")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-4", "REGRA-6"}, riscos = {"RISCO-5", "RISCO-4"}, tecnica = "risco",
            camada = "funcional",
            objetivo = "Provar que, se o arranjo falha (5xx, 400 ou conexão recusada), nenhuma mudança de status é publicada "
                    + "para um pagamento que não ficou gravado (RISCO-5). O resultado da criação (não criado, ou criado "
                    + "pendente) aguarda a P-10.")
    void deveNaoAvisarPagamentoInexistenteQuandoArranjoFalha(BiFunction<ArranjoSimulado, String, Map<String, Object>> falha,
                                                            EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.validoComValorUnico(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        evidence.step("E um arranjo que falha nos pedidos de liquidação da solicitação")
                .state("arranjo (simulado): resposta de POST /settlements", falha.apply(arranjo, pedido.contaCredor()));

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa inicia o pagamento de " + pedido.valor() + " BRL", () -> resposta[0] = api.criar(pedido))
                .state("resposta da API (resultado a confirmar, P-10; não verificado)", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(pedido))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

        // então: todo evento da solicitação é de um pagamento gravado
        evidence.step("Então nenhuma mudança de status é publicada para um pagamento que não está gravado",
                        () -> eventos.assertNone(TOPICO,
                                EventosDePagamento.doConsentimento(pedido.consentId()).and(e -> !banco.existe(e.key())),
                                JANELA_SEM_EVENTO))
                .state("tópico " + TOPICO + ": eventos do consentimento",
                        ComoEvidencia.eventos(EventosDePagamento.recebidos(eventos, EventosDePagamento.doConsentimento(pedido.consentId()))))
                .state("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(pedido))
                .verified("Em " + JANELA_SEM_EVENTO.toSeconds() + " s, nenhum evento do consentimento tem a chave de um pagamento "
                        + "que não está no payments-db");
        evidence.finalState("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(pedido));
    }

    private static Map<String, Object> requisicao(PedidoDePagamentoTeste pedido) {
        return ComoEvidencia.requisicao("POST", ApiDePagamentos.CAMINHO, pedido.chaveIdempotencia(), pedido.comoJson());
    }

    private static Named<BiFunction<ConsentServiceSimulado, String, Map<String, Object>>> falhaDoConsent(
            String nome, BiFunction<ConsentServiceSimulado, String, Map<String, Object>> falha) {
        return Named.of(nome, falha);
    }

    private static Named<BiFunction<ArranjoSimulado, String, Map<String, Object>>> falhaDoArranjo(
            String nome, BiFunction<ArranjoSimulado, String, Map<String, Object>> falha) {
        return Named.of(nome, falha);
    }
}
