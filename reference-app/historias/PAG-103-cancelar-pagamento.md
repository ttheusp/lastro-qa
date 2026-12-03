# PAG-103 – Cancelar pagamento pendente

**Tipo:** História · **Componente:** payment-initiation-service · **Épico:** Pagamentos com consentimento

## Descrição

**Como** empresa iniciadora,
**quero** cancelar um pagamento que ainda não foi liquidado,
**para** desfazer uma venda cancelada pelo cliente.

## Regras

1. Só é possível cancelar pagamento **pendente de liquidação**.
2. O cancelamento deve ser solicitado antes do **horário de corte** do arranjo.
3. Pagamento liquidado ou rejeitado não pode ser cancelado.
4. O cancelamento deve ser comunicado (ver PAG-101, regra 6).

## Critérios de aceite

```gherkin
Cenário: Cancelar pagamento pendente
  Dado um pagamento pendente de liquidação
  Quando a empresa cancela o pagamento
  Então o pagamento fica com status "Cancelado"
  E a mudança de status é publicada

Cenário: Cancelar pagamento já liquidado
  Dado um pagamento liquidado
  Quando a empresa tenta cancelar o pagamento
  Então o cancelamento é recusado
```

## Definições técnicas

- `POST /payments/{id}/cancel`.
- Status final: `CANCELLED`.
- Publica `payments.status-changed.v1`.
