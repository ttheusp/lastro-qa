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
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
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
    @Tag("PAG-101")
    @DisplayName("REGRA-5: reenvio com a mesma chave devolve o mesmo pagamento sem duplicar")
    void deveDevolverMesmoPagamentoSemDuplicarQuandoReenvioComMesmaChave() {
        // dado: um pagamento já criado com a chave
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        consentService.responde(consentimento);
        Response primeira = api.criar(pedido);
        assertThat(primeira.statusCode()).as("pré-condição: o primeiro envio cria o pagamento").isEqualTo(201);
        String paymentId = JSON.readTree(primeira.asString()).path("paymentId").asString();

        // quando
        Response reenvio = api.criar(pedido);

        // então: a resposta traz o mesmo pagamento (status HTTP e o restante do corpo: P-8)
        assertThat(JSON.readTree(reenvio.asString()).path("paymentId").asString()).as("paymentId do reenvio").isEqualTo(paymentId);
        assertThat(banco.registrosComChave(pedido.chaveIdempotencia())).extracting(r -> r.get("id")).containsExactly(paymentId);
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").hasSize(1);
        // no máximo um evento do consentimento: se a criação publica (exatamente um) aguarda a P-12
        eventos.assertNone(TOPICO, EventosDePagamento.segundoEvento(eventos,
                EventosDePagamento.doConsentimento(pedido.consentId())), JANELA_SEM_EVENTO);
    }

    @Test
    @Tag("defeito-PAG-101-D4") // busca da chave + INSERT sem trava nem UNIQUE (PaymentService.java:41-51; V1__create_payment.sql:11)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("REGRA-5, REGRA-4: reenvios simultâneos com a mesma chave geram um único pagamento e uma única liquidação")
    void deveGerarUmUnicoPagamentoEUmUnicoPedidoAoArranjoQuandoReenviosSimultaneosComMesmaChave() throws Exception {
        // dado: o consent-service lento abre a janela entre a busca da chave e o commit
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        consentService.respondeComAtraso(consentimento, CONSENT_SERVICE_LENTO);

        // quando
        List<Response> respostas = enviarAoMesmoTempo(pedido, ENVIOS_SIMULTANEOS);

        // então: um único pagamento e um único pedido de liquidação
        List<Map<String, Object>> gravados = banco.registrosComChave(pedido.chaveIdempotencia());
        assertThat(gravados).as("pagamentos gravados com a chave").hasSize(1);
        String paymentId = (String) gravados.getFirst().get("id");
        assertThat(arranjo.pedidosDaConta(pedido.contaCredor())).as("pedidos de liquidação com a conta do credor").hasSize(1);
        assertThat(idsDasRespostasDeSucesso(respostas)).as("paymentId das respostas de sucesso").containsOnly(paymentId);
        eventos.assertNone(TOPICO, EventosDePagamento.segundoEvento(eventos,
                EventosDePagamento.doConsentimento(pedido.consentId())), JANELA_SEM_EVENTO);
    }

    @Test
    @Tag("defeito-PAG-101-D4") // o reenvio não vê o pagamento ainda não commitado e cria outro (PaymentService.java:41-54)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("REGRA-5, REGRA-4: reenvio enquanto o arranjo demora a responder gera no máximo um pagamento e uma liquidação")
    void deveGerarNoMaximoUmPagamentoEUmaLiquidacaoQuandoReenvioEnquantoArranjoDemora() throws Exception {
        // dado: o arranjo demora a responder aos pedidos desta solicitação
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        consentService.responde(consentimento);
        arranjo.aceitaComAtraso(pedido.contaCredor(), ARRANJO_LENTO);
        Future<Response> primeiro = paralelo.submit(() -> api.criar(pedido));
        await().atMost(Duration.ofSeconds(10)).until(() -> !arranjo.pedidosDaConta(pedido.contaCredor()).isEmpty());

        // quando: as respostas aguardam a P-10 e a P-23 e não são verificadas
        api.criar(pedido);
        aguardar(primeiro);

        // então: no máximo um pagamento; todos os pedidos ao arranjo são desse pagamento (no máximo uma liquidação efetiva)
        List<Map<String, Object>> gravados = banco.registrosComChave(pedido.chaveIdempotencia());
        assertThat(gravados).as("pagamentos gravados com a chave").hasSizeLessThanOrEqualTo(1);
        Set<Object> idsGravados = gravados.stream().map(r -> r.get("id")).collect(Collectors.toSet());
        assertThat(paymentIdsPedidosAoArranjo(pedido)).as("paymentId dos pedidos de liquidação da solicitação")
                .hasSizeLessThanOrEqualTo(1)
                .allMatch(idsGravados::contains);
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
}
