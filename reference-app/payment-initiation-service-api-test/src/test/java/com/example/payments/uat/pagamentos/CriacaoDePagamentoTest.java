package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class CriacaoDePagamentoTest extends BaseTest {

    @Test(groups = {"PAG-T260", "regressivo"}, description = "Fluxo completo de criação de pagamento")
    public void fluxoCompletoDeCriacao() throws InterruptedException {
        String consentId = Massa.consentimentoAutorizado();

        // pedido sem credor é recusado
        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body("{\"consentId\":\"" + consentId + "\",\"amount\":\"50.00\",\"currency\":\"BRL\"}")
                .when().post(PAYMENTS)
                .then().statusCode(400).body("code", equalTo("INVALID_REQUEST"));

        // pedido válido é criado
        String paymentId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(consentId, "50.00"))
                .when().post(PAYMENTS)
                .then().statusCode(201).extract().path("paymentId");

        // pagamento gravado com os dados do pedido
        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200)
                .body("amount", equalTo("50.00"))
                .body("creditor.account", equalTo(Massa.CONTA_CREDOR));

        // e liquidado pelo arranjo
        Thread.sleep(10000);
        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200).body("status", equalTo("SETTLED"));
    }
}
