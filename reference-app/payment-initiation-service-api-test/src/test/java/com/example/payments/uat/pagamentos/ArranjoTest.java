package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Config;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.testng.annotations.Test;

public class ArranjoTest extends BaseTest {

    private static String pagamentoSemSaldo;

    @Test(groups = {"PAG-T230", "regressivo"}, description = "Pagamento é liquidado pelo arranjo dentro do prazo de uat")
    public void pagamentoLiquidadoDentroDoPrazo() throws InterruptedException {
        String paymentId = Massa.pagamentoCriado(Massa.consentimentoAutorizado(), "42.00");
        Instant limite = Instant.now().plusSeconds(Config.getInt("arranjo.prazo-liquidacao"));

        Response consulta = given().when().get(PAYMENTS + "/" + paymentId);
        while (!"SETTLED".equals(consulta.path("status")) && Instant.now().isBefore(limite)) {
            Thread.sleep(1000);
            consulta = given().when().get(PAYMENTS + "/" + paymentId);
        }

        assertEquals(consulta.path("status"), "SETTLED");
        Instant criado = Instant.parse(consulta.path("createdAt"));
        Instant liquidado = Instant.parse(consulta.path("settledAt"));
        assertTrue(Duration.between(criado, liquidado).getSeconds() <= Config.getInt("arranjo.prazo-liquidacao"));
    }

    @Test(groups = {"PAG-T231", "regressivo"}, priority = 1)
    public void criaPagamentoParaContaSemSaldo() {
        String consentId = Massa.consentimentoAutorizado();
        pagamentoSemSaldo = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(consentId, "20.00", "BRL", Config.get("arranjo.conta-sem-saldo")))
                .when().post(PAYMENTS)
                .then().statusCode(201).extract().path("paymentId");
    }

    @Test(groups = {"PAG-T231", "regressivo"}, dependsOnMethods = "criaPagamentoParaContaSemSaldo", priority = 2,
            description = "Arranjo recusa pagamento para conta sem saldo")
    public void pagamentoRecusadoPeloArranjo() throws InterruptedException {
        Thread.sleep(20000);
        given().when().get(PAYMENTS + "/" + pagamentoSemSaldo)
                .then().statusCode(200)
                .body("status", equalTo("REJECTED"))
                .body("statusReason", equalTo("INSUFFICIENT_FUNDS"))
                .body("endToEndId", notNullValue());
    }
}
