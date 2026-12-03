package com.example.payments.initiation.messaging;

import com.example.payments.initiation.PaymentInitiationApplication;
import com.example.payments.initiation.domain.Payment;
import com.example.payments.initiation.domain.PaymentStatus;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Publica payments.status-changed.v1 (contrato em contracts/events/payments.status-changed.v1.schema.json). */
@Component
public class PaymentEventPublisher {

    record PaymentData(String paymentId, String consentId, PaymentStatus status, BigDecimal amount, String currency, String statusReason) { }

    record PaymentStatusChangedEvent(String eventId, Instant occurredAt, PaymentData payment) { }

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public PaymentEventPublisher(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper, Clock clock) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public void statusChanged(Payment payment) {
        var eventId = UUID.randomUUID().toString();
        var event = new PaymentStatusChangedEvent(eventId, clock.instant(), new PaymentData(
                payment.getId(), payment.getConsentId(), payment.getStatus(), payment.getAmount(), payment.getCurrency(), payment.getStatusReason()));

        var record = new ProducerRecord<String, String>(PaymentInitiationApplication.STATUS_CHANGED_TOPIC, payment.getId(), jsonMapper.writeValueAsString(event));
        record.headers().add("eventId", eventId.getBytes(StandardCharsets.UTF_8));
        record.headers().add("eventType", "PaymentStatusChanged".getBytes(StandardCharsets.UTF_8));
        record.headers().add("eventVersion", "1".getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record);
    }
}
