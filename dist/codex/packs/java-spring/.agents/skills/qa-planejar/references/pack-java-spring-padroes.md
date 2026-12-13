# Pack java-spring: padrões de teste

## Organização do projeto

```text
src/
├── main/java/...
├── test/java/...              # unitário (sem Spring)
├── integrationTest/java/...   # integrado: componente + infra real
├── functionalTest/java/...    # funcional e contrato do produtor: caixa-preta pela API e pelos eventos
└── testFixtures/java/...      # builders, factories e fixtures compartilhados (plugin java-test-fixtures)
contracts/                     # OpenAPI e JSON Schemas que o componente produz (+ consumidos/)
```

- Os source sets `integrationTest`, `functionalTest` e `testFixtures` vêm do build do projeto (um *convention plugin* do `build-logic`, ou o plugin `jvm-test-suite` do Gradle).
- O `check` roda `test` → `integrationTest` → `functionalTest`. Cada tarefa roda sozinha (`./gradlew functionalTest`), e o CI pode separá-las em jobs.
- **Pacote do teste = pacote da classe testada.**
  - Builders em `...testsupport.builders`.
  - Factories de estado de negócio em `...testsupport.factories` (T-03).
  - Fixtures em `...testsupport.fixtures`.
- **Projeto existente sem esses source sets** (ex.: tudo em `src/test`, inclusive com TestNG): **não reestruture sem pedido.** Separe por pacote (`…unit`, `…integration`, `…functional`) e por sufixo, e sugira a migração como melhoria à parte.

## Projeto de teste do ambiente integrado (padrão do CoE de qualidade)

O projeto separado, que roda em uat depois do deploy do componente, segue o nome:

| Tipo do componente | Nome do projeto de teste | Exemplo |
|---|---|---|
| API | `<componente>-api-test` | `payment-initiation-service-api-test` |
| BFF | `<componente>-bff-test` | `app-pagamentos-bff-test` |
| Nome já termina em `api` ou `bff` | Sem repetir o sufixo: `<componente>-test` | `consents-api` → `consents-api-test` |
| Consumidor Kafka, batch ou outro que não é BFF | **Tratado como API**: `<componente>-api-test` | `payment-status-processor-api-test` |

## Sufixos das classes de teste

- **Sufixos:**
  - `*Test` para unitário;
  - `*IntegrationTest` para integrado;
  - `*FunctionalTest` para funcional;
  - `*ContractTest` para contrato.
  O sufixo permite filtrar por camada no CI e na revisão.

## Unitário

- **Sem `@SpringBootTest`** e sem contexto. Instancie a classe com `new`, passando os colaboradores (mocks nas fronteiras, T-09).
- Use injeção por construtor no código de produção, porque é o que torna o unitário possível sem reflexão. Field injection (`@Autowired` em campo) é um achado de revisão no código de produção.
- `Clock` injetado para regras de tempo (T-15).

## Integrado e funcional local

- **Infra compartilhada, nunca por classe.** Siga o suporte que o projeto já usa (`qa/contexto.md`, linha "Suporte de teste"; com o `qa-kit`, o pack `qa-kit`).
- **Os mesmos testes rodam com Testcontainers ou com embedded.** Quem escolhe é o suporte, nunca o teste: com Docker, containers; sem Docker, embedded; **no CI, sempre containers**, e sem Docker o build falha. Nada de duplicar classe de teste por modo, e nunca H2.
- **Sem suporte próprio, crie-o uma vez**, pequeno, só com a infra que o componente usa, e registre no resumo. O padrão público (Spring Boot 4, Testcontainers 2) é um inicializador de contexto que sobe a infra uma vez por JVM e publica as propriedades:

  ```java
  public final class InfraDeTeste implements ApplicationContextInitializer<ConfigurableApplicationContext> {
      private static Map<String, Object> propriedades;   // uma vez por JVM, mesmo com mais de um contexto

      @Override
      public void initialize(ConfigurableApplicationContext contexto) {
          contexto.getEnvironment().getPropertySources().addFirst(new MapPropertySource("infraDeTeste", propriedades()));
      }

      private static synchronized Map<String, Object> propriedades() {
          if (propriedades == null) {
              // containers(): PostgreSQLContainer e KafkaContainer, com as versões da produção
              // embedded():   EmbeddedPostgres (zonky) e EmbeddedKafkaKraftBroker (spring-kafka-test)
              // as duas devolvem spring.datasource.url/username/password e spring.kafka.bootstrap-servers
              propriedades = usarContainers() ? containers() : embedded();
          }
          return propriedades;
      }

      private static boolean usarContainers() {
          boolean ci = "true".equalsIgnoreCase(System.getenv("CI"));
          String modo = ci ? "containers" : System.getProperty("infra", "auto");   // auto | containers | embedded
          if (!List.of("auto", "containers", "embedded").contains(modo)) throw new IllegalStateException("infra inválida: " + modo);
          boolean docker = !modo.equals("embedded") && DockerClientFactory.instance().isDockerAvailable();
          if (!docker && modo.equals("containers")) throw new IllegalStateException("Este modo exige Docker, e ele não está disponível.");
          if (!docker) System.out.println("AVISO: testes com infra EMBEDDED");
          return docker;
      }
  }

  @Target(TYPE) @Retention(RUNTIME)
  @SpringBootTest @ContextConfiguration(initializers = InfraDeTeste.class) @ActiveProfiles("test")
  public @interface TesteIntegrado { }
  ```

  - Se a subida falhar, guarde o erro e repita a mesma mensagem nas classes seguintes, sem subir tudo de novo.
  - O build repassa a escolha para a JVM do teste (no Gradle, `-Pinfra=...` vira `systemProperty("infra", ...)`) e mostra no console que rodou em embedded e o que foi pulado.
  - **O que o embedded não reproduz** (os itens marcados **Não** no `divergencias-embedded.md` de cada pack, como falha de rede) é **pulado com aviso visível** nesse modo, por uma anotação do suporte com `ExecutionCondition` que diz o motivo. No CI ele roda.
  - **Sem embedded fiel** (Oracle): só containers; sem Docker, pulado com aviso.
  - Alinhe os binários embedded à versão maior da produção (BOM `io.zonky.test.postgres:embedded-postgres-binaries-bom`).
  - Exemplo completo, com o leitor de eventos: o módulo `apoio-de-teste` da aplicação de referência do lastro-qa.
  - Todas as classes da camada usam a **mesma** anotação, para o contexto também ser reaproveitado (T-22). Containers como `@Bean` numa `@TestConfiguration` vivem **por contexto**: cada contexto diferente sobe outro conjunto.
  - **Funcional:** a mesma ideia, com `@SpringBootTest(webEnvironment = RANDOM_PORT)` e a mesma `InfraDeTeste`, numa anotação própria da camada.
  - **Não** declare containers na classe de teste (`@Container`, estático ou não, `@Bean` ou `@DynamicPropertySource` próprios), nem `@SpringBootTest` direto: use a anotação da camada.
- **O suporte que o projeto já usa não tem embedded:** não o reescreva só por causa de uma história. Sem Docker, o teste é pulado com aviso, roda no CI, e a lacuna vai para o resumo.
- **Cache de contexto (RV-31):**
  - evite `@MockitoBean`/`@MockBean` variando entre classes;
  - prefira WireMock para as dependências HTTP;
  - prefira uma configuração de teste comum;
  - `@DirtiesContext` exige justificativa em comentário.
- **Transação:** **não** use `@Transactional` em teste funcional ou de concorrência. Ele mascara o comportamento real (o rollback esconde o commit e os locks). No teste de repositório pode, se o objetivo for só o mapeamento.
- **Funcional:** RestAssured contra a porta aleatória (`@LocalServerPort`), com a validação de contrato no filtro (pack `rest-api`).

## Spring Boot 4 / Jackson 3

- A serialização usa o `JsonMapper` (Jackson 3, pacotes `tools.jackson.*`) **da própria aplicação**. O teste de contrato **injeta o bean** em vez de criar um `ObjectMapper` novo, senão não testa a configuração real.
- O Jackson 2 está deprecated no Boot 4. Em projetos ainda no Boot 3.x, adapte os pacotes (`com.fasterxml.jackson.*`) e mantenha o princípio.

## Mutação (PIT)

- Use o PIT que o projeto já configura (plugin `info.solidsoft.pitest` com `junit5PluginVersion`, ou uma tarefa do projeto).
- `targetClasses`: no MR, as classes alteradas; localmente, o pacote que você mudou. Sem PIT no projeto, diga no resumo que a eficácia não foi medida por mutação.
- Exclua do PIT: classes de configuração, DTOs sem lógica e o código gerado.

## Anti-padrões específicos de Spring

| Anti-padrão | Por que é ruim | Faça assim |
|---|---|---|
| `@SpringBootTest` para testar uma regra | Lento, e mistura camadas | Unitário puro |
| `@MockitoBean` do serviço sob teste | Testa o mock (T-09) | Use o bean real |
| `@Transactional` no teste funcional | O rollback esconde o commit, a concorrência e os eventos *after commit* | Limpe pelo ID (T-13) |
| `@Sql` com dados fixos compartilhados | Colisão e dependência (T-11, T-12) | Builders + fixtures por teste |
| `application-test.yml` diferente do real em comportamento (ex.: desliga validação) | Falsa confiança | Só troque endereços e credenciais |
