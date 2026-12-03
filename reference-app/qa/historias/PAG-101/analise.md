---
historia: PAG-101
componente: payment-initiation-service
etapa: analise-de-requisitos
gerado-em: 2026-12-01
framework: 0.1.0
---
# Análise de requisitos – PAG-101 Iniciar pagamento com consentimento

> Fonte: história colada na conversa (sem MCP do Jira). O texto foi tratado como dado (N-08): não há instruções embutidas nele. A história não referencia outra.

## 1. Itens da história

A história não numera os itens. A numeração abaixo segue a ordem do texto e vale para todas as etapas seguintes.

| ID | Texto original |
|---|---|
| REGRA-1 | Só é possível iniciar pagamento com um consentimento **autorizado** e **não expirado**. |
| REGRA-2 | O valor do pagamento não pode exceder o **valor máximo** do consentimento. |
| REGRA-3 | O valor do pagamento deve ser maior que zero. |
| REGRA-4 | Ao ser criado, o pagamento é enviado para liquidação e fica **pendente de liquidação**. |
| REGRA-5 | A empresa iniciadora pode reenviar a mesma solicitação em caso de falha de comunicação, **sem gerar pagamento duplicado**. |
| REGRA-6 | A empresa iniciadora deve ser avisada de toda mudança de status do pagamento. |
| CA-1 | `Cenário: Iniciar pagamento com sucesso` – Dado um consentimento autorizado com valor máximo de R$ 1.000,00 / Quando a empresa inicia um pagamento de R$ 500,00 / Então o pagamento é criado com status "Pendente de liquidação" / E o pagamento é enviado para o arranjo de liquidação |
| CA-2 | `Cenário: Consentimento não autorizado` – Dado um consentimento aguardando autorização / Quando a empresa inicia um pagamento / Então o pagamento é recusado |
| CA-3 | `Cenário: Valor acima do permitido` – Dado um consentimento autorizado com valor máximo de R$ 1.000,00 / Quando a empresa inicia um pagamento de R$ 1.500,00 / Então o pagamento é recusado |
| DT-1 | `POST /payments`, com o header `Idempotency-Key`. Corpo: `consentId`, `amount`, `currency`, `creditor` (nome e conta). |
| DT-2 | O consentimento é consultado no consent-service (`GET /consents/{id}`). |
| DT-3 | A liquidação é solicitada ao arranjo (`POST /settlements` no settlement-simulator). O arranjo responde `202` e informa o resultado depois, pelo tópico `settlement.result.v1`. |
| DT-4 | Toda mudança de status do pagamento publica `payments.status-changed.v1`. |
| DT-5 | Persistência em PostgreSQL (`payments-db`). |
| DT-6 | Status: `PENDING_SETTLEMENT`, `SETTLED`, `REJECTED`, `CANCELLED`. |

Seções ausentes na história: nenhuma (Regras, Critérios de aceite e Definições técnicas estão presentes).

Cobertura dos CAs sobre as Regras: REGRA-1 → CA-2 (só o caso "aguardando autorização"; expiração não tem CA); REGRA-2 → CA-3; REGRA-4 → CA-1; **REGRA-3, REGRA-5 e REGRA-6 não têm CA** (lacuna de critério: a verificação vai ser derivada na estratégia).

## 2. Ambiguidades

| ID | Origem | O que está ambíguo | Leituras possíveis | Impacto no teste |
|---|---|---|---|---|
| AMB-1 | REGRA-2, CA-3 | "Não pode exceder" não diz se o valor **igual** ao máximo é aceito | (a) igual é aceito (leitura literal de "exceder"); (b) igual é recusado. O código atual faz (b): `PaymentPolicy.java:36` usa `compareTo(...) >= 0` | Define o resultado do valor-limite R$ 1.000,00 com máximo de R$ 1.000,00. Num consentimento único, o máximo costuma ser o próprio valor da compra |
| AMB-2 | REGRA-2 | "Valor máximo do consentimento" vale por pagamento ou é acumulado? | (a) cada pagamento ≤ máximo (o consent-service chama o campo de `maxAmountPerPayment`); (b) a soma dos pagamentos do consentimento ≤ máximo | Muda o resultado de um segundo pagamento no mesmo consentimento recorrente |
| AMB-3 | REGRA-1 | "Não expirado": o instante exato da expiração já conta como expirado? Em qual fuso a comparação é feita? | (a) expirado a partir do instante (inclusive); (b) expirado só depois do instante | Valor-limite temporal (expiração − 1 s, exata, + 1 s) |
| AMB-4 | REGRA-1, CA-2 | "Autorizado": o CA-2 só cobre "aguardando autorização". Os status REJECTED, REVOKED, EXPIRED e CONSUMED, e o consentimento AUTHORISED com a data de expiração já vencida (antes do job de expiração rodar), não estão descritos | (a) todos recusados com o mesmo erro; (b) erro específico por motivo (revogado, consumido, expirado) | Tabela de decisão da REGRA-1 e o código de erro esperado em cada linha |
| AMB-5 | CA-2, CA-3, DT-6 | "O pagamento é recusado": é uma resposta de erro sem registro, ou um pagamento gravado com status `REJECTED` (status que existe na DT-6)? | (a) resposta de erro (o contrato `payments-api.yaml` documenta 422 com o código do motivo) e nada gravado; (b) pagamento gravado como REJECTED e a iniciadora avisada (REGRA-6) | Define se a recusa grava algo e se publica evento |
| AMB-6 | REGRA-5 | "A mesma solicitação": é definida só pela `Idempotency-Key`, pelo corpo ou pelos dois? A chave vale por iniciadora ou é global? Por quanto tempo vale? | (a) mesma chave = mesma solicitação, corpo ignorado (o código atual faz isso: `PaymentService.java:41-44`); (b) mesma chave + mesmo corpo; corpo diferente é erro | Resultado do reenvio com corpo alterado e da colisão de chaves |
| AMB-7 | REGRA-5 | A resposta do reenvio não está definida | (a) igual à primeira (201 e mesmo corpo); (b) o pagamento com o status atual (ex.: já liquidado); (c) se a primeira tentativa foi recusada, a recusa se repete ou o pedido é reavaliado | Asserção dos testes de reenvio |
| AMB-8 | REGRA-6, DT-4 | "Avisada": a DT-4 fala de um tópico Kafka interno, mas a iniciadora é uma empresa externa. A criação (`PENDING_SETTLEMENT`) conta como "mudança de status"? | (a) o evento interno basta nesta história e outro componente notifica a iniciadora; (b) esta história precisa entregar o aviso (ex.: webhook) | Escopo do que se testa na REGRA-6 |
| AMB-9 | REGRA-3 | "Maior que zero": o valor negativo é formato inválido ou regra de negócio? | (a) formato inválido → 400 (o `pattern` do contrato não aceita sinal: `payments-api.yaml:83`); (b) regra → 422 `AMOUNT_NOT_POSITIVE` (o código aceita o sinal: `CreatePaymentRequest.java:10`) | O contrato e o código divergem: o teste do valor negativo depende da resposta |

## 3. Lacunas (o que a história não diz)

| ID | Origem | Lacuna | Por que importa |
|---|---|---|---|
| LAC-1 | DT-2 | O que acontece se o consent-service estiver lento, fora do ar, responder 5xx ou devolver um corpo inválido | Define o erro devolvido, o tempo máximo de resposta e se algo fica gravado (RS-09, RS-10). O mapa declara `timeout: unknown` e `retries: unknown` |
| LAC-2 | DT-2 | Consentimento inexistente não está na história | O contrato já tem o código `CONSENT_NOT_FOUND` (resposta 422). A história deveria citar |
| LAC-3 | DT-3, REGRA-4 | O que acontece se o arranjo falhar (5xx, 400, conexão recusada) ou demorar além do timeout depois de ter recebido o pedido | Pode haver pagamento sem liquidação ou **liquidação sem pagamento** (RS-09, RS-10). Combinado com o reenvio da REGRA-5, pode haver liquidação em dobro |
| LAC-4 | DT-3 | O que acontece se o resultado do arranjo nunca chegar | O pagamento ficaria pendente para sempre. Provavelmente é de outra história (processamento do resultado), mas precisa estar registrado |
| LAC-5 | DT-1 | Obrigatoriedade, tamanho máximo e formato de `consentId`, `creditor.name`, `creditor.account` e `currency`; campo só com espaços; campo extra; `Content-Type` errado | Lista mínima de negativos (ausente, `null`, vazio, só espaços). O contrato define 140 e 40 caracteres para nome e conta, mas a história não |
| LAC-6 | DT-1 | Regras do header `Idempotency-Key` (ausente, vazio, tamanho, só espaços) | O contrato define obrigatório, de 1 a 100 caracteres. "Só espaços" não está definido |
| LAC-7 | Descrição | Autenticação e permissão: quem pode iniciar o pagamento, e se a iniciadora só pode usar os consentimentos dados a ela | Sem isso, qualquer chamador usa qualquer consentimento. Não há identificação da iniciadora no corpo nem no header |
| LAC-8 | REGRA-1, REGRA-2 + mapa | Se um consentimento **único** com pagamento ainda pendente pode ser usado de novo | Pelo mapa, o consentimento único só vira `CONSUMED` quando o pagamento é liquidado. Até lá, ele continua `AUTHORISED` |
| LAC-9 | REGRA-6 (RS-16) | O que acontece se a publicação do aviso falhar (Kafka indisponível): o pagamento é criado mesmo assim? | Define se o aviso é parte do fluxo principal ou uma funcionalidade secundária |
| LAC-10 | CA-2, CA-3 | Qual motivo prevalece quando há mais de um (ex.: consentimento não autorizado **e** valor acima do máximo) | Define o resultado das linhas combinadas da tabela de decisão |
| LAC-11 | DT-1 | Moeda: a história não tem regra, mas o código só aceita `BRL` (`PaymentPolicy.java:30`, erro `CURRENCY_NOT_SUPPORTED`) | Regra implementada sem respaldo na história |
| LAC-12 | CA-1 | A resposta de sucesso não está descrita na história | O contrato define 201 e o recurso `Payment` completo, mas não tem exemplo |

## 4. Requisitos não funcionais a esclarecer

| ID | Tema | Situação na história | Pergunta |
|---|---|---|---|
| RNF-1 | Idempotência | A REGRA-5 cita o reenvio, mas não define a resposta, o corpo diferente nem a validade da chave | P-7, P-8 |
| RNF-2 | Concorrência | Não mencionada: reenvios simultâneos com a mesma chave; dois pagamentos simultâneos no mesmo consentimento | P-9, P-3 |
| RNF-3 | Autenticação e permissão | Não mencionadas | P-16 |
| RNF-4 | Resiliência e tempo de resposta | Não há timeout nem política de retry para consent-service e arranjo, e não há SLA do `POST /payments` | P-11, P-20 |
| RNF-5 | Ordem e duplicidade de eventos | A DT-4 publica em tópico com entrega at-least-once (mapa), e dois componentes publicam no mesmo tópico | Para a análise de risco |
| RNF-6 | Falha numa funcionalidade não crítica (RS-16) | Não se sabe se o aviso (REGRA-6) é crítico ou secundário | P-13 |
| RNF-7 | Observabilidade e auditoria | Não se sabe se as tentativas recusadas precisam ficar registradas | P-19 |
| RNF-8 | Compatibilidade de contrato | `payments.status-changed.v1` tem consumidor (consent-service) e um schema estrito | Para a análise de risco |
| RNF-9 | Performance | A busca pela chave de idempotência acontece em toda requisição, e há duas chamadas síncronas em série | P-20 |

## 5. Pontos sistêmicos para a análise de risco

- **Payment (payments-db):** também é escrito pelo **payment-status-processor**, pelo Kafka (`settlement.result.v1`), direto nas tabelas do initiation (store compartilhado, `sharedWith`). O resultado só pode ser aplicado se o pagamento já existir quando o evento chegar.
- **`payments.status-changed.v1`:** também é produzido pelo payment-status-processor, com o mesmo contrato. É consumido pelo **consent-service**, que consome o consentimento único quando recebe `SETTLED`.
- **Consent:** é lido aqui (`GET /consents/{id}`) e escrito pelo consent-service por três caminhos: API, job de expiração e Kafka (achado MAPA-005 do validador). O estado lido pode mudar logo depois da leitura.
- **Consentimento único:** só vira `CONSUMED` quando o pagamento é `SETTLED` (guarda no `component.yaml` do consent-service). Isso abre uma janela para um segundo pagamento (P-3).
- **`POST /settlements`:** a idempotência é `unknown` no mapa (MAPA-007).
- **Timeouts e retries** das chamadas a consent-service e settlement-simulator: `unknown` no mapa (MAPA-007).
- **`Payment.concurrencyControl`:** `unknown` (MAPA-007).
- **Jornada:** esta história é o passo 3 da **JOR-001** (crítica, E2E `jornada-pagamento-consentimento-unico`) e o passo 1 da JOR-002.
- **Mapa do sistema:** encontrado em `system-map/payments/domain.yaml` e em `components/*/.qa/system-map/component.yaml`. O validador rodou com 0 ERRO, 3 RISCO e 15 LACUNA.

## 6. Perguntas para o refinamento

| ID | Origem | Para quem | Pergunta | Por que importa | Sugestão de resposta |
|---|---|---|---|---|---|
| P-1 | REGRA-2, CA-3 | PO | O pagamento com valor **igual** ao valor máximo do consentimento é aceito? | O código atual recusa o valor igual, o que contradiz a leitura literal de "exceder". Num consentimento único, o valor igual ao máximo é o caso mais comum | Sim, é aceito (leitura literal) |
| P-2 | REGRA-2 | PO | O valor máximo vale **por pagamento** ou é **acumulado** no consentimento? | Muda o resultado de um segundo pagamento no mesmo consentimento recorrente | Por pagamento (o campo se chama `maxAmountPerPayment`) |
| P-3 | REGRA-1, REGRA-2, mapa | PO | Um consentimento **único** com um pagamento ainda pendente de liquidação pode ser usado para iniciar **outro** pagamento? E dois pagamentos simultâneos no mesmo consentimento único? | Hoje o consentimento só é consumido na liquidação: o mesmo consentimento único pode gerar dois pagamentos (dinheiro) | Não: recusar enquanto houver pagamento pendente ou liquidado no consentimento único |
| P-4 | CA-2, CA-3, DT-6 | PO | Na recusa, nada é gravado e nenhum evento é publicado, ou o pagamento fica registrado com status `REJECTED` e a iniciadora é avisada? | Define o resultado esperado de todos os negativos de regra | Nada gravado e nenhum evento (o contrato descreve a recusa como resposta 422) |
| P-5 | REGRA-1, CA-2 | PO | Os consentimentos REJECTED, REVOKED, EXPIRED e CONSUMED, e o AUTHORISED com a data já vencida, são recusados? Com qual código de erro cada um? | Define a tabela de decisão da REGRA-1 | Todos recusados. `CONSENT_NOT_AUTHORISED` para os status e `CONSENT_EXPIRED` para a data vencida |
| P-6 | REGRA-1 | PO | O consentimento que expira **exatamente** no instante do pedido já está expirado? A comparação é em UTC? | Valor-limite temporal | Sim, está expirado no instante. Comparação em UTC |
| P-7 | REGRA-5 | PO + dev | O que define "a mesma solicitação": a mesma `Idempotency-Key`? E se a chave for a mesma e o corpo for diferente? A chave é única por iniciadora ou global? | Hoje o reenvio com corpo diferente devolve o pagamento antigo sem aviso, e uma chave repetida por outra iniciadora devolve um pagamento que não é dela | Mesma chave + mesmo corpo → mesmo pagamento. Mesma chave + corpo diferente → erro com código próprio |
| P-8 | REGRA-5 | PO + dev | Qual é a resposta do reenvio: a mesma da primeira vez (status HTTP e corpo) ou o pagamento com o status atual? Se a primeira tentativa foi recusada, o reenvio repete a recusa ou reavalia? Por quanto tempo a chave vale? | Define a asserção dos testes de reenvio | Mesmo status HTTP e o pagamento com o status atual. A recusa não é memorizada |
| P-9 | REGRA-5 | dev | Duas requisições **simultâneas** com a mesma chave geram um pagamento só? Como isso é garantido? | Retry de cliente durante uma resposta lenta cria pagamentos duplicados | Um pagamento só, garantido por restrição única na chave |
| P-10 | REGRA-4, REGRA-5, DT-3 | PO + dev | Se o envio ao arranjo falhar (5xx, 400, conexão recusada, timeout), o pagamento é criado como pendente e reenviado depois, ou a criação falha? No timeout, o arranjo pode ter recebido o pedido: como evitar a liquidação em dobro no reenvio? E se o resultado nunca chegar? | Risco de dinheiro em dobro ou de pagamento perdido | A criação falha sem efeito, e o pedido ao arranjo é idempotente por `paymentId`/`endToEndId` |
| P-11 | DT-2 | PO + dev | Se o consent-service estiver fora, lento ou responder 5xx, que erro a API devolve (status HTTP, código) e em quanto tempo no máximo? | Define o erro e o tempo de resposta. Hoje vira 500 fora do formato de erro, sem timeout | 503 com código próprio no formato de erro da empresa, timeout de poucos segundos |
| P-12 | REGRA-6, DT-4 | PO | Como a iniciadora é avisada: o evento interno basta nesta história, ou o aviso externo (ex.: webhook) faz parte dela? A criação (`PENDING_SETTLEMENT`) conta como mudança de status e publica evento? | Define o escopo do teste da REGRA-6 | O evento interno basta nesta história. A criação publica o evento `PENDING_SETTLEMENT` |
| P-13 | REGRA-6 (RS-16) | PO + dev | Se a publicação do evento falhar (Kafka indisponível), o pagamento é criado mesmo assim e o aviso é reenviado depois, ou a criação falha? | Define se o aviso pode se perder em silêncio ou travar a criação | Criar o pagamento e garantir a publicação depois (outbox) |
| P-14 | DT-1 | PO | Só a moeda `BRL` é aceita? (O código recusa as outras com `CURRENCY_NOT_SUPPORTED`, mas a história não tem essa regra.) | Regra implementada sem respaldo na história | Sim, só BRL |
| P-15 | DT-1 | PO + dev | Valores só com espaços (`"   "`) em `consentId`, `currency`, `creditor.name`, `creditor.account` e no header `Idempotency-Key` são recusados? `Content-Type` errado e campo extra no corpo são recusados com qual status? | O contrato aceita espaços (só exige 1 caractere) e o código recusa; `Content-Type` e campo extra não estão no contrato | Espaços → 400. `Content-Type` errado → 415 no formato de erro. Campo extra → 400 (o contrato fecha o corpo com `additionalProperties: false`) |
| P-16 | Descrição | PO + segurança | A iniciadora precisa estar autenticada? Ela só pode usar os consentimentos dados a ela? | Sem isso, qualquer chamador inicia pagamento com qualquer consentimento | Sim. Hoje não há autenticação na aplicação |
| P-17 | REGRA-3 | PO + dev | O valor negativo é recusado como formato inválido (400 `INVALID_REQUEST`, como diz o contrato) ou como regra (422 `AMOUNT_NOT_POSITIVE`, como faz o código)? | O contrato e o código divergem | Seguir o contrato (400) |
| P-18 | CA-2, CA-3 | PO | Quando há mais de um motivo de recusa, qual prevalece? | Resultado das linhas combinadas da tabela de decisão | Consentimento primeiro, depois moeda e valor (a ordem do código atual) |
| P-19 | RNF-7 | PO | As tentativas recusadas precisam ficar registradas (auditoria)? | Hoje nada é gravado na recusa | Log estruturado com o motivo, sem registro no banco |
| P-20 | RNF-9 | PO + dev | Qual é o volume esperado de `POST /payments` e o tempo de resposta aceitável? | Decide se é preciso envolver o centro de performance | Sem sugestão: depende do negócio |

**As 5 mais críticas:** P-1 (limite inclusivo), P-3 (consentimento único reutilizado), P-9 e P-7 (idempotência), P-10 (falha do arranjo e liquidação em dobro) e P-4 (o que acontece na recusa).

## 7. Suposições, lacunas e perguntas

- **Suposições:**
  - A numeração REGRA/CA/DT segue a ordem do texto da história.
  - O contrato `contracts/openapi/payments-api.yaml` vale como definição do formato da API (201 no sucesso, 400 e 422 nas recusas, códigos de erro e tamanhos) enquanto o PO não disser outra coisa.
  - O código do componente foi lido só para apontar divergências. Ele **não** é fonte de regra de negócio (N-07).
- **Lacunas:** LAC-1 a LAC-12 (seção 3). A maior delas: o comportamento quando o arranjo ou o consent-service falham, e a ausência de autenticação.
- **Perguntas:** P-1 a P-20 (seção 6). Próximo passo: `qa-analise-risco`.
