package com.example.payments.initiation.testsupport.factories;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Estados de negócio conhecidos de um consentimento, como o consent-service os devolve (T-03). Cada chamada gera um
 * consentId novo (T-11). Valor máximo padrão: R$ 1.000,00 (CA-1 e CA-3 da PAG-101).
 */
public final class Consentimentos {

    private Consentimentos() { }

    /** Autorizado pelo cliente, com valor máximo de R$ 1.000,00 e expiração daqui a 1 dia. */
    public static ConsentimentoTeste autorizado() {
        return ConsentimentoTeste.builder().build();
    }

    /** Criado pela iniciadora e ainda não autorizado pelo cliente (CA-2). */
    public static ConsentimentoTeste aguardandoAutorizacao() {
        var c = autorizado();
        return c.toBuilder().status("AWAITING_AUTHORISATION").atualizadoEm(c.criadoEm()).build();
    }

    /** O cliente recusou a autorização. */
    public static ConsentimentoTeste rejeitado() {
        return autorizado().toBuilder().status("REJECTED").build();
    }

    /** O cliente revogou depois de autorizar. */
    public static ConsentimentoTeste revogado() {
        return autorizado().toBuilder().status("REVOKED").build();
    }

    /** O job de expiração já marcou o consentimento como expirado. */
    public static ConsentimentoTeste expirado() {
        return autorizado().toBuilder().status("EXPIRED").expiraEm(Instant.now().minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.SECONDS)).build();
    }

    /** Consentimento único já usado num pagamento liquidado. */
    public static ConsentimentoTeste consumido() {
        return autorizado().toBuilder().status("CONSUMED").build();
    }

    /** Ainda AUTHORISED, mas com a data de expiração vencida (o job de expiração ainda não rodou). */
    public static ConsentimentoTeste autorizadoComDataVencida() {
        return autorizado().toBuilder().expiraEm(Instant.now().minus(Duration.ofMinutes(10)).truncatedTo(ChronoUnit.SECONDS)).build();
    }
}
