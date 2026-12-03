# PAG-100 – Criar e autorizar consentimento de pagamento

**Tipo:** História · **Componente:** consent-service · **Épico:** Pagamentos com consentimento

## Descrição

**Como** cliente da instituição,
**quero** autorizar previamente que uma empresa inicie pagamentos em meu nome,
**para** pagar compras sem digitar os dados da conta a cada vez.

## Regras

1. O consentimento é criado pela empresa iniciadora e começa **aguardando autorização** do cliente.
2. O consentimento tem um tipo: **único** (um pagamento) ou **recorrente** (vários pagamentos).
3. O consentimento define o **valor máximo por pagamento**, maior que zero.
4. O consentimento tem uma **data de expiração**. Depois dela, não pode mais ser usado.
5. Um consentimento aguardando autorização que não for autorizado em **5 minutos** deve ser considerado expirado.
6. Só o cliente pode autorizar ou rejeitar o consentimento.
7. O cliente pode **revogar** um consentimento autorizado a qualquer momento.
8. Um consentimento rejeitado, revogado, expirado ou consumido não pode voltar a ser utilizável.

## Critérios de aceite

```gherkin
Cenário: Criar consentimento
  Dado uma empresa iniciadora
  Quando ela cria um consentimento recorrente com valor máximo de R$ 1.000,00 e expiração em 30 dias
  Então o consentimento é criado com status "Aguardando autorização"

Cenário: Autorizar consentimento
  Dado um consentimento aguardando autorização
  Quando o cliente autoriza o consentimento
  Então o consentimento fica com status "Autorizado"

Cenário: Revogar consentimento
  Dado um consentimento autorizado
  Quando o cliente revoga o consentimento
  Então o consentimento fica com status "Revogado"
```

## Definições técnicas

- `POST /consents` cria o consentimento. `POST /consents/{id}/authorise`, `POST /consents/{id}/reject` e `POST /consents/{id}/revoke` mudam o status. `GET /consents/{id}` consulta.
- Status: `AWAITING_AUTHORISATION`, `AUTHORISED`, `REJECTED`, `REVOKED`, `EXPIRED`, `CONSUMED`.
- Persistência em PostgreSQL (`consents-db`).
- O valor máximo é monetário, em BRL.
