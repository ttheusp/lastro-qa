---
historia: <CHAVE>
componente: <componente>
etapa: analise-de-risco
gerado-em: <AAAA-MM-DD>
framework: 1.0.0
---
# Análise de risco – <CHAVE> <título>

## 1. O que a mudança toca

| Tipo | Item | Operação | Quem mais lê ou escreve (mapa) |
|---|---|---|---|
| Entidade | Payment.status | escreve PENDING_SETTLEMENT → CANCELLED | payment-status-processor (Kafka, settlement.result.v1) |
| API | POST /payments/{id}/cancel | expõe | — |
| Tópico | payments.status-changed.v1 | produz | consent-service (consome) |

## 2. Checklist

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| RS-01 Outros leem ou escrevem a mesma entidade | sim | mapa + código (`ReservaDeEstoqueJob.java:57`) | RISCO-1 |
| RS-02 Concorrência / lost update | não sei | mapa (`concurrencyControl: unknown`) | P-4 |
| … | | | |
| PF-01 Índices | não | código (migração V2) | consulta usa a PK |

## 3. Riscos

| ID | O que pode dar errado | Cenário que dispara | Checklist | Fonte | I × P | Prioridade | Tratamento sugerido | Perguntas |
|---|---|---|---|---|---|---|---|---|
| RISCO-1 | Um pagamento cancelado vira liquidado | O cancelamento e o resultado do arranjo chegam quase juntos | RS-01, RS-02, RS-08 | mapa + código | 3 × 3 = 9 | alta | Integrado com as duas escritas concorrentes + funcional "liquidação depois do cancelamento" | P-3 |

## 4. Performance

- <achados PF> · Envolver o centro de performance: <sim (motivo) | não>

## 5. Divergências entre o mapa e o código

- <ex.: o código publica X, que não está no component.yaml>

## 6. Suposições, lacunas e perguntas

- **Suposições:** …
- **Lacunas:** …
- **Perguntas:** P-n (para quem): …
