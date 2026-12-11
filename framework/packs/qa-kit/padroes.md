# Pack qa-kit: como escrever com o kit

> **Opcional** (ADR-0021). Este pack só vale quando o **build do projeto** declara o qa-kit: dependências `qa.kit:qa-kit-*` (por exemplo `qa.kit:qa-kit-infra`, `qa.kit:qa-kit-postgresql`, `qa.kit:qa-kit-kafka`) no `build.gradle(.kts)` ou no `pom.xml`, direto ou por um catálogo de versões. Pack instalado e build sem o qa-kit: **pergunte** antes de adicionar a dependência (T-23). Sem o qa-kit, valem os padrões públicos dos packs de tecnologia.

O qa-kit é um projeto separado, consumido como dependência: **não** há código dele dentro do repositório do time, e o framework não o instala. Enquanto não houver repositório de artefatos corporativo, os artefatos `qa.kit:qa-kit-*` ficam só no `mavenLocal` da máquina (quem publica é `./gradlew publishToMavenLocal` no repositório do qa-kit). Para o projeto resolvê-los:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenLocal { content { includeGroup("qa.kit") } }   // só o grupo qa.kit sai do mavenLocal
        mavenCentral()
    }
}
// build.gradle.kts (uma linha por módulo, na configuração da camada: integrationTest, functionalTest...)
dependencies {
    integrationTestImplementation("qa.kit:qa-kit-infra:1.0.0-rc.1")
    integrationTestImplementation("qa.kit:qa-kit-postgresql:1.0.0-rc.1")   // um provider por infra usada
    integrationTestImplementation("qa.kit:qa-kit-kafka:1.0.0-rc.1")
}
```

Se o projeto usa um catálogo de versões, a versão do qa-kit mora nele (uma chave só) e o build usa o alias. Acrescentar a dependência é decisão do MR (T-23): diga no resumo, e não invente outra versão: a que este pack conhece está em `versoes-conhecidas` do `pack.yaml`. Versão diferente da conhecida: avise que a API pode ter mudado entre RCs.

O kit entrega, pronto, o que os packs de tecnologia descrevem como capacidade. Com o kit no build, use a coluna da direita:

| Capacidade (packs de tecnologia) | Com o kit |
|---|---|
| Base do teste integrado: componente + infra real, compartilhada por JVM | `@IntegrationTest` + `@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})` |
| Base do teste funcional: componente inteiro numa porta aleatória | `@FunctionalTest` + `@UsesInfra(...)`, com o RestAssured na `@LocalServerPort` |
| Mesmo teste com Testcontainers **ou** embedded, sem duplicar | Automático: `-Pqa.infra.mode=auto\|containers\|embedded` (com o plugin `qa.java-conventions` do qa-kit; sem ele, `-Dqa.infra.mode` ou `QA_INFRA_MODE`). `CI=true` força containers |
| Pular o teste que só faz sentido com Docker, com o motivo visível | `@RequiresDocker("motivo")` na **classe concreta** ou no método (numa superclasse, o motivo pode não aparecer) |
| Latência e indisponibilidade entre o componente e o banco | `@UsesInfra(value = POSTGRESQL, falhaDeRede = POSTGRESQL)` + `FalhaDeRede` (só PostgreSQL) |
| Leitor de eventos do tópico: publicar, esperar, provar ausência, ordem | `EventStreamTestSupport` (`KafkaEventStreamTestSupport`) |
| Mutação só no código alterado | `./gradlew :<modulo>:mutacaoAlterada` |
| Camadas com tarefas próprias | Plugins `qa.java-conventions` / `qa.spring-service` (do qa-kit: `qa.kit:qa-kit-gradle-plugins`, ou o esqueleto do perfil `api` do qa-kit) |

## Infra

```java
@IntegrationTest
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class CancelamentoVersusLiquidacaoIntegrationTest { ... }   // nenhuma linha sobre container, porta ou senha
```

- **Não** declare containers na classe (a infra sobe duas vezes), nem `@SpringBootTest` direto ao lado do `@UsesInfra` (outro contexto Spring) (T-22).
- A infra é **única por JVM**: os dados de um teste aparecem para os outros. IDs únicos e consultas filtradas pelo ID do teste são obrigatórios (T-11, T-13).
- `@IntegrationTest(properties = ...)` cria **outro contexto** Spring. Use só quando o teste precisa (ex.: o timeout do pool na falha de rede).
- O qa-kit tem provider só para **PostgreSQL** e **Kafka**. MongoDB, Redis e Oracle **não** têm: nesses projetos, a infra segue o padrão público do pack da tecnologia, mesmo com o kit no build.
- Sem Docker na máquina, o modo `auto` usa embedded. As diferenças estão no `divergencias-embedded.md` de cada pack. Se passou no embedded e falhou em containers, vale containers.

### Falha de rede (RS-09, PF-02)

```java
@IntegrationTest(properties = "spring.datasource.hikari.connection-timeout=2000")
@UsesInfra(value = Infra.POSTGRESQL, falhaDeRede = Infra.POSTGRESQL)
@RequiresDocker("falha de rede usa Toxiproxy, que só existe no modo containers")
class CriacaoComBancoLentoIntegrationTest {
    FalhaDeRede rede;
    @BeforeEach void rede() { rede = FalhaDeRede.de(Infra.POSTGRESQL); }   // no @BeforeEach, não no campo
    @AfterEach void restaurar() { rede.restaurar(); }                      // a latência não vaza para o próximo teste
    ...
}
```

Para o Kafka, o kit **não** tem falha de rede. Dependência HTTP lenta ou fora do ar usa o WireMock (`withFixedDelay`, `withFault`), não isto.

## Eventos

```java
static KafkaEventStreamTestSupport events;   // uma instância por classe

@BeforeAll static void abrir(@Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
    events = new KafkaEventStreamTestSupport(bootstrapServers);
}
@AfterAll static void fechar() { events.close(); }

@Test void ... {
    events.publish("settlement.result.v1", id, liquidado(id), Map.of("eventId", eventId));
    var evento = events.awaitOne("payments.status-changed.v1", e -> e.key().equals(id), Duration.ofSeconds(10));
    events.assertNone("payments.status-changed.v1", e -> e.key().equals(id) && e.offset() != evento.offset(), Duration.ofSeconds(2));
}
```

| Leitor de eventos (pack kafka) | Com o kit |
|---|---|
| Publicar e esperar o *ack* | `publish(topico, chave, payload, headers)` |
| Esperar exatamente um evento da chave | `awaitOne(topico, e -> e.key().equals(id), timeout)` |
| Esperar exatamente N (duplicidade) | `awaitAll(topico, filtro, n, timeout)` |
| Provar que nada mais chegou durante a janela (T-16) | `assertNone(topico, filtro, janela)` |
| Ordem de chegada (por partição) | `drain(topico)` |

- O `ReceivedEvent` devolvido é o que o teste verifica **inteiro**: payload com JsonUnit e headers (`eventId`, `eventType`, `eventVersion`), com o `eventId` do corpo igual ao do header (pack `kafka`, T-06).
- **Filtre sempre pela chave do teste:** o leitor lê o tópico desde o início, e o broker é compartilhado.
- `awaitAll` não vê duplicata que chega **depois** de atingir a contagem. Para provar "sem duplicata", combine `awaitOne` com `assertNone`.
- Uma instância por classe, fechada no `@AfterAll`: cada instância nova relê o tópico inteiro.
- Payload só texto (JSON). Com a `<lib-kafka-interna>`, use o adaptador dela que passou no TCK `EventStreamTestSupportContract`.

## Revisão (qa-revisao-suite)

Com o kit no build, também são achados:

| Achado | Severidade | Regra |
|---|---|---|
| Container declarado na classe ou `@SpringBootTest` + `@DynamicPropertySource` para infra que o kit já sobe | importante | T-22, RV-31 |
| `KafkaConsumer`/`poll()` no teste quando o kit está no build | importante | T-23 |
| Teste com `falhaDeRede` sem `@RequiresDocker` na classe concreta | importante | — |
| `FalhaDeRede` sem `restaurar()` no `@AfterEach` | importante | T-12 |
| `awaitAll` usado para provar "sem duplicata" | bloqueante (falsa confiança) | T-16 |
| Instância de `KafkaEventStreamTestSupport` sem `close()` | importante | T-22 |
