package com.example.payments.initiation.api;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.testsupport.contratos.Contratos;
import com.example.payments.initiation.testsupport.dependencias.DependenciasHttpSimuladas;
import com.example.payments.initiation.testsupport.dependencias.ServicosSimulados;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.example.payments.initiation.testsupport.factories.Consentimentos;
import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import com.example.payments.initiation.testsupport.factories.PedidosDePagamento;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.web.server.LocalServerPort;
import qa.framework.kit.infra.FunctionalTest;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.UsesInfra;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-101 · CEN-31 (contrato do produtor, ADR-0008): as respostas reais de {@code POST /payments} (201, 400 e 422) são
 * válidas contra contracts/openapi/payments-api.yaml (schema estrito, asserção de format ligada) e iguais ao esperado.
 * Gerado pela skill qa-automacao a partir de qa/historias/PAG-101/plano.md e casos.md (caso 21).
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano está {@code em-aprovacao}, com aprovação provisória dada na validação da
 * orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para automatizar
 * assim, com a aprovação provisória.
 *
 * <p><b>Lacuna:</b> o contrato não tem exemplos de resposta; a comparação inteira usa o esperado montado no teste (caso
 * 21). As respostas de falha de dependência e do reenvio entram quando a P-8 e a P-11 forem respondidas.
 */
@FunctionalTest(classes = PaymentInitiationApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
@DependenciasHttpSimuladas
class CreatePaymentContractTest {

    @LocalServerPort
    int porta;

    /** Uma linha do caso 21: a solicitação, o status documentado, o schema da resposta e o corpo esperado. */
    record Resposta(String descricao, Function<PedidoDePagamentoTeste, String> corpo, int status, String schema,
                    Function<PedidoDePagamentoTeste, String> esperado) {
        @Override
        public String toString() {
            return descricao;
        }
    }

    static Stream<Resposta> respostasDocumentadas() {
        return Stream.of(
                new Resposta("um pagamento válido de R$ 500,00 → 201", PedidoDePagamentoTeste::comoJson, 201, Contratos.PAYMENT,
                        p -> """
                                {
                                  "paymentId": "${json-unit.regex}%s",
                                  "consentId": "%s",
                                  "status": "PENDING_SETTLEMENT",
                                  "amount": "500.00",
                                  "currency": "BRL",
                                  "creditor": { "name": "Loja Exemplo", "account": "%s" },
                                  "endToEndId": "${json-unit.regex}^E\\\\d{8}\\\\d{12}[0-9A-Z]{11}$",
                                  "statusReason": null,
                                  "settledAt": null,
                                  "createdAt": "${json-unit.matches:instanteDoTeste}",
                                  "updatedAt": "${json-unit.matches:instanteDoTeste}"
                                }
                                """.formatted(Esperados.UUID, p.consentId(), p.contaCredor())),
                new Resposta("um pagamento sem o valor → 400",
                        p -> p.comoJson().replace("\"amount\":\"500.00\",", ""), 400, Contratos.ERRO_PAYMENTS,
                        p -> """
                                {
                                  "timestamp": "${json-unit.matches:instanteDoTeste}",
                                  "code": "INVALID_REQUEST",
                                  "message": "Requisição inválida",
                                  "error": "Bad Request",
                                  "details": [ { "reference": "amount", "message": "${json-unit.any-string}" } ]
                                }
                                """),
                new Resposta("um pagamento de R$ 1.500,00 → 422",
                        p -> p.comoJson().replace("\"amount\":\"500.00\"", "\"amount\":\"1500.00\""), 422, Contratos.ERRO_PAYMENTS,
                        p -> Esperados.erro("AMOUNT_ABOVE_CONSENT_LIMIT", "Pagamento recusado: AMOUNT_ABOVE_CONSENT_LIMIT",
                                "Unprocessable Content", "amount", "Valor acima do limite do consentimento")));
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("respostasDocumentadas")
    @Tag("PAG-101")
    @DisplayName("CA-1, CA-2, CA-3: respostas de criação e recusa de pagamento respeitam o contrato payments-api")
    void deveResponderConformeContratoQuandoCriaOuRecusaPagamento(Resposta linha) {
        // dado
        ConsentimentoTeste consentimento = Consentimentos.autorizado();
        PedidoDePagamentoTeste pedido = PedidosDePagamento.valido(consentimento.consentId());
        String corpo = linha.corpo().apply(pedido);
        ServicosSimulados.consentService().responde(consentimento);
        Instant inicio = Instant.now();

        // quando
        Response resposta = new ApiDePagamentos(porta).criar(pedido.chaveIdempotencia(), corpo);

        // então
        assertThat(resposta.statusCode()).isEqualTo(linha.status());
        List<String> violacoes = Contratos.paymentsApi().violacoes(linha.schema(), resposta.asString());
        assertThat(violacoes).as("violações de payments-api.yaml#%s", linha.schema()).isEmpty();
        assertThatJson(resposta.asString())
                .withMatcher("instanteDoTeste", Esperados.instanteEntre(inicio))
                .isEqualTo(linha.esperado().apply(pedido));
    }
}
