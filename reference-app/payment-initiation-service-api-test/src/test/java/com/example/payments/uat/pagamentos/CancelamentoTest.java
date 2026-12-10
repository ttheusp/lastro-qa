package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import com.example.payments.uat.base.Retry;
import org.testng.annotations.Test;

public class CancelamentoTest extends BaseTest {

    // Às vezes falha com 409: em uat o arranjo liquida antes de o cancelamento chegar.
    @Test(groups = {"PAG-T220", "regressivo"}, description = "Cancela pagamento pendente e ele continua cancelado",
            retryAnalyzer = Retry.class)
    public void cancelaPagamentoPendente() throws InterruptedException {
        String paymentId = Massa.pagamentoCriado(Massa.consentimentoAutorizado(), "75.00");

        given().when().post(PAYMENTS + "/" + paymentId + "/cancel")
                .then().statusCode(200).body("status", equalTo("CANCELLED"));

        Thread.sleep(5000);
        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200).body("status", equalTo("CANCELLED"));
    }

    @Test(groups = {"PAG-T221", "regressivo"}, description = "Cancelar pagamento inexistente devolve não encontrado")
    public void cancelaPagamentoInexistente() {
        given().when().post(PAYMENTS + "/00000000-0000-0000-0000-000000000000/cancel")
                .then().statusCode(404)
                .body("code", equalTo("PAYMENT_NOT_FOUND"));
    }
}
