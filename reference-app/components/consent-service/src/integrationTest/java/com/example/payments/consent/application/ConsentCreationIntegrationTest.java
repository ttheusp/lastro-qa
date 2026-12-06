package com.example.payments.consent.application;

import com.example.payments.consent.ConsentServiceApplication;
import com.example.payments.consent.api.ConsentResponse;
import com.example.payments.consent.domain.Consent;
import com.example.payments.consent.domain.ConsentType;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-101 · CEN-36 (integrado: consent-service + PostgreSQL). O cenário é da PAG-101 (RISCO-8, expiração deslocada pelo
 * fuso), mas o risco mora no consent-service: o plano o coloca aqui, e o time do consent-service precisa ser avisado
 * (P-22). Gerado pela skill qa-automacao a partir de qa/historias/PAG-101/plano.md.
 *
 * <p><b>Aprovação PROVISÓRIA:</b> o plano da PAG-101 está {@code em-aprovacao}, com aprovação provisória dada na
 * validação da orquestração de 01/12/2026, a revisar pelo mantenedor no MR de plano (ADR-0015). O usuário pediu para
 * automatizar assim, com a aprovação provisória.
 *
 * <p>O plano usa 31/12/2026 10:00 em -03:00 como exemplo. O teste usa o mesmo horário e offset numa data relativa ao
 * "agora" (daqui a 30 dias, T-15), para não depender do calendário. A consulta é a de {@code GET /consents/{id}}:
 * {@link ConsentService#get} + {@link ConsentResponse}, serializado pelo {@link JsonMapper} da própria aplicação.
 */
@IntegrationTest(classes = ConsentServiceApplication.class)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class ConsentCreationIntegrationTest {

    private static final String UUID = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

    @Autowired
    ConsentService service;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    @Tag("defeito-PAG-101-D7") // o offset é descartado (ConsentService.java:31) e o horário local volta como UTC (ConsentResponse.java:25)
    @Tag("expoe-bug-plantado")
    @Tag("PAG-101")
    @DisplayName("REGRA-1: consentimento criado com expiração em -03:00 é consultado com o mesmo instante em UTC")
    void deveDevolverMesmoInstanteDeExpiracaoQuandoCriadoComOffsetDiferenteDeUtc() {
        // dado: 10:00 em -03:00 daqui a 30 dias = 13:00Z do mesmo dia
        LocalDate dia = LocalDate.now(ZoneOffset.UTC).plusDays(30);
        OffsetDateTime expiracao = OffsetDateTime.of(dia, LocalTime.of(10, 0), ZoneOffset.ofHours(-3));
        Instant mesmoInstanteEmUtc = expiracao.toInstant();
        Instant inicio = Instant.now();

        // quando
        Consent criado = service.create(ConsentType.SINGLE, new BigDecimal("1000.00"), expiracao);
        String consentId = criado.getId();
        String consulta = jsonMapper.writeValueAsString(ConsentResponse.from(service.get(consentId)));

        // então: o documento inteiro; o instante da expiração é o mesmo, em UTC
        assertThat(consentId).matches(UUID);
        assertThatJson(consulta)
                .withMatcher("instanteDoTeste", instanteEntre(inicio))
                .isEqualTo("""
                        {
                          "consentId": "%s",
                          "type": "SINGLE",
                          "status": "AWAITING_AUTHORISATION",
                          "maxAmountPerPayment": "1000.00",
                          "expirationDateTime": "%s",
                          "createdAt": "${json-unit.matches:instanteDoTeste}",
                          "updatedAt": "${json-unit.matches:instanteDoTeste}"
                        }
                        """.formatted(consentId, mesmoInstanteEmUtc));
    }

    /** Data-hora ISO-8601 em UTC (sufixo Z) dentro da janela do teste (T-06). */
    private static Matcher<Object> instanteEntre(Instant inicio) {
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
