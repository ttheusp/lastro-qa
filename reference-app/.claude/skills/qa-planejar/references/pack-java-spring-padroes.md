# Pack java-spring: padrões de teste

## Organização do projeto

```text
src/
├── main/java/...
├── test/java/...              # unitário (sem Spring)
├── integrationTest/java/...   # integrado: componente + infra (@IntegrationTest)
├── functionalTest/java/...    # funcional e contrato do produtor: caixa-preta pela API e pelos eventos
└── testFixtures/java/...      # builders, factories e fixtures compartilhados (plugin java-test-fixtures)
contracts/                     # OpenAPI e JSON Schemas que o componente produz (+ consumidos/)
```

- Os source sets `integrationTest`, `functionalTest` e `testFixtures` vêm de um *convention plugin* (`build-logic`).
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

- **`@IntegrationTest` + `@UsesInfra(...)`** (kit, ADR-0010). Não use `@SpringBootTest` direto, nem containers declarados na classe de teste.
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

- Use o plugin `info.solidsoft.pitest` com `junit5PluginVersion`.
- No MR, os `targetClasses` vêm das classes alteradas (tarefa do kit). Localmente, rode no pacote que você mudou.
- Exclua do PIT: classes de configuração, DTOs sem lógica e o código gerado.

## Anti-padrões específicos de Spring

| Anti-padrão | Por que é ruim | Faça assim |
|---|---|---|
| `@SpringBootTest` para testar uma regra | Lento, e mistura camadas | Unitário puro |
| `@MockitoBean` do serviço sob teste | Testa o mock (T-09) | Use o bean real |
| `@Transactional` no teste funcional | O rollback esconde o commit, a concorrência e os eventos *after commit* | Limpe pelo ID (T-13) |
| `@Sql` com dados fixos compartilhados | Colisão e dependência (T-11, T-12) | Builders + fixtures por teste |
| `application-test.yml` diferente do real em comportamento (ex.: desliga validação) | Falsa confiança | Só troque endereços e credenciais |
