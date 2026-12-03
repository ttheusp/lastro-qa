package com.example.payments.initiation.domain;

import com.example.payments.initiation.domain.PaymentPolicy.ConsentSnapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAG-101 · CEN-01 a CEN-05 (unitário, regra pura em {@link PaymentPolicy#evaluate}). Gerado pela skill qa-automacao a
 * partir de qa/historias/PAG-101/plano.md, com aprovação PROVISÓRIA (validação da orquestração de 01/12/2026, a revisar
 * pelo mantenedor no MR de plano); o usuário pediu para seguir assim.
 *
 * <p>Automatizado só o que tem resultado definido. Ficaram de fora, "a confirmar":
 * <ul>
 *   <li>CEN-01: o código de recusa de REJECTED, REVOKED, EXPIRED e CONSUMED (P-5). Aqui só a recusa é verificada;</li>
 *   <li>CEN-02: consentimento que expira exatamente agora (P-6);</li>
 *   <li>CEN-03: valor igual ao máximo, 1.000,00 de 1.000,00 (P-1);</li>
 *   <li>CEN-05: moeda diferente de BRL (P-14);</li>
 *   <li>CEN-06 inteiro: precedência entre motivos (P-18).</li>
 * </ul>
 */
class PaymentPolicyTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String MAXIMO = "1000.00";

    private final PaymentPolicy policy = new PaymentPolicy(Clock.fixed(AGORA, ZoneOffset.UTC));

    @Nested
    @DisplayName("REGRA-2 e REGRA-3: valor do pagamento (consentimento autorizado, máximo de R$ 1.000,00)")
    class Valor {

        @ParameterizedTest(name = "{index}: valor {0} → aceito")
        @ValueSource(strings = {"0.01", "500.00", "999.99"})
        @DisplayName("Valor positivo abaixo do máximo do consentimento é aceito (CEN-03, CEN-04, CEN-05 com BRL)")
        void deveAceitarQuandoValorPositivoEAbaixoDoMaximo(String valor) {
            // dado
            var consentimento = autorizado(AGORA.plusSeconds(3600));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal(valor), "BRL", consentimento);

            // então
            assertThat(motivo).isEmpty();
        }

        @ParameterizedTest(name = "{index}: valor {0} → AMOUNT_ABOVE_CONSENT_LIMIT")
        @ValueSource(strings = {"1000.01", "1500.00"})
        @DisplayName("Valor acima do máximo do consentimento é recusado (CEN-03, CA-3)")
        void deveRecusarPorValorAcimaDoMaximoQuandoValorPassaDoMaximo(String valor) {
            // dado
            var consentimento = autorizado(AGORA.plusSeconds(3600));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal(valor), "BRL", consentimento);

            // então
            assertThat(motivo).contains(RejectionReason.AMOUNT_ABOVE_CONSENT_LIMIT);
        }

        @ParameterizedTest(name = "{index}: valor {0} → AMOUNT_NOT_POSITIVE")
        @ValueSource(strings = {"0.00", "-0.01"})
        @DisplayName("Valor zero ou negativo é recusado (CEN-04)")
        void deveRecusarPorValorNaoPositivoQuandoValorZeroOuNegativo(String valor) {
            // dado
            var consentimento = autorizado(AGORA.plusSeconds(3600));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal(valor), "BRL", consentimento);

            // então
            assertThat(motivo).contains(RejectionReason.AMOUNT_NOT_POSITIVE);
        }
    }

    @Nested
    @DisplayName("REGRA-1: consentimento autorizado e não expirado")
    class Consentimento {

        @Test
        @DisplayName("Consentimento autorizado que expira daqui a 1 segundo é aceito (CEN-02)")
        void deveAceitarQuandoConsentimentoExpiraUmSegundoDepoisDeAgora() {
            // dado
            var consentimento = autorizado(AGORA.plusSeconds(1));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal("500.00"), "BRL", consentimento);

            // então
            assertThat(motivo).isEmpty();
        }

        @Test
        @DisplayName("Consentimento autorizado vencido há 1 segundo é recusado por expiração (CEN-02)")
        void deveRecusarPorExpiracaoQuandoConsentimentoVenceuHaUmSegundo() {
            // dado
            var consentimento = autorizado(AGORA.minusSeconds(1));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal("500.00"), "BRL", consentimento);

            // então
            assertThat(motivo).contains(RejectionReason.CONSENT_EXPIRED);
        }

        @Test
        @DisplayName("Consentimento aguardando autorização é recusado como não autorizado (CEN-01, CA-2)")
        void deveRecusarPorNaoAutorizadoQuandoConsentimentoAguardandoAutorizacao() {
            // dado
            var consentimento = new ConsentSnapshot("consentimento-1", "AWAITING_AUTHORISATION", new BigDecimal(MAXIMO), AGORA.plusSeconds(3600));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal("500.00"), "BRL", consentimento);

            // então
            assertThat(motivo).contains(RejectionReason.CONSENT_NOT_AUTHORISED);
        }

        /** Parte definida do CEN-01: a recusa. O código devolvido em cada status aguarda a P-5 e não é verificado. */
        @ParameterizedTest(name = "{index}: consentimento {0} → recusado (código a confirmar, P-5)")
        @ValueSource(strings = {"REJECTED", "REVOKED", "EXPIRED", "CONSUMED"})
        @DisplayName("Consentimento rejeitado, revogado, expirado ou consumido é recusado (CEN-01; código a confirmar, P-5)")
        void deveRecusarQuandoConsentimentoEmStatusNaoUtilizavel(String status) {
            // dado
            var consentimento = new ConsentSnapshot("consentimento-1", status, new BigDecimal(MAXIMO), AGORA.plusSeconds(3600));

            // quando
            Optional<RejectionReason> motivo = policy.evaluate(new BigDecimal("500.00"), "BRL", consentimento);

            // então
            assertThat(motivo).as("pagamento recusado para consentimento %s", status).isPresent();
        }
    }

    private static ConsentSnapshot autorizado(Instant expiraEm) {
        return new ConsentSnapshot("consentimento-1", "AUTHORISED", new BigDecimal(MAXIMO), expiraEm);
    }
}
