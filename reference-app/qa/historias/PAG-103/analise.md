---
historia: PAG-103
componente: payment-initiation-service
etapa: analise-de-requisitos
gerado-em: 2026-12-01
framework: 0.1.0
---
# Análise de requisitos – PAG-103 Cancelar pagamento pendente

> Gerado seguindo a skill `qa-analise-requisitos` na validação noturna da Fase 4. Fonte: `historias/PAG-103-cancelar-pagamento.md` (sem MCP).

## 1. Itens da história

| ID | Texto original |
|---|---|
| REGRA-1 | Só é possível cancelar pagamento pendente de liquidação |
| REGRA-2 | O cancelamento deve ser solicitado antes do horário de corte do arranjo |
| REGRA-3 | Pagamento liquidado ou rejeitado não pode ser cancelado |
| REGRA-4 | O cancelamento deve ser comunicado (ver PAG-101, regra 6) |
| CA-1 | `Cenário: Cancelar pagamento pendente`: pendente → "Cancelado" + mudança publicada |
| CA-2 | `Cenário: Cancelar pagamento já liquidado`: liquidado → cancelamento recusado |
| DT-1 | `POST /payments/{id}/cancel` |
| DT-2 | Status final: `CANCELLED` |
| DT-3 | Publica `payments.status-changed.v1` |

Seções ausentes na história: nenhuma.

## 2. Ambiguidades

| ID | Origem | O que está ambíguo | Leituras possíveis | Impacto no teste |
|---|---|---|---|---|
| AMB-1 | REGRA-2 | "Horário de corte do arranjo" não está definido: hora, fuso, dias úteis, quem informa | (a) horário fixo diário (qual?); (b) varia por arranjo; (c) informado pelo arranjo | Sem isso, não há teste de valor limite de horário (antes, no instante e depois do corte) |
| AMB-2 | CA-2, REGRA-3 | "Recusado" não diz o status HTTP, o código nem a mensagem | 409 `INVALID_STATUS_TRANSITION`; 422 com código específico | Define a asserção do corpo de erro (T-07) |
| AMB-3 | REGRA-1, REGRA-3 | Cancelar um pagamento **já cancelado**: a REGRA-3 cita liquidado e rejeitado, mas não cancelado | (a) erro, como os outros estados finais; (b) sucesso idempotente (devolve o mesmo cancelamento) | Define o teste de requisição repetida |
| AMB-4 | REGRA-4 | "Comunicado" a quem? Só o evento `payments.status-changed.v1` (DT-3) ou também o arranjo? | (a) só o evento; (b) evento + aviso ao arranjo | Define se o teste verifica uma chamada ao arranjo |

## 3. Lacunas (o que a história não diz)

| ID | Origem | Lacuna | Por que importa |
|---|---|---|---|
| LAC-1 | REGRA-2 | Não há CA para o horário de corte | A regra fica sem critério verificável (N-02) |
| LAC-2 | REGRA-3 | Não há CA para cancelar um pagamento **rejeitado** | Transição inválida sem cenário |
| LAC-3 | DT-1 | Cancelar um pagamento **inexistente** | Status e corpo de erro não definidos (404?) |
| LAC-4 | DT-1 | **Quem pode cancelar:** qualquer iniciadora ou só a que criou? E sem autenticação? | Negativos de autenticação e permissão |
| LAC-5 | REGRA-4 / AMB-4 | O arranjo não é avisado do cancelamento. O que acontece se ele liquidar mesmo assim? | O dinheiro pode ser movimentado num pagamento cancelado |
| LAC-6 | DT-3 | O efeito do evento `CANCELLED` no consumidor (consent-service): um consentimento **único** volta a ser utilizável? | Impacto em consumidor downstream (PAG-104) |

## 4. Requisitos não funcionais a esclarecer

| ID | Tema | Situação na história | Pergunta |
|---|---|---|---|
| RNF-1 | Concorrência | Não citada. O mapa mostra outro escritor do mesmo status (seção 5) | P-3 |
| RNF-2 | Idempotência | Não citada | P-4 |
| RNF-3 | Autenticação e permissão | Não citadas | P-6 |
| RNF-4 | Auditoria | Não diz se o cancelamento registra quem cancelou e quando | P-8 |

## 5. Pontos sistêmicos para a análise de risco

- `Payment.status` também é escrito por **payment-status-processor**, **pelo Kafka** (`settlement.result.v1`), a partir do **mesmo estado** `PENDING_SETTLEMENT` (→ SETTLED/REJECTED). O cancelamento e a liquidação podem concorrer. Fonte: mapa do sistema, achado MAPA-005.
- `payments.status-changed.v1` é consumido por **consent-service** (PAG-104) e tem **dois produtores** (initiation e processor).
- O mapa declara `concurrencyControl: unknown` para Payment e `idempotency: unknown` para `cancelPayment`.
- Mapa do sistema: encontrado em `system-map/` e `components/*/.qa/system-map/`.

## 6. Perguntas para o refinamento

| ID | Origem | Para quem | Pergunta | Por que importa | Sugestão de resposta |
|---|---|---|---|---|---|
| P-1 | REGRA-2 | PO | Qual é o horário de corte (hora e fuso), vale em dias não úteis, e quem o define? | Sem isso a REGRA-2 não é testável | — (precisa de definição) |
| P-2 | AMB-4, LAC-5 | PO + time do arranjo | O arranjo precisa ser avisado do cancelamento? Se ele liquidar um pagamento já cancelado, qual é o estado final e o que acontece com o dinheiro? | Risco financeiro | Avisar o arranjo; se a liquidação chegar depois, manter CANCELLED e abrir uma tratativa |
| P-3 | RNF-1 | PO + dev | Se o cancelamento e o resultado da liquidação chegarem ao mesmo tempo, quem vence? | Sobrescrita e regressão de estado | Vence o primeiro a gravar. O segundo é recusado ou registrado, sem sobrescrever |
| P-4 | AMB-3 | PO | Cancelar um pagamento já cancelado é erro ou sucesso idempotente? | Retry do cliente depois de um timeout | Sucesso idempotente (devolve o pagamento cancelado) |
| P-5 | AMB-2 | Dev | Qual é o status e o código de erro para o cancelamento recusado? | Asserção do erro | 409 `INVALID_STATUS_TRANSITION` |
| P-6 | LAC-4 | PO + dev | Quem pode cancelar? Qual é a resposta sem autenticação ou sem permissão? | Negativos de segurança | Só a iniciadora dona do pagamento; 401/403 |
| P-7 | LAC-6 | PO | Com o pagamento cancelado, o consentimento **único** volta a ser utilizável? | Efeito em PAG-104 / consent-service | Sim, o consentimento continua AUTHORISED |
| P-8 | RNF-4 | PO | É preciso registrar quem cancelou e quando, para auditoria? | Evidência e auditoria | — |

## 7. Suposições, lacunas e perguntas

- **Suposições:** nenhuma regra foi assumida. As sugestões de resposta são só sugestões.
- **Lacunas:** LAC-1 a LAC-6.
- **Perguntas:** P-1 a P-8 (as mais críticas são P-2, P-3 e P-1).
