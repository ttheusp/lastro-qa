package com.example.payments.consent.messaging;

import com.example.payments.consent.application.ConsentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consome payments.status-changed.v1 e consome o consentimento único quando o pagamento é liquidado (PAG-104). */
@Component
public class PaymentStatusChangedListener {

    private final ConsentService service;
    private final JsonMapper jsonMapper;

    public PaymentStatusChangedListener(ConsentService service, JsonMapper jsonMapper) {
        this.service = service;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = "payments.status-changed.v1", groupId = "consent-service")
    public void onMessage(String message) {
        JsonNode payment = jsonMapper.readTree(message).path("payment");
        if ("SETTLED".equals(payment.path("status").asString())) {
            service.consumeIfSingle(payment.path("consentId").asString());
        }
    }
}
