---
historia: PAG-103
componente: payment-initiation-service
status: aprovado                # aprovado pelo mantenedor em 02/12/2026 (na conversa; sem MR de plano no repositório local)
versao: 1
autores: [agente (validação noturna da Fase 4)]
aprovacao:
  mr: ""
  aprovadores: [mantenedor]
  data: "2026-12-02"
framework: 0.1.0
---
# Plano de testes – PAG-103 Cancelar pagamento pendente

## 1. Escopo

- **Cobre** o cancelamento pela API (`POST /payments/{id}/cancel`), o evento publicado e os efeitos sistêmicos do cancelamento.
- **Os efeitos estão em outros componentes:** a liquidação concorrente (payment-status-processor) e o consentimento (consent-service). Os cenários desses componentes estão marcados com o componente onde moram.
- **Não cobre:** a autenticação e a permissão. A aplicação de referência não tem autenticação hoje (P-6). Fica como lacuna justificada.

## 2. Rastreabilidade

| Origem | Texto resumido | Riscos | Cenários | Camadas | Situação |
|---|---|---|---|---|---|
| REGRA-1 | Só cancela pendente | RISCO-1 | CEN-01, CEN-02, CEN-07 | unitário, funcional | coberto |
| REGRA-2 | Antes do horário de corte | — | CEN-05 | unitário, funcional | **parcial: resultado a confirmar (P-1). O código atual não verifica horário de corte (lacuna de implementação)** |
| REGRA-3 | Liquidado ou rejeitado não cancela | RISCO-1 | CEN-02, CEN-03 | unitário, funcional | coberto |
| REGRA-4 | Cancelamento comunicado | RISCO-3, RISCO-6 | CEN-06, CEN-10, CEN-12 | funcional, contrato, integrado | coberto (aviso ao arranjo: a confirmar, P-2) |
| CA-1 | Cancelar pendente → Cancelado + publicado | — | CEN-01, CEN-06 | funcional | coberto |
| CA-2 | Cancelar liquidado → recusado | — | CEN-03 | funcional | coberto |
| — (lacuna) | Cancelar já cancelado | RISCO-4 | CEN-04, CEN-13 | funcional | resultado a confirmar (P-4) |
| LAC-3 → REGRA-1 | Pagamento inexistente: um pagamento que não existe não está pendente (ligada à REGRA-1 por decisão do mantenedor (02/12/2026)) | — | CEN-07 | funcional | coberto |
| — (lacuna) | Autenticação e permissão | — | CEN-08 | — | **não coberto: não existe autenticação na aplicação de referência (P-6)** |

## 3. Riscos (de `riscos.md`)

| ID | Checklist | I × P | Resumo | Tratamento |
|---|---|---|---|---|
| RISCO-1 | RS-01, RS-02, RS-08 | 9 (alta) | Cancelado vira liquidado | CEN-09, CEN-11, CEN-16 |
| RISCO-2 | RS-14 | 9 (alta) | O arranjo liquida um pagamento cancelado | Pergunta P-2 + CEN-16 (E2E observa o comportamento) |
| RISCO-6 | RS-12 | 9 (alta) | `amount` numérico no evento | CEN-10 |
| RISCO-7 | RS-13 | 6 (alta) | O consentimento único continua utilizável | CEN-15 |
| RISCO-3 | RS-10, PF-09 | 3 (média) | Evento sem cancelamento efetivado | CEN-12 |
| RISCO-4 | RS-03 | 4 (média) | Retry do cancelamento devolve 409 | CEN-13 |
| RISCO-5 | RS-05 | 4 (média) | CANCELLED e SETTLED fora de ordem | CEN-14 |

## 4. Cenários por camada

| ID | Cenário | Técnica | Camada | Por que esta camada | Zephyr (título) | Status Zephyr |
|---|---|---|---|---|---|---|
| CEN-01 | Cancelar pagamento pendente → 200, corpo inteiro com `status: CANCELLED`, `updatedAt` na janela do teste | transicao-estados | funcional | Caixa-preta pela API: status HTTP + corpo + persistência | `[payment-initiation-service] POST /payments/{id}/cancel - Pagamento pendente fica cancelado` | candidato |
| CEN-02 | `Payment.cancel`: de PENDING_SETTLEMENT → CANCELLED; de SETTLED, REJECTED ou CANCELLED → `InvalidPaymentTransitionException` | transicao-estados | unitário | Regra pura da entidade: barata, cobre todas as transições | — | — |
| CEN-03 | Cancelar pagamento **liquidado** ou **rejeitado** → 409 `INVALID_STATUS_TRANSITION`, corpo de erro inteiro, status inalterado no banco | transicao-estados, negativo-robustez | funcional | O comportamento visível da recusa é contratual | `[payment-initiation-service] POST /payments/{id}/cancel - Cancelamento recusado para pagamento finalizado` | candidato |
| CEN-04 | Cancelar pagamento **já cancelado** → **a confirmar (P-4)**: 409 ou sucesso idempotente | transicao-estados | funcional | Mesmo motivo do CEN-03 | `[payment-initiation-service] POST /payments/{id}/cancel - <a confirmar P-4>` | candidato |
| CEN-05 | Horário de corte: antes, exatamente no corte e depois → **a confirmar (P-1)** | valor-limite | unitário (regra com `Clock`) + funcional (1 representante) | A regra temporal é barata no unitário; o funcional prova o erro na API | `[payment-initiation-service] POST /payments/{id}/cancel - <a confirmar P-1>` | candidato |
| CEN-06 | Cancelamento publica `payments.status-changed.v1` com chave = paymentId, `status: CANCELLED` e headers `eventId`, `eventType`, `eventVersion` | transicao-estados | funcional | Efeito observável pelo evento (caixa-preta) | Incluído no caso do CEN-01 como step "e a mudança é publicada" | candidato |
| CEN-07 | Cancelar pagamento inexistente → 404 `PAYMENT_NOT_FOUND`, corpo inteiro | negativo-robustez | funcional | Comportamento da API | `[payment-initiation-service] POST /payments/{id}/cancel - Pagamento inexistente não encontrado` | candidato |
| CEN-08 | Sem autenticação ou sem permissão | negativo-robustez | — | Não existe autenticação (P-6) | — | — |
| CEN-09 | Cancelamento e liquidação **concorrentes** (duas escritas em paralelo no banco real): o estado final é um só e consistente com as respostas, sem sobrescrita → regra de quem vence **a confirmar (P-3)** | risco | integrado (initiation + banco) | O risco está no UPDATE concorrente real. Mock não reproduz | — (integrado não é cadastrado) | — |
| CEN-10 | O evento de cancelamento é válido contra `contracts/events/payments.status-changed.v1.schema.json` e igual ao exemplo (campos dinâmicos verificados) | risco (contrato) | contrato | Serialização real × contrato (pega `amount` numérico) | `[payment-initiation-service] WRITE payments.status-changed.v1 - Evento de cancelamento conforme contrato` | candidato |
| CEN-11 | **No payment-status-processor:** pagamento CANCELLED no banco + `settlement.result.v1` SETTLED → continua CANCELLED, e nenhum `status-changed` SETTLED é publicado → **a confirmar (P-2/P-3)** | risco, transicao-estados | integrado (processor + banco + Kafka) | O risco mora no UPDATE do processor | — | — |
| CEN-12 | Falha no commit depois do envio do evento → nenhum evento de cancelamento publicado | risco | integrado | Exige forçar a falha transacional com infra real | — | — |
| CEN-13 | Retry do cancelamento (mesma requisição 2×) → resposta definida em P-4 e um único evento publicado | negativo-robustez | funcional | Comportamento de retry visível ao cliente | Incluído no caso do CEN-04 | candidato |
| CEN-14 | **No consent-service:** CANCELLED e depois SETTLED do mesmo pagamento (fora de ordem) → o consentimento segue a regra de P-3/P-7 | risco | integrado (consent + Kafka + banco) | Consumidor real com eventos reais | — | — |
| CEN-15 | **No consent-service:** com o pagamento de um consentimento SINGLE cancelado, o consentimento fica **a confirmar (P-7)** | risco | integrado | Idem | — | — |
| CEN-16 | **E2E JOR-002:** iniciar → cancelar antes da liquidação → resultado do arranjo chega → o pagamento termina CANCELLED, e o consentimento e o arranjo seguem P-2/P-7 | risco | E2E | Jornada crítica (N-03) que atravessa 4 componentes | `[Pagamentos] Cancelamento de pagamento pendente - Pagamento termina cancelado mesmo com liquidação posterior` | candidato |
| CEN-17 | Integração entre sistemas em uat: cancelar um pagamento real → 200 e evento observado no tópico de uat | particao-equivalencia | integração entre sistemas (`payment-initiation-service-api-test`) | Rotas, configuração e tópico reais | `[payment-initiation-service] POST /payments/{id}/cancel - Cancelamento em ambiente integrado publica evento` | candidato |

## 5. Ambiente integrado e E2E

- **`payment-initiation-service-api-test`:** CEN-17. Precisa de massa própria (consentimento autorizado + pagamento pendente criados pelo teste) e de leitura do tópico em uat.
- **E2E do domínio (`jornada-cancelamento-pagamento`):** CEN-16. Para garantir que o cancelamento chegue antes do resultado, o teste depende do atraso do arranjo em uat. **Lacuna:** como controlar isso em uat.

## 6. Performance

Nada a sinalizar (`riscos.md`, seção 4).

## 7. Suposições, lacunas e perguntas

- **Suposições:** nenhuma regra assumida. Os resultados pendentes estão marcados como "a confirmar (P-n)".
- **Lacunas:**
  - a regra de horário de corte não está implementada no código atual;
  - não há autenticação;
  - não há como controlar o atraso do arranjo em uat (CEN-16).
- **Perguntas:** P-1, P-2, P-3, P-4, P-6, P-7 (`analise.md`) e P-9 (`riscos.md`). **Bloqueiam resultados esperados:** P-1, P-2, P-3, P-4, P-7.

> **Aprovação:** aprovado pelo mantenedor em 02/12/2026, depois de ligar o CEN-07 (LAC-3) à REGRA-1. Os resultados "a confirmar (P-n)" continuam dependendo das respostas do PO.
