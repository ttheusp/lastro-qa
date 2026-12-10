package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class IdempotenciaTest extends BaseTest {

    @Test(groups = {"PAG-T270", "regressivo"}, description = "Reenvio com a mesma chave devolve o mesmo pagamento")
    public void reenvioComMesmaChave() {
        String consentId = Massa.consentimentoAutorizado();
        String chave = UUID.randomUUID().toString();

        String primeiro = given().contentType(ContentType.JSON).header("Idempotency-Key", chave)
                .body(Massa.pedido(consentId, "80.00"))
                .when().post(PAYMENTS)
                .then().statusCode(201).extract().path("paymentId");

        given().contentType(ContentType.JSON).header("Idempotency-Key", chave)
                .body(Massa.pedido(consentId, "80.00"))
                .when().post(PAYMENTS)
                .then().body("paymentId", equalTo(primeiro));
    }

    @Test(groups = {"PAG-T271"}, enabled = false)
    public void mesmaChaveComCorpoDiferente() {
        String consentId = Massa.consentimentoAutorizado();
        String chave = UUID.randomUUID().toString();

        given().contentType(ContentType.JSON).header("Idempotency-Key", chave)
                .body(Massa.pedido(consentId, "80.00"))
                .when().post(PAYMENTS)
                .then().statusCode(201);

        given().contentType(ContentType.JSON).header("Idempotency-Key", chave)
                .body(Massa.pedido(consentId, "90.00"))
                .when().post(PAYMENTS)
                .then().statusCode(422);
    }
}
