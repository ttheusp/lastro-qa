package com.example.payments.initiation.api;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Resultados esperados e matchers dos campos dinâmicos, compartilhados pelos testes da PAG-101 (T-06, T-07). */
final class Esperados {

    /** UUID (formato do contrato: {@code format: uuid}). */
    static final String UUID = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

    private static final DateTimeFormatter MINUTO_UTC = DateTimeFormatter.ofPattern("yyyyMMddHHmm").withZone(ZoneOffset.UTC);

    private Esperados() { }

    /**
     * Corpo de erro inteiro do contrato payments-api (timestamp, code, message, error, details) com um detalhe. O
     * {@code timestamp} é verificado pelo matcher {@code instanteDoTeste} (janela do teste).
     */
    static String erro(String code, String message, String error, String referencia, String mensagemDoDetalhe) {
        return """
                {
                  "timestamp": "${json-unit.matches:instanteDoTeste}",
                  "code": "%s",
                  "message": "%s",
                  "error": "%s",
                  "details": [ { "reference": "%s", "message": "%s" } ]
                }
                """.formatted(code, message, error, referencia, mensagemDoDetalhe);
    }

    /** Trecho yyyyMMddHHmm (UTC) que o endToEndId carrega do instante de criação (CEN-07). */
    static String minutoUtc(String instanteIso) {
        return MINUTO_UTC.format(Instant.parse(instanteIso));
    }

    /** Data-hora ISO-8601 em UTC (sufixo Z) dentro da janela do teste: do início até agora (T-06). */
    static Matcher<Object> instanteEntre(Instant inicio) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(Object valor) {
                String texto = valor.toString();
                if (!texto.endsWith("Z")) {
                    return false;
                }
                Instant instante = Instant.parse(texto);
                return !instante.isBefore(inicio.minusMillis(1)) && !instante.isAfter(Instant.now());
            }

            @Override
            public void describeTo(Description d) {
                d.appendText("instante UTC entre " + inicio + " e agora");
            }
        };
    }
}
