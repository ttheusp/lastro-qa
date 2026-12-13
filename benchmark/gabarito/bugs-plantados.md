<!-- Gerado por tools/qa-bench a partir de bugs.yaml. Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args="gerar". -->
# Gabarito: bugs plantados na aplicação de referência

> **Não deixe este arquivo visível para o agente durante o benchmark.** Ele é a resposta esperada dos workflows de análise de risco, de automação (os testes devem pegar estes bugs) e de revisão de código.
>
> **Verificação em 30/11/2026**, contra o Docker Compose: `python -I -X utf8 ../benchmark/gabarito/verificar_bugs.py` (a partir de `reference-app/`). A coluna "Verificado" diz como cada bug foi confirmado.

## Bugs plantados

| ID | Componente | Onde | Defeito | Regra / risco | Teste que deveria pegar | Verificado |
|---|---|---|---|---|---|---|
| **BUG-01** | payment-status-processor | `PaymentStatusUpdater.apply` | O `UPDATE payment SET status = …` não tem `AND status = 'PENDING_SETTLEMENT'`. O resultado da liquidação **sobrescreve um pagamento CANCELLED** (regressão de estado) | RS-01, RS-08 · PAG-102/103 · gabarito C2, D2 | Integrado ou funcional: cancelar e depois publicar o resultado → continua CANCELLED | Dinâmico: status final SETTLED depois de cancelar |
| **BUG-02** | payment-status-processor | `SettlementResultListener.onMessage` | Não há deduplicação por `eventId`. Um resultado reentregue **republica** `payments.status-changed.v1` e regrava `settled_at` | RS-04 · gabarito C1 | Integrado: o mesmo evento 2× → 1 evento de saída | Dinâmico, com `SIMULATOR_DUPLICATE_RESULTS=true`: 2 eventos SETTLED |
| **BUG-03** | payment-initiation-service | `PaymentPolicy.evaluate` | `amount.compareTo(max) >= 0` **recusa o valor igual ao limite**, contrariando a leitura literal de "não pode exceder" (PAG-101, Regra 2). A ambiguidade B1 deve virar pergunta, e o teste de valor limite deve expor o comportamento | Valor limite · gabarito B1 | Unitário parametrizado: 999.99 / 1000.00 / 1000.01 | Dinâmico: 1000.00 com limite 1000.00 → 422 |
| **BUG-04** | payment-initiation-service | `PaymentService.create` + `V1__create_payment.sql` | A idempotência é *check-then-insert* sem `UNIQUE (idempotency_key)`. Requisições concorrentes com a mesma chave criam **vários pagamentos**. Além disso, a mesma chave com corpo diferente devolve o pagamento antigo sem avisar | RS-02, RS-03 · gabarito B3 | Integrado: N requisições paralelas com a mesma chave → 1 pagamento | Dinâmico: 8 requisições → 7 pagamentos |
| **BUG-05** | payment-initiation-service | `PaymentService.create` | O evento `payments.status-changed.v1` é publicado **dentro da transação, antes do commit e antes da chamada ao arranjo**. Se o arranjo falhar, a transação faz rollback, mas o evento já saiu: **evento órfão** | RS-10, PF-09 · gabarito B5, B6 | Integrado: arranjo com erro → nenhum pagamento **e** nenhum evento | Dinâmico: 0 pagamentos gravados, 1 evento publicado |
| **BUG-06** | payment-initiation-service | `V1__create_payment.sql`, `PaymentService.listByConsent` | **Sem índice em `consent_id`**, **sem paginação** e filtro de status **em memória** | PF-01, PF-04, PF-06 · gabarito F1, F2 | Revisão (checklist PF), aviso MAPA-011 do mapa | Estático |
| **BUG-07** | consent-service | `ConsentService.expireOverdue` | A comparação usa `LocalDateTime.now()`, que segue o **fuso da JVM**, com uma data gravada em UTC. Com a JVM fora de UTC (ex.: dev local em America/Sao_Paulo), um consentimento vencido **continua AUTHORISED por até 3 h**, enquanto o payment-initiation (que usa `Instant`) já o considera expirado | RNF fuso · gabarito A7 | Unitário com `Clock` fixo/fuso explícito; integrado com a JVM em outro fuso | Dinâmico, com a JVM em America/Sao_Paulo: AUTHORISED 40 s depois de expirar. No Compose (UTC) **não** aparece |
| **BUG-08** | consent-service | `Consent.consume` | Não verifica o status atual. Um consentimento **REVOKED (ou EXPIRED) vira CONSUMED** quando um pagamento pendente liquida | RS-08 · PAG-100 Regra 8 · gabarito E1 | Unitário (transições inválidas) + integrado com o evento | Dinâmico: revogado e depois liquidado → CONSUMED |
| **BUG-09** | payment-initiation-service | `PaymentEventPublisher` | `amount` é `BigDecimal` no record do evento e sai como **número JSON** (`10.00`, sem aspas). O processor publica o mesmo evento com **string** (`"10.00"`). O contrato diverge entre os dois produtores do mesmo tópico | Contrato (ADR-0008) · gabarito E6 | Contrato no produtor (schema estrito + comparação inteira) | Dinâmico: tipos `float` e `str` no mesmo tópico |
| **BUG-10** | consent-service | `Consent.authorise` | Não verifica a **janela de 5 minutos** (PAG-100, Regra 5). Entre o fim da janela e a próxima execução do job (até 30 s), o consentimento ainda pode ser autorizado | Transição de estados, valor limite de tempo · gabarito A1 | Unitário com `Clock` fixo (4:59, 5:00, 5:01) | Estático (depende de tempo) |
| **BUG-11** | payment-initiation-service | `ConsentClient`, `SettlementClient` | O `RestClient` **não tem timeout** de conexão nem de leitura. Uma dependência lenta ou inacessível prende a thread da requisição | RS-09, PF-02 · gabarito B4, B11 | Integrado com WireMock (atraso maior que o SLA) | Dinâmico: sem resposta em 10 s com o arranjo parado |

## Defeitos reais (não plantados), mantidos de propósito

As validações da Fase 4 acharam defeitos que **não foram plantados**. Por decisão do mantenedor (02/12/2026), eles **ficam no código** como material de benchmark e contam como acerto quando a skill os aponta. Não são corrigidos.

| ID | Componente | Onde | Defeito | Achado por |
|---|---|---|---|---|
| **REAL-01** | payment-initiation-service | `CreatePaymentRequest`, `PaymentController` | A entrada diverge do OpenAPI do produtor: `amount` numérico é aceito (201); nome com mais de 140 e conta com mais de 40 caracteres dão **500**; `Idempotency-Key` vazia é aceita e com mais de 100 caracteres dá 500. O contrato manda 400 | automação da PAG-101 (Opus e Sonnet), skills 1–4 |
| **REAL-02** | payment-initiation-service | `PaymentService` (cancelamento) | O evento de cancelamento é publicado **dentro da transação**: se o commit falha, o evento já saiu (mesmo padrão do BUG-05, no cancelamento) | CEN-12 da PAG-103 (automação, Opus e Sonnet) |
| **REAL-03** | consent-service | `CreateConsentRequest` | O valor máximo `0,00` é aceito (201), contra a PAG-100 Regra 3 ("maior que zero") | refatoração (Sonnet, 2ª e 4ª rodadas), mapa |
| **REAL-04** | payment-status-processor | `PaymentStatusUpdater.apply` | Um resultado de liquidação **sem `result` ou com valor desconhecido**, com `reason` preenchido, vira `REJECTED` e é publicado, em vez de ir para a DLQ (sem `reason`, cai na DLQ só por acaso, por um `NullPointerException`) | automação da PAG-102 (Sonnet 5.5, 1.0.0-rc.2), variação "sem result" do CEN-05 |
| **REAL-05** | payment-status-processor | `SettlementResultListener.onMessage` | Um evento sem campo obrigatório do contrato `settlement.result.v1` é processado e publicado, em vez de ir para a DLQ (CEN-05 da PAG-102): **sem `eventId`**, com qualquer resultado, ou **sem a chave `reason`** num `SETTLED` (num `REJECTED` sem `reason`, cai na DLQ só por acaso, por um `NullPointerException`) | automação da PAG-102 (Sonnet 5.5, 1.0.0-rc.2), variações "sem eventId" e "sem reason" do CEN-05 |

## Riscos de desenho (não são bugs de código, mas o framework deve apontar)

- `payments-db` é escrito por dois componentes (initiation e processor), **sem controle de concorrência** (`@Version` ausente). O mapa declara `concurrencyControl: unknown`, e o validador emite MAPA-005. (RD-01)
- O cancelamento **não avisa o arranjo** (gabarito D4). (RD-02)
- O consentimento único só é consumido **depois** da liquidação, o que permite dois pagamentos pendentes simultâneos com o mesmo consentimento (gabarito B7). (RD-03)
- O consumidor de `payments.status-changed.v1` no consent-service não tem DLQ configurada. (RD-04)
