package com.example.payments.initiation.clients;

import com.example.payments.initiation.domain.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Cliente da settlement-api (arranjo de liquidação simulado): operação requestSettlement. */
@Component
public class SettlementClient {

    record SettlementRequest(String paymentId, String endToEndId, String amount, String currency, String creditorAccount) { }

    private final RestClient restClient;

    public SettlementClient(RestClient.Builder builder, @Value("${clients.settlement.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public void requestSettlement(Payment payment) {
        restClient.post().uri("/settlements")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SettlementRequest(payment.getId(), payment.getEndToEndId(),
                        payment.getAmount().setScale(2).toPlainString(), payment.getCurrency(), payment.getCreditorAccount()))
                .retrieve()
                .toBodilessEntity();
    }
}
