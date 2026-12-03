package com.example.payments.e2e.suporte;

import java.util.UUID;

/** Massa do pedido de pagamento: chave de idempotência única por execução (T-11). */
public record PedidoDePagamento(String consentId, String valor, String chaveDeIdempotencia) {

    public static final String NOME_CREDOR = "Loja Exemplo";
    public static final String CONTA_CREDOR = "0001-12345-6";

    public static PedidoDePagamento de(String consentId, String valor) {
        return new PedidoDePagamento(consentId, valor, "e2e-" + UUID.randomUUID());
    }

    public String comoJson() {
        return """
                {
                  "consentId": "%s",
                  "amount": "%s",
                  "currency": "BRL",
                  "creditor": { "name": "%s", "account": "%s" }
                }
                """.formatted(consentId, valor, NOME_CREDOR, CONTA_CREDOR);
    }
}
