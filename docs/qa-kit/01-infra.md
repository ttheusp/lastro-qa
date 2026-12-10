# 01 – Infra de teste: `kit-infra` e providers

[← qa-kit](README.md)

Código: [kit-infra](../../framework/kit/kit-infra/src/main/java/qa/framework/kit/infra), [kit-postgresql](../../framework/kit/kit-postgresql/src/main/java/qa/framework/kit/postgresql/PostgresInfraProvider.java), [KafkaInfraProvider](../../framework/kit/kit-kafka/src/main/java/qa/framework/kit/kafka/KafkaInfraProvider.java). Decisões: [ADR-0010](../adr/0010-testcontainers-e-embedded.md), [ADR-0009](../adr/0009-kafka-em-testes.md).

## O problema

O briefing (7.2) exige que **o mesmo teste integrado** rode com Testcontainers (CI, quem tem Docker) **ou** com infra embedded (quem não tem Docker), trocando só por configuração. Sem o kit, cada time resolve isso de um jeito:

- duplica a classe de teste;
- ou espalha `if (docker)` em classes base;
- ou desiste e usa H2, que não tem o dialeto, os tipos nem os índices do PostgreSQL.

Além disso, cada classe que declara o próprio container sobe a infra de novo e quebra o cache de contexto do Spring. A suíte fica lenta (T-22).

## A abstração

```java
@IntegrationTest                                  // @SpringBootTest sem servidor web
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})       // o quê, não o como
class PagamentoRepositoryIntegrationTest { ... }  // nenhuma linha sobre container, porta ou senha
```

O teste **não sabe**:

- em que modo está;
- qual imagem ou binário subiu;
- em que porta e com que credencial.

Ele recebe o `application.yml` de sempre, com as propriedades de conexão sobrescritas pelo kit.

## As peças

| Peça | Tipo | Papel |
|---|---|---|
| `@IntegrationTest` | Meta-anotação de `@SpringBootTest` | Componente com a infra, sem servidor web. Repassa `classes` e `properties` por `@AliasFor` |
| `@FunctionalTest` | Meta-anotação de `@SpringBootTest(webEnvironment = RANDOM_PORT)` | Componente inteiro numa porta aleatória, testado como caixa-preta |
| `@UsesInfra` | Anotação de classe, `@Inherited` | Declara `value` (infras) e `falhaDeRede` (infras atrás do Toxiproxy) |
| `Infra` | `enum` | `POSTGRESQL`, `KAFKA`. **Fechado** (ver [dívidas](#limitações-e-dívidas)) |
| `InfraMode` | `enum` + resolução estática | `CONTAINERS` ou `EMBEDDED`, decidido uma vez por JVM |
| `@RequiresDocker` | Anotação + `ExecutionCondition` da JUnit 5 | Pula o teste no modo embedded, com o motivo no relatório |
| `FalhaDeRede` | Interface + registro estático | Controla latência e indisponibilidade da infra que subiu atrás do proxy |
| `InfraProvider` | SPI (ServiceLoader) | Sobe uma infra num modo e devolve propriedades do Spring |
| `InfraContextCustomizerFactory` | `ContextCustomizerFactory` do Spring | A cola: lê as anotações, resolve o modo, chama os providers e injeta as propriedades |

## Como funciona, passo a passo

```mermaid
sequenceDiagram
    autonumber
    participant J as JUnit 5
    participant S as SpringExtension / TestContext
    participant F as InfraContextCustomizerFactory
    participant C as InfraContextCustomizer (record)
    participant M as InfraMode
    participant P as InfraProvider (ServiceLoader)
    participant E as Environment do contexto
    J->>S: executar classe de teste
    S->>F: createContextCustomizer(testClass)
    F->>F: junta @UsesInfra da classe, da hierarquia e das classes externas (@Nested)
    F-->>S: customizador (infras, comFalha) ou null
    S->>S: monta a chave de cache (inclui o customizador)
    alt contexto já está no cache
        S-->>J: reusa o contexto (nada sobe)
    else contexto novo
        S->>C: customizeContext(contexto)
        C->>M: resolve()
        M-->>C: CONTAINERS ou EMBEDDED (uma vez por JVM)
        loop cada infra
            C->>P: start(modo) ou startWithNetworkFaults(modo)
            P-->>C: propriedades (instância única por JVM)
        end
        C->>E: addFirst("qa-framework-infra", propriedades)
        S->>S: refresh do contexto (o componente conecta na infra)
    end
```

### Registro

O `kit-infra` registra a fábrica em [`META-INF/spring.factories`](../../framework/kit/kit-infra/src/main/resources/META-INF/spring.factories), como `org.springframework.test.context.ContextCustomizerFactory`. O Spring TestContext carrega todas as fábricas registradas para **toda** classe de teste Spring. A fábrica devolve `null` quando a classe não tem `@UsesInfra`, e o contexto segue sem alteração.

Cada provider se registra em `META-INF/services/qa.framework.kit.infra.spi.InfraProvider`, no próprio módulo. Colocar o módulo no classpath já ativa o provider.

### Coleta das anotações

```java
for (Class<?> c = testClass; c != null; c = c.getEnclosingClass()) {
    MergedAnnotations.from(c, SearchStrategy.TYPE_HIERARCHY).stream(UsesInfra.class)...
}
```

- `TYPE_HIERARCHY`: vale `@UsesInfra` na superclasse e nas interfaces. Uma classe base pode declarar a infra para todas as subclasses.
- `getEnclosingClass()`: uma classe `@Nested` herda a infra da classe externa.
- As infras são **somadas** (união): uma subclasse não consegue remover uma infra da base.
- Infra listada só em `falhaDeRede` entra no conjunto mesmo assim.

### Contexto em cache

O customizador é um `record InfraContextCustomizer(Set<Infra> infras, Set<Infra> withFaults)`. O Spring usa `equals`/`hashCode` dos customizadores na chave de cache do contexto. Logo:

| Situação | Mesmo contexto? |
|---|---|
| Duas classes com `@UsesInfra({POSTGRESQL, KAFKA})` e a mesma configuração | Sim |
| Uma com `POSTGRESQL`, outra com `POSTGRESQL, KAFKA` | Não |
| Mesma infra, mas uma com `falhaDeRede = POSTGRESQL` | Não (e a infra também é outra) |
| Mesma infra, `@IntegrationTest(properties = "x=1")` numa delas | Não: `properties` faz parte da chave do Spring |
| Mesma infra, `@MockitoBean` diferente | Não (regra do Spring, não do kit) |

**O modo não entra na chave.** Não precisa: ele é resolvido uma vez por JVM e não muda durante a execução. O [ADR-0010](../adr/0010-testcontainers-e-embedded.md) previa o modo na chave e containers como beans com `@ServiceConnection`. O código fez diferente: propriedades num `PropertySource` e modo fixo por JVM. Esta página descreve o código (pendência 6 do [ADR-0021](../adr/0021-kit-de-qualidade-separado.md)).

### Resolução do modo

```mermaid
flowchart TD
    A["InfraMode.resolve()"] --> B{"já resolvido<br/>nesta JVM?"}
    B -- sim --> Z["devolve o modo"]
    B -- não --> C{"CI=true?"}
    C -- sim --> D{"Docker disponível?"}
    D -- sim --> CT["CONTAINERS"]
    D -- não --> X1["falha: CI=true exige Testcontainers"]
    C -- não --> E{"qa.infra.mode<br/>(prop. de sistema ou QA_INFRA_MODE)"}
    E -- containers --> F{"Docker?"}
    F -- sim --> CT
    F -- não --> X2["falha: Docker não está disponível"]
    E -- embedded --> EM["EMBEDDED"]
    E -- "auto (padrão)" --> G{"Docker?"}
    G -- sim --> CT
    G -- não --> EM
    E -- outro valor --> X3["falha: qa.infra.mode inválido"]
    CT --> P["publica qa.infra.mode.resolved"]
    EM --> P
    P --> Z
```

Detalhes que importam no suporte:

- **Docker disponível** = `DockerClientFactory.instance().isDockerAvailable()` do Testcontainers. Qualquer `RuntimeException` ou `LinkageError` conta como "sem Docker", inclusive a falta do Testcontainers no classpath.
- *Double-checked locking* num campo `volatile`: seguro com testes em paralelo.
- Com `CI=true`, o valor de `qa.infra.mode` **nem é lido**: um valor inválido passa sem erro no CI.
- No Gradle, o valor chega à JVM de teste pelo build-logic (`-Pqa.infra.mode`), não por `-D` na linha do Gradle ([04](04-build-e-mutacao.md)).
- `qa.infra.mode.resolved` é publicado como propriedade de sistema. Hoje nada no kit o lê: a evidência em espera lia.

### Providers

Os dois providers seguem o mesmo molde:

```java
private static Map<String, Object> started;            // instância única por JVM

public synchronized Map<String, Object> start(InfraMode mode) {
    if (started == null) started = mode == CONTAINERS ? containers() : embedded();
    return started;
}
```

| | PostgreSQL | Kafka |
|---|---|---|
| Containers | `PostgreSQLContainer`, imagem `qa.infra.postgresql.image` (padrão `postgres:17.12`) | `KafkaContainer`, imagem `qa.infra.kafka.image` (padrão `apache/kafka:4.4.0`), `KAFKA_NUM_PARTITIONS=3` |
| Embedded | zonky `EmbeddedPostgres` (binários reais do PostgreSQL) | `EmbeddedKafkaKraftBroker(1, 3)` do spring-kafka-test |
| Propriedades | `spring.datasource.url`, `.username`, `.password` | `spring.kafka.bootstrap-servers` |
| Falha de rede | Sim (Toxiproxy, só containers) | Não: lança `UnsupportedOperationException` |
| Encerramento | *Shutdown hook* da JVM | *Shutdown hook* da JVM |

**Nunca H2.** É uma decisão (ADR-0010), não uma limitação: H2 não tem o dialeto, os tipos (`jsonb`, `timestamptz`) nem os planos de índice do PostgreSQL.

### Precedência das propriedades

O kit põe as propriedades **no topo** do `Environment` (`addFirst`, nome `qa-framework-infra`). Elas vencem o `application.yml`, o `application-test.yml` e as `properties` da anotação. Se o teste precisa sobrescrever uma URL de conexão, não use o kit para aquela infra.

## `@RequiresDocker`

```java
@ExtendWith(RequiresDocker.Condition.class)
public @interface RequiresDocker { String value(); }
```

A `Condition` é um `ExecutionCondition` da JUnit 5. No modo `EMBEDDED`, devolve `disabled("Requer Docker (modo embedded): <motivo>")`; nos outros, `enabled`.

- **Não é `@Inherited`**, e a condição lê o motivo do próprio elemento (`getAnnotation`), sem conferir se a anotação está presente. O `@ExtendWith` meta-presente, porém, é `@Inherited` e a JUnit o acha na superclasse: numa subclasse sem a anotação, o teste provavelmente **é** pulado, com o motivo vazio (a confirmar com um teste do kit). Por isso a orientação é pôr a anotação na classe concreta.
- Só JUnit 5. No TestNG, não tem efeito.
- No CI sem Docker, `InfraMode.resolve()` lança dentro da condição: o teste **dá erro**, não é pulado. É o comportamento desejado.

## `FalhaDeRede`

```mermaid
flowchart LR
    subgraph jvm["JVM de teste"]
        app["Componente<br/>(datasource)"]
        teste["Teste<br/>FalhaDeRede.de(POSTGRESQL)"]
    end
    subgraph docker["Rede Docker do kit"]
        tp["Toxiproxy<br/>proxy 'postgresql' :8666"]
        pg["PostgreSQL<br/>alias 'postgres':5432"]
    end
    app -- "JDBC na porta mapeada do proxy" --> tp
    tp -- "postgres:5432" --> pg
    teste -- "API de controle do Toxiproxy" --> tp
```

1. `startWithNetworkFaults` cria uma rede Docker, um PostgreSQL com o alias `postgres` e um container Toxiproxy (`qa.infra.toxiproxy.image`, padrão `ghcr.io/shopify/toxiproxy:2.12.0`).
2. Cria o proxy `postgresql` (porta 8666 → `postgres:5432`) e devolve a URL JDBC **do proxy**.
3. Registra o controle em `FalhaDeRede.registrar(POSTGRESQL, ...)`, um `EnumMap` estático.
4. O teste pega o controle com `FalhaDeRede.de(POSTGRESQL)` no `@BeforeEach`. Nesse ponto o contexto já subiu.

| Método | Efeito no Toxiproxy |
|---|---|
| `latencia(d)` | `restaurar()` + *toxic* `latency` no sentido `DOWNSTREAM` (infra → componente) |
| `indisponivel()` | `proxy.disable()`: conexões novas e abertas falham |
| `restaurar()` | Remove todos os *toxics* e `proxy.enable()` |

É uma **segunda instância** do PostgreSQL, separada da normal. O contexto com falha de rede não vê os dados dos outros testes, e vice-versa.

## Limitações e dívidas

| # | Limitação | Impacto | Correção prevista |
|---|---|---|---|
| L1 | `enum Infra` fechado | Infra nova (MongoDB, Redis, Oracle, provider interno) exige mudar o `kit-infra`. O pack `mongodb` cita `@UsesInfra(MONGODB)`, que não compila | C4 do ADR-0021: identificador aberto (ex.: `String` ou `Class<? extends InfraProvider>`) |
| L2 | `synchronized` de instância protegendo campo `static`, e o `ServiceLoader` cria um provider novo a cada busca | Com classes de teste em paralelo na mesma JVM, dois contextos podem subir duas infras; uma fica órfã até o fim da JVM | C5: trava estática (ou `static synchronized`) e cache dos providers |
| L3 | `FalhaDeRede.Registro` é um `EnumMap` sem sincronização | Mesmo cenário de paralelismo | C5 |
| L4 | Kafka sem falha de rede | Timeout e retry do produtor/consumidor só no teste de uat | O broker precisa anunciar o endereço do proxy (listener próprio). Fica para quando um cenário aprovado pedir |
| L5 | Só Spring TestContext + JUnit 5 | Projeto de uat em TestNG, ou teste sem contexto Spring, não usa o kit | C1 e C2: núcleo sem Spring, adaptadores Spring, JUnit e TestNG |
| L6 | `@RequiresDocker` não herdado | Subclasse sem a anotação provavelmente é pulada com o motivo vazio (a confirmar) | Avaliar `@Inherited` + `findAnnotation` com busca na hierarquia (mudança de comportamento: MINOR com nota) |
| L7 | Contextos diferentes no mesmo banco | Migração e carga inicial rodam de novo a cada contexto novo | Documentado; o time controla o número de contextos (T-22) |
| L8 | "Docker meio de pé" (daemon responde, imagem não baixa) | O modo vira containers e o teste falha no download | Documentado; forçar `embedded` ou configurar o registry |
| L9 | Mensagens citam ADRs e regras do lastro-qa | Acopla a biblioteca ao framework de IA | C6 |

## Como evoluir

### Adicionar uma infra (hoje)

1. Acrescente o valor no `enum Infra` (`kit-infra`). Com C4, este passo some.
2. Crie o módulo `kit-<infra>` com `api(project(":kit-infra"))` e as dependências de container e embedded.
3. Implemente `InfraProvider`:
   - `start(mode)` com instância única por JVM e *shutdown hook*;
   - devolva **só** as propriedades do Spring que a aplicação já lê (ex.: `spring.data.mongodb.uri`).
4. Registre em `src/main/resources/META-INF/services/qa.framework.kit.infra.spi.InfraProvider`.
5. Escreva os testes do provider e registre a tarefa `testEmbedded` (copie a de `kit-postgresql/build.gradle.kts`): **os mesmos testes nos dois modos**.
6. Se não houver embedded fiel (Oracle), `embedded()` lança uma exceção clara, e os testes usam `@RequiresDocker`.
7. Documente as divergências no pack da tecnologia e inclua o módulo em `settings.gradle.kts` e no catálogo.

### Adicionar falha de rede a uma infra

Implemente `startWithNetworkFaults(mode)`:

- uma instância **separada** da de `start`, também única por JVM;
- Toxiproxy na mesma rede Docker;
- devolva as propriedades apontando para o proxy;
- registre um `FalhaDeRede` com `FalhaDeRede.registrar(infra, ...)`.

Para o Kafka, o broker precisa anunciar o endereço do proxy aos clientes; sem isso, o cliente recebe o endereço real nos metadados e contorna o proxy.

### Suportar TestNG (C2)

Esboço, a validar no ADR de implementação:

- infra: um `IHookable` ou `ISuiteListener` que resolve o modo, sobe os providers e publica as propriedades como propriedades de sistema, para projetos TestNG com Spring (`AbstractTestNGSpringContextTests`) ou sem Spring;
- `@RequiresDocker`: um `IAnnotationTransformer` ou `IInvokedMethodListener` que pula o método no modo embedded, com o motivo.

## Suporte

| Mensagem ou sintoma | Causa | O que fazer |
|---|---|---|
| `Nenhum provider para KAFKA. Adicione a dependência de teste qa.framework.kit:kit-kafka.` | O módulo do provider não está no classpath da tarefa de teste | Adicione `integrationTestImplementation(qa.kit.kafka)` (ou `functionalTest...`) |
| `CI=true exige Testcontainers (ADR-0010), mas o Docker não está disponível nesta máquina.` | Runner sem Docker, ou `DOCKER_HOST` errado no job | Docker-in-Docker ou socket montado; confira `DOCKER_HOST` e `TESTCONTAINERS_HOST_OVERRIDE` ([ci.md](../referencia/ci.md)) |
| `qa.infra.mode=containers, mas o Docker não está disponível` | Pediu containers numa máquina sem Docker | Use `auto` ou `embedded` |
| `qa.infra.mode inválido: '...'` | Erro de digitação | `auto`, `containers` ou `embedded` |
| `Falha de rede (POSTGRESQL) só existe no modo containers.` | Teste com `falhaDeRede` rodando em embedded, sem `@RequiresDocker` | Adicione `@RequiresDocker("...")` na classe concreta |
| `Sem falha de rede para POSTGRESQL. Declare @UsesInfra(...)` | `FalhaDeRede.de` sem a infra em `falhaDeRede`, ou chamado antes de o contexto subir (inicializador de campo) | Declare `falhaDeRede` e chame no `@BeforeEach` |
| `O kit ainda não tem falha de rede para KAFKA.` | L4 | Teste no uat, ou implemente (seção anterior) |
| Falha ao subir o embedded do PostgreSQL no Windows | Falta o Visual C++ 2013 Redistributable | Instale, ou use containers |
| Download de imagem falha | Registry público bloqueado | `-Pqa.infra.postgresql.image=<registry>/postgres:17.12` em `~/.gradle/gradle.properties`, ou `hub.image.name.prefix` do Testcontainers |
| Verde na máquina, vermelho no CI | Divergência do embedded (versão, extensão, collation) ou timeout apertado | Rode local com `-Pqa.infra.mode=containers`. Vale o resultado dos containers |
| Dados de um teste aparecem em outro | Infra compartilhada (ideia 3) | IDs únicos e consultas filtradas pelo ID do teste |
| Suíte lenta | Muitos contextos: veja a [tabela do cache](#contexto-em-cache). Ligue `logging.level.org.springframework.test.context.cache=DEBUG` para ver os *misses* | Unifique `properties` e mocks; agrupe as classes pela infra |
| Teste pulado sem ninguém perceber | `@RequiresDocker` no embedded | Confira os pulados no relatório. O CI sempre roda containers |

**O que pedir num chamado:** versão do kit, modo resolvido (`qa.infra.mode.resolved` ou o log), saída de `docker info` (ou "sem Docker"), valor de `CI`, a tarefa Gradle e o stack trace completo da subida do contexto.

## Testes do próprio kit

`framework/kit/gradlew -p framework/kit check`:

- `test`: modo `auto` (containers, se houver Docker);
- `testEmbedded`: os mesmos testes com `qa.infra.mode=embedded`.

Existem nos módulos `kit-postgresql` (`PostgresInfraIntegrationTest`, `PostgresFalhaDeRedeIntegrationTest`) e `kit-kafka`. O CI do framework roda isso no job `qa-framework:kit`, com Docker-in-Docker.
