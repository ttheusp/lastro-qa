---
historia: PAG-103
componente: payment-initiation-service
etapa: analise-de-risco
gerado-em: 2026-12-01
framework: 0.1.0
---
# Análise de risco – PAG-103 Cancelar pagamento pendente

> Gerado seguindo a skill `qa-analise-risco`. Fontes: `analise.md`, o mapa do sistema (`system-map/payments/mapa-gerado.md`) e o código de `payment-initiation-service`, `payment-status-processor` e `consent-service`.

## 1. O que a mudança toca

| Tipo | Item | Operação | Quem mais lê ou escreve (mapa) |
|---|---|---|---|
| Entidade | `Payment.status` (PENDING_SETTLEMENT → CANCELLED) | escreve | **payment-status-processor**, pelo Kafka (`settlement.result.v1`): PENDING_SETTLEMENT → SETTLED/REJECTED |
| API | `POST /payments/{id}/cancel` | expõe | — |
| Tópico | `payments.status-changed.v1` | produz | consumido por **consent-service**; também produzido por **payment-status-processor** |
| Banco | `payments-db.payment` | UPDATE por id (JPA) | **compartilhado** com o payment-status-processor (`sharedWith`) |

## 2. Checklist

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| RS-01 Outros escrevem a mesma entidade | **sim** | mapa (MAPA-005) + código (`PaymentStatusUpdater.apply`) | RISCO-1 |
| RS-02 Concorrência / lost update | **sim** | código: `Payment` sem `@Version`. O `UPDATE` do processor é `WHERE id = :id`, **sem condição de status** | RISCO-1 |
| RS-03 Idempotência da API | **sim** (comportamento a decidir) | código: o 2º cancelamento lança `InvalidPaymentTransitionException` → 409 | RISCO-4 · P-4 |
| RS-04 Evento duplicado (consumidor) | não se aplica ao cancelamento | — | O cancelamento não consome eventos |
| RS-05 Fora de ordem | **sim** | mapa: `payments.status-changed.v1` tem 2 produtores, e a ordem entre eles não é garantida | RISCO-5 |
| RS-06 Reprocessamento | não | — | — |
| RS-07 DLQ | não se aplica | — | — |
| RS-08 Regressão de estado | **sim** | código: o processor sobrescreve sem verificar o estado atual (CANCELLED → SETTLED) | RISCO-1 |
| RS-09 Retries / timeouts | não | — | O cancelamento não chama dependências |
| RS-10 Falha parcial | **sim** | código: `PaymentService.cancel` publica o evento **dentro da transação**, antes do commit | RISCO-3 |
| RS-11 Consistência eventual | não sei | — | Quanto tempo o consent-service leva para refletir o cancelamento? (P-7) |
| RS-12 Contrato | **sim** | código: `PaymentEventPublisher` serializa `amount` como `BigDecimal` (número JSON); o contrato `payments.status-changed.v1` exige string | RISCO-6 |
| RS-13 Downstream | **sim** | código: o `PaymentStatusChangedListener` do consent-service ignora CANCELLED. O consentimento único continua AUTHORISED | RISCO-7 · P-7 |
| RS-14 Upstream | **sim** | história / LAC-5: o arranjo **não é avisado** e pode liquidar mesmo assim | RISCO-2 · P-2 |
| RS-15 Dados existentes | não | — | — |
| RS-16 Falha não crítica | não sei | — | A falha ao publicar o evento deve impedir o cancelamento? (P-9) |
| PF-01 a PF-08 | não | código | Busca por PK, sem listagem |
| PF-09 Transação longa / chamada externa dentro da transação | **sim** (baixo) | código: envio ao Kafka dentro de `@Transactional` | Coberto pelo RISCO-3 |

## 3. Riscos

| ID | O que pode dar errado | Cenário que dispara | Checklist | Fonte | I × P | Prioridade | Tratamento sugerido | Perguntas |
|---|---|---|---|---|---|---|---|---|
| RISCO-1 | **Um pagamento cancelado vira liquidado ou rejeitado** (sobrescrita e regressão de estado) | O cliente cancela, e o resultado do arranjo chega antes ou depois, ou ao mesmo tempo | RS-01, RS-02, RS-08 | mapa + código | 3 × 3 = **9** | alta | Integrado: cancelamento e liquidação concorrentes. Funcional: liquidação depois do cancelamento. E2E na jornada JOR-002 | P-2, P-3 |
| RISCO-2 | O arranjo liquida um pagamento que o cliente já cancelou (o dinheiro se move) | O cancelamento não é comunicado ao arranjo | RS-14 | história + código | 3 × 3 = **9** | alta | Pergunta ao PO (P-2). Integração entre sistemas em uat, quando houver uma regra | P-2 |
| RISCO-3 | Evento de cancelamento publicado para um pagamento que **não** foi cancelado (rollback depois do envio) | Falha no commit depois de `events.statusChanged` | RS-10, PF-09 | código | 3 × 1 = 3 | média | Integrado: forçar falha no commit e verificar que nenhum evento saiu | P-9 |
| RISCO-4 | O cliente faz retry do cancelamento (timeout) e recebe 409, entendendo que falhou | Requisição repetida | RS-03 | código | 2 × 2 = 4 | média | Funcional: cancelar duas vezes e verificar a resposta definida | P-4 |
| RISCO-5 | Consumidores recebem CANCELLED e SETTLED do mesmo pagamento em ordem invertida | Dois produtores no mesmo tópico, sem coordenação | RS-05 | mapa | 2 × 2 = 4 | média | Integrado no consumidor (consent-service): eventos fora de ordem | P-3 |
| RISCO-6 | Consumidores quebram com `amount` numérico | Qualquer cancelamento publicado | RS-12 | código + contrato | 3 × 3 = **9** | alta | **Contrato** (produtor): o evento de cancelamento valida contra o schema | — |
| RISCO-7 | O consentimento único continua AUTHORISED depois do cancelamento (pode ser o desejado ou não) | Cancelar um pagamento de consentimento SINGLE | RS-13 | código | 2 × 3 = 6 | alta | Depende da P-7. Integrado no consent-service quando houver resposta | P-7 |

## 4. Performance

Nada relevante: operação por chave primária. Não é preciso envolver o centro de performance.

## 5. Divergências entre o mapa e o código

- O mapa declara `concurrencyControl: unknown`. O código mostra que **não há controle** (sem `@Version`, `UPDATE` sem condição). Atualize o mapa para `none` no mesmo MR, para o risco ficar explícito.
- O mapa declara `cancelPayment.idempotency: unknown`. O código mostra que **não é idempotente** (409 na repetição).

## 6. Suposições, lacunas e perguntas

- **Suposições:** nenhuma. Os riscos verificados no código citam o arquivo.
- **Lacunas:** RS-11 e RS-16 dependem de resposta.
- **Perguntas novas:** P-9 (PO + dev): se a publicação do evento falhar, o cancelamento deve ser desfeito ou mantido (com reenvio do evento)?
