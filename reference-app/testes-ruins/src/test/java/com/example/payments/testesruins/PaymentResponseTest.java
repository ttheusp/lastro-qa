package com.example.payments.testesruins;

import com.example.payments.initiation.api.PaymentResponse;
import com.example.payments.initiation.domain.Payment;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentResponseTest {

    @Test
    void deveSerializarResposta() {
        Payment payment = Payment.pending("key-001", "consent-001", new BigDecimal("150.00"), "BRL", "Loja Exemplo", "0001-12345-6",
                Instant.parse("2026-01-01T10:00:00Z"));

        String json = JsonMapper.builder().build().writeValueAsString(PaymentResponse.from(payment));

        assertThat(json).contains("PENDING_SETTLEMENT");
        assertThat(json).contains("consent-001");
    }
}
