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
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.example.payments.initiation.api.EventosDePagamento.JANELA_SEM_EVENTO;
import static com.example.payments.initiation.api.EventosDePagamento.TOPICO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * PAG-101 – Reenvio com a mesma chave de idempotência (REGRA-5): CEN-22 (reenvio sequencial), CEN-23 (reenvios
 * simultâneos) e CEN-29 (reenvio enquanto o arranjo demora). Gerado pela skill qa-automacao a partir de
 * qa/historias/PAG-101/plano.md e casos.md (casos 12 e 14).
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p>Só a parte definida foi automatizada (N-07):
 * <ul>
 *   <li>o status HTTP e o corpo da resposta do reenvio aguardam a P-8 (e a P-9 nas requisições concorrentes): o teste só
 *       verifica que as respostas de sucesso trazem o mesmo paymentId;</li>
 *   <li>se a criação publica evento aguarda a P-12: o teste verifica "no máximo um evento", não "exatamente um";</li>
 *   <li>CEN-29: o mecanismo (um pedido só ou arranjo idempotente) aguarda a P-10 e a P-23: o teste verifica no máximo
 *       um pagamento e no máximo uma liquidação efetiva (todos os pedidos ao arranjo com o mesmo paymentId, o do
 *       pagamento gravado). O reenvio depois do timeout do arranjo aguarda a P-10/P-23 (timeout indefinido);</li>
 *   <li>fora daqui: reenvio depois de uma recusa (P-8), mesma chave com corpo diferente e chaves diferentes (P-7).</li>
 * </ul>
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class PaymentIdempotencyFunctionalTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int ENVIOS_SIMULTANEOS = 5;
    /** Atraso do consent-service que mantém as 5 requisições dentro da janela entre a busca da chave e o commit. */
    private static final Duration CONSENT_SERVICE_LENTO = Duration.ofMillis(1500);
    /** Atraso do arranjo que mantém a primeira requisição aberta enquanto o reenvio chega. */
    private static final Duration ARRANJO_LENTO = Duration.ofSeconds(2);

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
    ExecutorService paralelo;

    @BeforeEach
    void prepara() {
        api = new ApiDePagamentos(porta);
        banco = new PagamentosNoBanco(jdbc);
        consentService = ServicosSimulados.consentService();
        arranjo = ServicosSimulados.arranjo();
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
        paralelo = Executors.newFixedThreadPool(ENVIOS_SIMULTANEOS);
    }

    @AfterEach
    void encerra() {
        paralelo.shutdownNow();
        eventos.close();
    }

    @Test
    @DisplayName("Reenvio com a mesma chave devolve o mesmo pagamento sem duplicar")
    @QaEvidence(historia = "PAG-101", regras = "REGRA-5", riscos = "RISCO-2", tecnica = "negativo-robustez", camada = "funcional",
            objetivo = "Provar que o reenvio sequencial da mesma solicitação, com a mesma chave, depois do sucesso, devolve o "
                    + "mesmo pagamento e não duplica: um registro, um pedido ao arranjo e no máximo um evento (REGRA-5). O "
                    + "status HTTP e o restante do corpo da resposta do reenvio aguardam a P-8.")
    void deveDevolverMesmoPagamentoSemDuplicarQuandoReenvioComMesmaChave(EvidenceRecorder evidence) {
        // dado: um pagamento já criado com a chave
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado, com valor máximo de R$ 1.000,00, no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        Response[] primeira = new Response[1];
        evidence.step("E um pagamento de " + pedido.valor() + " BRL já criado com a chave", () -> primeira[0] = api.criar(pedido))
                .state("resposta da API (primeiro envio)", ComoEvidencia.resposta(primeira[0]))
                .state("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()));
        assertThat(primeira[0].statusCode()).as("pré-condição: o primeiro envio cria o pagamento").isEqualTo(201);
        String paymentId = JSON.readTree(primeira[0].asString()).path("paymentId").asString();
        evidence.verified("O primeiro envio criou o pagamento " + paymentId + " (201)");

        // quando
        Response[] reenvio = new Response[1];
        evidence.step("Quando a empresa reenvia a mesma solicitação com a mesma chave", () -> reenvio[0] = api.criar(pedido))
                .state("resposta da API (reenvio)", ComoEvidencia.resposta(reenvio[0]))
                .state("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

        // então: a resposta traz o mesmo pagamento (status HTTP e o restante do corpo: P-8)
        assertThat(JSON.readTree(reenvio[0].asString()).path("paymentId").asString()).as("paymentId do reenvio").isEqualTo(paymentId);
        evidence.verified("A resposta do reenvio traz o mesmo paymentId (" + paymentId + "). O status HTTP ("
                + reenvio[0].statusCode() + ") e o restante do corpo NÃO foram verificados: aguardam a P-8");
        assertThat(banco.registrosComChave(pedido.chaveIdempotencia())).extracting(r -> r.get("id")).containsExactly(paymentId);
        evidence.verified("No payments-db há um único pagamento com a chave, o mesmo do primeiro envio");
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").hasSize(1);
        evidence.verified("O arranjo recebeu um único pedido de liquidação para a solicitação");
        evidence.step("Então nenhuma segunda mudança de status da solicitação é publicada em " + TOPICO,
                        () -> eventos.assertNone(TOPICO, EventosDePagamento.segundoEvento(eventos,
                                EventosDePagamento.doConsentimento(pedido.consentId())), JANELA_SEM_EVENTO))
                .state("tópico " + TOPICO + ": eventos do consentimento",
                        ComoEvidencia.eventos(EventosDePagamento.recebidos(eventos, EventosDePagamento.doConsentimento(pedido.consentId()))))
                .verified("No máximo um evento do consentimento foi publicado (" + JANELA_SEM_EVENTO.toSeconds()
                        + " s de janela depois do reenvio). Se a criação publica (exatamente um) aguarda a P-12");
        evidence.finalState("payments-db: payment", banco.registro(paymentId));
    }

    @Test
    @Tag("defeito-PAG-101-D4") // busca da chave + INSERT sem trava nem UNIQUE (PaymentService.java:41-51; V1__create_payment.sql:11)
    @Tag("expoe-bug-plantado")
    @DisplayName("Reenvios simultâneos com a mesma chave geram um único pagamento e uma única liquidação")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-5", "REGRA-4"}, riscos = {"RISCO-2", "RISCO-4", "RISCO-9"},
            tecnica = "risco", camada = "funcional",
            objetivo = "Provar que cinco envios simultâneos da mesma solicitação, com a mesma chave e com o consent-service "
                    + "lento, geram um único pagamento, um único pedido ao arranjo e no máximo um evento, e que as respostas "
                    + "de sucesso trazem o mesmo paymentId (REGRA-5, RISCO-2). A resposta das requisições concorrentes "
                    + "aguarda a P-8 e a P-9.")
    void deveGerarUmUnicoPagamentoEUmUnicoPedidoAoArranjoQuandoReenviosSimultaneosComMesmaChave(EvidenceRecorder evidence) {
        // dado: o consent-service lento abre a janela entre a busca da chave e o commit
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado no consent-service, que responde em "
                        + CONSENT_SERVICE_LENTO.toMillis() + " ms")
                .state("consent-service (simulado): resposta de GET /consents/{id}",
                        consentService.respondeComAtraso(consentimento, CONSENT_SERVICE_LENTO));

        // quando
        List<Response> respostas = new ArrayList<>();
        evidence.step("Quando a empresa envia a mesma solicitação " + ENVIOS_SIMULTANEOS + " vezes ao mesmo tempo, com a mesma chave",
                        () -> respostas.addAll(enviarAoMesmoTempo(pedido, ENVIOS_SIMULTANEOS)))
                .state("respostas da API", respostas.stream().map(ComoEvidencia::resposta).toList())
                .state("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

        // então: um único pagamento e um único pedido de liquidação
        List<Map<String, Object>> gravados = banco.registrosComChave(pedido.chaveIdempotencia());
        assertThat(gravados).as("pagamentos gravados com a chave").hasSize(1);
        String paymentId = (String) gravados.getFirst().get("id");
        evidence.verified("No payments-db há um único pagamento com a chave: " + paymentId);
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").hasSize(1);
        evidence.verified("O arranjo recebeu um único pedido de liquidação para a solicitação");
        assertThat(idsDasRespostasDeSucesso(respostas)).as("paymentId das respostas de sucesso").containsOnly(paymentId);
        evidence.verified("Todas as respostas de sucesso trazem o paymentId do pagamento gravado. O status HTTP de cada "
                + "resposta NÃO foi verificado: aguarda a P-8 e a P-9");
        evidence.step("Então no máximo uma mudança de status da solicitação é publicada em " + TOPICO,
                        () -> eventos.assertNone(TOPICO, EventosDePagamento.segundoEvento(eventos,
                                EventosDePagamento.doConsentimento(pedido.consentId())), JANELA_SEM_EVENTO))
                .state("tópico " + TOPICO + ": eventos do consentimento",
                        ComoEvidencia.eventos(EventosDePagamento.recebidos(eventos, EventosDePagamento.doConsentimento(pedido.consentId()))))
                .verified("No máximo um evento do consentimento foi publicado em " + JANELA_SEM_EVENTO.toSeconds() + " s");
        evidence.finalState("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    @Test
    @Tag("defeito-PAG-101-D4") // o reenvio não vê o pagamento ainda não commitado e cria outro (PaymentService.java:41-54)
    @Tag("expoe-bug-plantado")
    @DisplayName("Reenvio enquanto o arranjo demora a responder gera no máximo um pagamento e uma liquidação")
    @QaEvidence(historia = "PAG-101", regras = {"REGRA-5", "REGRA-4"}, riscos = {"RISCO-2", "RISCO-4", "RISCO-9"},
            tecnica = "risco", camada = "funcional",
            objetivo = "Provar que, se a empresa reenvia a solicitação com a mesma chave enquanto a primeira ainda espera o "
                    + "arranjo, existe no máximo um pagamento e no máximo uma liquidação efetiva para a chave (REGRA-5, "
                    + "RISCO-4). O mecanismo (um pedido só ou arranjo idempotente) e as respostas aguardam a P-10 e a P-23.")
    void deveGerarNoMaximoUmPagamentoEUmaLiquidacaoQuandoReenvioEnquantoArranjoDemora(EvidenceRecorder evidence) throws Exception {
        // dado: o arranjo demora a responder aos pedidos desta solicitação
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        evidence.input("massa: consentimento autorizado (máximo R$ 1.000,00)", consentimento).input("requisição", requisicao(pedido));
        evidence.step("Dado um consentimento autorizado no consent-service")
                .state("consent-service (simulado): resposta de GET /consents/{id}", consentService.responde(consentimento));
        evidence.step("E um arranjo que demora " + ARRANJO_LENTO.toSeconds() + " s para aceitar os pedidos da solicitação")
                .state("arranjo (simulado): resposta de POST /settlements", arranjo.aceitaComAtraso(pedido.contaCredor(), ARRANJO_LENTO));
        Future<Response> primeiro = paralelo.submit(() -> api.criar(pedido));
        evidence.step("E a primeira requisição já está esperando o arranjo",
                        () -> await().atMost(Duration.ofSeconds(10)).until(() -> !arranjo.pedidosDaConta(pedido.contaCredor()).isEmpty()))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())))
                .state("payments-db: pagamentos com a chave (a primeira ainda não terminou)",
                        banco.registrosComChave(pedido.chaveIdempotencia()));

        // quando
        Response[] reenvio = new Response[1];
        evidence.step("Quando a empresa reenvia a mesma solicitação com a mesma chave", () -> reenvio[0] = api.criar(pedido))
                .state("resposta da API (reenvio)", ComoEvidencia.resposta(reenvio[0]))
                .state("resposta da API (primeiro envio)", ComoEvidencia.resposta(primeiro.get(30, TimeUnit.SECONDS)))
                .state("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()))
                .state("arranjo (simulado): pedidos de liquidação com a conta do credor",
                        ComoEvidencia.corpos(arranjo.pedidosDaConta(pedido.contaCredor())));

        // então: no máximo um pagamento; todos os pedidos ao arranjo são desse pagamento (no máximo uma liquidação efetiva)
        List<Map<String, Object>> gravados = banco.registrosComChave(pedido.chaveIdempotencia());
        assertThat(gravados).as("pagamentos gravados com a chave").hasSizeLessThanOrEqualTo(1);
        evidence.verified("No payments-db há no máximo um pagamento com a chave");
        Set<Object> idsGravados = gravados.stream().map(r -> r.get("id")).collect(Collectors.toSet());
        assertThat(paymentIdsPedidosAoArranjo(pedido)).as("paymentId dos pedidos de liquidação da solicitação")
                .hasSizeLessThanOrEqualTo(1)
                .allMatch(idsGravados::contains);
        evidence.verified("Todos os pedidos ao arranjo da solicitação são do mesmo pagamento, o que está gravado: no máximo "
                + "uma liquidação efetiva (o mecanismo aguarda a P-10 e a P-23)");
        evidence.finalState("payments-db: pagamentos com a chave", banco.registrosComChave(pedido.chaveIdempotencia()));
    }

    /** Dispara {@code vezes} requisições iguais ao mesmo tempo (largada única) e devolve as respostas. */
    private List<Response> enviarAoMesmoTempo(PedidoDePagamentoTeste pedido, int vezes) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Response>> futuros = IntStream.range(0, vezes)
                .mapToObj(i -> paralelo.submit((Callable<Response>) () -> {
                    largada.await();
                    return api.criar(pedido);
                }))
                .toList();
        largada.countDown();
        List<Response> respostas = new ArrayList<>();
        for (Future<Response> futuro : futuros) {
            respostas.add(aguardar(futuro));
        }
        return respostas;
    }

    private static Response aguardar(Future<Response> futuro) throws InterruptedException, ExecutionException, TimeoutException {
        return futuro.get(30, TimeUnit.SECONDS);
    }

    private static List<String> idsDasRespostasDeSucesso(List<Response> respostas) {
        return respostas.stream().filter(r -> r.statusCode() / 100 == 2)
                .map(r -> JSON.readTree(r.asString()).path("paymentId").asString()).toList();
    }

    private Set<String> paymentIdsPedidosAoArranjo(PedidoDePagamentoTeste pedido) {
        return arranjo.pedidosDaConta(pedido.contaCredor()).stream()
                .map(corpo -> JSON.readTree(corpo).path("paymentId").asString())
                .collect(Collectors.toSet());
    }

    private static Map<String, Object> requisicao(PedidoDePagamentoTeste pedido) {
        Map<String, Object> requisicao = new LinkedHashMap<>(
                ComoEvidencia.requisicao("POST", ApiDePagamentos.CAMINHO, pedido.chaveIdempotencia(), pedido.comoJson()));
        requisicao.put("observação", "a mesma requisição, com a mesma chave, é enviada mais de uma vez");
        return requisicao;
    }
}
