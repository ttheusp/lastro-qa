package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.contratos.Contratos;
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
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import static com.example.payments.initiation.api.EventosDePagamento.JANELA_SEM_EVENTO;
import static com.example.payments.initiation.api.EventosDePagamento.TOPICO;
import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.chaveUnicaComTamanho;
import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.contaUnicaComTamanho;
import static com.example.payments.initiation.testsupport.factories.PedidosDePagamento.nomeComTamanho;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-101 – Requisição inválida recusada sem criar pagamento (caso 10 do casos.md): CEN-17, CEN-18, CEN-19 (141/41),
 * CEN-20 e CEN-21 (ausente, vazia, 101). Resultado esperado igual para todas as linhas: 400 {@code INVALID_REQUEST} no
 * formato de erro do contrato, {@code details} apontando o(s) campo(s) com problema, e nenhum efeito (nenhum pagamento
 * gravado, nenhum pedido ao arranjo, nenhum evento). Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-101/plano.md e casos.md.
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>Fora daqui, "a confirmar" (P-15): campos e chave só com espaços (exceto o valor), {@code Content-Type} errado e
 * campo extra no corpo (caso 11). Valor negativo: P-17.
 *
 * <p>As linhas são as mesmas do caso 10 e têm o mesmo resultado esperado. Elas estão em quatro métodos só para que as
 * linhas que expõem defeito (com {@code @Tag}) não tirem as outras do {@code check} padrão. As quatro usam a mesma
 * verificação ({@link #assertRecusadaSemEfeito}).
 *
 * <p>Suposição: quando o problema não é de um campo do corpo (corpo vazio ou malformado, header de idempotência),
 * {@code details} vem vazio (pack rest-api, seção 2: "lista vazia quando não há detalhe"). O contrato não diz se o
 * header deve ser apontado.
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentCreationValidationFunctionalTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> NENHUM_CAMPO = Set.of();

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

    /** Uma linha do caso 10: como a requisição é montada a partir da solicitação válida e que campos o erro aponta. */
    record RequisicaoInvalida(String descricao, Function<PedidoDePagamentoTeste, String> chave,
                              Function<PedidoDePagamentoTeste, String> corpo, Set<String> camposApontados) {
        @Override
        public String toString() {
            return descricao;
        }
    }

    static Stream<RequisicaoInvalida> requisicoesInvalidas() {
        return Stream.of(
                // CEN-17: amount
                noCorpo("valor com 3 casas decimais (10.001)", c -> c.put("amount", "10.001"), "amount"),
                noCorpo("valor sem casas decimais (10)", c -> c.put("amount", "10"), "amount"),
                noCorpo("valor com 1 casa decimal (10.5)", c -> c.put("amount", "10.5"), "amount"),
                noCorpo("valor com texto (abc)", c -> c.put("amount", "abc"), "amount"),
                noCorpo("valor com 17 dígitos inteiros", c -> c.put("amount", "12345678901234567.00"), "amount"),
                noCorpo("valor ausente", c -> c.remove("amount"), "amount"),
                noCorpo("valor nulo", c -> c.putNull("amount"), "amount"),
                noCorpo("valor vazio", c -> c.put("amount", ""), "amount"),
                noCorpo("valor só com espaços", c -> c.put("amount", "   "), "amount"),
                // CEN-18: consentId, currency, creditor
                noCorpo("consentimento ausente", c -> c.remove("consentId"), "consentId"),
                noCorpo("consentimento nulo", c -> c.putNull("consentId"), "consentId"),
                noCorpo("consentimento vazio", c -> c.put("consentId", ""), "consentId"),
                noCorpo("moeda ausente", c -> c.remove("currency"), "currency"),
                noCorpo("moeda nula", c -> c.putNull("currency"), "currency"),
                noCorpo("moeda vazia", c -> c.put("currency", ""), "currency"),
                noCorpo("credor ausente", c -> c.remove("creditor"), "creditor"),
                noCorpo("credor nulo", c -> c.putNull("creditor"), "creditor"),
                noCorpo("credor sem nome nem conta ({})", c -> c.putObject("creditor"), "creditor.name", "creditor.account"),
                noCorpo("nome do credor ausente", c -> credor(c).remove("name"), "creditor.name"),
                noCorpo("nome do credor nulo", c -> credor(c).putNull("name"), "creditor.name"),
                noCorpo("nome do credor vazio", c -> credor(c).put("name", ""), "creditor.name"),
                noCorpo("conta do credor ausente", c -> credor(c).remove("account"), "creditor.account"),
                noCorpo("conta do credor nula", c -> credor(c).putNull("account"), "creditor.account"),
                noCorpo("conta do credor vazia", c -> credor(c).put("account", ""), "creditor.account"),
                // CEN-20: currency fora do padrão, corpo vazio e JSON malformado
                noCorpo("moeda em minúsculas (brl)", c -> c.put("currency", "brl"), "currency"),
                noCorpo("moeda com 2 letras (BR)", c -> c.put("currency", "BR"), "currency"),
                noCorpo("moeda com 4 letras (BRLL)", c -> c.put("currency", "BRLL"), "currency"),
                new RequisicaoInvalida("corpo vazio", PedidoDePagamentoTeste::chaveIdempotencia, p -> "", NENHUM_CAMPO),
                new RequisicaoInvalida("corpo com JSON malformado", PedidoDePagamentoTeste::chaveIdempotencia,
                        p -> p.comoJson().substring(0, p.comoJson().length() - 2), NENHUM_CAMPO),
                // CEN-21: header ausente
                new RequisicaoInvalida("chave de idempotência ausente", p -> null, PedidoDePagamentoTeste::comoJson, NENHUM_CAMPO));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("requisicoesInvalidas")
    @DisplayName("Requisição inválida é recusada sem criar pagamento")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-3", "REGRA-5"}, riscos = {"RISCO-5", "RISCO-10"},
            tecnica = "negativo-robustez", camada = "funcional",
            objetivo = "Provar que uma requisição fora do contrato (valor, consentimento, moeda, credor, corpo ou chave de "
                    + "idempotência inválidos) é recusada com 400 INVALID_REQUEST apontando o campo, sem gravar pagamento, "
                    + "sem pedir liquidação e sem publicar mudança de status (lacunas LAC-5 e LAC-6).")
    void deveRecusarSemCriarPagamentoQuandoRequisicaoInvalida(RequisicaoInvalida invalida, EvidenceRecorder evidence) {
        assertRecusadaSemEfeito(invalida, evidence);
    }

    static Stream<RequisicaoInvalida> valorNumerico() {
        return Stream.of(noCorpo("valor enviado como número (10.00), e não como texto",
                c -> c.put("amount", new BigDecimal("10.00")), "amount"));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("valorNumerico")
    @Tag("defeito-PAG-101-D1") // o valor numérico é convertido em texto e passa a validação (CreatePaymentRequest.java:10)
    @Tag("expoe-bug-plantado")
    @DisplayName("Requisição inválida é recusada sem criar pagamento")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-3", "REGRA-5"}, riscos = {"RISCO-5", "RISCO-10"},
            tecnica = "negativo-robustez", camada = "funcional",
            objetivo = "Provar que o valor enviado como número (o contrato exige texto com 2 casas) é recusado com 400 "
                    + "INVALID_REQUEST apontando amount, sem nenhum efeito (CEN-17).")
    void deveRecusarSemCriarPagamentoQuandoValorEnviadoComoNumero(RequisicaoInvalida invalida, EvidenceRecorder evidence) {
        assertRecusadaSemEfeito(invalida, evidence);
    }

    static Stream<RequisicaoInvalida> acimaDoTamanhoDoContrato() {
        return Stream.of(
                noCorpo("nome do credor com 141 caracteres", c -> credor(c).put("name", nomeComTamanho(141)), "creditor.name"),
                noCorpo("conta do credor com 41 caracteres", c -> credor(c).put("account", contaUnicaComTamanho(41)),
                        "creditor.account"),
                new RequisicaoInvalida("chave de idempotência com 101 caracteres", p -> chaveUnicaComTamanho(101),
                        PedidoDePagamentoTeste::comoJson, NENHUM_CAMPO));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("acimaDoTamanhoDoContrato")
    @Tag("defeito-PAG-101-D2") // sem validação de tamanho: falha no banco (500) depois do evento e do pedido ao arranjo
    @Tag("expoe-bug-plantado")
    @DisplayName("Requisição inválida é recusada sem criar pagamento")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-3", "REGRA-5"}, riscos = {"RISCO-5", "RISCO-10"},
            tecnica = "valor-limite", camada = "funcional",
            objetivo = "Provar que nome do credor com 141, conta com 41 e chave de idempotência com 101 caracteres (limite do "
                    + "contrato + 1) são recusados com 400 INVALID_REQUEST, sem nenhum efeito (CEN-19, CEN-21, RISCO-5).")
    void deveRecusarSemCriarPagamentoQuandoCampoAcimaDoTamanhoDoContrato(RequisicaoInvalida invalida, EvidenceRecorder evidence) {
        assertRecusadaSemEfeito(invalida, evidence);
    }

    static Stream<RequisicaoInvalida> chaveVazia() {
        return Stream.of(new RequisicaoInvalida("chave de idempotência vazia", p -> "", PedidoDePagamentoTeste::comoJson, NENHUM_CAMPO));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("chaveVazia")
    @Tag("defeito-PAG-101-D3") // o header vazio é aceito (PaymentController.java:33): o contrato exige de 1 a 100
    @Tag("expoe-bug-plantado")
    @DisplayName("Requisição inválida é recusada sem criar pagamento")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-3", "REGRA-5"}, riscos = {"RISCO-5", "RISCO-10"},
            tecnica = "valor-limite", camada = "funcional",
            objetivo = "Provar que a chave de idempotência vazia (o contrato exige de 1 a 100 caracteres) é recusada com 400 "
                    + "INVALID_REQUEST, sem nenhum efeito (CEN-21).")
    void deveRecusarSemCriarPagamentoQuandoChaveDeIdempotenciaVazia(RequisicaoInvalida invalida, EvidenceRecorder evidence) {
        assertRecusadaSemEfeito(invalida, evidence);
    }

    /**
     * O cenário inteiro, igual para todas as linhas: dado um consentimento autorizado, quando a empresa envia a
     * requisição inválida, então 400 INVALID_REQUEST apontando o(s) campo(s) e nenhum efeito.
     */
    private void assertRecusadaSemEfeito(RequisicaoInvalida invalida, EvidenceRecorder evidence) {
        // dado: consentimento autorizado e uma solicitação válida de valor único, que a linha torna inválida
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste valida = PedidosDePagamento.validoComValorUnico(consentimento.consentId());
        String chave = invalida.chave().apply(valida);
        String corpo = invalida.corpo().apply(valida);
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento)
                .input("massa: solicitação válida de partida (chave, consentimento, conta e valor únicos)", valida)
                .input("requisição enviada (" + invalida.descricao() + ")",
                        ComoEvidencia.requisicao("POST", ApiDePagamentos.CAMINHO, chave, corpo));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Instant inicio = Instant.now();

        // quando
        Response[] resposta = new Response[1];
        evidence.step("Quando a empresa inicia um pagamento com " + invalida.descricao(), () -> resposta[0] = api.criar(chave, corpo))
                .state("resposta da API", ComoEvidencia.resposta(resposta[0]))
                .state("payments-db: pagamentos da solicitação (mesma chave, consentimento, conta ou valor)",
                        banco.registrosDaSolicitacao(valida))
                .state("arranjo (simulado): pedidos de liquidação da solicitação (mesma conta ou valor)",
                        ComoEvidencia.corpos(arranjo.pedidosDaContaOuDoValor(valida.contaCredor(), valida.valor())));

        // então: 400 com o corpo de erro inteiro; details verificado à parte (referências + formato pelo contrato)
        assertThat(resposta[0].statusCode()).isEqualTo(400);
        assertThatJson(resposta[0].asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .whenIgnoringPaths("details")
                .isEqualTo("""
                        {
                          "timestamp": "${json-unit.matches:instanteDoTeste}",
                          "code": "INVALID_REQUEST",
                          "message": "Requisição inválida",
                          "error": "Bad Request",
                          "details": []
                        }
                        """);
        assertThat(Contratos.paymentsApi().violacoes(Contratos.ERRO_PAYMENTS, resposta[0].asString()))
                .as("violações do schema Error do payments-api (cada detalhe com reference e message preenchidos)").isEmpty();
        assertThat(referencias(resposta[0].asString())).as("campos apontados em details").isEqualTo(invalida.camposApontados());
        evidence.verified("A API recusou com 400 e o corpo de erro do contrato: code INVALID_REQUEST, timestamp na janela do "
                + "teste e details apontando " + (invalida.camposApontados().isEmpty() ? "nenhum campo" : invalida.camposApontados()));

        // então: nenhum efeito (T-08)
        assertThat(banco.registrosDaSolicitacao(valida)).as("pagamentos gravados para a solicitação").isEmpty();
        evidence.verified("Nenhum pagamento foi gravado no payments-db para a solicitação");
        assertThat(arranjo.pedidosDaContaOuDoValor(valida.contaCredor(), valida.valor())).as("pedidos ao arranjo").isEmpty();
        evidence.verified("O arranjo não recebeu pedido de liquidação para a solicitação");
        evidence.step("Então nenhuma mudança de status da solicitação é publicada em " + TOPICO,
                        () -> eventos.assertNone(TOPICO, EventosDePagamento.daSolicitacao(valida), JANELA_SEM_EVENTO))
                .verified("Nenhum evento com o consentimento ou o valor da solicitação foi publicado em "
                        + JANELA_SEM_EVENTO.toSeconds() + " s");
        evidence.finalState("payments-db: pagamentos da solicitação", banco.registrosDaSolicitacao(valida));
    }

    private static Set<String> referencias(String corpoDaResposta) {
        Set<String> campos = new LinkedHashSet<>();
        JSON.readTree(corpoDaResposta).path("details").forEach(d -> campos.add(d.path("reference").asString()));
        return campos;
    }

    private static RequisicaoInvalida noCorpo(String descricao, Consumer<ObjectNode> alteracao, String... campos) {
        return new RequisicaoInvalida(descricao, PedidoDePagamentoTeste::chaveIdempotencia, p -> {
            ObjectNode corpo = (ObjectNode) JSON.readTree(p.comoJson());
            alteracao.accept(corpo);
            return JSON.writeValueAsString(corpo);
        }, Set.of(campos));
    }

    private static ObjectNode credor(ObjectNode corpo) {
        return (ObjectNode) corpo.get("creditor");
    }
}
