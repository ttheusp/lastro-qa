# PAG-104 – Marcar consentimento único como consumido

**Tipo:** História · **Componente:** consent-service · **Épico:** Pagamentos com consentimento

## Descrição

**Como** cliente,
**quero** que um consentimento de pagamento único não possa ser usado de novo depois do pagamento,
**para** ter certeza de que não serei cobrado duas vezes.

## Regras

1. Um consentimento **único** é **consumido** quando o seu pagamento é **liquidado**.
2. Um consentimento consumido não pode ser usado para novos pagamentos.
3. Um consentimento recorrente nunca é consumido. Ele vale até expirar ou ser revogado.

## Critérios de aceite

```gherkin
Cenário: Consumir consentimento único
  Dado um consentimento único autorizado
  E um pagamento iniciado com esse consentimento
  Quando o pagamento é liquidado
  Então o consentimento fica com status "Consumido"

Cenário: Consentimento recorrente não é consumido
  Dado um consentimento recorrente autorizado
  E um pagamento iniciado com esse consentimento
  Quando o pagamento é liquidado
  Então o consentimento continua com status "Autorizado"
```

## Definições técnicas

- O consent-service consome `payments.status-changed.v1` (evento com `paymentId`, `consentId`, `status`).
- Quando o status é `SETTLED` e o consentimento é do tipo `SINGLE`, o status vira `CONSUMED`.
