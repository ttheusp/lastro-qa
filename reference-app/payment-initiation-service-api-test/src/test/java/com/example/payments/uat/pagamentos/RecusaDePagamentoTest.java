package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class RecusaDePagamentoTest extends BaseTest {

    @Test(groups = {"PAG-T210", "regressivo"}, description = "Recusa pagamento em moeda diferente de real com o erro completo")
    public void recusaMoedaNaoSuportada() {
        String consentId = Massa.consentimentoAutorizado();

        given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(consentId, "100.00", "USD", Massa.CONTA_CREDOR))
                .when().post(PAYMENTS)
                .then().statusCode(422)
                .body("timestamp", notNullValue())
                .body("code", equalTo("CURRENCY_NOT_SUPPORTED"))
                .body("message", notNullValue())
                .body("error", equalTo("Unprocessable Content"))
                .body("details", hasSize(1))
                .body("details[0].reference", equalTo("currency"))
                .body("details[0].message", equalTo("Moeda não suportada"));
    }
}
