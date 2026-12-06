# Kit do qa-framework

Código de suporte a testes, distribuído **como fonte** (included build): sem artefato publicado (ADR-0004). Nos repositórios dos times, ele chega em `.qa/kit` pelo sync. Na aplicação de referência, entra por `includeBuild("../framework/kit")`.

| Módulo | O que tem | ADR |
|---|---|---|
| `kit-infra` | `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`, `@RequiresDocker`, `qa.infra.mode` (auto/containers/embedded; `CI=true` força containers), a porta `FalhaDeRede` e o SPI `InfraProvider` | 0010 |
| `kit-postgresql` | Provider PostgreSQL: Testcontainers (`postgres:17.12`) × zonky embedded. Falha de rede com Toxiproxy (`ghcr.io/shopify/toxiproxy:2.12.0`), só em containers | 0010 |
| `kit-kafka` | Provider Kafka: Testcontainers (`apache/kafka:4.4.0`) × `EmbeddedKafkaKraftBroker`. Porta `EventStreamTestSupport` + `KafkaEventStreamTestSupport` | 0009, 0010 |
| `kit-kafka-tck` | `EventStreamTestSupportContract`: o TCK da porta de eventos. O adaptador da `<lib-kafka-interna>` (overlay interno) precisa passar | 0005, 0009 |

> **Evidência em espera (ADR-0017).** Os módulos `kit-evidence` e `kit-evidence-tck` saíram da distribuição e estão guardados em `framework/em-espera/kit/`. A evidência volta numa biblioteca própria. Até lá, os testes não têm código de evidência (T-20).

## Infra: o mesmo teste com Testcontainers ou embedded

```java
@IntegrationTest                       // ou @FunctionalTest (porta aleatória, caixa-preta)
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class PaymentRepositoryIntegrationTest { ... }   // nenhuma referência a container ou broker
```

Escolha do modo:

```bash
./gradlew integrationTest                          # auto: containers se houver Docker
./gradlew integrationTest -Pqa.infra.mode=embedded # força embedded
```

No CI, `CI=true` força containers e falha se não houver Docker. Teste que só faz sentido com a infra real leva `@RequiresDocker("motivo")`: no modo embedded ele é pulado com aviso.

### Falha de rede (latência e indisponibilidade da infra)

```java
@IntegrationTest(properties = "spring.datasource.hikari.connection-timeout=2000")
@UsesInfra(value = Infra.POSTGRESQL, falhaDeRede = Infra.POSTGRESQL)   // PostgreSQL atrás de um Toxiproxy
@RequiresDocker("falha de rede usa Toxiproxy, que só existe no modo containers")
class CriacaoComBancoLentoIntegrationTest {
    FalhaDeRede rede;
    @BeforeEach void rede() { rede = FalhaDeRede.de(Infra.POSTGRESQL); }   // o proxy sobe com o contexto
    @AfterEach void restaurar() { rede.restaurar(); }

    @Test void deveResponderErroQuandoOBancoFicaLento() {
        rede.latencia(Duration.ofSeconds(3));      // ou rede.indisponivel()
        ...
    }
}
```

- É uma instância separada da infra normal, também única por JVM: o contexto Spring com falha de rede não se mistura com os outros.
- Hoje existe para o **PostgreSQL**. Para o **Kafka**, o broker precisa anunciar o endereço do proxy aos clientes (listener próprio). Isso fica para quando um cenário aprovado pedir (ex.: CEN-35 da PAG-101, que depende da P-13).
- Dependência **HTTP** lenta ou fora do ar não precisa disto: use o WireMock (`withFixedDelay`, `withFault`).

## Eventos (Kafka)

```java
try (var events = new KafkaEventStreamTestSupport(bootstrapServers)) {
    events.publish("settlement.result.v1", paymentId, payload, Map.of("eventId", eventId));
    var evento = events.awaitOne("payments.status-changed.v1", e -> e.key().equals(paymentId), Duration.ofSeconds(10));
    events.assertNone("payments.status-changed.v1", e -> e.key().equals(paymentId) && e != evento, Duration.ofSeconds(2));
}
```

## Testes do kit

`./gradlew check` (JDK 21) roda o TCK de eventos e os providers de infra nos **dois modos**: `test` (auto → containers com Docker) e `testEmbedded`.
