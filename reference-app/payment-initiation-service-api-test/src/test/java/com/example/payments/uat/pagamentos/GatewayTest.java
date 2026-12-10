package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Config;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class GatewayTest extends BaseTest {

    @Test(groups = {"PAG-T240", "regressivo"}, description = "Chamada sem token é recusada")
    public void recusaChamadaSemToken() {
        given().baseUri(Config.get("gateway.url")).contentType(ContentType.JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(UUID.randomUUID().toString(), "10.00"))
                .when().post(PAYMENTS)
                .then().statusCode(401);
    }

    @Test(groups = {"PAG-T240", "regressivo"}, description = "Chamada com token é encaminhada ao serviço")
    public void encaminhaChamadaComToken() {
        given().baseUri(Config.get("gateway.url")).contentType(ContentType.JSON)
                .header("Authorization", "Bearer " + Config.get("gateway.token"))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(Massa.consentimentoAutorizado(), "10.00"))
                .when().post(PAYMENTS)
                .then().statusCode(201);
    }
}
