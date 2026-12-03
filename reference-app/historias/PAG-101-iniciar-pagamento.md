# PAG-101 – Iniciar pagamento com consentimento

**Tipo:** História · **Componente:** payment-initiation-service · **Épico:** Pagamentos com consentimento

## Descrição

**Como** empresa iniciadora,
**quero** iniciar um pagamento usando um consentimento autorizado pelo cliente,
**para** receber pela venda sem que o cliente precise acessar o app da instituição.

## Regras

1. Só é possível iniciar pagamento com um consentimento **autorizado** e **não expirado**.
2. O valor do pagamento não pode exceder o **valor máximo** do consentimento.
3. O valor do pagamento deve ser maior que zero.
4. Ao ser criado, o pagamento é enviado para liquidação e fica **pendente de liquidação**.
5. A empresa iniciadora pode reenviar a mesma solicitação em caso de falha de comunicação, **sem gerar pagamento duplicado**.
6. A empresa iniciadora deve ser avisada de toda mudança de status do pagamento.

## Critérios de aceite

```gherkin
Cenário: Iniciar pagamento com sucesso
  Dado um consentimento autorizado com valor máximo de R$ 1.000,00
  Quando a empresa inicia um pagamento de R$ 500,00
  Então o pagamento é criado com status "Pendente de liquidação"
  E o pagamento é enviado para o arranjo de liquidação

Cenário: Consentimento não autorizado
  Dado um consentimento aguardando autorização
  Quando a empresa inicia um pagamento
  Então o pagamento é recusado

Cenário: Valor acima do permitido
  Dado um consentimento autorizado com valor máximo de R$ 1.000,00
  Quando a empresa inicia um pagamento de R$ 1.500,00
  Então o pagamento é recusado
```

## Definições técnicas

- `POST /payments`, com o header `Idempotency-Key`. Corpo: `consentId`, `amount`, `currency`, `creditor` (nome e conta).
- O consentimento é consultado no consent-service (`GET /consents/{id}`).
- A liquidação é solicitada ao arranjo (`POST /settlements` no settlement-simulator). O arranjo responde `202` e informa o resultado depois, pelo tópico `settlement.result.v1`.
- Toda mudança de status do pagamento publica `payments.status-changed.v1`.
- Persistência em PostgreSQL (`payments-db`).
- Status: `PENDING_SETTLEMENT`, `SETTLED`, `REJECTED`, `CANCELLED`.
