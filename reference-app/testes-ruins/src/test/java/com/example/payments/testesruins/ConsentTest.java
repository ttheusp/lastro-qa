package com.example.payments.testesruins;

import com.example.payments.consent.domain.Consent;
import com.example.payments.consent.domain.ConsentStatus;
import com.example.payments.consent.domain.ConsentType;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ConsentTest {

    @Test
    void consome() {
        Consent consent = Consent.create(ConsentType.SINGLE, new BigDecimal("100.00"), LocalDateTime.of(2027, 6, 1, 0, 0), Instant.now());
        consent.authorise(Instant.now());
        consent.consume(Instant.now());
        assertEquals(ConsentStatus.CONSUMED, consent.getStatus());
    }

    @Test
    void naoExpirado() {
        Consent consent = Consent.create(ConsentType.RECURRING, new BigDecimal("100.00"), LocalDateTime.of(2027, 6, 1, 0, 0), Instant.now());
        assertFalse(consent.isExpired());
    }

    @Test
    @Disabled("falha às vezes no CI")
    void revogaDepoisDeAutorizar() {
        Consent consent = Consent.create(ConsentType.RECURRING, new BigDecimal("100.00"), LocalDateTime.now().plusDays(1), Instant.now());
        consent.authorise(Instant.now());
        consent.revoke(Instant.now());
        assertEquals(ConsentStatus.REVOKED, consent.getStatus());
    }
}
