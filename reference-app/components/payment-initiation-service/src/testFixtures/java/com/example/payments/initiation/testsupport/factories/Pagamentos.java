package com.example.payments.initiation.testsupport.factories;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Estados de negócio conhecidos de um pagamento (T-03). Cada chamada gera IDs novos (T-11). */
public final class Pagamentos {

    private Pagamentos() { }

    /** Recém-criado, aguardando o resultado do arranjo. */
    public static PagamentoTeste pendenteDeLiquidacao() {
        return PagamentoTeste.builder().build();
    }

    /** O arranjo liquidou. */
    public static PagamentoTeste liquidado() {
        return pendenteDeLiquidacao().toBuilder()
                .status("SETTLED")
                .liquidadoEm(Instant.now().truncatedTo(ChronoUnit.MICROS))
                .build();
    }

    /** O arranjo rejeitou por saldo insuficiente. */
    public static PagamentoTeste rejeitado() {
        return pendenteDeLiquidacao().toBuilder().status("REJECTED").motivoStatus("Saldo insuficiente").build();
    }

    /** A empresa cancelou antes da liquidação. */
    public static PagamentoTeste cancelado() {
        return pendenteDeLiquidacao().toBuilder().status("CANCELLED").build();
    }
}
