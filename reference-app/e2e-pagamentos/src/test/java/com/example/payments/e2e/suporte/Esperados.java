package com.example.payments.e2e.suporte;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;

import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Corpos esperados inteiros (T-06) e matchers dos campos dinâmicos. Nenhum campo dinâmico é ignorado: cada um é
 * verificado pelo formato ou pela janela de tempo do teste.
 */
public final class Esperados {

    /** Folga para o relógio do host × o dos contêineres (mesma máquina, mas o relógio do Docker pode divergir um pouco). */
    private static final Duration FOLGA_DE_RELOGIO = Duration.ofSeconds(5);

    public static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    public static final String END_TO_END_REGEX = "E[0-9]{8}[0-9]{12}[0-9A-Z]{11}";

    /** Placeholders JsonUnit (usados com {@code withMatcher}). */
    public static final String UUID = "\"${json-unit.matches:uuid}\"";
    public static final String END_TO_END = "\"${json-unit.matches:endToEndId}\"";
    public static final String AGORA = "\"${json-unit.matches:agora}\"";
    public static final String NULO = "null";

    private Esperados() { }

    public static String texto(String valor) {
        return "\"" + valor + "\"";
    }

    public static Matcher<Object> uuid() {
        return formato(UUID_REGEX);
    }

    public static Matcher<Object> endToEndId() {
        return formato(END_TO_END_REGEX);
    }

    public static Matcher<Object> formato(String regex) {
        Pattern padrao = Pattern.compile(regex);
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(Object valor) {
                return padrao.matcher(valor.toString()).matches();
            }

            @Override
            public void describeTo(Description d) {
                d.appendText("texto no formato " + regex);
            }
        };
    }

    /** Data-hora ISO-8601 em UTC dentro da janela do teste (do início, com folga, até agora, com folga). */
    public static Matcher<Object> instanteEntre(Instant inicio) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(Object valor) {
                String texto = valor.toString();
                if (!texto.endsWith("Z")) {
                    return false;
                }
                Instant instante = Instant.parse(texto);
                return !instante.isBefore(inicio.minus(FOLGA_DE_RELOGIO)) && !instante.isAfter(Instant.now().plus(FOLGA_DE_RELOGIO));
            }

            @Override
            public void describeTo(Description d) {
                d.appendText("instante UTC entre " + inicio + " e agora (folga de " + FOLGA_DE_RELOGIO.toSeconds() + " s)");
            }
        };
    }

    /** Consentimento inteiro (contrato consents-api). Id e instantes vêm como fragmentos JSON (texto entre aspas, ou placeholder). */
    public static String consentimento(String consentId, String tipo, String status, String valorMaximo, String expiracao,
                                       String criadoEm, String atualizadoEm) {
        return """
                {
                  "consentId": %s,
                  "type": "%s",
                  "status": "%s",
                  "maxAmountPerPayment": "%s",
                  "expirationDateTime": "%s",
                  "createdAt": %s,
                  "updatedAt": %s
                }
                """.formatted(consentId, tipo, status, valorMaximo, expiracao, criadoEm, atualizadoEm);
    }

    /** Pagamento inteiro (contrato payments-api). Os campos dinâmicos vêm como fragmentos JSON. */
    public static String pagamento(String paymentId, String consentId, String status, String valor, String endToEndId,
                                   String statusReason, String settledAt, String criadoEm, String atualizadoEm) {
        return """
                {
                  "paymentId": %s,
                  "consentId": "%s",
                  "status": "%s",
                  "amount": "%s",
                  "currency": "BRL",
                  "creditor": { "name": "%s", "account": "%s" },
                  "endToEndId": %s,
                  "statusReason": %s,
                  "settledAt": %s,
                  "createdAt": %s,
                  "updatedAt": %s
                }
                """.formatted(paymentId, consentId, status, valor, PedidoDePagamento.NOME_CREDOR, PedidoDePagamento.CONTA_CREDOR,
                endToEndId, statusReason, settledAt, criadoEm, atualizadoEm);
    }

    /** Evento payments.status-changed.v1 inteiro (contrato). */
    public static String mudancaDeStatus(String eventId, String occurredAt, String paymentId, String consentId, String status,
                                         String valor, String statusReason) {
        return """
                {
                  "eventId": "%s",
                  "occurredAt": %s,
                  "payment": {
                    "paymentId": "%s",
                    "consentId": "%s",
                    "status": "%s",
                    "amount": "%s",
                    "currency": "BRL",
                    "statusReason": %s
                  }
                }
                """.formatted(eventId, occurredAt, paymentId, consentId, status, valor, statusReason);
    }

    /** Resultado do arranjo inteiro (contrato settlement.result.v1). */
    public static String resultadoDoArranjo(String eventId, String paymentId, String resultado, String motivo, String liquidadoEm) {
        return """
                {
                  "eventId": "%s",
                  "paymentId": "%s",
                  "result": "%s",
                  "reason": %s,
                  "settledAt": %s
                }
                """.formatted(eventId, paymentId, resultado, motivo, liquidadoEm);
    }
}
