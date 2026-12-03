package com.example.payments.initiation.testsupport.factories;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Massa de um pagamento para testes (T-03): imutável, com builder e toBuilder() para variações pontuais.
 * Os instantes são truncados em microssegundos (a precisão do timestamptz do PostgreSQL), para comparação exata.
 */
public record PagamentoTeste(
        String id,
        String consentId,
        String valor,
        String moeda,
        String nomeCredor,
        String contaCredor,
        String status,
        String motivoStatus,
        String endToEndId,
        String chaveIdempotencia,
        Instant liquidadoEm,
        Instant criadoEm,
        Instant atualizadoEm) {

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder()
                .id(id).consentId(consentId).valor(valor).moeda(moeda).nomeCredor(nomeCredor).contaCredor(contaCredor)
                .status(status).motivoStatus(motivoStatus).endToEndId(endToEndId).chaveIdempotencia(chaveIdempotencia)
                .liquidadoEm(liquidadoEm).criadoEm(criadoEm).atualizadoEm(atualizadoEm);
    }

    public static final class Builder {
        private String id = UUID.randomUUID().toString();
        private String consentId = UUID.randomUUID().toString();
        private String valor = "150.00";
        private String moeda = "BRL";
        private String nomeCredor = "Loja Exemplo";
        private String contaCredor = "0001-12345-6";
        private String status = "PENDING_SETTLEMENT";
        private String motivoStatus;
        private String endToEndId = "E99999999" + "202612010000" + UUID.randomUUID().toString().replace("-", "").substring(0, 11).toUpperCase();
        private String chaveIdempotencia = UUID.randomUUID().toString();
        private Instant liquidadoEm;
        private Instant criadoEm = Instant.now().truncatedTo(ChronoUnit.MICROS);
        private Instant atualizadoEm = criadoEm;

        public Builder id(String v) { id = v; return this; }
        public Builder consentId(String v) { consentId = v; return this; }
        public Builder valor(String v) { valor = v; return this; }
        public Builder moeda(String v) { moeda = v; return this; }
        public Builder nomeCredor(String v) { nomeCredor = v; return this; }
        public Builder contaCredor(String v) { contaCredor = v; return this; }
        public Builder status(String v) { status = v; return this; }
        public Builder motivoStatus(String v) { motivoStatus = v; return this; }
        public Builder endToEndId(String v) { endToEndId = v; return this; }
        public Builder chaveIdempotencia(String v) { chaveIdempotencia = v; return this; }
        public Builder liquidadoEm(Instant v) { liquidadoEm = v; return this; }
        public Builder criadoEm(Instant v) { criadoEm = v; return this; }
        public Builder atualizadoEm(Instant v) { atualizadoEm = v; return this; }

        public PagamentoTeste build() {
            return new PagamentoTeste(id, consentId, valor, moeda, nomeCredor, contaCredor, status, motivoStatus, endToEndId,
                    chaveIdempotencia, liquidadoEm, criadoEm, atualizadoEm);
        }
    }
}
