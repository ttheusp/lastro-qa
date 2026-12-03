package com.example.payments.initiation.testsupport.factories;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Massa de um consentimento como o consent-service o devolve em {@code GET /consents/{id}} (schema {@code Consent} do
 * contrato consents-api). Imutável, com builder e toBuilder() para variações pontuais (T-03). Datas relativas ao
 * "agora" do teste (T-15).
 */
public record ConsentimentoTeste(
        String consentId,
        String tipo,
        String status,
        String valorMaximo,
        Instant expiraEm,
        Instant criadoEm,
        Instant atualizadoEm) {

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder().consentId(consentId).tipo(tipo).status(status).valorMaximo(valorMaximo)
                .expiraEm(expiraEm).criadoEm(criadoEm).atualizadoEm(atualizadoEm);
    }

    /** Corpo de {@code GET /consents/{id}} no formato do contrato do produtor (consents-api, schema Consent). */
    public String comoJson() {
        return """
                {"consentId":"%s","type":"%s","status":"%s","maxAmountPerPayment":"%s","expirationDateTime":"%s","createdAt":"%s","updatedAt":"%s"}"""
                .formatted(consentId, tipo, status, valorMaximo, expiraEm, criadoEm, atualizadoEm);
    }

    public static final class Builder {
        private String consentId = UUID.randomUUID().toString();
        private String tipo = "SINGLE";
        private String status = "AUTHORISED";
        private String valorMaximo = "1000.00";
        private Instant criadoEm = Instant.now().minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MILLIS);
        private Instant atualizadoEm = criadoEm.plus(Duration.ofMinutes(2));
        private Instant expiraEm = Instant.now().plus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);

        public Builder consentId(String v) { consentId = v; return this; }
        public Builder tipo(String v) { tipo = v; return this; }
        public Builder status(String v) { status = v; return this; }
        public Builder valorMaximo(String v) { valorMaximo = v; return this; }
        public Builder expiraEm(Instant v) { expiraEm = v; return this; }
        public Builder criadoEm(Instant v) { criadoEm = v; return this; }
        public Builder atualizadoEm(Instant v) { atualizadoEm = v; return this; }

        public ConsentimentoTeste build() {
            return new ConsentimentoTeste(consentId, tipo, status, valorMaximo, expiraEm, criadoEm, atualizadoEm);
        }
    }
}
