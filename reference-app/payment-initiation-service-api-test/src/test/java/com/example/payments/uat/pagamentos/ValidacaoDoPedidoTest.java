package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class ValidacaoDoPedidoTest extends BaseTest {

    @Test(groups = {"PAG-T280", "regressivo"}, description = "Recusa pedido sem consentimento")
    public void recusaSemConsentimento() {
        enviar("{\"amount\":\"10.00\",\"currency\":\"BRL\",\"creditor\":{\"name\":\"Loja Exemplo\",\"account\":\"0001-1\"}}")
                .then().statusCode(400).body("code", equalTo("INVALID_REQUEST"));
    }

    @Test(groups = {"PAG-T281", "regressivo"}, description = "Recusa pedido sem nome do credor")
    public void recusaSemNomeDoCredor() {
        enviar("{\"consentId\":\"c-1\",\"amount\":\"10.00\",\"currency\":\"BRL\",\"creditor\":{\"account\":\"0001-1\"}}")
                .then().statusCode(400).body("code", equalTo("INVALID_REQUEST"));
    }

    @Test(groups = {"PAG-T282", "regressivo"}, description = "Recusa pedido sem conta do credor")
    public void recusaSemContaDoCredor() {
        enviar("{\"consentId\":\"c-1\",\"amount\":\"10.00\",\"currency\":\"BRL\",\"creditor\":{\"name\":\"Loja Exemplo\"}}")
                .then().statusCode(400).body("code", equalTo("INVALID_REQUEST"));
    }

    private io.restassured.response.Response enviar(String corpo) {
        return given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(corpo).when().post(PAYMENTS);
    }
}
