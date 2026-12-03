package com.example.payments.testesruins;

import com.example.payments.statusprocessor.PaymentStatusUpdater;
import com.example.payments.statusprocessor.PaymentStatusUpdater.UpdatedPayment;
import com.example.payments.statusprocessor.SettlementResultListener;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SettlementResultListenerTest {

    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    PaymentStatusUpdater updater = mock(PaymentStatusUpdater.class);
    SettlementResultListener listener = new SettlementResultListener(updater, kafka, JsonMapper.builder().build(), Clock.systemUTC());

    @Test
    void processaResultado() {
        when(updater.apply(any())).thenReturn(new UpdatedPayment("pay-1", "consent-1", "SETTLED", "10.00", "BRL", null));

        listener.onMessage("""
                {"eventId":"e-1","paymentId":"pay-1","result":"SETTLED","reason":null,"settledAt":"2026-01-01T10:00:00Z"}
                """);

        verify(updater).apply(any());
        verify(kafka, times(1)).send(any(org.apache.kafka.clients.producer.ProducerRecord.class));
    }

    @Test
    void processaRejeicao() {
        when(updater.apply(any())).thenReturn(new UpdatedPayment("pay-1", "consent-1", "SETTLED", "10.00", "BRL", null));

        listener.onMessage("""
                {"eventId":"e-2","paymentId":"pay-1","result":"REJECTED","reason":"INSUFFICIENT_FUNDS","settledAt":null}
                """);

        verify(updater).apply(any());
    }
}
