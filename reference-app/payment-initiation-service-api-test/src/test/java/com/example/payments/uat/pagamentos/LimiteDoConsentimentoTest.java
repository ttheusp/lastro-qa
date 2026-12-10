package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

public class LimiteDoConsentimentoTest extends BaseTest {

    private String consentId;

    @BeforeClass
    public void consentimento() {
        consentId = Massa.consentimentoAutorizado("1000.00");
    }

    @Test(groups = {"PAG-T201", "regressivo"}, description = "Aceita pagamento de um centavo")
    public void valorMinimo() {
        criar("0.01").then().statusCode(201).body("status", equalTo("PENDING_SETTLEMENT"));
    }

    @Test(groups = {"PAG-T202", "regressivo"}, description = "Aceita pagamento logo abaixo do limite do consentimento")
    public void valorAbaixoDoLimite() {
        criar("999.99").then().statusCode(201).body("status", equalTo("PENDING_SETTLEMENT"));
    }

    @Test(groups = {"PAG-T203", "regressivo"}, description = "Recusa pagamento um centavo acima do limite do consentimento")
    public void valorAcimaDoLimite() {
        criar("1000.01").then().statusCode(422).body("code", equalTo("AMOUNT_ABOVE_CONSENT_LIMIT"));
    }

    @Test(groups = {"PAG-T204", "regressivo"}, description = "Recusa pagamento bem acima do limite do consentimento")
    public void valorMuitoAcimaDoLimite() {
        criar("1500.00").then().statusCode(422).body("code", equalTo("AMOUNT_ABOVE_CONSENT_LIMIT"));
    }

    @Test(groups = {"PAG-T205", "regressivo"}, description = "Recusa pagamento igual ao limite do consentimento")
    public void valorIgualAoLimiteEhRecusado() {
        criar("1000.00").then().statusCode(422)
                .body("code", equalTo("AMOUNT_ABOVE_CONSENT_LIMIT"))
                .body("details[0].reference", equalTo("amount"));
    }

    private io.restassured.response.Response criar(String valor) {
        return given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(consentId, valor))
                .when().post(PAYMENTS);
    }
}
