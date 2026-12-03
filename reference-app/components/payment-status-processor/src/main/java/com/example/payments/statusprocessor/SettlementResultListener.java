package com.example.payments.statusprocessor;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Consome settlement.result.v1, atualiza o pagamento e publica payments.status-changed.v1 (PAG-102). */
@Component
public class SettlementResultListener {

    record StatusChangedEvent(String eventId, Instant occurredAt, PaymentStatusUpdater.UpdatedPayment payment) { }

    private final PaymentStatusUpdater updater;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public SettlementResultListener(PaymentStatusUpdater updater, KafkaTemplate<String, String> kafkaTemplate,
                                    JsonMapper jsonMapper, Clock clock) {
        this.updater = updater;
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @KafkaListener(topics = PaymentStatusProcessorApplication.SETTLEMENT_RESULT_TOPIC, groupId = "payment-status-processor")
    public void onMessage(String message) {
        var result = jsonMapper.readValue(message, SettlementResult.class);
        var payment = updater.apply(result);

        var eventId = UUID.randomUUID().toString();
        var record = new ProducerRecord<String, String>(PaymentStatusProcessorApplication.STATUS_CHANGED_TOPIC, payment.paymentId(),
                jsonMapper.writeValueAsString(new StatusChangedEvent(eventId, clock.instant(), payment)));
        record.headers().add("eventId", eventId.getBytes(StandardCharsets.UTF_8));
        record.headers().add("eventType", "PaymentStatusChanged".getBytes(StandardCharsets.UTF_8));
        record.headers().add("eventVersion", "1".getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record);
    }
}
