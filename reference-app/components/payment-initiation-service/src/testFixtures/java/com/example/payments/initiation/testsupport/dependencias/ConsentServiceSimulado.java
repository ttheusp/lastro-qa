package com.example.payments.initiation.testsupport.dependencias;

import com.example.payments.initiation.testsupport.contratos.Contratos;
import com.example.payments.initiation.testsupport.factories.ConsentimentoTeste;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;

import java.time.Duration;
import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/**
 * consent-service simulado: stubs de {@code GET /consents/{id}} por consentId (único por teste). Os corpos que o
 * produtor devolveria são validados contra o contrato dele, consents-api.yaml (T-10, ADR-0008).
 */
public final class ConsentServiceSimulado {

    private final WireMockServer servidor;

    ConsentServiceSimulado(WireMockServer servidor) {
        this.servidor = servidor;
    }

    public String baseUrl() {
        return servidor.baseUrl();
    }

    /** 200 com o consentimento (schema Consent do consents-api). */
    public void responde(ConsentimentoTeste consentimento) {
        respondeComAtraso(consentimento, Duration.ZERO);
    }

    /** 200 com o consentimento, depois de {@code atraso} (dependência lenta, RS-09: abre a janela de concorrência). */
    public void respondeComAtraso(ConsentimentoTeste consentimento, Duration atraso) {
        String corpo = consentimento.comoJson();
        Contratos.consentsApi().exigeValido(Contratos.CONSENT, corpo, "stub de GET /consents/{id} (200)");
        servidor.stubFor(get(urlPathEqualTo(caminho(consentimento.consentId())))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody(corpo).withFixedDelay((int) atraso.toMillis())));
    }

    /** 404 com o corpo de erro do contrato (CONSENT_NOT_FOUND): o consentimento não existe. */
    public void respondeNaoEncontrado(String consentId) {
        String corpo = """
                {"timestamp":"%s","code":"CONSENT_NOT_FOUND","message":"Consentimento %s não encontrado","error":"Not Found","details":[]}"""
                .formatted(Instant.now(), consentId);
        Contratos.consentsApi().exigeValido(Contratos.ERRO_CONSENTS, corpo, "stub de GET /consents/{id} (404)");
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId)))
                .willReturn(aResponse().withStatus(404).withHeader("Content-Type", "application/json").withBody(corpo)));
    }

    /** 503 sem corpo: falha de infraestrutura, fora do contrato do produtor (que só documenta 200 e 404). */
    public void respondeErroDoServidor(String consentId) {
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId))).willReturn(aResponse().withStatus(503)));
    }

    /**
     * A conexão é encerrada sem resposta (reset). É o equivalente, por requisição, à conexão recusada: a URL do
     * consent-service é a mesma para o contexto inteiro, então não dá para fechar a porta só para um teste.
     */
    public void encerraConexao(String consentId) {
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId))).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
    }

    /**
     * 200 com um corpo que o contrato NÃO aceita (dependência com dado inválido). Falha se o corpo for válido, para o teste
     * não simular por engano um caso que não é o pedido.
     */
    public void respondeForaDoContrato(String consentId, String corpo) {
        var violacoes = Contratos.consentsApi().violacoes(Contratos.CONSENT, corpo);
        if (violacoes.isEmpty()) {
            throw new IllegalArgumentException("O corpo é válido contra o schema Consent: não simula um corpo inválido");
        }
        servidor.stubFor(get(urlPathEqualTo(caminho(consentId)))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(corpo)));
    }

    private static String caminho(String consentId) {
        return "/consents/" + consentId;
    }
}
