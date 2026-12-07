package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.contratos.Contratos;
import com.example.payments.initiation.testsupport.dependencias.ArranjoSimulado;
import com.example.payments.initiation.testsupport.dependencias.ConsentServiceSimulado;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.dependencias.ServicosSimulados;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.example.payments.initiation.testsupport.factories.Consentimentos;
import com.example.payments.initiation.testsupport.factories.PagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidosDePagamento;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.chaveUnicaComTamanho;
import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.contaUnicaComTamanho;
import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.nomeComTamanho;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * PAG-101 – Iniciar pagamento com consentimento: criação e recusas de regra pela API ({@code POST /payments}).
 * Cenários CEN-08 (com os limites aceitos do CEN-19 e do CEN-21), CEN-10, CEN-11, CEN-12, CEN-13 e CEN-16 do plano.
 * Gerado pela skill qa-automacao a partir de qa/historias/PAG-101/plano.md e casos.md.
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>Só a parte definida dos cenários foi automatizada (N-07):
 * <ul>
 *   <li>o que fica gravado ou publicado numa recusa aguarda a P-4: os testes de recusa verificam a resposta e a ausência
 *       de pedido ao arranjo, e NÃO verificam o banco nem o tópico;</li>
 *   <li>CEN-11: o código, a mensagem e os detalhes do erro de cada status aguardam a P-5; o teste verifica o 422, o
 *       formato de erro do contrato e a ausência de pedido ao arranjo;</li>
 *   <li>CEN-16: só o valor zero; o valor negativo aguarda a P-17;</li>
 *   <li>o evento publicado na criação (CEN-09) aguarda a P-12: os testes de criação não verificam o tópico.</li>
 * </ul>
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentCreationFunctionalTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int porta;

    @Autowired
    JdbcTemplate jdbc;

    ApiDePagamentos api;
    PagamentosNoBanco banco;
    ConsentServiceSimulado consentService;
    ArranjoSimulado arranjo;

    @BeforeEach
    void prepara() {
        api = new ApiDePagamentos(porta);
        banco = new PagamentosNoBanco(jdbc);
        consentService = ServicosSimulados.consentService();
        arranjo = ServicosSimulados.arranjo();
    }

    static Stream<Named<UnaryOperator<PedidoDePagamentoTeste>>> pedidosValidos() {
        return Stream.of(
                variacao("R$ 500,00 (CA-1)", p -> p),
                variacao("R$ 0,01, o menor valor positivo", p -> p.toBuilder().valor("0.01").build()),
                variacao("R$ 999,99, o máximo do consentimento menos R$ 0,01", p -> p.toBuilder().valor("999.99").build()),
                variacao("nome do credor com 140 caracteres, o máximo do contrato",
                        p -> p.toBuilder().nomeCredor(nomeComTamanho(140)).build()),
                variacao("conta do credor com 40 caracteres, o máximo do contrato",
                        p -> p.toBuilder().contaCredor(contaUnicaComTamanho(40)).build()),
                variacao("chave de idempotência com 100 caracteres, o máximo do contrato",
                        p -> p.toBuilder().chaveIdempotencia(chaveUnicaComTamanho(100)).build()));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("pedidosValidos")
    @Tag("PAG-101")
    @DisplayName("CA-1: pagamento válido é criado pendente de liquidação e enviado ao arranjo")
    void deveCriarPagamentoPendenteEEnviarAoArranjoQuandoConsentimentoAutorizado(UnaryOperator<PedidoDePagamentoTeste> variacao) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = variacao.apply(PedidosDePagamento.valido(consentimento.consentId()));
        consentService.responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então: a resposta inteira (T-06); os campos gerados têm verificação própria
        assertThat(resposta.statusCode()).isEqualTo(201);
        JsonNode corpo = JSON.readTree(resposta.asString());
        String paymentId = corpo.path("paymentId").asString();
        String endToEndId = corpo.path("endToEndId").asString();
        String criadoEm = corpo.path("createdAt").asString();
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "paymentId": "${json-unit.regex}%s",
                          "consentId": "%s",
                          "status": "PENDING_SETTLEMENT",
                          "amount": "%s",
                          "currency": "BRL",
                          "creditor": { "name": "%s", "account": "%s" },
                          "endToEndId": "${json-unit.regex}^E\\\\d{8}\\\\d{12}[0-9A-Z]{11}$",
                          "statusReason": null,
                          "settledAt": null,
                          "createdAt": "${json-unit.matches:instanteDoTeste}",
                          "updatedAt": "%s"
                        }
                        """.formatted(Esperados.UUID, pedido.consentId(), pedido.valor(), pedido.nomeCredor(),
                        pedido.contaCredor(), criadoEm));
        assertThat(endToEndId.substring(9, 21)).as("yyyyMMddHHmm (UTC) do endToEndId").isEqualTo(Esperados.minutoUtc(criadoEm));

        // então: gravado com os mesmos dados (T-08)
        List<Map<String, Object>> gravados = banco.registrosComChave(pedido.chaveIdempotencia());
        assertThat(gravados).as("pagamentos gravados com a chave de idempotência").hasSize(1);
        assertThat(gravados.getFirst()).containsEntry("id", paymentId);
        PagamentoTeste gravado = banco.lido(paymentId);
        assertThat(gravado).usingRecursiveComparison().ignoringFields("criadoEm", "atualizadoEm")
                .isEqualTo(new PagamentoTeste(paymentId, pedido.consentId(), pedido.valor(), "BRL", pedido.nomeCredor(),
                        pedido.contaCredor(), "PENDING_SETTLEMENT", null, endToEndId, pedido.chaveIdempotencia(), null, null, null));
        assertThat(gravado.criadoEm()).isCloseTo(Instant.parse(criadoEm), within(1, ChronoUnit.MICROS));
        assertThat(gravado.atualizadoEm()).isEqualTo(gravado.criadoEm());

        // então: um único pedido de liquidação, conforme o contrato do arranjo (DT-3, REGRA-4)
        List<String> pedidosAoArranjo = arranjo.pedidosDaConta(pedido.contaCredor());
        assertThat(pedidosAoArranjo).as("pedidos de liquidação com a conta do credor").hasSize(1);
        assertThat(Contratos.settlementApi().violacoes(Contratos.PEDIDO_DE_LIQUIDACAO, pedidosAoArranjo.getFirst()))
                .as("violações do contrato settlement-api (pedido)").isEmpty();
        assertThatJson(pedidosAoArranjo.getFirst()).isEqualTo("""
                { "paymentId": "%s", "endToEndId": "%s", "amount": "%s", "currency": "BRL", "creditorAccount": "%s" }
                """.formatted(paymentId, endToEndId, pedido.valor(), pedido.contaCredor()));
    }

    @Test
    @Tag("PAG-101")
    @DisplayName("CA-2: pagamento com consentimento aguardando autorização é recusado")
    void deveRecusarPagamentoQuandoConsentimentoAguardandoAutorizacao() {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.aguardandoAutorizacao();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        consentService.responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("CONSENT_NOT_AUTHORISED", "Pagamento recusado: CONSENT_NOT_AUTHORISED",
                        "Unprocessable Content", "consentId", "Consentimento não está autorizado"));
        verificaNenhumPedidoAoArranjo(pedido);
    }

    static Stream<Named<ConsentimentoTeste>> consentimentosNaoUtilizaveis() {
        return Stream.of(
                Named.of("rejeitado pelo cliente", Consentimentos.rejeitado()),
                Named.of("revogado", Consentimentos.revogado()),
                Named.of("expirado", Consentimentos.expirado()),
                Named.of("consumido", Consentimentos.consumido()),
                Named.of("autorizado, com a data de expiração já vencida", Consentimentos.autorizadoComDataVencida()));
    }

    /** Parte definida do CEN-11: 422 e nenhum pedido ao arranjo. O code, a mensagem e os detalhes aguardam a P-5. */
    @ParameterizedTest(name = "{index}: consentimento {0}")
    @MethodSource("consentimentosNaoUtilizaveis")
    @Tag("PAG-101")
    @DisplayName("CA-2: pagamento com consentimento que não pode ser usado é recusado (código do erro a confirmar, P-5)")
    void deveRecusarPagamentoQuandoConsentimentoNaoUtilizavel(ConsentimentoTeste consentimento) {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        consentService.responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então: 422 no formato de erro do contrato; code, message e details aguardam a P-5
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(Contratos.paymentsApi().violacoes(Contratos.ERRO_PAYMENTS, resposta.asString()))
                .as("violações do schema Error do payments-api").isEmpty();
        JsonNode corpo = JSON.readTree(resposta.asString());
        assertThat(corpo.path("error").asString()).isEqualTo("Unprocessable Content");
        assertThat(Instant.parse(corpo.path("timestamp").asString())).isBetween(inicio.minusMillis(1), Instant.now());
        verificaNenhumPedidoAoArranjo(pedido);
    }

    @Test
    @Tag("PAG-101")
    @DisplayName("REGRA-1: pagamento com consentimento inexistente é recusado")
    void deveRecusarPagamentoQuandoConsentimentoInexistente() {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(Consentimentos.autorizado().consentId());
        consentService.respondeNaoEncontrado(pedido.consentId());
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("CONSENT_NOT_FOUND", "Consentimento " + pedido.consentId() + " não encontrado",
                        "Unprocessable Content", "consentId", "Consentimento não encontrado"));
        verificaNenhumPedidoAoArranjo(pedido);
    }

    @ParameterizedTest(name = "{index}: valor {0} com máximo de 1000.00")
    @ValueSource(strings = {"1500.00", "1000.01"})
    @Tag("PAG-101")
    @DisplayName("CA-3: pagamento acima do valor máximo do consentimento é recusado")
    void deveRecusarPagamentoQuandoValorAcimaDoMaximoDoConsentimento(String valor) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId()).toBuilder().valor(valor).build();
        consentService.responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("AMOUNT_ABOVE_CONSENT_LIMIT", "Pagamento recusado: AMOUNT_ABOVE_CONSENT_LIMIT",
                        "Unprocessable Content", "amount", "Valor acima do limite do consentimento"));
        verificaNenhumPedidoAoArranjo(pedido);
    }

    @Test
    @Tag("PAG-101")
    @DisplayName("REGRA-3: pagamento com valor zero é recusado")
    void deveRecusarPagamentoQuandoValorZero() {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId()).toBuilder().valor("0.00").build();
        consentService.responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = api.criar(pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("AMOUNT_NOT_POSITIVE", "Pagamento recusado: AMOUNT_NOT_POSITIVE",
                        "Unprocessable Content", "amount", "Valor deve ser maior que zero"));
        verificaNenhumPedidoAoArranjo(pedido);
    }

    /** REGRA-4: pagamento recusado não é enviado ao arranjo (a chamada é síncrona: terminou antes da resposta). */
    private void verificaNenhumPedidoAoArranjo(PedidoDePagamentoTeste pedido) {
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
    }

    private static Named<UnaryOperator<PedidoDePagamentoTeste>> variacao(String nome, UnaryOperator<PedidoDePagamentoTeste> v) {
        return Named.of(nome, v);
    }
}
