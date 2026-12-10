# Kit de teste

Código Java de suporte a testes, distribuído **como código-fonte** (*included build* do Gradle). Nos repositórios dos times, ele chega em `.qa/kit/` pelo `QaSync`. Na aplicação de referência, entra por `includeBuild("../framework/kit")`.

Fonte: [framework/kit/](../../framework/kit). Decisões: [ADR-0009](../adr/0009-kafka-em-testes.md) (Kafka), [ADR-0010](../adr/0010-testcontainers-e-embedded.md) (Testcontainers × embedded). Versão 1.0.0-rc.1, Java 21, BOM do Spring Boot 4.2.0 (`framework/kit/build.gradle.kts`).

> **Opcional desde a 1.0.0-rc.1** ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md)): as skills e os packs funcionam sem o kit, e só o pack `qa-kit` ensina a API dele. O kit vai para um projeto próprio, o qa-kit; a documentação de manutenção está em [docs/qa-kit/](../qa-kit/README.md).

## Módulos

| Módulo | Coordenada no catálogo `qa` | O que tem | Fonte |
|---|---|---|---|
| `kit-infra` | `qa.kit.infra` | `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`, `@RequiresDocker`, `Infra`, `InfraMode`, `FalhaDeRede`, SPI `InfraProvider` e `InfraContextCustomizerFactory` | `framework/kit/kit-infra/` |
| `kit-postgresql` | `qa.kit.postgresql` | `PostgresInfraProvider`: Testcontainers × zonky embedded, falha de rede com Toxiproxy | `framework/kit/kit-postgresql/` |
| `kit-kafka` | `qa.kit.kafka` | `EventStreamTestSupport` (porta), `KafkaEventStreamTestSupport` (implementação pública), `KafkaInfraProvider` | `framework/kit/kit-kafka/` |
| `kit-kafka-tck` | (sem entrada no catálogo) | `EventStreamTestSupportContract`: o TCK da porta de eventos | `framework/kit/kit-kafka-tck/` |

Os módulos estão em `framework/kit/settings.gradle.kts` (`include("kit-infra", "kit-postgresql", "kit-kafka", "kit-kafka-tck")`). As coordenadas vêm de `framework/perfis/qa.versions.toml`.

**Em espera** ([ADR-0017](../adr/0017-evidencia-em-espera.md)): `kit-evidence` (`@QaEvidence`, `EvidenceRecorder`, extensão JUnit, listener TestNG) e `kit-evidence-tck`, guardados em [framework/em-espera/kit/](../../framework/em-espera/README.md). Não estão no `settings.gradle.kts`, nem no catálogo.

**Não existe provider** para Oracle, MongoDB nem Redis: o enum `Infra` tem só `POSTGRESQL` e `KAFKA` (`kit-infra/.../Infra.java`). Os packs `oracle`, `mongodb` e `redis` trazem só conhecimento.

## Como ligar no build

```kotlin
// settings.gradle.kts
includeBuild(".qa/kit")
dependencyResolutionManagement {
    versionCatalogs { create("qa") { from(files(".qa/qa.versions.toml")) } }
}

// build.gradle.kts do módulo (só o que usar)
dependencies {
    integrationTestImplementation(qa.kit.infra)
    integrationTestImplementation(qa.kit.postgresql)
    integrationTestImplementation(qa.kit.kafka)
}
```

O perfil `api` já traz isso (`framework/perfis/api/settings.gradle.kts` e `build.gradle.kts`, com PostgreSQL e Kafka comentados). Componente existente: [docs/uso/02, item 3](../uso/02-componente-existente.md#3-ligar-o-kit-e-as-convenções-opcional-em-níveis).

---

## `@IntegrationTest`

**Para que serve:** teste integrado: o componente com a infra real (banco, Kafka), **sem servidor web**.

```java
@IntegrationTest
@UsesInfra(Infra.POSTGRESQL)
class PedidoRepositoryIntegrationTest { ... }
```

| Atributo | Tipo | Padrão | Repassa para |
|---|---|---|---|
| `classes` | `Class<?>[]` | `{}` | `@SpringBootTest(classes)` |
| `properties` | `String[]` | `{}` | `@SpringBootTest(properties)` |

**Por dentro:** é uma meta-anotação de `@SpringBootTest` (ambiente web padrão do Spring Boot, `MOCK`), com `@AliasFor` nos dois atributos. É `@Inherited`. Ela **não sobe infra sozinha**: a infra vem do `@UsesInfra`. Fonte: `kit-infra/src/main/java/qa/framework/kit/infra/IntegrationTest.java`.

**Riscos e limitações:**

- Cada combinação diferente de `properties` gera **outro contexto Spring** no cache, e o tempo da suíte cresce (T-22, RV-31). Use `properties` só quando o teste precisa (ex.: o timeout do pool na falha de rede).

## `@FunctionalTest`

**Para que serve:** teste funcional local: o componente inteiro numa **porta aleatória**, testado como caixa-preta pela API e pelos eventos.

```java
@FunctionalTest
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class CotacaoFunctionalTest { ... }
```

Mesmos atributos do `@IntegrationTest`. **Por dentro:** `@SpringBootTest(webEnvironment = RANDOM_PORT)`. Fonte: `kit-infra/.../FunctionalTest.java`.

**Riscos e limitações:** a porta é aleatória: o cliente (RestAssured) precisa recebê-la do contexto (`@LocalServerPort`), normalmente numa classe base (T-23). Mesma observação sobre `properties` e o cache de contexto.

## `@UsesInfra`

**Para que serve:** declarar a infra de que o teste precisa. O kit sobe cada uma em Testcontainers ou embedded, conforme o modo, e publica **só as propriedades de conexão do Spring**. O teste não sabe em que modo está.

```java
@UsesInfra(value = {Infra.POSTGRESQL, Infra.KAFKA}, falhaDeRede = Infra.POSTGRESQL)
```

| Atributo | Tipo | Padrão | O que faz |
|---|---|---|---|
| `value` | `Infra[]` | obrigatório | Infras a subir |
| `falhaDeRede` | `Infra[]` | `{}` | Infras que sobem **atrás de um proxy** de falha de rede (Toxiproxy). Só no modo containers |

**Propriedades publicadas** (fonte: os providers):

| Infra | Propriedades |
|---|---|
| `POSTGRESQL` | `spring.datasource.url`, `spring.datasource.username`, `spring.datasource.password` |
| `KAFKA` | `spring.kafka.bootstrap-servers` |

**Por dentro** (fonte: `kit-infra/.../spi/InfraContextCustomizerFactory.java`):

1. O `META-INF/spring.factories` do `kit-infra` registra o `InfraContextCustomizerFactory` como `org.springframework.test.context.ContextCustomizerFactory`. O Spring TestContext o chama para toda classe de teste Spring.
2. A fábrica junta os `@UsesInfra` da classe, da hierarquia (`MergedAnnotations`, `TYPE_HIERARCHY`) e das classes externas (`getEnclosingClass()`, para `@Nested`). Infra listada em `falhaDeRede` entra no conjunto mesmo que falte em `value`.
3. Sem nenhuma infra, não há customizador. Com infra, o customizador resolve o modo (`InfraMode.resolve()`), acha o provider de cada infra pelo `ServiceLoader` (`META-INF/services/qa.framework.kit.infra.spi.InfraProvider`, um em cada módulo) e chama `start(mode)` ou, para as de `falhaDeRede`, `startWithNetworkFaults(mode)`.
4. As propriedades entram como a **primeira** fonte do `Environment` (`addFirst`, nome `qa-framework-infra`): vencem o `application.yml` do teste.
5. O customizador é um `record` com os dois conjuntos de infra: `equals`/`hashCode` pelos conjuntos. Classes com a mesma infra **reutilizam o contexto Spring** do cache (T-22). Infra com falha de rede é outra instância, logo outro contexto.

**Riscos e limitações:**

- **Infra única por JVM.** Os providers guardam a instância em campo `static` (`started`): todas as classes de teste do mesmo processo usam o **mesmo** banco e o **mesmo** broker. Dados criados por um teste ficam visíveis para os outros. Por isso os IDs únicos (T-11) e as consultas filtradas pelo ID do teste (T-13) são obrigatórios. Cada tarefa de teste do Gradle (`test`, `integrationTest`, `functionalTest`) e cada *fork* é outra JVM, com outra instância.
- **Migrações e esquema:** contextos Spring diferentes no mesmo processo apontam para o mesmo banco. O que o componente faz na subida (migração, carga inicial) roda de novo a cada contexto novo.
- **Esquecer o módulo do provider** (ex.: `@UsesInfra(Infra.KAFKA)` sem `qa.kit.kafka`) falha na subida do contexto com "Nenhum provider para KAFKA. Adicione a dependência de teste qa.framework.kit:kit-kafka".
- Só funciona em testes que usam o **Spring TestContext** (JUnit 5 com `@SpringBootTest` e derivados). Num teste sem contexto Spring, a anotação não tem efeito.
- Infra que já existe no `application.yml` do teste é **sobrescrita** pelas propriedades do kit (fonte com precedência máxima).

## `InfraMode` e `qa.infra.mode`

**Para que serve:** escolher, uma vez por JVM, entre Testcontainers e embedded.

| Valor | Efeito |
|---|---|
| `auto` (padrão) | Docker disponível → `CONTAINERS`; senão → `EMBEDDED` |
| `containers` | `CONTAINERS`; sem Docker, falha com "qa.infra.mode=containers, mas o Docker não está disponível nesta máquina." |
| `embedded` | `EMBEDDED` |
| outro | Falha: "qa.infra.mode inválido" |
| **`CI=true`** (variável de ambiente) | **Sempre** `CONTAINERS`, qualquer que seja o valor pedido; sem Docker, falha. Nunca há troca silenciosa para embedded no CI |

```powershell
.\gradlew.bat integrationTest -Pqa.infra.mode=embedded
```

**Por dentro** (fonte: `kit-infra/.../InfraMode.java`):

- Lê a propriedade de sistema `qa.infra.mode` ou, se vazia, a variável de ambiente `QA_INFRA_MODE`.
- Detecta o Docker com `DockerClientFactory.instance().isDockerAvailable()` (Testcontainers). Qualquer `RuntimeException` ou `LinkageError` conta como "sem Docker".
- Resolve **uma vez** (*double-checked locking* num campo `volatile`) e publica o resultado na propriedade de sistema `qa.infra.mode.resolved` (`containers` ou `embedded`). A evidência da `arquivo/v1.0.0` lia essa propriedade; hoje ninguém no framework a consome.
- No Gradle, use **`-P`**, não `-D`: o build-logic repassa `-Pqa.infra.mode` e toda propriedade `qa.infra.*` para a JVM dos testes (`framework/build-logic/.../JavaConventionsPlugin.java`). Um `-D` na linha do Gradle não chega à JVM de teste.

**Riscos e limitações:**

- **O embedded não é igual ao real.** As diferenças conhecidas estão em `framework/packs/<pack>/divergencias-embedded.md` (versão do PostgreSQL, extensões, collation; broker Kafka no mesmo processo, sem rede real). Passou no embedded e falhou em containers: vale o resultado dos containers.
- **Falso positivo de tempo:** no embedded, o Kafka roda no mesmo processo, com latência menor; um timeout apertado pode passar na máquina e falhar no CI (`packs/kafka/divergencias-embedded.md`).
- **Docker "meio de pé"** (daemon que responde, mas não baixa a imagem) é detectado como disponível: o modo vira containers e o teste falha ao baixar a imagem. Force `-Pqa.infra.mode=embedded` ou ajuste o registry ([docs/uso/05](../uso/05-testes-locais.md)).

## `@RequiresDocker`

**Para que serve:** marcar o teste que só faz sentido com a infra real (falha de rede, recurso que o embedded não tem, Oracle).

```java
@RequiresDocker("falha de rede usa Toxiproxy, que só existe no modo containers")
class CriacaoComBancoLentoIntegrationTest { ... }
```

| Atributo | Tipo | O que é |
|---|---|---|
| `value` | `String` (obrigatório) | O motivo, que aparece no relatório quando o teste é pulado |

**Por dentro:** `@ExtendWith(RequiresDocker.Condition.class)`, um `ExecutionCondition` da JUnit 5. No modo embedded, devolve `disabled("Requer Docker (modo embedded): <motivo>")`; nos outros casos, `enabled`. Vale em classe ou método. Fonte: `kit-infra/.../RequiresDocker.java`.

**Riscos e limitações:**

- **Não é `@Inherited`.** A condição lê a anotação do próprio elemento (`getAnnotation`): numa subclasse sem a anotação, o teste não é pulado. Ponha na classe concreta ou no método.
- **Só JUnit 5.** No TestNG, a anotação não tem efeito.
- Na máquina sem Docker, o teste **some do resultado** (pulado). Confira o relatório: pulado não é verde.
- No CI sem Docker, `InfraMode.resolve()` falha dentro da condição, e o teste dá erro, não é pulado (o comportamento desejado pelo ADR-0010).

## `FalhaDeRede`

**Para que serve:** simular **latência** e **indisponibilidade** entre o componente e a infra, para testar timeout, retry, falha parcial e "a falha não se perde em silêncio" (RS-09, PF-02).

```java
@IntegrationTest(properties = "spring.datasource.hikari.connection-timeout=2000")
@UsesInfra(value = Infra.POSTGRESQL, falhaDeRede = Infra.POSTGRESQL)
@RequiresDocker("falha de rede usa Toxiproxy, que só existe no modo containers")
class CriacaoComBancoLentoIntegrationTest {
    FalhaDeRede rede;
    @BeforeEach void rede() { rede = FalhaDeRede.de(Infra.POSTGRESQL); }
    @AfterEach void restaurar() { rede.restaurar(); }

    @Test void deveResponderErroQuandoOBancoFicaLento() {
        rede.latencia(Duration.ofSeconds(3));   // ou rede.indisponivel()
        ...
    }
}
```

| Método | O que faz (implementação do PostgreSQL) |
|---|---|
| `latencia(Duration)` | Restaura e adiciona um *toxic* de latência no sentido **infra → componente** (`ToxicDirection.DOWNSTREAM`) |
| `indisponivel()` | Desliga o proxy (`proxy.disable()`) |
| `restaurar()` | Remove todos os *toxics* e religa o proxy |
| `FalhaDeRede.de(Infra)` | Devolve o controle registrado para a infra. Sem registro, falha com a orientação de declarar `falhaDeRede` e usar `@RequiresDocker` |

**Por dentro** (fonte: `kit-postgresql/.../PostgresInfraProvider.java`, método `proxied()`):

1. Cria uma rede Docker, um PostgreSQL (`qa.infra.postgresql.image`, padrão `postgres:17.12`) com o alias `postgres` e um Toxiproxy (`qa.infra.toxiproxy.image`, padrão `ghcr.io/shopify/toxiproxy:2.12.0`).
2. Cria o proxy `postgresql` na porta 8666 do Toxiproxy, apontando para `postgres:5432`.
3. Registra o controle em `FalhaDeRede.registrar(...)` e devolve a URL JDBC **do proxy**.
4. É uma **instância separada** do PostgreSQL normal, também única por JVM. O contexto com falha de rede não compartilha banco com os outros testes.
5. O registro (`FalhaDeRede.Registro`) é um `EnumMap` estático, por JVM.

**Riscos e limitações:**

- **Só PostgreSQL.** Para o Kafka, `startWithNetworkFaults` não foi implementado e lança `UnsupportedOperationException` ("O kit ainda não tem falha de rede para KAFKA") (`kit-infra/.../spi/InfraProvider.java`). O motivo está no `framework/kit/README.md`: o broker precisaria anunciar o endereço do proxy.
- **Só no modo containers.** No embedded, a subida do contexto falha com a orientação de usar `@RequiresDocker`.
- **Estado compartilhado:** o proxy é um por JVM. Sem `restaurar()` no `@AfterEach`, a latência de um teste vaza para o próximo. Testes com falha de rede em paralelo, na mesma JVM, interferem entre si.
- `FalhaDeRede.de(...)` só funciona **depois** que o contexto Spring subiu: chame no `@BeforeEach`, não num inicializador de campo.
- Latência só no sentido infra → componente. Latência na ida, perda de pacotes ou banda limitada não são oferecidas.
- **Dependência HTTP** lenta ou fora do ar não usa isto: use o WireMock (`withFixedDelay`, `withFault`) (`framework/kit/README.md`).
- Custo: dois containers a mais e um contexto Spring a mais.

## `InfraProvider` (SPI)

**Para que serve:** ponto de extensão para uma infra nova (ex.: um provider interno no complemento da empresa, [ADR-0005](../adr/0005-complemento-interno-overlay.md)).

| Método | Contrato |
|---|---|
| `Infra infra()` | A infra que o provider atende |
| `Map<String,Object> start(InfraMode)` | Sobe a infra no modo e devolve as propriedades do Spring. Chamadas repetidas devolvem a mesma instância |
| `Map<String,Object> startWithNetworkFaults(InfraMode)` | Opcional. Padrão: `UnsupportedOperationException` |

Registro: `META-INF/services/qa.framework.kit.infra.spi.InfraProvider`. Fonte: `kit-infra/.../spi/InfraProvider.java`.

**Limitação:** o enum `Infra` é fechado. Uma infra nova exige mudar o `kit-infra`, não só criar um provider.

## Providers

### PostgreSQL (`PostgresInfraProvider`)

| Modo | Como sobe | Credenciais |
|---|---|---|
| containers | `PostgreSQLContainer` com `qa.infra.postgresql.image` (padrão `postgres:17.12`) | As do container |
| embedded | zonky `EmbeddedPostgres.builder().start()` (binários reais do PostgreSQL, `io.zonky.test:embedded-postgres:2.2.2`) | Banco `postgres`, usuário `postgres`, senha `postgres` |

Os dois param num *shutdown hook* da JVM. No Windows, o embedded pode exigir o Visual C++ 2013 Redistributable (mensagem de erro do provider e `packs/postgresql/divergencias-embedded.md`). **Nunca H2** (comentário do provider, ADR-0010).

### Kafka (`KafkaInfraProvider`)

| Modo | Como sobe |
|---|---|
| containers | `KafkaContainer` com `qa.infra.kafka.image` (padrão `apache/kafka:4.4.0`) e `KAFKA_NUM_PARTITIONS=3` |
| embedded | `EmbeddedKafkaKraftBroker(1, 3)` do spring-kafka-test: 1 broker KRaft, 3 partições |

Fonte: `kit-kafka/.../KafkaInfraProvider.java`. Nenhum dos dois testa *failover* de líder (1 broker). As imagens podem vir do registry da empresa por `-Pqa.infra.*.image=...` ou pelo `hub.image.name.prefix` do Testcontainers ([docs/uso/05](../uso/05-testes-locais.md)).

---

## `EventStreamTestSupport`

**Para que serve:** a **porta** de testes com eventos. Toda interação de teste com Kafka passa por ela, nunca por `KafkaConsumer` ou pela lib interna direto (ADR-0009).

```java
try (var events = new KafkaEventStreamTestSupport(bootstrapServers)) {
    events.publish("frete.cotado.v1", cotacaoId, payload, Map.of("eventId", eventId));
    var evento = events.awaitOne("frete.status.v1", e -> e.key().equals(cotacaoId), Duration.ofSeconds(10));
    events.assertNone("frete.status.v1", e -> e.key().equals(cotacaoId) && e != evento, Duration.ofSeconds(2));
}
```

| Método | O que faz |
|---|---|
| `publish(topic, key, payload, headers)` | Publica e **espera a confirmação** do broker (`send(...).get()`, `acks=all`) |
| `awaitOne(topic, match, timeout)` | Espera o primeiro evento que casa; falha com mensagem clara no timeout |
| `awaitAll(topic, match, expected, timeout)` | Espera `expected` eventos que casam; falha se, ao atingir a contagem, já houver mais |
| `assertNone(topic, match, window)` | Prova que nenhum evento que casa aparece durante a janela (T-16) |
| `drain(topic)` | Todos os eventos já recebidos do tópico, na ordem de chegada |
| `close()` | Para os consumidores e o produtor |

`ReceivedEvent` traz `topic`, `partition`, `offset`, `key`, `headers` (cópia imutável), `payload` e `timestamp`.

**Por dentro** (fonte: `kit-kafka/.../KafkaEventStreamTestSupport.java`):

- Um `KafkaProducer<String,String>` com `acks=all`.
- **Um consumidor por tópico observado**, criado na primeira vez que o teste observa aquele tópico, numa *thread* daemon. Cada um tem um `group.id` único (`qa-kit-<UUID>`) e `auto.offset.reset=earliest`: não rouba mensagens da aplicação nem de outros testes, e não perde o evento publicado antes de a observação começar.
- O consumidor acumula tudo o que chega numa lista (`CopyOnWriteArrayList`). As esperas usam **Awaitility** com *poll* de 100 ms, nunca `sleep`.
- `assertNone` usa `await().during(janela).atMost(janela + 2 s)`.
- Cabeçalhos com valor nulo são descartados; chave e payload são lidos como `String` (UTF-8).

**Riscos e limitações:**

- **Filtre sempre pela chave do teste** (`e -> e.key().equals(id)`). O consumidor lê o tópico **desde o início**, e o broker é único por JVM: chegam também os eventos de outros testes e de execuções anteriores no mesmo processo.
- **Duplicata tardia passa despercebida no `awaitAll`.** A verificação de "mais que o esperado" acontece no instante em que a contagem é atingida. Um duplicado que chega depois não é visto. Para provar que **não** houve duplicata, combine `awaitOne` com `assertNone` numa janela justificada, como no exemplo.
- **`assertNone` custa a janela inteira** em tempo de suíte: escolha a menor janela que o risco justifica (RV-34).
- **Primeira observação de um tópico** espera até 30 s pela atribuição de partições. Se o tópico não existir e não for criado, a espera estoura com o timeout do Awaitility, não com a mensagem do kit.
- **Só texto.** Payload binário (Avro, Protobuf) não é suportado pela implementação pública: seria outro adaptador da porta.
- **Feche a instância** (`try-with-resources`). Sem `close()`, os consumidores continuam rodando em segundo plano.
- Cada instância nova cria consumidores novos, que releem o tópico inteiro. Muitas instâncias por suíte deixam a suíte mais lenta conforme o tópico cresce.
- A ordem em `drain` é a ordem de chegada **por partição**: a ordem global entre partições não é garantida.

## `EventStreamTestSupportContract` (TCK)

**Para que serve:** provar que uma implementação da porta (a pública ou o adaptador da `<lib-kafka-interna>` no complemento interno) se comporta como o framework espera.

```java
class MeuAdaptadorContractTest extends EventStreamTestSupportContract {
    @Override protected EventStreamTestSupport create() { return new MeuAdaptador(...); }
}
```

Casos do TCK (fonte: `kit-kafka-tck/.../EventStreamTestSupportContract.java`): publica e recebe com chave, cabeçalhos e payload inteiros; ignora eventos de outras chaves; `awaitAll` conta duplicados e falha quando chegam mais que o esperado; falha com mensagem clara no timeout; `assertNone` passa sem eventos e falha quando um aparece; preserva a ordem de publicação da mesma chave.

A implementação pública passa no TCK nos dois modos: a tarefa `test` (auto) e a `testEmbedded` (`kit-kafka/build.gradle.kts`, `KafkaEventStreamTestSupportContractTest`).

---

## Tempo e custo

| Item | Custo aproximado | Fonte |
|---|---|---|
| Infra por JVM | Sobe uma vez por processo de teste e é reaproveitada | providers (campos `static`) |
| Contexto Spring | Reaproveitado entre classes com a mesma infra e a mesma configuração | `InfraContextCustomizer` (`record`) |
| Falha de rede | Dois containers e um contexto a mais | `PostgresInfraProvider.proxied()` |
| Primeira observação de tópico | Até a atribuição de partições (no máximo 30 s) | `KafkaEventStreamTestSupport.Capture` |

**Paralelismo:** o kit não configura execução paralela. Com testes paralelos na mesma JVM, a infra é compartilhada (IDs únicos são obrigatórios) e a `FalhaDeRede` interfere entre testes. Com *forks* do Gradle, cada fork sobe a própria infra.

## Testes do próprio kit

`framework/kit/gradlew -p framework/kit check` roda o TCK de eventos e os testes dos providers nos dois modos: `test` (auto) e `testEmbedded` (`qa.infra.mode=embedded`), definidos em `kit-kafka/build.gradle.kts` e `kit-postgresql/build.gradle.kts`. O CI do framework roda isso no job `qa-framework:kit` (`.gitlab-ci.yml` da raiz).
