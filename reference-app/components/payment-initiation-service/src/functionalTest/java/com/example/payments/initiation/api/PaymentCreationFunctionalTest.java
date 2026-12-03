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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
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
 *       de pedido ao arranjo, e NÃO verificam o banco nem o tópico (o banco aparece na evidência, sem verificação);</li>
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
    @DisplayName("Pagamento válido é criado pendente de liquidação e enviado ao arranjo")
    @QaEvidence(historia = "PAG-101", criterios = "CA-1", regras = {"REGRA-2", "REGRA-3", "REGRA-4", "REGRA-5"},
            riscos = "RISCO-5", tecnica = "particao-equivalencia", camada = "funcional",
            objetivo = "Provar que, com um consentimento autorizado de máximo R$ 1.000,00, um pagamento válido (inclusive nos "
                    + "limites aceitos de valor, nome, conta e chave) é criado pendente de liquidação, fica gravado com os "
                    + "mesmos dados e gera um único pedido de liquidação ao arranjo (CA-1, REGRA-4). O evento da criação "
                    + "aguarda a P-12 e não é verificado aqui.")
    void deveCriarPagamentoPendenteEEnviarAoArranjoQuandoConsentimentoAutorizado(UnaryOperator<PedidoDePagamentoTeste> variacao,
                                                                                 EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = variacao.apply(PedidosDePagamento.valido(consentimento.consentId()));
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento)
                .input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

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
        evidence.verified("A API respondeu 201 com o pagamento inteiro: PENDING_SETTLEMENT, valor " + pedido.valor()
                + ", moeda BRL e credor iguais ao pedido; paymentId UUID; endToEndId no padrão do contrato, com o minuto UTC "
                + "da criação; statusReason e settledAt nulos; createdAt na janela do teste e updatedAt igual a createdAt");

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
        evidence.verified("No payments-db há um único pagamento com a chave, com o mesmo id, consentimento, valor, moeda, "
                + "credor e endToEndId da resposta, PENDING_SETTLEMENT, sem motivo nem data de liquidação, e criado no "
                + "mesmo instante da resposta");

        // então: um único pedido de liquidação, conforme o contrato do arranjo (DT-3, REGRA-4)
        List<String> pedidosAoArranjo = arranjo.pedidosDaConta(pedido.contaCredor());
        assertThat(pedidosAoArranjo).as("pedidos de liquidação com a conta do credor").hasSize(1);
        assertThat(Contratos.settlementApi().violacoes(Contratos.PEDIDO_DE_LIQUIDACAO, pedidosAoArranjo.getFirst()))
                .as("violações do contrato settlement-api (pedido)").isEmpty();
        assertThatJson(pedidosAoArranjo.getFirst()).isEqualTo("""
                { "paymentId": "%s", "endToEndId": "%s", "amount": "%s", "currency": "BRL", "creditorAccount": "%s" }
                """.formatted(paymentId, endToEndId, pedido.valor(), pedido.contaCredor()));
        evidence.verified("O arranjo recebeu um único pedido de liquidação, válido contra settlement-api.yaml, com o paymentId, "
                + "o endToEndId, o valor, a moeda e a conta do credor do pagamento");
        evidence.finalState("payments-db: payment", banco.registro(paymentId));
    }

    @Test
    @DisplayName("Pagamento com consentimento aguardando autorização é recusado")
    @QaEvidence(historia = "PAG-101", criterios = "CA-2", regras = "REGRA-1", tecnica = "particao-equivalencia",
            camada = "funcional",
            objetivo = "Provar que um pagamento com consentimento aguardando autorização é recusado com 422 "
                    + "CONSENT_NOT_AUTHORISED e não gera pedido ao arranjo (CA-2, REGRA-1). O registro da recusa aguarda a P-4.")
    void deveRecusarPagamentoQuandoConsentimentoAguardandoAutorizacao(EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.aguardandoAutorizacao();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento aguardando autorização", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento aguardando autorização no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("CONSENT_NOT_AUTHORISED", "Pagamento recusado: CONSENT_NOT_AUTHORISED",
                        "Unprocessable Content", "consentId", "Consentimento não está autorizado"));
        evidence.verified("A API recusou com 422 e o corpo de erro inteiro: code CONSENT_NOT_AUTHORISED, apontando consentId, "
                + "timestamp na janela do teste");
        verificaNenhumPedidoAoArranjo(evidence, pedido);
        evidence.finalState("payments-db: pagamentos com a chave (registro da recusa a confirmar, P-4; não verificado)",
                banco.registrosComChave(pedido.chaveIdempotencia()));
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
    @DisplayName("Pagamento com consentimento que não pode ser usado é recusado (código do erro a confirmar, P-5)")
    @QaEvidence(historia = "PAG-101", criterios = "CA-2", regras = "REGRA-1", riscos = "RISCO-8", tecnica = "tabela-decisao",
            camada = "funcional",
            objetivo = "Provar que um pagamento com consentimento rejeitado, revogado, expirado, consumido ou autorizado com "
                    + "data vencida é recusado com 422, no formato de erro do contrato, sem pedido ao arranjo (REGRA-1). "
                    + "O código de erro de cada linha aguarda a P-5 e não é verificado.")
    void deveRecusarPagamentoQuandoConsentimentoNaoUtilizavel(ConsentimentoTeste consentimento, EvidenceRecorder evidence) {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento " + consentimento.status() + " expirando em " + consentimento.expiraEm(), consentimento)
                .input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento que não pode ser usado (" + consentimento.status() + ", expira em "
                        + consentimento.expiraEm() + ") no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

        // então: 422 no formato de erro do contrato; code, message e details aguardam a P-5
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThat(Contratos.paymentsApi().violacoes(Contratos.ERRO_PAYMENTS, resposta.asString()))
                .as("violações do schema Error do payments-api").isEmpty();
        JsonNode corpo = JSON.readTree(resposta.asString());
        assertThat(corpo.path("error").asString()).isEqualTo("Unprocessable Content");
        assertThat(Instant.parse(corpo.path("timestamp").asString())).isBetween(inicio.minusMillis(1), Instant.now());
        evidence.verified("A API recusou com 422, com o corpo válido contra o schema Error do contrato, error "
                + "\"Unprocessable Content\" e timestamp na janela do teste. O code devolvido (" + corpo.path("code").asString()
                + ") NÃO foi verificado: aguarda a P-5");
        verificaNenhumPedidoAoArranjo(evidence, pedido);
        evidence.finalState("payments-db: pagamentos com a chave (registro da recusa a confirmar, P-4; não verificado)",
                banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    @Test
    @DisplayName("Pagamento com consentimento inexistente é recusado")
    @QaEvidence(historia = "PAG-101", regras = "REGRA-1", tecnica = "negativo-robustez", camada = "funcional",
            objetivo = "Provar que, quando o consent-service responde 404, a API recusa com 422 CONSENT_NOT_FOUND apontando o "
                    + "consentimento e não pede liquidação (REGRA-1; lacuna LAC-2). O registro da recusa aguarda a P-4.")
    void deveRecusarPagamentoQuandoConsentimentoInexistente(EvidenceRecorder evidence) {
        // dado
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(Consentimentos.autorizado().consentId());
        evidence.input("requisição com um consentId que não existe no consent-service", requisicao(pedido));
        evidence.step("Dado um consentimento que não existe no consent-service (404)")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.respondeNaoEncontrado(pedido.consentId()));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("CONSENT_NOT_FOUND", "Consentimento " + pedido.consentId() + " não encontrado",
                        "Unprocessable Content", "consentId", "Consentimento não encontrado"));
        evidence.verified("A API recusou com 422 e o corpo de erro inteiro: code CONSENT_NOT_FOUND, mensagem com o consentId, "
                + "apontando consentId, timestamp na janela do teste");
        verificaNenhumPedidoAoArranjo(evidence, pedido);
        evidence.finalState("payments-db: pagamentos com a chave (registro da recusa a confirmar, P-4; não verificado)",
                banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    @ParameterizedTest(name = "{index}: valor {0} com máximo de 1000.00")
    @ValueSource(strings = {"1500.00", "1000.01"})
    @DisplayName("Pagamento acima do valor máximo do consentimento é recusado")
    @QaEvidence(historia = "PAG-101", criterios = "CA-3", regras = "REGRA-2", riscos = "RISCO-1",
            tecnica = "particao-equivalencia", camada = "funcional",
            objetivo = "Provar que, com máximo de R$ 1.000,00, os pagamentos de R$ 1.500,00 (CA-3) e de R$ 1.000,01 (limite + "
                    + "R$ 0,01) são recusados com 422 AMOUNT_ABOVE_CONSENT_LIMIT apontando o valor, sem pedido ao arranjo "
                    + "(REGRA-2). O valor igual ao máximo aguarda a P-1 e o registro da recusa aguarda a P-4.")
    void deveRecusarPagamentoQuandoValorAcimaDoMaximoDoConsentimento(String valor, EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId()).toBuilder().valor(valor).build();
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("AMOUNT_ABOVE_CONSENT_LIMIT", "Pagamento recusado: AMOUNT_ABOVE_CONSENT_LIMIT",
                        "Unprocessable Content", "amount", "Valor acima do limite do consentimento"));
        evidence.verified("A API recusou com 422 e o corpo de erro inteiro: code AMOUNT_ABOVE_CONSENT_LIMIT, apontando amount, "
                + "timestamp na janela do teste");
        verificaNenhumPedidoAoArranjo(evidence, pedido);
        evidence.finalState("payments-db: pagamentos com a chave (registro da recusa a confirmar, P-4; não verificado)",
                banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    @Test
    @DisplayName("Pagamento com valor zero é recusado")
    @QaEvidence(historia = "PAG-101", regras = "REGRA-3", riscos = "RISCO-10", tecnica = "valor-limite", camada = "funcional",
            objetivo = "Provar que um pagamento de R$ 0,00 é recusado com 422 AMOUNT_NOT_POSITIVE apontando o valor, sem pedido "
                    + "ao arranjo (REGRA-3). O valor negativo aguarda a P-17 e o registro da recusa aguarda a P-4.")
    void deveRecusarPagamentoQuandoValorZero(EvidenceRecorder evidence) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId()).toBuilder().valor("0.00").build();
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response resposta = quandoIniciaOPagamento(evidence, pedido);

        // então
        assertThat(resposta.statusCode()).isEqualTo(422);
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.erro("AMOUNT_NOT_POSITIVE", "Pagamento recusado: AMOUNT_NOT_POSITIVE",
                        "Unprocessable Content", "amount", "Valor deve ser maior que zero"));
        evidence.verified("A API recusou com 422 e o corpo de erro inteiro: code AMOUNT_NOT_POSITIVE, apontando amount, "
                + "timestamp na janela do teste");
        verificaNenhumPedidoAoArranjo(evidence, pedido);
        evidence.finalState("payments-db: pagamentos com a chave (registro da recusa a confirmar, P-4; não verificado)",
                banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    /** O passo "Quando": envia a solicitação e registra a resposta, o banco e os pedidos ao arranjo depois dela (T-20). */
    private Response quandoIniciaOPagamento(EvidenceRecorder evidence, PedidoDePagamentoTeste pedido) {
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa inicia o pagamento de " + pedido.valor() + " BRL", () -> resposta[0] = api.criar(pedido))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: pagamentos com a chave de idempotência", banco.registrosComChave(pedido.chaveIdempotencia()))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));
        return resposta[0];
    }

    /** REGRA-4: pagamento recusado não é enviado ao arranjo (a chamada é síncrona: terminou antes da resposta). */
    private void verificaNenhumPedidoAoArranjo(EvidenceRecorder evidence, PedidoDePagamentoTeste pedido) {
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").isEmpty();
        evidence.verified("O arranjo não recebeu nenhum pedido de liquidação com a conta do credor do teste");
    }

    private static Map<String, Object> requisicao(PedidoDePagamentoTeste pedido) {
        return ComoEvidencia.requisicao("POST", ApiDePagamentos.CAMINHO, pedido.chaveIdempotencia(), pedido.comoJson());
    }

    private static Named<UnaryOperator<PedidoDePagamentoTeste>> variacao(String nome, UnaryOperator<PedidoDePagamentoTeste> v) {
        return Named.of(nome, v);
    }
}
