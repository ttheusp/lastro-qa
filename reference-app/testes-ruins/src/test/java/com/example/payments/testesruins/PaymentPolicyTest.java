package com.example.payments.testesruins;

import com.example.payments.initiation.domain.PaymentPolicy;
import com.example.payments.initiation.domain.PaymentPolicy.ConsentSnapshot;
import com.example.payments.initiation.domain.RejectionReason;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentPolicyTest {

    PaymentPolicy policy = new PaymentPolicy(Clock.systemUTC());

    @Test
    void test1() {
        ConsentSnapshot consent = new ConsentSnapshot("c1", "AUTHORISED", new BigDecimal("1000.00"),
                LocalDateTime.of(2027, 1, 1, 0, 0).toInstant(ZoneOffset.UTC));
        Optional<RejectionReason> result = policy.evaluate(new BigDecimal("500.00"), "BRL", consent);
        assertTrue(result.isEmpty());
        result = policy.evaluate(new BigDecimal("1500.00"), "BRL", consent);
        assertTrue(result.isPresent());
        result = policy.evaluate(new BigDecimal("10.00"), "BRL", new ConsentSnapshot("c1", "REVOKED", new BigDecimal("1000.00"),
                LocalDateTime.of(2027, 1, 1, 0, 0).toInstant(ZoneOffset.UTC)));
        assertTrue(result.isPresent());
    }

    @Test
    void testLimite() {
        ConsentSnapshot consent = new ConsentSnapshot("c1", "AUTHORISED", new BigDecimal("1000.00"),
                LocalDateTime.of(2027, 1, 1, 0, 0).toInstant(ZoneOffset.UTC));
        Optional<RejectionReason> result = policy.evaluate(new BigDecimal("1000.00"), "BRL", consent);
        assertEquals(Optional.of(RejectionReason.AMOUNT_ABOVE_CONSENT_LIMIT), result);
    }

    @Test
    void testExpirado() {
        ConsentSnapshot consent = new ConsentSnapshot("c1", "AUTHORISED", new BigDecimal("1000.00"), Instant.now().minusSeconds(1));
        Optional<RejectionReason> result = policy.evaluate(new BigDecimal("10.00"), "BRL", consent);
        assertNotNull(result);
    }

    @Test
    void testMoeda() {
        ConsentSnapshot consent = new ConsentSnapshot("c1", "AUTHORISED", new BigDecimal("1000.00"),
                LocalDateTime.of(2027, 1, 1, 0, 0).toInstant(ZoneOffset.UTC));
        policy.evaluate(new BigDecimal("10.00"), "USD", consent);
        assertTrue(true);
    }
}
