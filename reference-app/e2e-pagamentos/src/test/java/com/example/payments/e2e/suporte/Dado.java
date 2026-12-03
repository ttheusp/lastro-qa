package com.example.payments.e2e.suporte;

import io.restassured.response.Response;
import qa.framework.kit.evidence.EvidenceRecorder;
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

    /** Cria e autoriza um consentimento único de R$ 1.000,00, registrando os passos e o estado real (GET) na evidência. */
    public static ConsentimentoAutorizado consentimentoUnicoAutorizado(EvidenceRecorder evidence) {
        String expiracao = Instant.now().plus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS).toString();
        String corpo = """
                { "type": "SINGLE", "maxAmountPerPayment": "%s", "expirationDateTime": "%s" }
                """.formatted(VALOR_MAXIMO, expiracao);
        evidence.input("massa: consentimento único (POST /consents)", ComoEvidencia.requisicao("POST", "/consents", null, corpo));
        Instant inicio = Instant.now();

        Response[] criado = new Response[1];
        evidence.step("Dado um consentimento único, com valor máximo de R$ 1.000,00, criado pela empresa",
                        () -> criado[0] = ApiDoAmbiente.criarConsentimento(corpo))
                .state("consent-service: resposta de POST /consents", ComoEvidencia.resposta(criado[0]));
        assertThat(criado[0].statusCode()).isEqualTo(201);
        String consentId = campo(criado[0].asString(), "consentId");
        assertThatJson(criado[0].asString())
                .withMatcher("uuid", Esperados.uuid()).withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.UUID, "SINGLE", "AWAITING_AUTHORISATION", VALOR_MAXIMO, expiracao,
                        Esperados.AGORA, Esperados.AGORA));
        evidence.verified("O consent-service criou o consentimento (HTTP 201) aguardando autorização, com o corpo inteiro "
                + "esperado: id UUID, tipo SINGLE, máximo 1000.00, expiração enviada e createdAt/updatedAt na janela do teste");

        Response[] autorizado = new Response[1];
        Response[] consultado = new Response[1];
        evidence.step("E o cliente autoriza o consentimento", () -> {
                    autorizado[0] = ApiDoAmbiente.autorizarConsentimento(consentId);
                    consultado[0] = ApiDoAmbiente.consultarConsentimento(consentId);
                })
                .state("consent-service: resposta de POST /consents/{id}/authorise", ComoEvidencia.resposta(autorizado[0]))
                .state("consent-service: consent (GET /consents/{id})", ComoEvidencia.resposta(consultado[0]));
        assertThat(autorizado[0].statusCode()).isEqualTo(200);
        // o POST traz o instante com a precisão da JVM (nanos) e a consulta, a do banco (micros): mesma data (ver Acoes.emMicrossegundos)
        String criadoEm = Acoes.emMicrossegundos(campo(criado[0].asString(), "createdAt"));
        String atualizadoEm = Acoes.emMicrossegundos(campo(autorizado[0].asString(), "updatedAt"));
        assertThatJson(autorizado[0].asString())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentId), "SINGLE", "AUTHORISED", VALOR_MAXIMO, expiracao,
                        Esperados.AGORA, Esperados.AGORA));
        assertThat(Acoes.emMicrossegundos(campo(autorizado[0].asString(), "createdAt"))).isEqualTo(criadoEm);
        assertThat(consultado[0].statusCode()).isEqualTo(200);
        assertThatJson(consultado[0].asString())
                .isEqualTo(Esperados.consentimento(Esperados.texto(consentId), "SINGLE", "AUTHORISED", VALOR_MAXIMO, expiracao,
                        Esperados.texto(criadoEm), Esperados.texto(atualizadoEm)));
        evidence.verified("O consentimento " + consentId + " está AUTHORISED (HTTP 200), com o corpo inteiro igual na "
                + "resposta da autorização e na consulta, e createdAt preservado");
        return new ConsentimentoAutorizado(consentId, expiracao, criadoEm, atualizadoEm);
    }
}
