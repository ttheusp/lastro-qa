package com.example.payments.e2e.suporte;

import io.restassured.response.Response;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/** Massa das jornadas por estado de negócio (T-03), criada pelas APIs reais do ambiente, com IDs gerados pelo próprio ambiente. */
public final class Dado {

    public static final String VALOR_MAXIMO = "1000.00";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Consentimento único autorizado: o que a jornada precisa para iniciar o pagamento. */
    public record ConsentimentoAutorizado(String consentId, String expiracao, String criadoEm, String atualizadoEm) { }

    private Dado() { }

    /** Lê um campo (caminho com pontos) de um corpo JSON. */
    public static String campo(String json, String caminho) {
        JsonNode no = JSON.readTree(json);
        for (String parte : caminho.split("\\.")) {
            no = no.path(parte);
        }
        return no.asString();
    }

    /** Cria e autoriza um consentimento único de R$ 1.000,00 e confere o estado real (GET). */
    public static ConsentimentoAutorizado consentimentoUnicoAutorizado() {
        String expiracao = Instant.now().plus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS).toString();
        String corpo = """
                { "type": "SINGLE", "maxAmountPerPayment": "%s", "expirationDateTime": "%s" }
                """.formatted(VALOR_MAXIMO, expiracao);
        Instant inicio = Instant.now();

        Response criado = ApiDoAmbiente.criarConsentimento(corpo);
        assertThat(criado.statusCode()).isEqualTo(201);
        String consentId = campo(criado.asString(), "consentId");
        assertThatJson(criado.asString())
                .withMatcher("uuid", Esperados.uuid()).withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.UUID, "SINGLE", "AWAITING_AUTHORISATION", VALOR_MAXIMO, expiracao,
                        Esperados.AGORA, Esperados.AGORA));

        Response autorizado = ApiDoAmbiente.autorizarConsentimento(consentId);
        Response consultado = ApiDoAmbiente.consultarConsentimento(consentId);
        assertThat(autorizado.statusCode()).isEqualTo(200);
        // o POST traz o instante com a precisão da JVM (nanos) e a consulta, a do banco (micros): mesma data (ver Acoes.emMicrossegundos)
        String criadoEm = Acoes.emMicrossegundos(campo(criado.asString(), "createdAt"));
        String atualizadoEm = Acoes.emMicrossegundos(campo(autorizado.asString(), "updatedAt"));
        assertThatJson(autorizado.asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentId), "SINGLE", "AUTHORISED", VALOR_MAXIMO, expiracao,
                        Esperados.AGORA, Esperados.AGORA));
        assertThat(Acoes.emMicrossegundos(campo(autorizado.asString(), "createdAt"))).isEqualTo(criadoEm);
        assertThat(consultado.statusCode()).isEqualTo(200);
        assertThatJson(consultado.asString())
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentId), "SINGLE", "AUTHORISED", VALOR_MAXIMO, expiracao,
                        Esperados.texto(criadoEm), Esperados.texto(atualizadoEm)));
        return new ConsentimentoAutorizado(consentId, expiracao, criadoEm, atualizadoEm);
    }
}
