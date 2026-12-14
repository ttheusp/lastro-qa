# Formato do mapa do sistema (guia para o agente)

Formato v1, `apiVersion: qa-framework/system-map/v1` (ADR-0007). O schema completo está em `system-map.schema.json`. Este guia diz **o que preencher, onde achar no código e o que o validador cobra**.

## 1. Documentos

| `kind` | Quem escreve | Onde fica |
|---|---|---|
| `Component` | O time, com a ajuda desta skill. Revisado no MR | `.qa/system-map/component.yaml` |
| `ComponentFacts` | Só o extrator automático. **Nunca à mão** | `.qa/system-map/component.generated.yaml` |
| `Domain` | O dono do domínio | Repositório central; snapshot em `.qa/system-map/dominio/` |

## 2. Campos do `Component`

| Campo | Obrigatório | Conteúdo |
|---|---|---|
| `metadata.name` | sim | kebab-case, igual ao nome do componente no domínio |
| `metadata.domain`, `team`, `description` | sim | Domínio, time dono, uma frase de negócio |
| `spec.type` | sim | `service`, `consumer`, `job`, `gateway` ou `external-simulator` |
| `spec.responsibilities` | sim | Frases de negócio, uma por responsabilidade |
| `spec.stores[]` | se tiver banco | `id`, `technology`, `purpose`, `sharedWith` (outros componentes que acessam o **mesmo banco** direto) |
| `spec.entities[]` | se for **dono** de entidade | `name` (PascalCase), `store`, `identity`, `concurrencyControl`, `indexes`, `stateMachine` |
| `spec.entityAccess[]` | sim, se lê ou escreve entidades | Uma linha por meio: `entity`, `mode` (`read`, `write`, `read-write`), `fields`, `transitions` (`ORIGEM->DESTINO`), `via` |
| `spec.apis.provides[]` | se expõe API | `id`, `type: rest`, `spec` (caminho do OpenAPI), `operations[]` com `id`, `method`, `path`, `idempotency`, `reads`, `writes`, `pagination` (listagens) |
| `spec.apis.consumes[]` | se chama API | `component`, `api`, `operations`, `timeout`, `retries`, `fallback` |
| `spec.topics.produces[]` | se publica | `name`, `key`, `schema`, `ordering`, `delivery`, `headers` |
| `spec.topics.consumes[]` | se consome | `name`, `group`, `idempotency`, `assumesOrdering`, `retry`, `dlq` |

Formato de `via` e `trigger`: `api:<MÉTODO> <caminho>`, `topic:<tópico>`, `job:<nome>`, `manual:<origem>`. O caminho da API é o mesmo da operação, com as variáveis entre chaves (`/payments/{id}/cancel`).

Valores aceitos (do schema):

- `concurrencyControl`: `optimistic-version`, `pessimistic-lock`, `conditional-update`, `none`, `unknown`;
- `idempotency` (operação): `idempotency-key`, `natural`, `none`, `unknown`;
- `idempotency` (consumidor): `dedup-by-event-id`, `natural`, `none`, `unknown`;
- `assumesOrdering`: `yes`, `no`, `unknown`;
- `ordering`: `per-key`, `none`, `unknown`; `delivery`: `at-least-once`, `at-most-once`, `exactly-once`, `unknown`;
- `timeout`: `500ms`, `2s`, `1m` ou `unknown`; `retries`: inteiro ≥ 0 ou `unknown`;
- `pagination`: `cursor`, `offset`, `none`, `unknown`.

## 3. Onde achar cada fato (Spring)

| Fato | Onde procurar |
|---|---|
| Endpoints | `@RestController` + `@RequestMapping` da classe + `@GetMapping`/`@PostMapping`/… do método. Confira com `contracts/openapi/*.yaml` |
| Clients HTTP | `RestClient`, `WebClient`, `RestTemplate`, `@HttpExchange`, `@FeignClient`. URL base em `application*.yml`. Timeout em `ClientHttpRequestFactory`/`HttpClient`/propriedades |
| Tópicos consumidos | `@KafkaListener(topics = …, groupId = …)`, `spring.kafka.consumer.*`, beans `DefaultErrorHandler`, `DeadLetterPublishingRecoverer` |
| Tópicos produzidos | `KafkaTemplate.send(tópico, chave, valor)` ou `ProducerRecord`. A **chave** é o 2º argumento (sem chave = `key: none`) |
| Stores | Driver no `build.gradle(.kts)`, `spring.datasource.url`, `spring.data.mongodb.*` |
| Entidades | `@Entity`/`@Table`, `@Document`, interfaces `*Repository` |
| Índices | Migrações (`db/migration/V*__*.sql`: `CREATE INDEX`, `UNIQUE`, `PRIMARY KEY`), `@Indexed`, `@CompoundIndex`, `@Table(indexes = …)` |
| Consultas | Métodos derivados (`findByConsentIdAndStatus`), `@Query`, `JdbcTemplate` (filtros e `ORDER BY`) |
| Jobs | `@Scheduled`, Quartz, `CommandLineRunner` recorrente |
| Estados e transições | O enum de status + todo método que muda o status: no domínio (`cancel()`, `settle()`), no serviço, e **`UPDATE … SET status`** direto em SQL ou JPQL (escritor oculto) |
| Escrita em banco de outro componente | `UPDATE`/`INSERT` em tabelas cujo dono é outro componente (vira `entityAccess` + `sharedWith` no store do dono) |

## 4. Prova para cada valor semântico

| Campo e valor | Prova necessária no código |
|---|---|
| `concurrencyControl: optimistic-version` | Campo `@Version` na entidade, e todos os escritores passam pela entidade (um `UPDATE` direto sem a versão anula a proteção: registre) |
| `concurrencyControl: pessimistic-lock` | `@Lock(PESSIMISTIC_WRITE)`, `SELECT … FOR UPDATE` no caminho de **todos** os escritores |
| `concurrencyControl: conditional-update` | `UPDATE … WHERE id = ? AND status = ?` com checagem das linhas afetadas, em **todos** os escritores |
| `concurrencyControl: none` | Você verificou todos os escritores (inclusive os de outros componentes, pelo mapa do domínio) e nenhum tem controle. Cite os escritores verificados |
| `idempotency: idempotency-key` | O código lê o header, guarda a chave (com `UNIQUE` ou consulta) e devolve a mesma resposta na repetição. Só o header no contrato **não basta** |
| `idempotency: natural` | Repetir a operação não muda nada **e devolve a mesma resposta de sucesso** (ex.: `PUT` que grava o mesmo valor), e você consegue explicar por quê. **Se a repetição é recusada** (ex.: 409 porque o estado já mudou), o efeito é único, mas o cliente que repetiu por timeout recebe erro: declare `unknown` e descreva o comportamento atual em `notes`. Assim a pergunta "qual é a resposta esperada na repetição?" (RS-03) não some |
| `idempotency: none` | Você verificou que a repetição cria outro efeito (ex.: `POST` sem chave cria outro registro) |
| `idempotency: dedup-by-event-id` (consumidor) | O `eventId` é guardado e consultado antes do efeito |
| `assumesOrdering: yes` | O consumidor aplica o estado do evento sem comparar com o atual (o último a chegar vence) |
| `assumesOrdering: no` | O consumidor compara versão, data ou estado antes de aplicar, ou o efeito é comutativo |
| `timeout: 2s` | Configuração explícita do client ou propriedade lida por ele |
| `retries: n` | Retry configurado (Spring Retry, Resilience4j, laço explícito) |
| `retry` / `dlq` (consumidor) | `DefaultErrorHandler` com `BackOff`, `DeadLetterPublishingRecoverer` ou `@RetryableTopic` |
| `ordering: per-key` | O `send` usa uma chave de negócio (ex.: `paymentId`) |
| `delivery: at-least-once` | Producer com retries (o padrão do cliente Kafka) e sem transação: declare como fato da configuração, citando-a |

Sem a prova: `unknown`. O validador transforma cada `unknown` em LACUNA (MAPA-007), e a análise de risco a trata como risco.

## 5. Regras do validador (`tools/system-map`)

As regras rodam sobre o **mapa agregado** (domínio + todos os fragmentos):

| Regra | Categoria | O que cobra |
|---|---|---|
| MAPA-001 | ERRO | Entidade, componente, API e operação citados existem |
| MAPA-002 | ERRO | Todo tópico consumido tem produtor no domínio ou em `externalSystems` |
| MAPA-003 | ERRO | Máquina de estados consistente: `initial`, `from` e `to` existem; estado `final` sem saída; todo estado alcançável |
| MAPA-004 | RISCO | Transição para um estado anterior da lista sem `allowedRegression: true` |
| MAPA-005 | RISCO | Entidade ou campo com mais de um escritor, ou escrito por mais de um meio |
| MAPA-006 | ERRO | Transição da máquina de estados sem o `entityAccess` correspondente no `by`, ou o contrário |
| MAPA-007 | LACUNA | `unknown` em concorrência, idempotência, ordem, entrega, timeout ou retries |
| MAPA-008 | ERRO (com o `component.generated.yaml` ao lado) | Fato extraído sem declaração (drift) |
| MAPA-009 | ERRO | Passo de jornada aponta para componente ou ação inexistente |
| MAPA-010 | ERRO | Jornada crítica sem `e2eTag` |
| MAPA-011 | RISCO | Listagem `GET` sem `pagination`, ou consulta sem índice correspondente |

## 6. Erros comuns

- Declarar a máquina de estados no componente que **não** é o dono (só o dono declara; os outros declaram `entityAccess`).
- Esquecer o `UPDATE` direto de outro componente no banco compartilhado. É o escritor que a análise de risco mais precisa ver.
- Copiar a garantia do contrato ("aceita `Idempotency-Key`") como se fosse do código.
- Usar `none` quando a verdade é "não procurei" (`unknown`).
- Esquecer o prefixo do `@RequestMapping` da classe no caminho da operação.
