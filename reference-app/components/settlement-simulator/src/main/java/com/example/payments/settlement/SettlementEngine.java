package com.example.payments.settlement;

import com.example.payments.settlement.SettlementController.SettlementRequest;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Decide o resultado conforme SimulationProperties e o publica em settlement.result.v1 depois do atraso configurado. */
@Component
public class SettlementEngine {

    record SettlementResult(String eventId, String paymentId, String result, String reason, Instant settledAt) { }

    private final SimulationProperties properties;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TaskScheduler scheduler;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public SettlementEngine(SimulationProperties properties, KafkaTemplate<String, String> kafkaTemplate,
                            TaskScheduler scheduler, JsonMapper jsonMapper, Clock clock) {
        this.properties = properties;
        this.kafkaTemplate = kafkaTemplate;
        this.scheduler = scheduler;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public void schedule(SettlementRequest request) {
        scheduler.schedule(() -> publish(decide(request)), clock.instant().plus(properties.resultDelay()));
    }

    SettlementResult decide(SettlementRequest request) {
        String cents = request.amount().substring(request.amount().indexOf('.') + 1);
        String rejection = properties.rejectionsByCents().get(cents);
        Instant now = clock.instant();
        return rejection == null
                ? new SettlementResult(UUID.randomUUID().toString(), request.paymentId(), "SETTLED", null, now)
                : new SettlementResult(UUID.randomUUID().toString(), request.paymentId(), "REJECTED", rejection, null);
    }

    private void publish(SettlementResult result) {
        int times = properties.duplicateResults() ? 2 : 1;
        for (int i = 0; i < times; i++) {
            var record = new ProducerRecord<String, String>(SettlementSimulatorApplication.RESULT_TOPIC, result.paymentId(), jsonMapper.writeValueAsString(result));
            record.headers().add("eventId", result.eventId().getBytes(StandardCharsets.UTF_8));
            kafkaTemplate.send(record);
        }
    }
}
