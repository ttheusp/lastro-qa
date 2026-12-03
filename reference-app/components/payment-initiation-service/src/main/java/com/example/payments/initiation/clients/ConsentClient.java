package com.example.payments.initiation.clients;

import com.example.payments.initiation.domain.PaymentPolicy.ConsentSnapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;

/** Cliente da consents-api (consent-service): operação getConsent. */
@Component
public class ConsentClient {

    record ConsentPayload(String consentId, String type, String status, String maxAmountPerPayment, Instant expirationDateTime) { }

    private final RestClient restClient;

    public ConsentClient(RestClient.Builder builder, @Value("${clients.consent.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public ConsentSnapshot get(String consentId) {
        try {
            var payload = restClient.get().uri("/consents/{id}", consentId).retrieve().body(ConsentPayload.class);
            return new ConsentSnapshot(payload.consentId(), payload.status(), new BigDecimal(payload.maxAmountPerPayment()), payload.expirationDateTime());
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new ConsentNotFoundException(consentId);
            }
            throw e;
        }
    }

    public static class ConsentNotFoundException extends RuntimeException {
        public ConsentNotFoundException(String consentId) {
            super("Consentimento %s não encontrado".formatted(consentId));
        }
    }
}
