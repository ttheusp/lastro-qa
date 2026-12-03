package com.example.payments.initiation.testsupport.factories;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Solicitações de pagamento em estados conhecidos e os valores de limite do contrato payments-api (T-03, T-18). */
public final class PedidosDePagamento {

    private PedidosDePagamento() { }

    /** Solicitação válida de R$ 500,00 em BRL (CA-1), para o consentimento informado. Chave e conta novas. */
    public static PedidoDePagamentoTeste valido(String consentId) {
        return PedidoDePagamentoTeste.builder().consentId(consentId).build();
    }

    /**
     * Solicitação válida com um valor único entre R$ 100,00 e R$ 899,99. Serve para achar no banco, no arranjo e no
     * tópico o efeito de uma requisição cujo corpo foi alterado (ex.: sem o credor), quando a conta não vai no corpo.
     */
    public static PedidoDePagamentoTeste validoComValorUnico(String consentId) {
        long centavos = ThreadLocalRandom.current().nextLong(10_000, 90_000);
        return valido(consentId).toBuilder().valor("%d.%02d".formatted(centavos / 100, centavos % 100)).build();
    }

    /** Conta do credor única por execução, no formato "0001-" + 13 caracteres (18 no total; o contrato aceita até 40). */
    public static String contaUnica() {
        return "0001-" + UUID.randomUUID().toString().replace("-", "").substring(0, 13).toUpperCase(Locale.ROOT);
    }

    /** Conta do credor única com exatamente {@code tamanho} caracteres (limite do contrato: 40). */
    public static String contaUnicaComTamanho(int tamanho) {
        return completar(contaUnica(), tamanho, '9');
    }

    /** Chave de idempotência única com exatamente {@code tamanho} caracteres (limite do contrato: 1 a 100). */
    public static String chaveUnicaComTamanho(int tamanho) {
        return completar(UUID.randomUUID().toString(), tamanho, 'K');
    }

    /** Nome do credor com exatamente {@code tamanho} caracteres (limite do contrato: 140). */
    public static String nomeComTamanho(int tamanho) {
        return completar("Loja Exemplo ", tamanho, 'A');
    }

    private static String completar(String inicio, int tamanho, char preenchimento) {
        if (inicio.length() >= tamanho) {
            return inicio.substring(0, tamanho);
        }
        return inicio + String.valueOf(preenchimento).repeat(tamanho - inicio.length());
    }
}
