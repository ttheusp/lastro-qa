# Mapa do sistema: formato v1

> Status: **proposta da Fase 1** ([ADR-0007](adr/0007-mapa-do-sistema.md)). O schema validável está em [framework/schemas/system-map.schema.json](../framework/schemas/system-map.schema.json). Os exemplos abaixo são **ilustrativos**. O mapa oficial do domínio de referência será escrito na Fase 3.

## 1. Para que serve

O mapa registra a visão sistêmica que hoje só existe na cabeça do QA (seção 4 do briefing): **quem lê e quem escreve cada entidade**, por qual meio, com quais garantias. A skill `qa-planejar` consulta o mapa na etapa de riscos para aplicar o checklist 6.6 (RS-01 a RS-16). Por isso o formato privilegia o que alimenta esse checklist: múltiplos escritores, transições, idempotência, ordem de eventos e garantias desconhecidas.

O mapa não é o contexto do componente. O `qa/contexto.md` ([ADR-0018](adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)) guarda o que o mapa não diz (regras confirmadas, convenções de teste, riscos recorrentes, decisões) e não repete a estrutura que está aqui.

## 2. Modelo

Três tipos de documento YAML, todos com `apiVersion: qa-framework/system-map/v1`:

| `kind` | Quem escreve | Onde fica | Conteúdo |
|---|---|---|---|
| `Component` | O time do componente (N3), revisado no MR | `.qa/system-map/component.yaml` no repositório do componente | Responsabilidades, stores, **entidades das quais é dono** (com máquina de estados e índices), **acessos a entidades** (leitura e escrita, campos, transições, meio), APIs expostas e consumidas, tópicos produzidos e consumidos com as suas garantias |
| `ComponentFacts` | O extrator, nunca à mão | `.qa/system-map/component.generated.yaml` | Só os **fatos** encontrados no código e na configuração (tópicos, endpoints, clients HTTP, entidades, índices), cada um com a evidência (arquivo:linha) |
| `Domain` | O dono do domínio | Repositório central do mapa do domínio | Lista de componentes, sistemas externos e **jornadas críticas** (com a tag dos testes E2E) |

Princípios do formato:

- **`unknown` é um valor válido e desejado.** É melhor declarar "não sei se é idempotente" do que omitir. O validador transforma cada `unknown` numa lacuna, e a análise de risco a trata como risco (regra 6 do briefing: declarar lacunas).
- **O dono declara a máquina de estados, e cada escritor declara o próprio acesso.** A redundância é proposital. Se as duas declarações divergem, isso é um achado.
- **A semântica é humana e os fatos são automáticos.** O extrator não adivinha garantias de ordem ou de idempotência. Ele só aponta o que existe no código e não está declarado (drift).
- **Ele referencia os contratos em vez de copiá-los.** `spec` aponta para o OpenAPI, e `schema` aponta para o JSON Schema do evento ([ADR-0008](adr/0008-testes-de-contrato.md)).

## 3. Exemplo (ilustrativo)

`payment-initiation-service/.qa/system-map/component.yaml`:

```yaml
apiVersion: qa-framework/system-map/v1
kind: Component
metadata:
  name: payment-initiation-service
  domain: payments
  team: time-pagamentos
  description: Recebe e gerencia pedidos de pagamento iniciados pelo cliente.
spec:
  type: service
  responsibilities:
    - Criar pagamentos vinculados a um consentimento autorizado
    - Cancelar pagamentos ainda não liquidados
  stores:
    - id: payments-db
      technology: postgresql
      purpose: system-of-record
      sharedWith: [payment-status-processor]   # banco compartilhado: fica explícito
  entities:
    - name: Payment
      store: payments-db
      identity: paymentId
      concurrencyControl: unknown               # lacuna: vira risco na análise
      indexes:
        - fields: [consentId, status]
          reason: Busca de pagamentos ativos por consentimento
      stateMachine:
        field: status
        initial: CREATED
        states:
          - name: CREATED
          - name: PENDING_SETTLEMENT
          - { name: SETTLED, final: true }
          - { name: REJECTED, final: true }
          - { name: CANCELLED, final: true }
        transitions:
          - { from: CREATED, to: PENDING_SETTLEMENT, by: payment-initiation-service, trigger: "api:POST /payments" }
          - { from: PENDING_SETTLEMENT, to: CANCELLED, by: payment-initiation-service, trigger: "api:POST /payments/{id}/cancel" }
          - { from: PENDING_SETTLEMENT, to: SETTLED, by: payment-status-processor, trigger: "topic:settlement.result.v1" }
          - { from: PENDING_SETTLEMENT, to: REJECTED, by: payment-status-processor, trigger: "topic:settlement.result.v1" }
  entityAccess:
    - entity: Payment
      mode: read-write
      fields: [status, updatedAt]
      transitions: ["CREATED->PENDING_SETTLEMENT", "PENDING_SETTLEMENT->CANCELLED"]
      via: "api:POST /payments/{id}/cancel"
    - entity: Consent
      mode: read
      via: "api:GET /consents/{id}"
  apis:
    provides:
      - id: payments-api
        type: rest
        spec: contracts/openapi/payments-api.yaml
        operations:
          - { id: createPayment, method: POST, path: /payments, idempotency: idempotency-key, writes: [Payment], reads: [Consent] }
          - { id: cancelPayment, method: POST, path: "/payments/{id}/cancel", idempotency: unknown, writes: [Payment] }
    consumes:
      - { component: consent-service, api: consents-api, operations: [getConsent], timeout: 2s, retries: 1 }
  topics:
    produces:
      - name: payments.created.v1
        key: paymentId
        schema: contracts/events/payments.created.v1.schema.json
        ordering: per-key
        delivery: at-least-once
```

`payment-status-processor/.qa/system-map/component.yaml`:

```yaml
apiVersion: qa-framework/system-map/v1
kind: Component
metadata:
  name: payment-status-processor
  domain: payments
  team: time-pagamentos
  description: Aplica no pagamento o resultado da liquidação.
spec:
  type: consumer
  responsibilities:
    - Atualizar o status do pagamento conforme o resultado do arranjo
  entityAccess:
    - entity: Payment
      mode: write
      fields: [status, settledAt]
      transitions: ["PENDING_SETTLEMENT->SETTLED", "PENDING_SETTLEMENT->REJECTED"]
      via: "topic:settlement.result.v1"
  topics:
    consumes:
      - name: settlement.result.v1
        group: payment-status-processor
        idempotency: unknown
        assumesOrdering: unknown
        retry: 3 tentativas com backoff exponencial
        dlq: settlement.result.v1.dlq
```

`system-map/payments/domain.yaml` (repositório central):

```yaml
apiVersion: qa-framework/system-map/v1
kind: Domain
metadata:
  name: payments
  description: Pagamentos iniciados com consentimento do cliente.
  owner: time-pagamentos
spec:
  components: [consent-service, payment-initiation-service, payment-status-processor, settlement-simulator]
  externalSystems:
    - name: settlement-arrangement
      description: Arranjo de liquidação (simulado pelo settlement-simulator)
      topics: [settlement.result.v1]
  journeys:
    - id: JOR-001
      name: Pagamento imediato com consentimento autorizado
      critical: true
      owner: time-pagamentos
      e2eTag: jornada-pagamento-imediato
      steps:
        - { component: consent-service, action: "api:POST /consents/{id}/authorise" }
        - { component: payment-initiation-service, action: "api:POST /payments" }
        - { component: settlement-simulator, action: "topic:settlement.result.v1" }
        - { component: payment-status-processor, action: "topic:settlement.result.v1" }
```

O que o validador reporta para esse exemplo, e que alimenta diretamente a análise de risco. Cada achado vem em linguagem de negócio, com três partes:

```text
[RISCO] Entidade Payment · MAPA-005
  O que o mapa diz: O status de Payment é alterado por 2 componentes. A partir de PENDING_SETTLEMENT, podem acontecer
                    ao mesmo tempo: CANCELLED, por payment-initiation-service pela API (POST /payments/{id}/cancel);
                    ou SETTLED/REJECTED, por payment-status-processor pelo Kafka (tópico settlement.result.v1).
                    Nenhum controle de concorrência está declarado.
  Por que importa:  Se duas dessas mudanças acontecerem quase ao mesmo tempo, a última a gravar vence: uma pode desfazer
                    a outra. Sobrescrita, concorrência e regressão de estado: RS-01, RS-02, RS-08.
  O que fazer:      Pergunte ao PO qual deve ser o estado final em cada combinação. Planeje um teste integrado com as
                    escritas em paralelo. Declare no mapa como a concorrência é controlada.

[LACUNA] Componente payment-initiation-service · MAPA-007
  O que o mapa diz: Não se sabe o que acontece se POST /payments/{id}/cancel for chamado duas vezes.
  Por que importa:  Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).
  O que fazer:      Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário no plano.
```

As categorias são:

| Categoria | O que significa |
|---|---|
| **ERRO** | O mapa está inconsistente e precisa ser corrigido antes de ser usado |
| **RISCO** | Risco sistêmico a tratar na análise da história (pergunta + teste) |
| **LACUNA** | Informação que ninguém declarou; vira pergunta e, enquanto não for respondida, é tratada como risco |

É exatamente o risco de sobrescrita, regressão de estado e concorrência do exemplo da seção 4 do briefing, agora detectado por regra.

## 4. Regras de validação

O schema garante a estrutura. O validador (`tools/system-map`) aplica as regras semânticas sobre o **mapa agregado** do domínio:

| Regra | Categoria | Verificação |
|---|---|---|
| MAPA-001 | ERRO | Referências resolvem: entidade, componente, API e operação citados existem |
| MAPA-002 | ERRO | Todo tópico consumido tem produtor no domínio ou está em `externalSystems` |
| MAPA-003 | ERRO | Máquina de estados consistente: `initial`, `from` e `to` existem. Estado `final` não tem transição de saída. Todo estado é alcançável |
| MAPA-004 | RISCO | Transição de regressão (para um estado anterior na lista) sem `allowedRegression: true` |
| MAPA-005 | RISCO | Entidade ou campo com mais de um escritor, ou escrito por mais de um meio (API e consumidor) |
| MAPA-006 | ERRO | Transição da máquina de estados cujo `by` não declara a mesma transição em `entityAccess`, ou o contrário |
| MAPA-007 | LACUNA | Valores `unknown` em concorrência, idempotência, ordem, entrega, timeout ou retries |
| MAPA-008 | ERRO no `validate` (com o `component.generated.yaml` ao lado) | Fato em `ComponentFacts` sem declaração no `Component` (drift). Declaração sem fato gera só aviso |
| MAPA-009 | ERRO | Passo de jornada aponta para um componente ou ação inexistente |
| MAPA-010 | ERRO | Jornada `critical: true` sem `e2eTag` (regra 6.1: cenário crítico tem E2E) |
| MAPA-011 | RISCO (performance) | Operação `GET` de listagem sem `pagination` declarada, ou leitura por campos sem índice correspondente quando o extrator encontrou a consulta (checklist 6.7) |

## 5. Renderização (Mermaid)

O gerador produz três visões a partir do mapa agregado:

**Domínio:** componentes, tópicos e stores.

```mermaid
flowchart LR
  consent[consent-service]
  init[payment-initiation-service]
  proc[payment-status-processor]
  sim[settlement-simulator]
  db[(payments-db)]
  t1([payments.created.v1])
  t2([settlement.result.v1])
  init -- "GET /consents/{id}" --> consent
  init -- produz --> t1
  t1 --> sim
  sim -- produz --> t2
  t2 --> proc
  init -- escreve Payment --> db
  proc -- "escreve Payment ⚠" --> db
```

**Entidade:** máquina de estados, com o escritor em cada transição.

```mermaid
stateDiagram-v2
  [*] --> CREATED
  CREATED --> PENDING_SETTLEMENT: initiation (API)
  PENDING_SETTLEMENT --> CANCELLED: initiation (API)
  PENDING_SETTLEMENT --> SETTLED: status-processor (Kafka)
  PENDING_SETTLEMENT --> REJECTED: status-processor (Kafka)
  SETTLED --> [*]
  REJECTED --> [*]
  CANCELLED --> [*]
```

**Jornada:** um `sequenceDiagram` por jornada, na ordem dos `steps`.

## 6. Geração parcial automática

O extrator lê **código-fonte e configuração** (não precisa compilar) e escreve `component.generated.yaml`:

| Fato | De onde |
|---|---|
| Tópicos consumidos | `@KafkaListener(topics=…)`, propriedades em `application*.yml` |
| Tópicos produzidos | Chamadas a `KafkaTemplate.send(…)` com nome constante ou propriedade |
| Endpoints expostos | `@RequestMapping`/`@GetMapping`… ou o arquivo OpenAPI em `contracts/` |
| Clients HTTP | `@HttpExchange`, `RestClient`/`WebClient` com URL base em propriedade, Feign |
| Stores e entidades | Dependências do build (driver), `@Entity`/`@Document`, repositórios Spring Data |
| Índices | Migrações Flyway/Liquibase (`CREATE INDEX`), `@Indexed`/`@CompoundIndex` |

Os fatos que não dá para extrair com segurança (garantias, máquina de estados, campos escritos) são mantidos pelo time, com ajuda da skill `qa-mapa-sistema`. A skill lê o código e propõe o diff do `component.yaml` para revisão humana.

## 7. Ciclo de manutenção

1. Um MR que muda tópicos, endpoints, entidades ou estados **atualiza o `component.yaml` no mesmo MR**. A skill `qa-revisao-suite` cobra isso.
2. O dev roda o extrator e o validador antes do push ([guia 05, item 4](uso/05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)). Se há drift (MAPA-008), o validador dá ERRO. O framework não traz job de CI para isso ([ADR-0026](adr/0026-sem-templates-de-ci.md)); o time pode pôr os dois comandos no pipeline.
3. Um job agendado no repositório central do domínio busca os fragmentos dos componentes (GitLab API, token só de leitura), agrega, valida as regras entre componentes, gera os diagramas e publica uma nova versão.
4. Os componentes recebem o **snapshot agregado** pelo sync, em `.qa/system-map/dominio/`, somente leitura. Com o GitLab MCP, a skill pode ler a versão mais recente direto do repositório central.

No piloto, com poucos componentes, os passos 3 e 4 podem começar manuais. O formato não muda.

## 8. Alternativas consideradas

Os detalhes estão no [ADR-0007](adr/0007-mapa-do-sistema.md). Em resumo: o catálogo do Backstage, o AsyncAPI e o Structurizr/C4 descrevem componentes e interfaces, mas **nenhum descreve "quem escreve qual estado de qual entidade"**, que é o centro do checklist 6.6. O formato v1 usa nomes compatíveis com esses padrões (`Component`, `Domain`, `spec`, `metadata`), o que facilita exportar para eles no futuro.
