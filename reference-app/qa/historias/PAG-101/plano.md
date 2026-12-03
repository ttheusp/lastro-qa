---
historia: PAG-101
componente: payment-initiation-service
status: aprovado                # aprovado pelo mantenedor em 02/12/2026 (na conversa; sem MR de plano no repositório local)
versao: 1
autores: [agente (validação da orquestração de 01/12/2026)]
aprovacao:
  mr: ""
  aprovadores: [mantenedor]
  data: "2026-12-02"
framework: 0.1.0
---
# Plano de testes – PAG-101 Iniciar pagamento com consentimento

> **Aprovação:** aprovado pelo mantenedor em 02/12/2026 (a aprovação provisória da orquestração de 01/12 foi revisada).
>
> - O aprovador não é o autor (ADR-0015): o plano foi escrito pelo agente.
> - Os resultados que dependem de perguntas ao PO estão como **"a confirmar (P-n)"**. Nenhum foi decidido pelo agente.

Entradas: [`analise.md`](analise.md) (P-1 a P-20), [`riscos.md`](riscos.md) (RISCO-1 a RISCO-14; P-21 a P-23), o código do componente e os contratos em `contracts/`.

## 1. Escopo

- **Cobre:**
  - a criação de pagamento pela API (`POST /payments` com `Idempotency-Key`);
  - a consulta ao consentimento (consent-service);
  - o pedido de liquidação ao arranjo (settlement-simulator);
  - a persistência no payments-db;
  - o evento `payments.status-changed.v1` publicado na criação;
  - os efeitos sistêmicos da criação: reenvio, concorrência, falha parcial e dependências.
- **Fica em outro componente** (marcado no cenário com o componente onde mora):
  - a expiração do consentimento com fuso (consent-service);
  - a aplicação do resultado do arranjo (payment-status-processor). Esta só entra no E2E e como efeito do RISCO-13.
- **Não cobre:**
  - **autenticação e permissão:** não existem na aplicação de referência (P-16). Lacuna justificada;
  - **aviso externo à iniciadora** (webhook ou equivalente): a história só define o evento interno (DT-4). Aguardando P-12;
  - **resultado do arranjo que nunca chega:** é do processamento do resultado, não da criação (P-10);
  - **auditoria das recusas:** aguardando P-19.

## 2. Rastreabilidade

| Origem | Texto resumido | Riscos | Cenários | Camadas | Situação |
|---|---|---|---|---|---|
| REGRA-1 | Só consentimento autorizado e não expirado | RISCO-6, RISCO-8 | CEN-01, CEN-02, CEN-10, CEN-11, CEN-12, CEN-26, CEN-27, CEN-36 | unitário, funcional, integrado | coberto (códigos por status a confirmar, P-5; instante exato da expiração a confirmar, P-6; consentimento único a confirmar, P-3) |
| REGRA-2 | Valor não excede o máximo do consentimento | RISCO-1, RISCO-6 | CEN-03, CEN-13, CEN-14, CEN-15 | unitário, funcional | **parcial: valor igual ao máximo (P-1) e limite acumulado (P-2) a confirmar** |
| REGRA-3 | Valor maior que zero | RISCO-10 | CEN-04, CEN-16, CEN-17 | unitário, funcional | coberto (valor negativo: 400 ou 422 a confirmar, P-17) |
| REGRA-4 | Criado → enviado ao arranjo e pendente de liquidação | RISCO-4, RISCO-5, RISCO-13 | CEN-07, CEN-08, CEN-28, CEN-32, CEN-33, CEN-37, CEN-38, CEN-39 | unitário, funcional, integrado, integração entre sistemas, E2E | coberto (falha do arranjo a confirmar, P-10; pedido × commit a confirmar, P-21) |
| REGRA-5 | Reenvio sem pagamento duplicado | RISCO-2, RISCO-4, RISCO-7, RISCO-11 | CEN-21, CEN-22, CEN-23, CEN-24, CEN-25, CEN-29, CEN-34 | funcional, integrado | coberto (resposta do reenvio e corpo diferente a confirmar: P-7, P-8, P-9) |
| REGRA-6 | Iniciadora avisada de toda mudança de status | RISCO-3, RISCO-12, RISCO-14 | CEN-09, CEN-30, CEN-35, CEN-38, CEN-39 | funcional, contrato, integrado, E2E | **parcial: só o evento interno. O aviso externo à iniciadora aguarda P-12; Kafka indisponível a confirmar, P-13** |
| CA-1 | Máximo R$ 1.000,00, pagamento R$ 500,00 → pendente + enviado ao arranjo | — | CEN-07, CEN-08, CEN-09, CEN-30, CEN-31, CEN-37, CEN-38 | unitário, funcional, contrato, integração entre sistemas, E2E | coberto |
| CA-2 | Consentimento aguardando autorização → recusado | — | CEN-01, CEN-06, CEN-10, CEN-31 | unitário, funcional, contrato | coberto (o que fica gravado na recusa a confirmar, P-4) |
| CA-3 | Máximo R$ 1.000,00, pagamento R$ 1.500,00 → recusado | RISCO-1 | CEN-03, CEN-06, CEN-13, CEN-31 | unitário, funcional, contrato | coberto (o que fica gravado na recusa a confirmar, P-4) |
| LAC-2 → REGRA-1 | Consentimento inexistente: um consentimento que não existe não está autorizado (ligada à REGRA-1 por decisão do mantenedor (02/12/2026)) | — | CEN-12 | funcional | coberto |
| — (lacuna LAC-1) | consent-service lento ou fora | RISCO-9 | CEN-27 | funcional | coberto (erro e tempo máximo a confirmar, P-11) |
| — (lacuna LAC-3) | Arranjo com falha ou lento | RISCO-4, RISCO-5 | CEN-28, CEN-29 | funcional | coberto (resultado a confirmar, P-10 e P-23) |
| — (lacunas LAC-5, LAC-6) | Validação dos campos e do header | RISCO-5, RISCO-10 | CEN-17, CEN-18, CEN-19, CEN-20, CEN-21 | funcional | coberto (espaços, `Content-Type` e campo extra a confirmar, P-15) |
| — (lacuna LAC-8) | Consentimento único reutilizado | RISCO-6 | CEN-26 | funcional | resultado a confirmar (P-3) |
| — (lacuna LAC-11) | Moeda diferente de BRL | — | CEN-05 | unitário | resultado a confirmar (P-14) |
| — (lacuna LAC-10) | Mais de um motivo de recusa | — | CEN-06 | unitário | resultado a confirmar (P-18) |
| — (lacuna LAC-7) | Autenticação e permissão | — | CEN-40 | — | **não coberto: não existe autenticação na aplicação de referência (P-16)** |
| — (lacuna LAC-4) | Resultado do arranjo que nunca chega | — | — | — | **não coberto: fora do escopo da criação (processamento do resultado); P-10** |
| — (RNF-7) | Auditoria das tentativas recusadas | — | — | — | **não coberto: aguardando P-19** |

## 3. Riscos (de `riscos.md`)

| ID | Checklist | I × P | Resumo | Tratamento |
|---|---|---|---|---|
| RISCO-1 | regra × implementação | 3 × 3 = 9 (alta) | Valor igual ao máximo é recusado (`>=`) | CEN-03, CEN-14 |
| RISCO-2 | RS-02, RS-03 | 3 × 3 = 9 (alta) | Reenvios simultâneos com a mesma chave duplicam o pagamento | CEN-22, CEN-23 |
| RISCO-3 | RS-12, RS-13 | 3 × 3 = 9 (alta) | Evento com `amount` numérico, fora do contrato | CEN-30 |
| RISCO-4 | RS-03, RS-09, RS-10, RS-14 | 3 × 2 = 6 (alta) | Arranjo lento + reenvio = liquidação em dobro | CEN-29 (+ CEN-28) |
| RISCO-5 | RS-10 | 3 × 2 = 6 (alta) | Aviso e pedido ao arranjo de pagamento não gravado | CEN-19, CEN-21, CEN-28, CEN-32 |
| RISCO-6 | RS-01, RS-02, RS-11 | 3 × 2 = 6 (alta) | Consentimento único usado em dois pagamentos | CEN-26 |
| RISCO-7 | RS-03 | 3 × 2 = 6 (alta) | Mesma chave com corpo diferente devolve o pagamento antigo | CEN-24, CEN-25 |
| RISCO-8 | RS-14 | 3 × 2 = 6 (alta) | Expiração do consentimento deslocada pelo fuso (consent-service) | CEN-36 (+ CEN-02) |
| RISCO-9 | RS-09, PF-02, PF-09 | 2 × 2 = 4 (média) | Dependência lenta sem timeout trava a criação e o pool | CEN-27, CEN-29 |
| RISCO-10 | RS-12 | 2 × 2 = 4 (média) | A API responde fora do próprio contrato | CEN-16, CEN-17, CEN-21, CEN-27, CEN-31 |
| RISCO-11 | PF-01, PF-02, PF-09 | 2 × 2 = 4 (média) | Busca da chave sem índice | CEN-34 + revisão PF + centro de performance condicional (P-20) |
| RISCO-12 | RS-16, RS-10 | 3 × 1 = 3 (média) | Kafka fora: aviso perdido em silêncio ou criação travada | CEN-35 |
| RISCO-13 | RS-01, RS-10, RS-11 | 3 × 1 = 3 (média) | Resultado do arranjo chega antes do commit | CEN-33 |
| RISCO-14 | RS-05 | 2 × 1 = 2 (baixa) | `SETTLED` antes de `PENDING_SETTLEMENT` para a iniciadora | CEN-09 verifica a chave de partição. **A inversão entre produtores fica fora do plano:** prioridade baixa (N-02) |

## 4. Cenários por camada

Convenções usadas na tabela:

- **"Nenhum efeito"** = nenhum pagamento gravado, nenhum evento `payments.status-changed.v1` e nenhum pedido ao arranjo.
- **"Hoje: …"** descreve o comportamento atual do código, para quem automatizar. **Não** é o resultado esperado (N-06, N-07).
- Os status HTTP e os códigos de erro citados vêm do contrato `payments-api.yaml`: 201, 400 e 422, e o enum de `code`.

| ID | Cenário | Técnica | Camada | Por que esta camada | Zephyr (título) | Status Zephyr |
|---|---|---|---|---|---|---|
| CEN-01 | `PaymentPolicy`: consentimento `AUTHORISED` e não vencido → sem motivo. `AWAITING_AUTHORISATION` → `CONSENT_NOT_AUTHORISED` (CA-2). `REJECTED`, `REVOKED`, `EXPIRED` e `CONSUMED` → recusa, com o código **a confirmar (P-5)** (hoje: `CONSENT_NOT_AUTHORISED`) | tabela-decisao | unitário | Regra pura em `PaymentPolicy.evaluate`: barata e cobre todas as linhas | — (unitário não é cadastrado) | — |
| CEN-02 | Expiração com `Clock` fixo: vencida há 1 s → `CONSENT_EXPIRED`; expira exatamente agora → **a confirmar (P-6)** (hoje: recusa); expira daqui a 1 s → aceita | valor-limite | unitário | Regra temporal com `Clock` injetado (T-15) | — | — |
| CEN-03 | Máximo R$ 1.000,00: 999,99 → aceita; 1.000,00 → **a confirmar (P-1)** (hoje: recusa); 1.000,01 e 1.500,00 → `AMOUNT_ABOVE_CONSENT_LIMIT` | valor-limite | unitário | O risco está na comparação (`PaymentPolicy.java:36`) | — | — |
| CEN-04 | 0,01 → aceita; 0,00 e −0,01 → `AMOUNT_NOT_POSITIVE` | valor-limite | unitário | Regra pura (`PaymentPolicy.java:33`) | — | — |
| CEN-05 | Moeda `BRL` → aceita; outra moeda de formato válido (`USD`) → **a confirmar (P-14)** (hoje: `CURRENCY_NOT_SUPPORTED`) | particao-equivalencia | unitário | Regra pura (`PaymentPolicy.java:30`) | — | — |
| CEN-06 | Mais de um motivo ao mesmo tempo (não autorizado + valor acima; vencido + valor 0,00; outra moeda + valor acima) → motivo devolvido **a confirmar (P-18)** (hoje: status → expiração → moeda → valor > 0 → máximo) | tabela-decisao | unitário | A precedência é a ordem das condições na regra | — | — |
| CEN-07 | `Payment.pending` + `EndToEndId`: status `PENDING_SETTLEMENT`; `createdAt` = `updatedAt` = instante do `Clock`; `settledAt` e `statusReason` nulos; `paymentId` UUID novo a cada chamada; `endToEndId` com 32 caracteres no padrão do contrato (`E` + 8 dígitos + `yyyyMMddHHmm` UTC do `Clock` + 11 alfanuméricos maiúsculos) | particao-equivalencia | unitário | Construção do estado inicial sem infra | — | — |
| CEN-08 | **CA-1:** consentimento autorizado com máximo R$ 1.000,00 e pagamento de 500,00 (e os representantes 0,01 e 999,99) → 201 com o corpo inteiro (`status: PENDING_SETTLEMENT`, `amount` igual ao pedido, `currency: BRL`, `creditor`, `endToEndId` no padrão, `statusReason` e `settledAt` `null`, `createdAt` = `updatedAt` na janela do teste). Pagamento gravado com os mesmos dados. **Um** pedido ao arranjo com `paymentId`, `endToEndId`, `amount`, `currency` e `creditorAccount` do pagamento (`settlement-api.yaml`) | particao-equivalencia, valor-limite | funcional | Caixa-preta pela API: status, corpo, banco e chamada ao arranjo (WireMock) | `[payment-initiation-service] POST /payments - Pagamento criado pendente de liquidação e enviado ao arranjo` | candidato |
| CEN-09 | Na criação, **um** evento `payments.status-changed.v1` com chave = `paymentId`, `status: PENDING_SETTLEMENT`, os dados do pagamento e os headers `eventId` (igual ao campo), `eventType: PaymentStatusChanged` e `eventVersion: 1` → **a confirmar (P-12: a criação conta como mudança de status?)** (hoje: publica) | transicao-estados | funcional | Efeito observável pelo evento (`EventStreamTestSupport`) | `[payment-initiation-service] WRITE payments.status-changed.v1 - Criação publicada como pendente de liquidação (a confirmar P-12)` | candidato |
| CEN-10 | **CA-2:** consentimento `AWAITING_AUTHORISATION` → 422 `CONSENT_NOT_AUTHORISED`, corpo de erro inteiro (`details[0].reference: consentId`) e nenhum pedido ao arranjo. Se algo é gravado ou publicado na recusa: **a confirmar (P-4)** | particao-equivalencia | funcional | A recusa visível é contratual | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento aguardando autorização` | candidato |
| CEN-11 | Consentimento `REJECTED`, `REVOKED`, `EXPIRED`, `CONSUMED` e `AUTHORISED` com data vencida → 422 e nenhum pedido ao arranjo. Código por linha **a confirmar (P-5)** (hoje: `CONSENT_NOT_AUTHORISED` nos quatro status e `CONSENT_EXPIRED` na data vencida) | tabela-decisao | funcional | Um representante por linha da tabela, com o corpo de erro real | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento não utilizável (código a confirmar P-5)` | candidato |
| CEN-12 | Consentimento inexistente (o consent-service responde 404) → 422 `CONSENT_NOT_FOUND`, `details[0].reference: consentId` e nenhum pedido ao arranjo. Registro da recusa **a confirmar (P-4)** | negativo-robustez | funcional | Tradução do 404 da dependência no erro da API | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento inexistente` | candidato |
| CEN-13 | **CA-3:** máximo R$ 1.000,00 e pagamento de 1.500,00 (e o limite + ε, 1.000,01) → 422 `AMOUNT_ABOVE_CONSENT_LIMIT`, `details[0].reference: amount`, nenhum pedido ao arranjo. Registro da recusa **a confirmar (P-4)** | particao-equivalencia, valor-limite | funcional | Prova o erro na API. As outras variações ficam no CEN-03 | `[payment-initiation-service] POST /payments - Pagamento recusado com valor acima do máximo do consentimento` | candidato |
| CEN-14 | Valor **igual** ao máximo (1.000,00 de 1.000,00) → **a confirmar (P-1)** (hoje: 422 `AMOUNT_ABOVE_CONSENT_LIMIT`) | valor-limite | funcional | O caso mais comum em consentimento único: a prova precisa ser pela API | `[payment-initiation-service] POST /payments - Pagamento com valor igual ao máximo do consentimento (a confirmar P-1)` | candidato |
| CEN-15 | Consentimento `RECURRING` com máximo de R$ 1.000,00: segundo pagamento de 600,00 depois de um de 600,00 (chaves diferentes) → **a confirmar (P-2)** (hoje: aceito) | risco | funcional | Depende do estado real de outros pagamentos | `[payment-initiation-service] POST /payments - Segundo pagamento que soma acima do máximo (a confirmar P-2)` | candidato |
| CEN-16 | Valor 0,00 → 422 `AMOUNT_NOT_POSITIVE`, `details[0].reference: amount` e nenhum pedido ao arranjo (registro da recusa **a confirmar, P-4**). Valor −1,00 → **a confirmar (P-17)** (o contrato indica 400 pelo `pattern`; hoje: 422) | valor-limite, negativo-robustez | funcional | O erro visível é contratual | `[payment-initiation-service] POST /payments - Pagamento recusado com valor zero` | candidato |
| CEN-17 | `amount` inválido: 3 casas (`10.001`), sem casas (`10`), 1 casa (`10.5`), número em vez de string (`10.00`), texto (`abc`), 17 dígitos inteiros, ausente, `null`, `""` e `"   "` → 400 `INVALID_REQUEST` com o corpo de erro do contrato, nenhum efeito | negativo-robustez, valor-limite | funcional | A validação de entrada só existe na camada web | `[payment-initiation-service] POST /payments - Requisição inválida recusada sem criar pagamento` | candidato |
| CEN-18 | `consentId`, `currency`, `creditor.name` e `creditor.account` ausentes, `null` e `""`; `creditor` ausente, `null` e `{}` → 400 `INVALID_REQUEST`, com `details` apontando o campo (ex.: `creditor.account`), nenhum efeito. Os mesmos campos com `"   "` → **a confirmar (P-15)** (o contrato aceita espaços; hoje: 400) | negativo-robustez | funcional | Idem | Steps no caso do CEN-17. Os espaços vão no caso `… - Espaços, Content-Type errado e campo extra (a confirmar P-15)` | candidato |
| CEN-19 | Tamanho: `creditor.name` com 140 e `creditor.account` com 40 caracteres → 201. Com 141 e 41 → 400 `INVALID_REQUEST` (`maxLength` do contrato), nenhum efeito (hoje: passam a validação e falham no banco com 500, depois de o evento sair; RISCO-5) | valor-limite | funcional | O efeito parcial só aparece com o banco real; a prova é pela API | Steps 140/40 no caso do CEN-08; steps 141/41 no caso do CEN-17 | candidato |
| CEN-20 | `currency` fora do padrão (`brl`, `BR`, `BRLL`), corpo vazio e JSON malformado → 400 `INVALID_REQUEST`, nenhum efeito. `Content-Type` errado e campo extra no corpo → **a confirmar (P-15)** | negativo-robustez | funcional | Validação e desserialização na camada web | Steps no caso do CEN-17; o resto no caso de P-15 | candidato |
| CEN-21 | `Idempotency-Key` ausente, `""` e com 101 caracteres → 400 `INVALID_REQUEST` (contrato: obrigatório, de 1 a 100), nenhum efeito (hoje: `""` é aceito; 101 vira 500 depois do evento). Com 100 caracteres → 201. Com `"   "` → **a confirmar (P-15)** | valor-limite, negativo-robustez | funcional | Header validado na camada web; o limite da coluna só aparece com o banco real | Steps no caso do CEN-17 (ausente, vazio, 101) e no caso do CEN-08 (100) | candidato |
| CEN-22 | Reenvio sequencial com a mesma chave e o mesmo corpo depois do sucesso → mesmo `paymentId`, um único registro, um único pedido ao arranjo e um único evento. Status HTTP e corpo da resposta do reenvio **a confirmar (P-8)** (hoje: 201 com o estado atual). Reenvio depois de uma **recusa** (422) → **a confirmar (P-8)**: repete a recusa ou reavalia | negativo-robustez | funcional | Comportamento de retry visível ao cliente | `[payment-initiation-service] POST /payments - Reenvio com a mesma chave devolve o mesmo pagamento sem duplicar` e `… - Reenvio depois de uma recusa (a confirmar P-8)` | candidato |
| CEN-23 | Cinco requisições **simultâneas** com a mesma chave e o mesmo corpo, com o consent-service lento (WireMock com atraso) para abrir a janela → um único pagamento gravado, um único pedido ao arranjo e um único evento. As respostas de sucesso referem-se ao mesmo `paymentId`. A resposta das requisições concorrentes fica **a confirmar (P-8, P-9)** (hoje: vários pagamentos) | risco | funcional | O risco está nas transações reais em paralelo no banco. Pela exceção de esforço parecido, o teste vai pela API em vez do integrado | `[payment-initiation-service] POST /payments - Reenvios simultâneos com a mesma chave geram um único pagamento e uma única liquidação` | candidato |
| CEN-24 | Mesma chave com corpo diferente (outro valor, outro consentimento, outro credor) → **a confirmar (P-7)** (hoje: 201 com o pagamento original, sem aviso) | negativo-robustez | funcional | Comportamento visível ao cliente | `[payment-initiation-service] POST /payments - Mesma chave com corpo diferente (a confirmar P-7)` | candidato |
| CEN-25 | Chaves diferentes com o mesmo corpo, em consentimento `RECURRING` e com valores que somados não passam do máximo → dois pagamentos distintos e dois pedidos ao arranjo → **a confirmar (P-7)** (leitura da DT-1) | particao-equivalencia | funcional | Idem | `[payment-initiation-service] POST /payments - Chaves diferentes geram pagamentos distintos (a confirmar P-7)` | candidato |
| CEN-26 | Consentimento `SINGLE` com um pagamento pendente → novo pagamento com outra chave, em sequência e em paralelo → **a confirmar (P-3)** (hoje: aceita os dois) | risco | funcional | Depende do estado real do consentimento e dos pagamentos | `[payment-initiation-service] POST /payments - Consentimento único com pagamento pendente (a confirmar P-3)` | candidato |
| CEN-27 | consent-service com atraso maior que o timeout, 5xx, conexão recusada e corpo inválido → nenhum efeito (REGRA-1: sem consentimento verificado não há pagamento). Status HTTP, código e tempo máximo de resposta **a confirmar (P-11)** (hoje: 500 fora do formato de erro, sem timeout) | negativo-robustez | funcional | WireMock com atraso e falhas, prova pela API e pelo banco | `[payment-initiation-service] POST /payments - Pagamento não criado com consent-service indisponível` | candidato |
| CEN-28 | Arranjo responde 5xx, 400 ou recusa a conexão → resultado **a confirmar (P-10)**. Em qualquer resultado: evento `PENDING_SETTLEMENT` publicado **se e somente se** o pagamento ficou gravado (hoje: o evento sai e o pagamento não é gravado) | negativo-robustez, risco | funcional | Prova pela API, pelo banco e pela ausência do evento | `[payment-initiation-service] POST /payments - Falha do arranjo não deixa aviso de pagamento inexistente` | candidato |
| CEN-29 | Reenvio com a mesma chave enquanto o arranjo demora a responder, e depois do timeout do arranjo → no máximo **um** pagamento e **uma** liquidação efetiva para a mesma chave (REGRA-5). O mecanismo (um pedido só ou arranjo idempotente) e a resposta ficam **a confirmar (P-10, P-23)** (hoje: sem timeout; o reenvio durante a espera cria outro pagamento e outro pedido) | risco | funcional | WireMock do arranjo com atraso; conta os pedidos recebidos | Step no caso do CEN-23 | candidato |
| CEN-30 | O evento publicado na criação valida contra `payments.status-changed.v1.schema.json` (schema estrito, asserção de `format` ligada) e é igual ao exemplo, com os campos dinâmicos verificados: `eventId` UUID igual ao header, `occurredAt` na janela, `amount` string `"500.00"`. Hoje falha: `amount` sai como número (RISCO-3). Se P-12 disser que a criação não publica, o cenário usa o evento de outra mudança de status | risco | contrato | Serialização real (`JsonMapper` da aplicação) × schema | `[payment-initiation-service] WRITE payments.status-changed.v1 - Evento de criação conforme o contrato` | candidato |
| CEN-31 | Respostas reais de `POST /payments` (201, 400 e 422) × `payments-api.yaml` estrito, com comparação inteira com o exemplo. **Lacuna:** o contrato ainda não tem exemplos (achado de lint). As respostas de falha de dependência e do reenvio entram quando P-8 e P-11 forem respondidas | risco | contrato | Payload serializado real × schema do produtor | `[payment-initiation-service] POST /payments - Respostas de criação e recusa conformes ao contrato` | candidato |
| CEN-32 | Falha forçada no commit do pagamento (ex.: trigger de teste no PostgreSQL que rejeita o INSERT) → nenhum evento `PENDING_SETTLEMENT` e nenhum pedido ao arranjo para o pagamento que não existe (REGRA-4: só o pagamento criado é enviado). Mecanismo: P-21. Hoje: os dois saem antes do commit | risco | integrado (initiation + PostgreSQL + Kafka + WireMock) | Exige forçar a falha transacional no banco real | — (integrado não é cadastrado) | — |
| CEN-33 | No instante em que o arranjo (WireMock) recebe o pedido, o pagamento já está gravado e visível para outra conexão → **a confirmar (P-21)** (hoje: o pedido sai antes do commit; RISCO-13) | risco | integrado | Visibilidade entre transações só existe no banco real | — | — |
| CEN-34 | A busca pela chave de idempotência usa índice (`EXPLAIN` no PostgreSQL real, com massa suficiente). Opcional: complementa a revisão PF-01 | risco | integrado | Plano de execução só existe no banco real | — | — |
| CEN-35 | Kafka indisponível durante a criação → **a confirmar (P-13)**: criar e publicar depois, ou falhar. Em qualquer decisão: a falha não se perde em silêncio (REGRA-6), e o tempo máximo de resposta segue P-11/P-20 | risco | integrado (`@RequiresDocker`, Toxiproxy) | Falha de rede do broker; não roda no embedded | — | — |
| CEN-36 | **No consent-service:** consentimento criado com `expirationDateTime` `2026-12-31T10:00:00-03:00` → `GET /consents/{id}` devolve o mesmo instante (`2026-12-31T13:00:00Z`). Hoje devolve `10:00:00Z` (RISCO-8). Dono avisado: P-22 | risco | integrado (consent-service + PostgreSQL) | O risco está na conversão e no tipo da coluna (`LocalDateTime`) | — | — |
| CEN-37 | Em uat, com um consentimento criado e autorizado pelo teste: criar pagamento → 201 `PENDING_SETTLEMENT` com o corpo inteiro. O arranjo de uat aceita o pedido (o pagamento sai de `PENDING_SETTLEMENT` dentro da janela configurada). Evento observado no tópico de uat com a chave do pagamento | particao-equivalencia | integração entre sistemas (`payment-initiation-service-api-test`) | Rotas, configuração (URLs, timeouts) e Kafka reais | `[payment-initiation-service] POST /payments - Pagamento criado em ambiente integrado e enviado ao arranjo` | candidato |
| CEN-38 | **E2E JOR-001:** consentimento único criado e autorizado → pagamento iniciado (201, `PENDING_SETTLEMENT`) → arranjo liquida → pagamento `SETTLED` com `settledAt` → consentimento `CONSUMED`. Evento `SETTLED` publicado com a chave do pagamento; o evento `PENDING_SETTLEMENT` **a confirmar (P-12)** | risco | E2E | Jornada crítica (N-03) que passa pelos 4 componentes | `[Pagamentos] Pagamento com consentimento único - Pagamento liquidado e consentimento consumido` | candidato |
| CEN-39 | **E2E JOR-001, risco principal:** o arranjo rejeita (valor com centavos `,99`, regra do simulador) → pagamento `REJECTED` com o motivo da rejeição; o consentimento continua `AUTHORISED` (o mapa só consome com `SETTLED`); evento `REJECTED` publicado | risco | E2E | Variação de maior risco da jornada crítica | `[Pagamentos] Pagamento com consentimento único - Pagamento rejeitado pelo arranjo e consentimento continua autorizado` | candidato |
| CEN-40 | Sem autenticação, sem permissão e com consentimento de outra iniciadora | negativo-robustez | — | Não existe autenticação na aplicação de referência (P-16) | — | — |

**Números:**

- 40 cenários: unitário 7, funcional 22, contrato 2, integrado 5 (1 no consent-service), integração entre sistemas 1, E2E 2 e 1 não coberto (autenticação).
- Todos os 13 riscos altos e médios têm cenário. O baixo (RISCO-14) está justificado.
- Todo CA gerou mais de um cenário: CA-1 → 7, CA-2 → 4, CA-3 → 4.

**Defeitos prováveis:** são os cenários em que o comportamento atual diverge do esperado por regra ou contrato. Na automação, uma falha nesses cenários é **defeito a reportar**, não um teste a ajustar (N-06):

- CEN-17 (número em vez de string pode ser aceito);
- CEN-19 e CEN-21 (500 em vez de 400; `""` aceito);
- CEN-23 (pagamento duplicado);
- CEN-28 e CEN-32 (evento de pagamento inexistente);
- CEN-29 (liquidação em dobro);
- CEN-30 (`amount` numérico);
- CEN-36 (fuso).

## 5. Ambiente integrado e E2E

- **Funcional local:**
  - WireMock para o consent-service e o arranjo, com atraso, 5xx e conexão recusada. É usado em CEN-23, CEN-27, CEN-28 e CEN-29.
  - Os stubs usam os exemplos dos contratos consumidos, ou são validados contra cópias de `consents-api.yaml` e `settlement-api.yaml` em `contracts/consumidos/` (pack rest-api, seção 6). **Lacuna:** o schema `Consent` não tem exemplo.
  - Para provar que um evento **não** saiu, a ausência é verificada pela porta `EventStreamTestSupport` depois de confirmar que a requisição terminou.
- **Integrado:**
  - CEN-35 exige Docker (Toxiproxy) e é pulado no modo embedded, com aviso.
  - CEN-36 mora no consent-service: o plano daquele componente recebe o cenário, e o time precisa ser avisado.
- **`payment-initiation-service-api-test` (uat), CEN-37:**
  - precisa de massa própria: consentimento criado e autorizado pelo teste, com IDs únicos;
  - precisa de leitura do tópico de uat;
  - precisa de um arranjo em uat que aceite o pedido.
- **E2E do domínio (`jornada-pagamento-consentimento-unico`), CEN-38 e CEN-39:**
  - o CEN-39 depende do simulador configurável em uat (rejeição por centavos);
  - **Lacuna:** se uat usar um arranjo real de homologação, a rejeição não é controlável. A alternativa é cobrir a rejeição no integrado do payment-status-processor e manter só o caminho feliz no E2E.

## 6. Performance (checklist PF)

- **PF-01:** `findByIdempotencyKey` sem índice, executada em toda criação. A correção do RISCO-2 com UNIQUE cria o índice.
- **PF-02:** duas chamadas síncronas em série, sem timeout.
- **PF-09:** transação do banco aberta durante as chamadas HTTP e a publicação.
- Os três podem ser resolvidos no MR. **Envolver o centro de performance:** condicional. Sim, se P-20 indicar volume alto no `POST /payments` (caminho de escrita da JOR-001).

## 7. Suposições, lacunas e perguntas

- **Suposições:**
  - O contrato `payments-api.yaml` define os status HTTP (201, 400, 422), os códigos de erro e os tamanhos usados como resultado esperado.
  - Três invariantes foram tratados como consequência direta das regras, não como regra nova:
    - "pagamento recusado ou não criado não é enviado ao arranjo" (REGRA-4);
    - "no máximo uma liquidação por solicitação" (REGRA-5);
    - "sem consentimento verificado não há pagamento" (REGRA-1).
  - O INSERT do pagamento só acontece no commit (riscos.md, seção 6). O CEN-32 confirma.
- **Lacunas:**
  - não há autenticação (CEN-40);
  - não há aviso externo à iniciadora (P-12);
  - o contrato não tem exemplos;
  - em uat, a rejeição pode não ser controlável (CEN-39).
- **Perguntas:**
  - P-1 a P-20 (`analise.md`) e P-21 a P-23 (`riscos.md`).
  - **Bloqueiam resultados esperados:** P-1, P-2, P-3, P-4, P-5, P-6, P-7, P-8, P-9, P-10, P-11, P-12, P-13, P-14, P-15, P-17, P-18, P-21 e P-23.
  - As que mais pesam: P-1, P-3, P-7/P-9 e P-10.
- **Próximo passo:** `qa-design-casos`. Depois, abrir o MR de plano com `qa/historias/PAG-101/`. O aprovador não pode ser o autor, e o merge registra a aprovação.

> **Aprovação:** aprovado pelo mantenedor em 02/12/2026, depois de ligar o LAC-2/CEN-12 à REGRA-1. Os resultados "a confirmar (P-n)" continuam dependendo das respostas do PO.
