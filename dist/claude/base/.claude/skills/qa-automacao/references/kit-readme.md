# Kit do qa-framework

Código de suporte a testes, distribuído **como fonte** (included build): sem artefato publicado (ADR-0004). Nos repositórios dos times, ele chega em `.qa/kit` pelo sync. Na aplicação de referência, entra por `includeBuild("../framework/kit")`.

| Módulo | O que tem | ADR |
|---|---|---|
| `kit-evidence` | Porta `EvidenceRecorder`, anotação `@QaEvidence`, integração com JUnit 5 (autodetecção) e TestNG (ServiceLoader), implementação simples (JSON + HTML em `build/qa-evidences/`), mascaramento de credenciais | 0011 |
| `kit-evidence-tck` | `EvidenceRecorderContract`: o TCK que **toda** implementação de evidência precisa passar, inclusive a lib corporativa | 0005, 0011 |
| `kit-infra` | `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`, `@RequiresDocker`, `qa.infra.mode` (auto/containers/embedded; `CI=true` força containers), a porta `FalhaDeRede` e o SPI `InfraProvider` | 0010 |
| `kit-postgresql` | Provider PostgreSQL: Testcontainers (`postgres:17.12`) × zonky embedded. Falha de rede com Toxiproxy (`ghcr.io/shopify/toxiproxy:2.12.0`), só em containers | 0010 |
| `kit-kafka` | Provider Kafka: Testcontainers (`apache/kafka:4.4.0`) × `EmbeddedKafkaKraftBroker`. Porta `EventStreamTestSupport` + `KafkaEventStreamTestSupport` | 0009, 0010 |
| `kit-kafka-tck` | `EventStreamTestSupportContract`: o TCK da porta de eventos. O adaptador da `<lib-kafka-interna>` (overlay interno) precisa passar | 0005, 0009 |

## Usar no teste

```java
@Test
@DisplayName("Pagamento pendente fica cancelado")
@QaEvidence(historia = "PAG-103", criterios = "CA-1", regras = {"REGRA-1", "REGRA-4"}, tecnica = "transicao-estados", camada = "funcional")
void deveCancelarPagamentoPendente(EvidenceRecorder evidence) {        // TestNG: Evidence.current()
    evidence.input("pagamento", pagamento);
    evidence.step("Quando a empresa cancela o pagamento", () -> resposta = api.cancelar(id))
            .state("payments-db: payment", db.paymentAsJson(id))
            .verified("status CANCELLED");
    evidence.finalState("payments-db: payment", db.paymentAsJson(id));
}
```

**Configuração** (propriedades de sistema):

- `qa.evidence.dir`: diretório de saída (padrão `build/qa-evidences`);
- `qa.evidence.redact-keys`: chaves mascaradas (padrão: credenciais; vazio = nada);
- `qa.environment`: ambiente (padrão `local`).

O commit e o pipeline vêm de `CI_COMMIT_SHA` e `CI_JOB_URL`.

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

## Ligar a lib corporativa de evidências

1. Implemente `EvidenceRecorderProvider` (com `priority()` > 0) e `EvidenceSession`. Ela precisa saber exportar no formato canônico (`export()`), conforme `framework/schemas/evidence.schema.json`.
2. Registre em `META-INF/services/qa.framework.kit.evidence.spi.EvidenceRecorderProvider`.
3. Crie um teste que estende `EvidenceRecorderContract` e devolve o seu provider. Quando ele passar, a lib está conforme.

Nenhum teste dos times muda: com a lib no classpath, o provider dela vence o simples.

## Testes do kit

`./gradlew check` (JDK 21) roda os TCKs contra as implementações públicas, as integrações com JUnit 5 e TestNG e os providers de infra nos **dois modos**: `test` (auto → containers com Docker) e `testEmbedded`. Resultado em 01/12/2026: 18 testes em containers e 8 em embedded, todos passando.
