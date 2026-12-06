---
id: exemplos
camada: nucleo
descricao: Índice dos exemplos bons e ruins de código de teste, no domínio fictício de pagamentos com consentimento.
---
# Exemplos bons e ruins

Os exemplos usam o domínio fictício da aplicação de referência:

- `Payment`, `PaymentStatus` (`PENDING_SETTLEMENT`, `SETTLED`, `REJECTED`, `CANCELLED`);
- `Consent`, `ConsentStatus` (`AWAITING_AUTHORISATION`, `AUTHORISED`, `REJECTED`, `REVOKED`, `EXPIRED`, `CONSUMED`);
- `PaymentPolicy`, `PaymentService`, `PaymentRepository`, `ConsentClient`, `SettlementClient`;
- tópicos `payments.created.v1` e `settlement.result.v1`.

> **Situação:** escritos na Fase 2, antes do código da aplicação de referência. As APIs do kit (`@IntegrationTest`, `@UsesInfra`, `EventStreamTestSupport`) são os **esboços** dos ADRs 0009 e 0010. Os arquivos 01 e 04 usam um segundo domínio fictício, de **cotação de frete**, para não repetir a aplicação de referência. Na Fase 4, cada exemplo bom será substituído pelo teste real aprovado da aplicação de referência (briefing 10: "os aprovados viram os exemplos de referência").

| Arquivo | Regras |
|---|---|
| [01-asercoes.md](01-asercoes.md) | T-05, T-06, T-07, T-24, T-27, RV-12, RV-13, RV-23 |
| [02-assincronia-e-tempo.md](02-assincronia-e-tempo.md) | T-14, T-15, T-16 |
| [03-dados-e-isolamento.md](03-dados-e-isolamento.md) | T-03, T-11, T-12, T-13 |
| [04-dubles.md](04-dubles.md) | T-08, T-09, T-10, T-25, RV-15, RV-21 |
| [05-legibilidade-e-parametrizacao.md](05-legibilidade-e-parametrizacao.md) | T-01, T-02, T-17, T-18 |
| [06-riscos-sistemicos.md](06-riscos-sistemicos.md) | RS-01, RS-02, RS-04, RS-05, RS-08 |
| [07-contrato-no-produtor.md](07-contrato-no-produtor.md) | RV-27, ADR-0008 |
