package com.example.payments.initiation.application;

import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** payments.status-changed.v1 no integrado: filtros pelos dados únicos do teste e a forma do evento na evidência. */
final class EventosDoTopico {

    static final String TOPICO = "payments.status-changed.v1";
    /**
     * Janela para provar que um evento NÃO saiu (T-16): o publisher entrega o evento ao produtor Kafka dentro da
     * transação, antes do commit; 3 s cobre a latência local com folga (a mesma janela dos funcionais).
     */
    static final Duration JANELA_SEM_EVENTO = Duration.ofSeconds(3);

    /** Lê decimais sem mudar a forma (150.00 continua 150.00 na evidência). */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    private EventosDoTopico() { }

    static Predicate<ReceivedEvent> doConsentimento(String consentId) {
        return e -> consentId.equals(lerPayload(e).path("payment").path("consentId").asString(null));
    }

    static Predicate<ReceivedEvent> doPagamento(String paymentId) {
        return e -> paymentId.equals(e.key());
    }

    /** Eventos já recebidos que casam com o filtro, com payload e metadados, para a evidência. */
    static List<Map<String, Object>> recebidos(EventStreamTestSupport eventos, Predicate<ReceivedEvent> filtro) {
        return eventos.drain(TOPICO).stream().filter(filtro).map(e -> {
            Map<String, Object> estado = new LinkedHashMap<>();
            estado.put("payload", lerPayload(e));
            estado.put("chave", e.key());
            estado.put("headers", e.headers());
            estado.put("partição", e.partition());
            estado.put("offset", e.offset());
            return estado;
        }).toList();
    }

    private static JsonNode lerPayload(ReceivedEvent e) {
        try {
            return JSON.readTree(e.payload() == null ? "{}" : e.payload());
        } catch (JacksonException naoJson) {
            return JSON.getNodeFactory().textNode(e.payload());
        }
    }
}
