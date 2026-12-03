# Mapa do domínio payments

> Gerado por tools/system-map a partir dos arquivos do mapa. Não edite: altere os YAML e gere de novo.

## Componentes, tópicos e stores

```mermaid
flowchart LR
  consent_service[consent-service]
  payment_initiation_service[payment-initiation-service]
  payment_status_processor[payment-status-processor]
  settlement_simulator[settlement-simulator]
  t_payments_status_changed_v1([payments.status-changed.v1])
  t_settlement_result_v1([settlement.result.v1])
  s_consents_db[(consents-db)]
  s_payments_db[(payments-db)]
  t_payments_status_changed_v1 --> consent_service
  payment_initiation_service -- produz --> t_payments_status_changed_v1
  payment_initiation_service -- "getConsent" --> consent_service
  payment_initiation_service -- "requestSettlement" --> settlement_simulator
  payment_status_processor -- produz --> t_payments_status_changed_v1
  t_settlement_result_v1 --> payment_status_processor
  settlement_simulator -- produz --> t_settlement_result_v1
  consent_service -- "escreve Consent" --> s_consents_db
  payment_initiation_service -- "escreve Payment" --> s_payments_db
  payment_status_processor -- "escreve Payment ⚠" --> s_payments_db
```

## Estados de Consent (dono: consent-service)

```mermaid
stateDiagram-v2
  [*] --> AWAITING_AUTHORISATION
  AWAITING_AUTHORISATION --> AUTHORISED: consent-service (api)
  AWAITING_AUTHORISATION --> REJECTED: consent-service (api)
  AWAITING_AUTHORISATION --> EXPIRED: consent-service (job)
  AUTHORISED --> REVOKED: consent-service (api)
  AUTHORISED --> EXPIRED: consent-service (job)
  AUTHORISED --> CONSUMED: consent-service (topic)
  REJECTED --> [*]
  REVOKED --> [*]
  EXPIRED --> [*]
  CONSUMED --> [*]
```

## Estados de Payment (dono: payment-initiation-service)

```mermaid
stateDiagram-v2
  [*] --> PENDING_SETTLEMENT
  PENDING_SETTLEMENT --> CANCELLED: payment-initiation-service (api)
  PENDING_SETTLEMENT --> SETTLED: payment-status-processor (topic)
  PENDING_SETTLEMENT --> REJECTED: payment-status-processor (topic)
  SETTLED --> [*]
  REJECTED --> [*]
  CANCELLED --> [*]
```

## JOR-001 – Pagamento com consentimento único (crítica, E2E: `jornada-pagamento-consentimento-unico`)

```mermaid
sequenceDiagram
  participant consent_service as consent-service
  participant payment_initiation_service as payment-initiation-service
  participant settlement_simulator as settlement-simulator
  participant payment_status_processor as payment-status-processor
  consent_service->>consent_service: api:POST /consents · Iniciadora cria o consentimento único
  consent_service->>consent_service: api:POST /consents/{id}/authorise · Cliente autoriza
  consent_service->>payment_initiation_service: api:POST /payments · Iniciadora inicia o pagamento
  payment_initiation_service->>settlement_simulator: api:POST /settlements · Pagamento enviado ao arranjo
  settlement_simulator->>payment_status_processor: topic:settlement.result.v1 · Resultado aplicado ao pagamento
  payment_status_processor->>consent_service: topic:payments.status-changed.v1 · Consentimento único consumido
```

## JOR-002 – Cancelamento de pagamento pendente (crítica, E2E: `jornada-cancelamento-pagamento`)

```mermaid
sequenceDiagram
  participant payment_initiation_service as payment-initiation-service
  participant payment_status_processor as payment-status-processor
  payment_initiation_service->>payment_initiation_service: api:POST /payments · Iniciadora inicia o pagamento
  payment_initiation_service->>payment_initiation_service: api:POST /payments/{id}/cancel · Iniciadora cancela antes da liquidação
  payment_initiation_service->>payment_status_processor: topic:settlement.result.v1 · Resultado do arranjo chega depois
```

## JOR-003 – Conciliação de pagamentos por consentimento

```mermaid
sequenceDiagram
  participant payment_initiation_service as payment-initiation-service
  payment_initiation_service->>payment_initiation_service: api:GET /payments · Iniciadora lista os pagamentos do consentimento
```

## Achados do validador

| Categoria | Quantos | O que significa |
|---|---|---|
| **ERRO** | 0 | O mapa está inconsistente. Corrija o YAML antes de usá-lo na análise |
| **RISCO** | 3 | Risco sistêmico que a análise de risco da história precisa tratar (pergunta ao PO + teste) |
| **LACUNA** | 14 | Informação que ninguém declarou. Vira pergunta para o time; enquanto não for respondida, é tratada como risco |

### RISCO

#### Entidade Consent · MAPA-005

- **O que o mapa diz:** O status de Consent é alterado por consent-service, por 3 caminhos independentes. A partir de AWAITING_AUTHORISATION, podem acontecer ao mesmo tempo: AUTHORISED, por consent-service pela API (POST /consents/{id}/authorise); ou REJECTED, por consent-service pela API (POST /consents/{id}/reject); ou EXPIRED, por consent-service por job agendado (expire-consents). A partir de AUTHORISED, podem acontecer ao mesmo tempo: REVOKED, por consent-service pela API (POST /consents/{id}/revoke); ou EXPIRED, por consent-service por job agendado (expire-consents); ou CONSUMED, por consent-service pelo Kafka (tópico payments.status-changed.v1). Nenhum controle de concorrência está declarado.
- **Por que importa:** Se duas dessas mudanças acontecerem quase ao mesmo tempo, a última a gravar vence: uma pode desfazer a outra (ex.: um registro cancelado ou revogado mudar para outro estado final). Sobrescrita, concorrência e regressão de estado: RS-01, RS-02, RS-08.
- **O que fazer:** Pergunte ao PO qual deve ser o estado final em cada combinação. Planeje um teste integrado com as escritas em paralelo. Declare no mapa como a concorrência é controlada (concurrencyControl).

#### Entidade Payment · MAPA-005

- **O que o mapa diz:** O status de Payment é alterado por 2 componentes. A partir de PENDING_SETTLEMENT, podem acontecer ao mesmo tempo: CANCELLED, por payment-initiation-service pela API (POST /payments/{id}/cancel); ou SETTLED/REJECTED, por payment-status-processor pelo Kafka (tópico settlement.result.v1). Nenhum controle de concorrência está declarado.
- **Por que importa:** Se duas dessas mudanças acontecerem quase ao mesmo tempo, a última a gravar vence: uma pode desfazer a outra (ex.: um registro cancelado ou revogado mudar para outro estado final). Sobrescrita, concorrência e regressão de estado: RS-01, RS-02, RS-08.
- **O que fazer:** Pergunte ao PO qual deve ser o estado final em cada combinação. Planeje um teste integrado com as escritas em paralelo. Declare no mapa como a concorrência é controlada (concurrencyControl).

#### Componente payment-initiation-service · MAPA-011

- **O que o mapa diz:** GET /payments devolve uma lista sem paginação.
- **Por que importa:** Com volume alto, a resposta fica grande e lenta, e a consulta precisa de índice no banco (PF-01, PF-04).
- **O que fazer:** Pergunte o volume esperado e o limite por página. Confira o índice na migração. Se o volume for alto, sinalize o centro de performance.

### LACUNA

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não está declarado como Consent evita que duas atualizações simultâneas se sobrescrevam.
- **Por que importa:** Sem essa informação não dá para avaliar lost update e sobrescrita (RS-02).
- **O que fazer:** Pergunte ao time de dev: lock otimista (@Version), lock pessimista, update condicional ou nada? Registre em concurrencyControl.

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não se sabe o que acontece se POST /consents/{id}/authorise for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).
- **Por que importa:** Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
- **O que fazer:** Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano.

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não se sabe o que acontece se POST /consents/{id}/reject for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).
- **Por que importa:** Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
- **O que fazer:** Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano.

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não se sabe o que acontece se POST /consents/{id}/revoke for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).
- **Por que importa:** Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
- **O que fazer:** Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano.

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não se sabe se consent-service trata evento repetido do tópico payments.status-changed.v1.
- **Por que importa:** O Kafka pode reentregar o mesmo evento. Sem tratamento, o efeito acontece duas vezes (RS-04).
- **O que fazer:** Pergunte como a duplicidade é tratada (ex.: deduplicação por eventId). Planeje um teste com o mesmo evento publicado duas vezes.

#### Componente consent-service · MAPA-007

- **O que o mapa diz:** Não se sabe se consent-service depende da ordem dos eventos do tópico payments.status-changed.v1.
- **Por que importa:** Eventos fora de ordem podem levar a entidade a um estado antigo (RS-05, RS-08).
- **O que fazer:** Pergunte se a ordem importa e como ela é garantida. Planeje um teste com eventos fora de ordem.

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não está declarado como Payment evita que duas atualizações simultâneas se sobrescrevam.
- **Por que importa:** Sem essa informação não dá para avaliar lost update e sobrescrita (RS-02).
- **O que fazer:** Pergunte ao time de dev: lock otimista (@Version), lock pessimista, update condicional ou nada? Registre em concurrencyControl.

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não se sabe o que acontece se POST /payments/{id}/cancel for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).
- **Por que importa:** Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
- **O que fazer:** Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano.

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não está declarado o tempo máximo de espera (timeout) das chamadas para consent-service.
- **Por que importa:** Se consent-service ficar lento ou fora do ar, as requisições podem ficar presas e derrubar o tempo de resposta (RS-09, PF-02).
- **O que fazer:** Pergunte o timeout configurado e o SLA esperado. Planeje um teste com a dependência lenta (WireMock com atraso).

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não se sabe se as chamadas para consent-service são repetidas em caso de falha.
- **Por que importa:** Retry sem idempotência no destino pode duplicar efeitos. Sem retry, uma falha momentânea vira erro para o usuário (RS-09).
- **O que fazer:** Pergunte a política de retry. Teste a falha momentânea da dependência.

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não está declarado o tempo máximo de espera (timeout) das chamadas para settlement-simulator.
- **Por que importa:** Se settlement-simulator ficar lento ou fora do ar, as requisições podem ficar presas e derrubar o tempo de resposta (RS-09, PF-02).
- **O que fazer:** Pergunte o timeout configurado e o SLA esperado. Planeje um teste com a dependência lenta (WireMock com atraso).

#### Componente payment-initiation-service · MAPA-007

- **O que o mapa diz:** Não se sabe se as chamadas para settlement-simulator são repetidas em caso de falha.
- **Por que importa:** Retry sem idempotência no destino pode duplicar efeitos. Sem retry, uma falha momentânea vira erro para o usuário (RS-09).
- **O que fazer:** Pergunte a política de retry. Teste a falha momentânea da dependência.

#### Componente payment-status-processor · MAPA-007

- **O que o mapa diz:** Não se sabe se payment-status-processor depende da ordem dos eventos do tópico settlement.result.v1.
- **Por que importa:** Eventos fora de ordem podem levar a entidade a um estado antigo (RS-05, RS-08).
- **O que fazer:** Pergunte se a ordem importa e como ela é garantida. Planeje um teste com eventos fora de ordem.

#### Componente settlement-simulator · MAPA-007

- **O que o mapa diz:** Não se sabe o que acontece se POST /settlements for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).
- **Por que importa:** Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
- **O que fazer:** Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano.

