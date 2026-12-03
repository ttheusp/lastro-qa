# PAG-102 – Processar o resultado da liquidação

**Tipo:** História · **Componente:** payment-status-processor · **Épico:** Pagamentos com consentimento

## Descrição

**Como** empresa iniciadora,
**quero** que o status do pagamento reflita o resultado informado pelo arranjo de liquidação,
**para** saber se recebi ou não.

## Regras

1. O arranjo informa o resultado da liquidação: **liquidado** ou **rejeitado**, com o motivo da rejeição.
2. Quando o arranjo informar liquidado, o pagamento passa a **liquidado**, com a data e a hora da liquidação.
3. Quando o arranjo informar rejeitado, o pagamento passa a **rejeitado**, com o motivo.
4. Toda mudança de status deve ser comunicada (ver PAG-101, regra 6).

## Critérios de aceite

```gherkin
Cenário: Pagamento liquidado
  Dado um pagamento pendente de liquidação
  Quando o arranjo informa que o pagamento foi liquidado
  Então o pagamento fica com status "Liquidado"
  E a mudança de status é publicada

Cenário: Pagamento rejeitado pelo arranjo
  Dado um pagamento pendente de liquidação
  Quando o arranjo informa que o pagamento foi rejeitado por saldo insuficiente
  Então o pagamento fica com status "Rejeitado" e motivo "Saldo insuficiente"
  E a mudança de status é publicada
```

## Definições técnicas

- Consome o tópico `settlement.result.v1` (JSON) com: `eventId`, `paymentId`, `result` (`SETTLED` | `REJECTED`), `reason`, `settledAt`.
- Atualiza o pagamento diretamente no `payments-db` (o mesmo banco do payment-initiation-service).
- Publica `payments.status-changed.v1`.
- Os eventos que não puderem ser processados vão para `settlement.result.v1.dlq`.
