package com.example.payments.initiation.testsupport.dependencias;

import com.example.payments.initiation.testsupport.contratos.Contratos;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

/**
 * Arranjo de liquidação simulado: {@code POST /settlements} (settlement-api.yaml). Por padrão aceita (202) qualquer
 * pedido; um teste muda a resposta só para os pedidos com a conta do credor dele (única por teste, T-13). O corpo do 202
 * é validado contra o contrato do produtor (T-10).
 */
public final class ArranjoSimulado {

    private static final String LIQUIDACOES = "/settlements";
    private static final int PRIORIDADE_PADRAO = 10;
    private static final int PRIORIDADE_DO_TESTE = 1;

    private final WireMockServer servidor;

    ArranjoSimulado(WireMockServer servidor) {
        this.servidor = servidor;
        servidor.stubFor(post(urlEqualTo(LIQUIDACOES)).atPriority(PRIORIDADE_PADRAO).willReturn(aceito()));
    }

    public String baseUrl() {
        return servidor.baseUrl();
    }

    /** Aceita (202) os pedidos da conta só depois de {@code atraso} (arranjo lento, RS-09). */
    public Map<String, Object> aceitaComAtraso(String contaCredor, Duration atraso) {
        servidor.stubFor(post(urlEqualTo(LIQUIDACOES)).atPriority(PRIORIDADE_DO_TESTE)
                .withRequestBody(matchingJsonPath("$.creditorAccount", equalTo(contaCredor)))
                .willReturn(aceito().withFixedDelay((int) atraso.toMillis())));
        return descricao(contaCredor, "202 Accepted depois de " + atraso.toMillis() + " ms");
    }

    /** Responde {@code status} sem corpo aos pedidos da conta (ex.: 503 indisponível; 400 pedido inválido, sem schema no contrato). */
    public Map<String, Object> respondeComStatus(String contaCredor, int status) {
        servidor.stubFor(post(urlEqualTo(LIQUIDACOES)).atPriority(PRIORIDADE_DO_TESTE)
                .withRequestBody(matchingJsonPath("$.creditorAccount", equalTo(contaCredor)))
                .willReturn(aResponse().withStatus(status)));
        return descricao(contaCredor, status + " sem corpo");
    }

    /** Encerra a conexão sem resposta (reset) nos pedidos da conta: o equivalente, por requisição, à conexão recusada. */
    public Map<String, Object> encerraConexao(String contaCredor) {
        servidor.stubFor(post(urlEqualTo(LIQUIDACOES)).atPriority(PRIORIDADE_DO_TESTE)
                .withRequestBody(matchingJsonPath("$.creditorAccount", equalTo(contaCredor)))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        return descricao(contaCredor, "conexão encerrada pelo servidor (reset), sem resposta HTTP");
    }

    /** Corpos dos pedidos de liquidação recebidos para a conta do credor, na ordem de chegada. */
    public List<String> pedidosDaConta(String contaCredor) {
        return pedidosDaContaOuDoValor(contaCredor, null);
    }

    /** Corpos dos pedidos recebidos com a conta OU o valor informados (para corpos de requisição em que falta um dos dois). */
    public List<String> pedidosDaContaOuDoValor(String contaCredor, String valor) {
        Map<String, LoggedRequest> porId = new TreeMap<>();
        for (String[] filtro : List.of(new String[]{"$.creditorAccount", contaCredor}, new String[]{"$.amount", valor})) {
            if (filtro[1] != null) {
                servidor.findAll(postRequestedFor(urlEqualTo(LIQUIDACOES))
                                .withRequestBody(matchingJsonPath(filtro[0], equalTo(filtro[1]))))
                        .forEach(r -> porId.put(r.getId().toString(), r));
            }
        }
        return porId.values().stream().sorted(Comparator.comparing(LoggedRequest::getLoggedDate))
                .map(LoggedRequest::getBodyAsString).toList();
    }

    /** 202 do contrato: settlementId novo por stub, paymentId devolvido do pedido (template), status ACCEPTED. */
    private static ResponseDefinitionBuilder aceito() {
        String corpo = """
                {"settlementId":"%s","paymentId":"{{jsonPath request.body '$.paymentId'}}","status":"ACCEPTED"}"""
                .formatted(UUID.randomUUID());
        Contratos.settlementApi().exigeValido(Contratos.LIQUIDACAO_ACEITA, corpo, "stub de POST /settlements (202)");
        return aResponse().withStatus(202).withHeader("Content-Type", "application/json").withBody(corpo)
                .withTransformers("response-template");
    }

    private static Map<String, Object> descricao(String contaCredor, String resposta) {
        Map<String, Object> stub = new LinkedHashMap<>();
        stub.put("requisição esperada", "POST " + LIQUIDACOES + " com creditorAccount = " + contaCredor);
        stub.put("resposta", resposta);
        return stub;
    }
}
