package com.example.payments.initiation.testsupport.factories;

import java.util.UUID;

/**
 * Massa de uma solicitação de {@code POST /payments} (DT-1 da PAG-101): o header {@code Idempotency-Key} e o corpo
 * {@code CreatePaymentRequest}. Imutável, com builder e toBuilder() (T-03). A chave e a conta do credor são únicas por
 * execução (T-11): o teste usa as duas para achar, no banco e no arranjo simulado, só o que ele mesmo provocou (T-13).
 */
public record PedidoDePagamentoTeste(
        String chaveIdempotencia,
        String consentId,
        String valor,
        String moeda,
        String nomeCredor,
        String contaCredor) {

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder().chaveIdempotencia(chaveIdempotencia).consentId(consentId).valor(valor).moeda(moeda)
                .nomeCredor(nomeCredor).contaCredor(contaCredor);
    }

    /** Corpo JSON da requisição, no formato do contrato payments-api (CreatePaymentRequest). */
    public String comoJson() {
        return """
                {"consentId":%s,"amount":%s,"currency":%s,"creditor":{"name":%s,"account":%s}}"""
                .formatted(texto(consentId), texto(valor), texto(moeda), texto(nomeCredor), texto(contaCredor));
    }

    private static String texto(String valor) {
        return valor == null ? "null" : '"' + valor.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    public static final class Builder {
        private String chaveIdempotencia = UUID.randomUUID().toString();
        private String consentId = UUID.randomUUID().toString();
        private String valor = "500.00";
        private String moeda = "BRL";
        private String nomeCredor = "Loja Exemplo";
        private String contaCredor = PedidosDePagamento.contaUnica();

        public Builder chaveIdempotencia(String v) { chaveIdempotencia = v; return this; }
        public Builder consentId(String v) { consentId = v; return this; }
        public Builder valor(String v) { valor = v; return this; }
        public Builder moeda(String v) { moeda = v; return this; }
        public Builder nomeCredor(String v) { nomeCredor = v; return this; }
        public Builder contaCredor(String v) { contaCredor = v; return this; }

        public PedidoDePagamentoTeste build() {
            return new PedidoDePagamentoTeste(chaveIdempotencia, consentId, valor, moeda, nomeCredor, contaCredor);
        }
    }
}
