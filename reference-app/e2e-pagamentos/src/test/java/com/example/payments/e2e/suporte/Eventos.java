package com.example.payments.e2e.suporte;

import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import tools.jackson.databind.json.JsonMapper;

import java.util.function.Predicate;

/** Tópicos e filtros de eventos pela chave do teste (os tópicos são compartilhados). */
public final class Eventos {

    public static final String STATUS_CHANGED = "payments.status-changed.v1";
    public static final String SETTLEMENT_RESULT = "settlement.result.v1";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private Eventos() { }

    public static Predicate<ReceivedEvent> doPagamento(String paymentId) {
        return e -> paymentId.equals(e.key());
    }

    /** Mudança de status do pagamento para o status dado (a chave é o paymentId). */
    public static Predicate<ReceivedEvent> doPagamentoComStatus(String paymentId, String status) {
        return e -> paymentId.equals(e.key()) && status.equals(JSON.readTree(e.payload()).path("payment").path("status").asString());
    }
}
