package com.example.payments.initiation.testsupport.dependencias;

import com.example.payments.initiation.testsupport.contratos.Contratos;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/**
 * consent-service simulado: stubs de {@code GET /consents/{id}} por consentId (único por teste). Os corpos que o
 * produtor devolveria são validados contra o contrato dele, consents-api.yaml (T-10, ADR-0008). Cada método devolve a
 * descrição do stub, para a evidência mostrar o que a dependência respondeu.
 */
public final class ConsentServiceSimulado {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final WireMockServer servidor;

    ConsentServiceSimulado(WireMockServer servidor) {
        this.servidor = servidor;
    }

    public String baseUrl() {
        return servidor.baseUrl();
    }

    /** 200 com o consentimento (schema Consent do consents-api). */
    public Map<String, Object> responde(ConsentimentoTeste consentimento) {
        return respondeComAtraso(consentimento, Duration.ZERO);
    }

    /** 200 com o consentimento, depois de {@code atraso} (dependência lenta, RS-09: abre a janela de concorrência). */
    public Map<String, Object> respondeComAtraso(ConsentimentoTeste consentimento, Duration atraso) {
        String corpo = consentimento.comoJson();
        Contratos.consentsApi().exigeValido(Contratos.CONSENT, corpo, "stub de GET /consents/{id} (200)");
        servidor.stubFor(get(urlPathEqualTo(caminho(consentimento.consentId())))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody(corpo).withFixedDelay((int) atraso.toMillis())));
        return descricao(consentimento.consentId(), 200, corpo, atraso.isZero() ? null : atraso.toMillis() + " ms de atraso");
    }

    /** 404 com o corpo de erro do contrato (CONSENT_NOT_FOUND): o consentimento não existe. */
    public Map<String, Object> respondeNaoEncontrado(String consentId) {
        String corpo = """
                {"timestamp":"%s","code":"CONSENT_NOT_FOUND","message":"Consentimento %s não encontrado","error":"Not Found","details":[]}"""
                .formatted(Instant.now(), consentId);
        Contratos.consentsApi().exigeValido(Contratos.ERRO_CONSENTS, corpo, "stub de GET /consents/{id} (404)");
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId)))
                .willReturn(aResponse().withStatus(404).withHeader("Content-Type", "application/json").withBody(corpo)));
        return descricao(consentId, 404, corpo, null);
    }

    /** 503 sem corpo: falha de infraestrutura, fora do contrato do produtor (que só documenta 200 e 404). */
    public Map<String, Object> respondeErroDoServidor(String consentId) {
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId))).willReturn(aResponse().withStatus(503)));
        return descricao(consentId, 503, null, "falha de infraestrutura, sem corpo");
    }

    /**
     * A conexão é encerrada sem resposta (reset). É o equivalente, por requisição, à conexão recusada: a URL do
     * consent-service é a mesma para o contexto inteiro, então não dá para fechar a porta só para um teste.
     */
    public Map<String, Object> encerraConexao(String consentId) {
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId))).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        return descricao(consentId, null, null, "conexão encerrada pelo servidor (reset), sem resposta HTTP");
    }

    /**
     * 200 com um corpo que o contrato NÃO aceita (dependência com dado inválido). Falha se o corpo for válido, para o teste
     * não simular por engano um caso que não é o pedido.
     */
    public Map<String, Object> respondeForaDoContrato(String consentId, String corpo) {
        var violacoes = Contratos.consentsApi().violacoes(Contratos.CONSENT, corpo);
        if (violacoes.isEmpty()) {
            throw new IllegalArgumentException("O corpo é válido contra o schema Consent: não simula um corpo inválido");
        }
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId)))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(corpo)));
        return descricao(consentId, 200, corpo, "fora do contrato: " + violacoes);
    }

    private static String caminho(String consentId) {
        return "/consents/" + consentId;
    }

    private static Map<String, Object> descricao(String consentId, Integer status, String corpo, String observacao) {
        Map<String, Object> stub = new LinkedHashMap<>();
        stub.put("requisição esperada", "GET " + caminho(consentId));
        stub.put("status HTTP", status == null ? "(sem resposta)" : status);
        stub.put("corpo", corpo == null ? "(sem corpo)" : JSON.readTree(corpo));
        if (observacao != null) {
            stub.put("observação", observacao);
        }
        return stub;
    }
}
