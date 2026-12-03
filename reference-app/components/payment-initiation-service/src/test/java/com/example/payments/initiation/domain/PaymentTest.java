package com.example.payments.initiation.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PAG-103 · CEN-02 (transição de estados, unitário). Gerado pela skill qa-automacao a partir do plano com aprovação
 * PROVISÓRIA (validação noturna de 01/12/2026).
 *
 * <p>Achado de desenho: a entidade não modela SETTLED/REJECTED (quem grava é o payment-status-processor, por SQL),
 * então a recusa a partir desses estados é coberta no funcional (CEN-03), não aqui.
 */
class PaymentTest {

    private final Instant agora = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    @DisplayName("Pagamento pendente de liquidação passa para cancelado")
    void deveCancelarQuandoPendenteDeLiquidacao() {
        // dado
        Payment pagamento = Payment.pending("chave", "consentimento", new BigDecimal("150.00"), "BRL", "Loja", "0001-1", agora);

        // quando
        pagamento.cancel(agora.plusSeconds(5));

        // então
        assertThat(pagamento.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(pagamento.getUpdatedAt()).isEqualTo(agora.plusSeconds(5));
        assertThat(pagamento.getCreatedAt()).isEqualTo(agora);
    }

    @Test
    @DisplayName("Pagamento já cancelado não pode ser cancelado de novo")
    void deveRecusarQuandoJaCancelado() {
        // dado
        Payment pagamento = Payment.pending("chave", "consentimento", new BigDecimal("150.00"), "BRL", "Loja", "0001-1", agora);
        pagamento.cancel(agora);

        // quando / então
        assertThatThrownBy(() -> pagamento.cancel(agora.plusSeconds(1)))
                .isInstanceOf(InvalidPaymentTransitionException.class)
                .hasMessage("Pagamento %s não pode passar de CANCELLED para CANCELLED".formatted(pagamento.getId()));
        assertThat(pagamento.getUpdatedAt()).isEqualTo(agora);
    }

    // PAG-101 · CEN-07 (partição de equivalência, unitário): estado inicial do pagamento criado. Gerado pela skill
    // qa-automacao a partir de qa/historias/PAG-101/plano.md, com aprovação PROVISÓRIA (validação da orquestração de
    // 01/12/2026, a revisar pelo mantenedor); o usuário pediu para seguir assim.

    private static final String UUID_V4 = "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$";

    /** Campos esperados de um pagamento recém-criado (mesmos nomes da entidade, para a comparação recursiva, T-06). */
    private record PagamentoEsperado(String consentId, BigDecimal amount, String currency, String creditorName,
                                     String creditorAccount, PaymentStatus status, String statusReason,
                                     String idempotencyKey, Instant settledAt, Instant createdAt, Instant updatedAt) { }

    @Test
    @DisplayName("Pagamento novo fica pendente de liquidação, com as datas do relógio e o identificador fim a fim em UTC")
    void deveCriarPendenteDeLiquidacaoQuandoPagamentoNovo() {
        // dado: 23:59:30 de 01/12 em -03:00 = 02:59:30 de 02/12 em UTC (prova que o identificador usa UTC)
        Instant instante = Instant.parse("2026-12-02T02:59:30.123456Z");

        // quando
        Payment pagamento = Payment.pending("chave-1", "consentimento-1", new BigDecimal("500.00"), "BRL", "Loja Exemplo",
                "0001-12345-6", instante);

        // então: o objeto inteiro; os dois campos gerados têm verificação própria
        assertThat(pagamento).usingRecursiveComparison()
                .ignoringFields("id", "endToEndId")
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .isEqualTo(new PagamentoEsperado("consentimento-1", new BigDecimal("500.00"), "BRL", "Loja Exemplo",
                        "0001-12345-6", PaymentStatus.PENDING_SETTLEMENT, null, "chave-1", null, instante, instante));
        assertThat(pagamento.getId()).matches(UUID_V4);
        assertThat(pagamento.getEndToEndId())
                .as("E + 8 dígitos + yyyyMMddHHmm em UTC + 11 alfanuméricos maiúsculos")
                .hasSize(32)
                .matches("^E\\d{8}202612020259[0-9A-Z]{11}$");
    }

    @Test
    @DisplayName("Cada pagamento novo recebe um identificador próprio")
    void deveGerarIdentificadorNovoQuandoCriaOutroPagamento() {
        // dado
        Payment primeiro = Payment.pending("chave-1", "consentimento-1", new BigDecimal("500.00"), "BRL", "Loja", "0001-1", agora);

        // quando
        Payment segundo = Payment.pending("chave-1", "consentimento-1", new BigDecimal("500.00"), "BRL", "Loja", "0001-1", agora);

        // então
        assertThat(segundo.getId()).matches(UUID_V4).isNotEqualTo(primeiro.getId());
    }
}
