package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Config;
import com.example.payments.uat.base.Massa;
import org.testng.annotations.Test;

public class JornadaConsentimentoUnicoTest extends BaseTest {

    @Test(groups = {"PAG-T250", "regressivo"},
            description = "Pagamento com consentimento único é liquidado e o consentimento fica consumido")
    public void pagamentoLiquidadoConsomeConsentimento() throws InterruptedException {
        String consentId = Massa.consentimentoAutorizado();
        String paymentId = Massa.pagamentoCriado(consentId, "300.00");

        Thread.sleep(15000);

        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200).body("status", equalTo("SETTLED"));
        given().baseUri(Config.get("consent-service.url")).when().get("/consents/" + consentId)
                .then().statusCode(200).body("status", equalTo("CONSUMED"));
    }
}
