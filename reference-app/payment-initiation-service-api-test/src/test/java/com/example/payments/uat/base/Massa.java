package com.example.payments.uat.base;

import static io.restassured.RestAssured.given;

import io.restassured.http.ContentType;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Massa de teste criada no próprio ambiente uat (consentimentos e pagamentos). */
public final class Massa {

    public static final String VALOR_MAXIMO = "1000.00";
    public static final String CONTA_CREDOR = "0001-123456";

    private Massa() { }

    /** Cria e autoriza um consentimento único no consent-service de uat. */
    public static String consentimentoAutorizado(String valorMaximo) {
        String corpo = "{\"type\":\"SINGLE\",\"maxAmountPerPayment\":\"" + valorMaximo + "\",\"expirationDateTime\":\""
                + OffsetDateTime.now(ZoneOffset.UTC).plusDays(1) + "\"}";
        String consentId = given().baseUri(Config.get("consent-service.url")).contentType(ContentType.JSON).body(corpo)
                .when().post("/consents")
                .then().statusCode(201).extract().path("consentId");
        given().baseUri(Config.get("consent-service.url"))
                .when().post("/consents/" + consentId + "/authorise")
                .then().statusCode(200);
        return consentId;
    }

    public static String consentimentoAutorizado() {
        return consentimentoAutorizado(VALOR_MAXIMO);
    }

    public static String pedido(String consentId, String valor) {
        return pedido(consentId, valor, "BRL", CONTA_CREDOR);
    }

    public static String pedido(String consentId, String valor, String moeda, String conta) {
        return "{\"consentId\":\"" + consentId + "\",\"amount\":\"" + valor + "\",\"currency\":\"" + moeda
                + "\",\"creditor\":{\"name\":\"Loja Exemplo\",\"account\":\"" + conta + "\"}}";
    }

    /** Cria o pagamento e devolve o paymentId. */
    public static String pagamentoCriado(String consentId, String valor) {
        return given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(pedido(consentId, valor))
                .when().post(BaseTest.PAYMENTS)
                .then().statusCode(201).extract().path("paymentId");
    }
}
