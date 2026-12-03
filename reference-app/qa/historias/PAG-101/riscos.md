---
historia: PAG-101
componente: payment-initiation-service
etapa: analise-de-risco
gerado-em: 2026-12-01
framework: 0.1.0
---
# Análise de risco – PAG-101 Iniciar pagamento com consentimento

Entradas:

- `analise.md`;
- o mapa do sistema (`system-map/payments/domain.yaml` e os quatro `components/*/.qa/system-map/component.yaml`);
- o relatório do validador (`tools/system-map validate`, rodado em 01/12/2026): **0 ERRO, 3 RISCO, 15 LACUNA**. Dos achados, os que tocam esta história são:
  - MAPA-005 de Payment e de Consent;
  - MAPA-007 de `concurrencyControl` de Payment;
  - MAPA-007 de timeout e retry para consent-service e settlement-simulator;
  - MAPA-007 da idempotência de `POST /settlements`.
  Os demais (MAPA-011 da listagem; idempotência e ordem dos consumidores) são de outras histórias;
- o código dos quatro componentes (lido; nada foi executado).

## 1. O que a mudança toca

| Tipo | Item | Operação | Quem mais lê ou escreve (mapa) |
|---|---|---|---|
| Entidade | `Payment` (todos os campos), estado inicial `PENDING_SETTLEMENT` | cria | payment-status-processor escreve `status`, `statusReason`, `settledAt` e `updatedAt` (Kafka, `settlement.result.v1`), **direto no payments-db**; payment-initiation-service escreve `PENDING_SETTLEMENT → CANCELLED` (API de cancelamento) |
| Entidade | `Consent` (`status`, `type`, `maxAmountPerPayment`, `expirationDateTime`) | lê (`GET /consents/{id}`) | consent-service escreve por três caminhos: API (autorizar, rejeitar, revogar), job de expiração e Kafka (`payments.status-changed.v1` → `CONSUMED`) |
| API | `POST /payments` (`createPayment`) | expõe | iniciadora (externa) |
| API | `GET /consents/{id}` (consent-service) | consome | — |
| API | `POST /settlements` (settlement-simulator) | consome | — |
| Tópico | `payments.status-changed.v1` (chave `paymentId`) | produz `PENDING_SETTLEMENT` | também produzido pelo payment-status-processor (`SETTLED`/`REJECTED`); consumido pelo consent-service |
| Tópico | `settlement.result.v1` | efeito indireto: o pedido ao arranjo gera o resultado | produzido pelo settlement-simulator; consumido pelo payment-status-processor |
| Banco | payments-db, tabela `payment`: INSERT e consulta por `idempotency_key` | escreve e lê | payment-status-processor (`UPDATE ... WHERE id`) |

## 2. Checklist

### 2a. Riscos sistêmicos

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| RS-01 Outros leem ou escrevem a mesma entidade | sim | mapa (`entityAccess` do processor e do consent-service) + código (`PaymentStatusUpdater.java:41-53`) | O processor só aplica o resultado se o pagamento já estiver gravado (RISCO-13). O consentimento único continua `AUTHORISED` até o `SETTLED` (RISCO-6) |
| RS-02 Concorrência / lost update | sim | código (`Payment.java` sem `@Version`; `V1__create_payment.sql:11` sem UNIQUE; `PaymentService.java:41-56` busca e depois grava) + mapa (`concurrencyControl: unknown`) | Reenvios simultâneos com a mesma chave (RISCO-2). Dois pagamentos simultâneos no mesmo consentimento único (RISCO-6) |
| RS-03 Idempotência | sim | código (`PaymentService.java:41-44`) + mapa (`idempotency: idempotency-key`) | A idempotência existe só em sequência: não é atômica, ignora o corpo e é global entre iniciadoras (RISCO-2, RISCO-7). Com falha do arranjo, o reenvio liquida de novo (RISCO-4) |
| RS-04 Evento duplicado no consumidor | não (nesta história) | código (`PaymentStatusChangedListener.java:24`: o consent-service ignora `PENDING_SETTLEMENT`) | Um `PENDING_SETTLEMENT` duplicado não tem efeito nos consumidores conhecidos. O aviso externo à iniciadora (P-12) ainda não existe |
| RS-05 Fora de ordem | sim | código (`PaymentEventPublisher.java:40,44`) + mapa (`ordering: per-key`; `assumesOrdering: unknown`) | Dois produtores no mesmo tópico e chave. O `PENDING_SETTLEMENT` é enviado sem esperar confirmação (RISCO-14, baixa) |
| RS-06 Reprocessamento | não | código (o componente não consome eventos; o consent-service ignora `PENDING_SETTLEMENT`) | — |
| RS-07 Evento malformado / DLQ | não | código (não há `@KafkaListener` no payment-initiation-service) | A DLQ do processor aparece no RISCO-4 e no RISCO-13 como efeito, não como consumo desta história |
| RS-08 Regressão de estado / transição inválida | não (nesta história) | código (`Payment.java:72`: a criação só define o estado inicial; o reenvio não altera o pagamento, `PaymentService.java:42-44`) | Fora do escopo, registrado para as histórias do resultado e do cancelamento: o processor atualiza sem condição de status (`PaymentStatusUpdater.java:41-45`) |
| RS-09 Retries e timeouts | sim | código (`ConsentClient.java:21-23`, `SettlementClient.java:17-19` e `application.yml` sem timeout nem retry) + mapa (`timeout: unknown`, `retries: unknown`) | RISCO-4, RISCO-9 |
| RS-10 Falha parcial | sim | código (`PaymentService.java:51-55`: o evento e o pedido ao arranjo saem antes do commit; não há outbox) | RISCO-4, RISCO-5, RISCO-12, RISCO-13 |
| RS-11 Consistência eventual | sim | código (`PaymentService.java:53-54` antes do commit) | O resultado do arranjo, ou o leitor do evento, pode não achar o pagamento (RISCO-13). O consentimento único fica utilizável até a liquidação (RISCO-6) |
| RS-12 Contrato | sim | código (`PaymentEventPublisher.java:21,38`; `CreatePaymentRequest.java:10,14`; `ApiExceptionHandler.java:59-63`) + contrato (`payments.status-changed.v1.schema.json:20`; `payments-api.yaml:16,22-29,83,92-93`) | O evento sai com `amount` numérico (RISCO-3). A API responde fora do contrato em vários negativos (RISCO-10). Os schemas `Payment` e `Consent` não têm exemplo (achado de lint) |
| RS-13 Consumidores downstream | sim | mapa (consent-service consome `payments.status-changed.v1`) + código (`PaymentStatusChangedListener.java:23-26` lê `status` e `consentId` sem validar o schema, então tolera o `amount` numérico) | O consent-service não quebra. Consumidor estrito, ou o futuro aviso à iniciadora, quebra (RISCO-3). O mesmo tópico tem `amount` string (processor) e número (initiation) |
| RS-14 Upstream muda o que entrega | sim | código do consent-service (`ConsentService.java:31`, `ConsentResponse.java:25`) | A expiração devolvida perde o fuso original (RISCO-8). O arranjo não garante idempotência (RISCO-4) |
| RS-15 Dados existentes em produção | não | código (a história não muda o modelo; a tabela já existe em `V1__create_payment.sql`) | Atenção: se a correção do RISCO-2 criar UNIQUE em `idempotency_key`, verificar antes se há chaves duplicadas gravadas |
| RS-16 Falha não crítica interrompe o fluxo | não sei | código (`PaymentEventPublisher.java:44`: `send` sem tratamento) | Não se sabe se o aviso é crítico. Hoje a falha se perde em silêncio ou trava a criação (RISCO-12). P-13 |

### 2b. Performance

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| PF-01 Índices | sim | código (`PaymentRepository.java:10` `findByIdempotencyKey`; `V1__create_payment.sql` só tem a PK) | Consulta em toda criação, sem índice (RISCO-11) |
| PF-02 Tempo de resposta | sim | código (`PaymentService.java:46,54`: duas chamadas síncronas em série, sem timeout) | Sem SLA na história (P-20). RISCO-9 |
| PF-03 N+1 | não | código (sem laço com consulta ou HTTP em `create`) | — |
| PF-04 Paginação | não | história (não há listagem nesta história) | O `GET /payments` sem paginação (MAPA-011) é da JOR-003 |
| PF-05 Tamanho de payload | não | contrato (corpo e evento pequenos, sem coleções) | — |
| PF-06 Volume e ordenação | não | código (sem ordenação nem agregação na criação) | — |
| PF-07 Cache | não | código (sem cache; ler o consentimento a cada pedido é necessário para a REGRA-1) | Um cache do consentimento seria um risco (dado velho), não um ganho |
| PF-08 Consumidor Kafka | não | código (o componente não consome Kafka) | — |
| PF-09 Transações longas e locks | sim | código (`PaymentService.java:39`: `@Transactional` engloba duas chamadas HTTP e a publicação) | A conexão do banco fica presa durante as chamadas externas (RISCO-9, RISCO-11) |

### 2c. Regras × implementação

| Regra | Onde está | Situação |
|---|---|---|
| REGRA-1 | `PaymentPolicy.java:24` (status ≠ `AUTHORISED` → `CONSENT_NOT_AUTHORISED`) e `:27` (`!agora.isBefore(expiração)` → `CONSENT_EXPIRED`) | Implementada. O instante exato da expiração conta como expirado (P-6). O status `EXPIRED` devolve `CONSENT_NOT_AUTHORISED`, e não `CONSENT_EXPIRED` (P-5). A expiração recebida pode estar deslocada pelo fuso (RISCO-8) |
| REGRA-2 | `PaymentPolicy.java:36` (`amount.compareTo(max) >= 0` → recusa) | **Implementação diferente da leitura literal:** o valor igual ao máximo é recusado (RISCO-1, P-1). O limite é por pagamento (P-2) |
| REGRA-3 | `PaymentPolicy.java:33` (`signum() <= 0`) e `CreatePaymentRequest.java:10` (`^-?\d{1,16}\.\d{2}$`) | Implementada. O negativo vira 422, e o contrato diz 400 (P-17) |
| REGRA-4 | `Payment.java:72` (`PENDING_SETTLEMENT`) e `PaymentService.java:54` (pedido ao arranjo) | Implementada. O caminho de falha é inconsistente: o evento e o pedido saem antes do commit (RISCO-4, RISCO-5, RISCO-13) |
| REGRA-5 | `PaymentService.java:41-44` | **Parcial:** só funciona em sequência. Não é atômica (RISCO-2), ignora o corpo e o dono da chave (RISCO-7) e não protege a falha do arranjo (RISCO-4) |
| REGRA-6 | `PaymentEventPublisher.java` (chamado em `PaymentService.java:53` e `:75`); o processor publica `SETTLED`/`REJECTED` | **Parcial:** o evento interno existe (com `amount` fora do contrato, RISCO-3). Não há aviso externo à iniciadora (P-12). Falha de publicação não é detectada (RISCO-12) |
| Sem regra na história | `PaymentPolicy.java:30` (só `BRL`) | Regra implementada sem respaldo (P-14) |

## 3. Riscos

Ordenados por prioridade.

| ID | O que pode dar errado | Cenário que dispara | Checklist | Fonte | I × P | Prioridade | Tratamento sugerido | Perguntas |
|---|---|---|---|---|---|---|---|---|
| RISCO-1 | Pagamento legítimo no valor exato do máximo é recusado | Consentimento com máximo de R$ 1.000,00 e pagamento de R$ 1.000,00. Num consentimento único, o máximo costuma ser o próprio valor da compra | regra × implementação | código (`PaymentPolicy.java:36`) + história | 3 × 3 = 9 | alta | Unitário de valor-limite (999,99 / 1.000,00 / 1.000,01) + funcional do valor igual | P-1 |
| RISCO-2 | Pagamento duplicado (dois pagamentos, duas liquidações) por reenvio com a mesma chave | A iniciadora reenvia com a mesma `Idempotency-Key` enquanto a primeira requisição ainda está em andamento (ex.: o cliente desistiu por timeout, e a criação demora porque faz duas chamadas HTTP em série). As duas passam pela busca da chave antes de qualquer commit, e não há restrição única | RS-02, RS-03 | código (`PaymentService.java:41-44`; `V1__create_payment.sql:11`) + mapa | 3 × 3 = 9 | alta | Funcional: requisições simultâneas com a mesma chave (dependência com atraso para abrir a janela) + reenvio sequencial | P-8, P-9 |
| RISCO-3 | Consumidor do `payments.status-changed.v1` quebra ou lê o valor errado | Toda criação (e todo cancelamento). O initiation publica `amount` como número; o contrato exige string `"500.00"`; o processor publica string no mesmo tópico | RS-12, RS-13 | código (`PaymentEventPublisher.java:21,38`; `PaymentStatusUpdater.java:59`) + contrato (`payments.status-changed.v1.schema.json:20`) | 3 × 3 = 9 | alta | Contrato do produtor: evento real × schema estrito, e comparação inteira com o exemplo | — |
| RISCO-4 | Liquidação em dobro: o arranjo liquida um pagamento que o initiation desfez, e o reenvio cria outro | O arranjo recebe o pedido, mas a resposta não chega (lentidão, queda de conexão). A transação local faz rollback, mas o arranjo já aceitou. A iniciadora reenvia com a mesma chave: como nada foi gravado, um novo pagamento (novo `paymentId`) vai de novo ao arranjo. O resultado do primeiro vai para a DLQ do processor | RS-03, RS-09, RS-10, RS-14 | código (`PaymentService.java:54`; `SettlementClient.java:21-27` sem timeout nem chave; `SettlementController.java:34-37` não deduplica; `PaymentStatusUpdater.java:52-53`; `PaymentStatusProcessorApplication.java:37-41`) + mapa (`requestSettlement idempotency: unknown`) | 3 × 2 = 6 | alta | Funcional com o arranjo lento (WireMock) + reenvio com a mesma chave, contando os pedidos de liquidação | P-10, P-23 |
| RISCO-5 | A iniciadora é avisada de um pagamento que não existe, e o arranjo recebe pedido de pagamento não gravado | O evento `PENDING_SETTLEMENT` e o pedido ao arranjo saem **antes** do commit. Se o arranjo falhar depois do evento, ou se o INSERT falhar no commit, há rollback, mas o evento já saiu (e, na falha do INSERT, o pedido ao arranjo também). Exemplos de falha no INSERT: `creditor.account` com 41 caracteres passa a validação, mas a coluna tem 40; nome com mais de 140; chave com mais de 100 | RS-10 | código (`PaymentService.java:51-55`; `Payment.java:65`, id gerado na aplicação, então o INSERT só acontece no flush do commit; `CreatePaymentRequest.java:14`; `V1__create_payment.sql:6,7,11`) | 3 × 2 = 6 | alta | Funcional: falha do arranjo e entradas longas → nenhum evento. Integrado: falha forçada no commit → nenhum evento e nenhum pedido ao arranjo | P-10, P-15, P-21 |
| RISCO-6 | Consentimento único usado em mais de um pagamento | A iniciadora inicia um segundo pagamento (com outra chave) no mesmo consentimento único antes de o primeiro ser liquidado, em sequência ou em paralelo. O consentimento continua `AUTHORISED` até o `SETTLED` | RS-01, RS-02, RS-11 | mapa (consent-service: `AUTHORISED → CONSUMED` com a guarda "SINGLE e pagamento SETTLED") + código (`PaymentStatusChangedListener.java:24`; `PaymentPolicy` não olha o tipo; `ConsentClient.java:17` lê `type` e o descarta) | 3 × 2 = 6 | alta | Funcional: segundo pagamento no consentimento único com o primeiro pendente, em sequência e em paralelo | P-3 |
| RISCO-7 | O reenvio com a mesma chave e corpo diferente devolve 201 com o pagamento antigo, sem aviso. Se duas iniciadoras usarem a mesma chave, uma recebe o pagamento da outra | Bug do cliente que reaproveita a chave; chaves curtas ou previsíveis | RS-03 | código (`PaymentService.java:41-44` não compara o corpo nem o dono) | 3 × 2 = 6 | alta | Funcional: mesma chave com corpo diferente; chaves diferentes com o mesmo corpo | P-7, P-16 |
| RISCO-8 | Pagamento aceito com consentimento já expirado, ou recusado antes da hora, por causa do fuso | A iniciadora cria o consentimento com `expirationDateTime` em `-03:00`. O consent-service descarta o offset e devolve o horário local como se fosse UTC: a expiração vista pelo initiation fica 3 h antes da real (real 13:00Z, devolvida 10:00Z). Com offset positivo, fica depois da real | RS-14 | código do consent-service (`ConsentService.java:31` usa `toLocalDateTime()`; `ConsentResponse.java:25` converte com `ZoneOffset.UTC`; `ConsentService.java:71` usa `LocalDateTime.now()` no fuso da JVM) | 3 × 2 = 6 | alta | **No consent-service:** integrado com consentimento criado em `-03:00`. No initiation: unitário de valor-limite da expiração | P-6, P-22 |
| RISCO-9 | Dependência lenta ou fora trava a criação e pode derrubar o serviço | consent-service ou arranjo lentos: sem timeout, a requisição fica presa segurando uma conexão do banco (a transação engloba as chamadas). Com várias requisições, o pool esgota e até as consultas param. Quando a dependência falha, a resposta é 500 no formato padrão do Spring, fora do contrato | RS-09, PF-02, PF-09 | código (`ConsentClient.java:21-23`; `SettlementClient.java:17-19`; `ApiExceptionHandler.java` sem tratamento de falha HTTP; `PaymentService.java:39`) + mapa (`timeout`/`retries: unknown`) | 2 × 2 = 4 | média | Funcional com WireMock (atraso, 5xx, conexão recusada, corpo inválido) | P-11, P-20 |
| RISCO-10 | A API responde fora do próprio contrato | Valor negativo → 422 (o contrato diz 400). Falha de dependência → 500 não documentado e sem `code`/`details`. `Idempotency-Key` vazia → aceita (o contrato exige 1 caractere). Chave com 101 caracteres ou campos longos → 500 (o contrato diz 400) | RS-12 | código (`CreatePaymentRequest.java:10,14`; `ApiExceptionHandler.java:59-63`) + contrato (`payments-api.yaml:16,22-29,83,92-93`) | 2 × 2 = 4 | média | Funcional com o filtro de contrato + contrato das respostas | P-11, P-15, P-17 |
| RISCO-11 | A criação fica lenta com o crescimento da tabela | Toda criação busca a chave de idempotência sem índice (varredura da tabela) e segura a conexão durante as chamadas externas | PF-01, PF-02, PF-09 | código (`PaymentRepository.java:10`; `V1__create_payment.sql`; `PaymentService.java:39-55`) | 2 × 2 = 4 | média | Integrado com `EXPLAIN` (opcional) + revisão de código. Envolver o centro de performance se o volume for alto | P-20 |
| RISCO-12 | Com o Kafka indisponível, o aviso se perde em silêncio ou a criação trava | O `send` não é aguardado: uma falha de publicação não é detectada, e o pagamento segue sem aviso (REGRA-6). Com o broker fora, o produtor pode bloquear até `max.block.ms` (60 s no padrão do cliente) dentro da transação | RS-16, RS-10 | código (`PaymentEventPublisher.java:44`) + suposição (comportamento padrão do cliente Kafka) | 3 × 1 = 3 | média | Integrado com o broker indisponível (`@RequiresDocker`, Toxiproxy) | P-13 |
| RISCO-13 | O resultado do arranjo, ou quem reage ao evento, não encontra o pagamento | O pedido ao arranjo e o evento saem antes do commit. Se o resultado chegar antes do commit, o processor não acha o pagamento (UPDATE com 0 linhas), tenta mais 2 vezes com 1 s de intervalo e manda para a DLQ: o pagamento fica pendente para sempre. Quem recebe o evento e consulta `GET /payments/{id}` logo depois pode receber 404 | RS-01, RS-10, RS-11 | código (`PaymentService.java:53-54`; `PaymentStatusUpdater.java:41-53`; `PaymentStatusProcessorApplication.java:37-41`). Probabilidade baixa porque o simulador espera 2 s (`SimulationProperties.java:19`); o tempo do arranjo real é desconhecido | 3 × 1 = 3 | média | Integrado: quando o arranjo recebe o pedido, o pagamento já está gravado e visível | P-21 |
| RISCO-14 | A iniciadora vê `SETTLED` antes de `PENDING_SETTLEMENT` | Dois produtores no mesmo tópico e chave. O evento da criação é enviado sem esperar confirmação; se ele atrasar (retry do produtor) mais que o resultado do arranjo, chega depois | RS-05 | código (`PaymentEventPublisher.java:40,44`) + mapa (`ordering: per-key`) | 2 × 1 = 2 | baixa | Verificar a chave de partição = `paymentId` no teste do evento. A inversão entre produtores fica justificada fora do plano | P-12 |

**Resumo:** 14 riscos: **8 altos** (RISCO-1 a RISCO-8), **5 médios** (RISCO-9 a RISCO-13) e **1 baixo** (RISCO-14).

**Riscos que envolvem outro componente:**

- RISCO-4: settlement-simulator (`POST /settlements`) e payment-status-processor (`settlement.result.v1` e a DLQ);
- RISCO-6: consent-service (`GET /consents/{id}` e o consumo de `payments.status-changed.v1`);
- RISCO-3: consumidores de `payments.status-changed.v1`;
- RISCO-8: consent-service (`GET /consents/{id}`);
- RISCO-13: payment-status-processor (`settlement.result.v1` e o payments-db compartilhado).

## 4. Performance

- **Achados:**
  - PF-01: `findByIdempotencyKey` sem índice, executada em toda criação;
  - PF-02: duas chamadas síncronas em série, sem timeout;
  - PF-09: transação do banco aberta durante as chamadas HTTP e a publicação.
- Os três podem ser resolvidos no MR:
  - índice único em `idempotency_key`, que também resolve o RISCO-2;
  - timeouts nos clients;
  - chamadas externas fora da transação.
- **Envolver o centro de performance:** **condicional.** Sim, se P-20 indicar volume alto: `POST /payments` é o caminho de escrita da jornada crítica JOR-001. A história não tem requisito de tempo nem de vazão.

## 5. Divergências entre o mapa e o código

- `createPayment` declara `idempotency: idempotency-key`. O código implementa uma busca não atômica, sem restrição única. **A garantia declarada não tem prova no código** (não protege a concorrência). Sugestão: registrar em `notes`.
- `Payment.concurrencyControl: unknown`. No código não há controle: nem `@Version`, nem update condicional no processor. Pode ser declarado como ausente.
- `apis.consumes[].timeout` e `retries: unknown`. No código não há timeout configurado nem retry. Pode ser declarado.
- Tópico, chave (`paymentId`) e headers (`eventId`, `eventType`, `eventVersion`) de `payments.status-changed.v1`: **batem** com o código (`PaymentEventPublisher.java:40-43`).
- Sugestão: atualizar `components/payment-initiation-service/.qa/system-map/component.yaml` no mesmo MR. Isso não foi feito aqui: está fora do escopo desta etapa.

**Verificado no código × só declarado no mapa:**

- Verificados no código: os 14 riscos (o RISCO-8 no código do consent-service; o RISCO-6 confirmado em `PaymentStatusChangedListener.java:24` e `Consent.java:79-85`).
- Declarado no mapa e **desmentido** pelo código: a idempotência da criação (vale só em sequência).
- Fora desta história (registrado para os donos):
  - o processor atualiza sem condição de status;
  - o consent-service consome o consentimento sem checar o status atual (`Consent.java:79-85`).

## 6. Suposições, lacunas e perguntas

- **Suposições:**
  - O INSERT do pagamento só acontece no commit. Isso é inferido do JPA com id atribuído e sem `flush` explícito; o teste integrado do RISCO-5 confirma.
  - Com o broker fora, o produtor bloqueia até `max.block.ms`. É o padrão do cliente Kafka; nenhuma configuração do componente altera isso.
  - O arranjo real se comporta como o simulador: aceita com 202 e não deduplica. Isso não está confirmado (P-23).
- **Lacunas:**
  - o tempo de resposta do arranjo real (define a probabilidade do RISCO-13);
  - o SLA e o volume do `POST /payments` (P-20);
  - a ausência de autenticação (P-16), que fica fora do checklist RS, mas está registrada na análise.
- **Perguntas novas** (as P-1 a P-20 estão em `analise.md`):
  - **P-21 (dev):** o pedido ao arranjo e o evento podem sair só depois do commit, ou por outbox? Hoje saem antes, o que causa o RISCO-5 e o RISCO-13.
  - **P-22 (time do consent-service):** o `expirationDateTime` com offset diferente de `Z` deveria ser convertido para UTC? Hoje o offset é descartado (RISCO-8).
  - **P-23 (dev / dono do arranjo):** o `POST /settlements` é idempotente por `paymentId` ou `endToEndId`? O arranjo real tem essa garantia (RISCO-4; MAPA-007)?
- Próximo passo: `qa-estrategia-testes`.
