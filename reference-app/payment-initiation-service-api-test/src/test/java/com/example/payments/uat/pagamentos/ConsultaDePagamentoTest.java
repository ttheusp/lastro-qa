package com.example.payments.uat.pagamentos;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import com.example.payments.uat.base.BaseTest;
import com.example.payments.uat.base.Massa;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.testng.annotations.Test;

public class ConsultaDePagamentoTest extends BaseTest {

    @Test(groups = {"PAG-T222", "regressivo"}, description = "Cria pagamento com consentimento autorizado")
    public void criaPagamentoComConsentimentoAutorizado() {
        String consentId = Massa.consentimentoAutorizado();

        String paymentId = given().contentType(ContentType.JSON).header("Idempotency-Key", UUID.randomUUID().toString())
                .body(Massa.pedido(consentId, "150.00"))
                .when().post(PAYMENTS)
                .then().statusCode(201).body("status", equalTo("PENDING_SETTLEMENT"))
                .extract().path("paymentId");

        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200)
                .body("paymentId", equalTo(paymentId))
                .body("consentId", equalTo(consentId))
                .body("status", equalTo("PENDING_SETTLEMENT"))
                .body("amount", equalTo("150.00"))
                .body("currency", equalTo("BRL"))
                .body("creditor.name", equalTo("Loja Exemplo"))
                .body("creditor.account", equalTo(Massa.CONTA_CREDOR))
                .body("endToEndId", notNullValue())
                .body("statusReason", nullValue())
                .body("settledAt", nullValue());
    }

    @Test(groups = {"PAG-T211", "regressivo"}, description = "Consulta devolve valor e datas no formato do contrato")
    public void consultaNoFormatoDoContrato() {
        String paymentId = Massa.pagamentoCriado(Massa.consentimentoAutorizado(), "10.50");

        given().when().get(PAYMENTS + "/" + paymentId)
                .then().statusCode(200)
                .body("amount", matchesPattern("^\\d{1,16}\\.\\d{2}$"))
                .body("createdAt", matchesPattern("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$"))
                .body("updatedAt", matchesPattern("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z$"));
    }
}
