# PAG-105 – Consultar os pagamentos de um consentimento

**Tipo:** História · **Componente:** payment-initiation-service · **Épico:** Pagamentos com consentimento

## Descrição

**Como** empresa iniciadora,
**quero** consultar todos os pagamentos feitos com um consentimento,
**para** conciliar as minhas vendas.

## Regras

1. A consulta retorna todos os pagamentos do consentimento informado.
2. Os pagamentos mais recentes aparecem primeiro.
3. É possível filtrar por status.

## Critérios de aceite

```gherkin
Cenário: Listar pagamentos de um consentimento
  Dado um consentimento recorrente com 3 pagamentos
  Quando a empresa consulta os pagamentos do consentimento
  Então os 3 pagamentos são retornados do mais recente para o mais antigo

Cenário: Filtrar por status
  Dado um consentimento com 2 pagamentos liquidados e 1 cancelado
  Quando a empresa consulta os pagamentos liquidados do consentimento
  Então 2 pagamentos são retornados
```

## Definições técnicas

- `GET /payments?consentId={id}&status={status}`.
- A resposta é uma lista de pagamentos, no mesmo formato de `GET /payments/{id}`.
