package com.example.payments.e2e.suporte;

import io.restassured.response.Response;

import static io.restassured.RestAssured.given;

/** As chamadas HTTP do E2E, sempre com as URLs do {@link Ambiente} (nada de endereço fixo no teste). */
public final class ApiDoAmbiente {

    private ApiDoAmbiente() { }

    public static Response criarConsentimento(String corpo) {
        return given().baseUri(Ambiente.atual().consentServiceUrl()).contentType("application/json").body(corpo)
                .when().post("/consents");
    }

    public static Response autorizarConsentimento(String consentId) {
        return given().baseUri(Ambiente.atual().consentServiceUrl()).when().post("/consents/{id}/authorise", consentId);
    }

    public static Response consultarConsentimento(String consentId) {
        return given().baseUri(Ambiente.atual().consentServiceUrl()).when().get("/consents/{id}", consentId);
    }

    public static Response criarPagamento(PedidoDePagamento pedido) {
        return given().baseUri(Ambiente.atual().paymentInitiationUrl()).contentType("application/json")
                .header("Idempotency-Key", pedido.chaveDeIdempotencia()).body(pedido.comoJson())
                .when().post("/payments");
    }

    public static Response consultarPagamento(String paymentId) {
        return given().baseUri(Ambiente.atual().paymentInitiationUrl()).when().get("/payments/{id}", paymentId);
    }

    public static Response cancelarPagamento(String paymentId) {
        return given().baseUri(Ambiente.atual().paymentInitiationUrl()).when().post("/payments/{id}/cancel", paymentId);
    }
}
