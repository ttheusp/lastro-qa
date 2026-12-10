# Perfis, build-logic, catálogo e packs

O que o QaSync instala além das regras e das skills: o **perfil** (esqueleto de um repositório novo e convenções de build), o **catálogo de versões** e os **packs** (conhecimento por tecnologia).

## Perfis

Escolhidos no `init` com `--perfil api|projeto-de-teste --componente <nome-em-kebab> --pacote <pacote.base>`. O perfil precisa do kit (não combina com `--sem-kit`).

O que o perfil instala tem duas partes:

| Parte | O que é | Dono |
|---|---|---|
| **Gerenciada** | `.qa/build-logic/` (convention plugins) e `.qa/qa.versions.toml` (catálogo). Entra no lock e é atualizada pelo `update` | Framework |
| **Esqueleto** | `build.gradle.kts`, `settings.gradle.kts`, `.gitignore`, o `src/` inicial e o wrapper do Gradle. Criado **só no `init`** e **só se o repositório não tiver build** (`build.gradle(.kts)`, `settings.gradle(.kts)` ou `pom.xml`) | Time, a partir da criação |

Repositório que já tem build não ganha nenhum arquivo de build: a CLI avisa e o time liga o kit e o catálogo à mão ([02, item 3](../uso/02-componente-existente.md#3-ligar-o-kit-e-as-convenções-opcional-em-níveis)). Nos arquivos do esqueleto, `{{componente}}` e `{{pacote}}` são trocados pelos valores do `init`, e a pasta `__pacote__` vira o pacote.

### Perfil `api` (componente Spring Boot)

| Arquivo | Conteúdo |
|---|---|
| `settings.gradle.kts` | `includeBuild(".qa/build-logic")` nos plugins, `includeBuild(".qa/kit")` e o catálogo `qa` lido de `.qa/qa.versions.toml`. Repositório Maven Central ou o da empresa por `qaMavenUrl` (e `qaMavenUsuario`/`qaMavenSenha`) em `~/.gradle/gradle.properties` |
| `build.gradle.kts` | Plugin `qa.spring-service`; `kit-infra` no integrado e no funcional; RestAssured, JsonUnit, json-schema-validator e WireMock no funcional; `kit-postgresql` e `kit-kafka` comentados |
| `src/main/java/<pacote>/Aplicacao.java` | Classe principal do Spring Boot |
| `src/main/resources/application.yml` | Só `spring.application.name` |
| `.gitignore` | `build/`, `.gradle/`, `out/`, `.idea/`, `*.iml` e `**/qa-evidences/` |

### Perfil `projeto-de-teste` (`<componente>-api-test`)

Testes de caixa-preta contra um ambiente em que o componente já roda. Não usa o build-logic: o `build.gradle.kts` é Java puro.

| Arquivo | Conteúdo |
|---|---|
| `settings.gradle.kts` | `rootProject.name = "<componente>-api-test"`, `includeBuild(".qa/kit")` e o catálogo `qa` |
| `build.gradle.kts` | Java 21; BOM do Spring Boot; `spring-boot-starter-test`, Awaitility, RestAssured, JsonUnit, json-schema-validator e `kit-kafka`. A tarefa `test` lê `-Pambiente` (padrão `local`) e o passa como perfil do Spring; exclui as tags de `-Pqa.testes.excluirTags` (padrão `quarentena`); roda sempre (`upToDateWhen { false }`) |
| `suporte/TesteDoAmbiente.java` | Anotação com `@SpringBootTest(classes = ConfiguracaoDosTestes.class, webEnvironment = NONE)`: sobe só a configuração dos testes, nunca a aplicação |
| `suporte/ConfiguracaoDosTestes.java` | Bean `RequestSpecification api` com a URL base do ambiente e JSON |
| `suporte/Ambiente.java` | `record` com `@ConfigurationProperties("ambiente")`: `nome`, `apiBaseUrl`, `kafkaBootstrapServers` |
| `AmbienteConfiguradoTest.java` | Confere que `ambiente.api-base-url` está definido (não chama o ambiente) |
| `application.yml`, `application-local.yml`, `application-uat.yml` | Comum; `localhost:8080` e `localhost:9092`; `${UAT_API_BASE_URL}` e `${UAT_KAFKA_BOOTSTRAP_SERVERS}` |

Guia: [04](../uso/04-projeto-de-teste-do-ambiente-integrado.md).

**Riscos dos perfis:**

- Sem a variável `UAT_API_BASE_URL`, o `AmbienteConfiguradoTest` falha de propósito e mostra o nome dela.
- O esqueleto não é atualizado pelo `update`. Melhoria no perfil de uma versão nova chega só a repositórios novos; os antigos copiam à mão o que quiserem.
- O `.gitignore` e dois comentários (`qa.environment` no `build.gradle.kts` do `projeto-de-teste` e a "evidência" no build-logic) ainda falam da evidência da `arquivo/v1.0.0`, que está em espera.

**Fonte:** `framework/perfis/api/` e `framework/perfis/projeto-de-teste/`; o QaSync copia de `dist/comum/perfis/`.

## Build-logic (convention plugins)

Fica em `.qa/build-logic/` (gerenciado) e entra pelo `pluginManagement { includeBuild(".qa/build-logic") }`.

| Plugin | O que aplica |
|---|---|
| `qa.java-conventions` | Java 21 (toolchain), UTF-8, `-parameters`; `java-test-fixtures`; source sets `integrationTest` e `functionalTest`, cada um com tarefa própria; `check` roda `test` → `integrationTest` → `functionalTest`; JUnit Platform em todas as tarefas de teste (TestNG roda pela engine da JUnit Platform); a tarefa `mutacaoAlterada` |
| `qa.spring-service` | `qa.java-conventions` + plugin do Spring Boot + BOM do Boot em todas as configurações de dependência; `spring-boot-starter-webmvc`, `-actuator`, `-validation`, `-jackson`; `spring-boot-starter-test` e o launcher da JUnit Platform no teste |

Propriedades que o build-logic lê:

| Propriedade | Efeito |
|---|---|
| `-Pqa.testes.excluirTags=a,b` | Tags fora de todas as tarefas de teste e da mutação. Padrão `quarentena`; vazio = nenhuma |
| `-Pqa.infra.mode=auto\|containers\|embedded` | Modo da infra do kit ([kit](kit.md)) |
| `-Pqa.infra.*` (qualquer) | Repassada como propriedade de sistema aos testes. Assim a imagem do registry da empresa (`qa.infra.postgresql.image`, `qa.infra.kafka.image`...) entra por `~/.gradle/gradle.properties` ou pelo CI, sem editar o build |
| `-Pqa.mutacao.base=<ref>` | Base do `git diff` da `mutacaoAlterada`. Sem ela: `CI_MERGE_REQUEST_DIFF_BASE_SHA`; sem as duas: `origin/main` |
| `-Pqa.mutacao.classes=<globs>` | Classes a mutar, no lugar das alteradas |
| `-Pqa.mutacao.limite=<n>` | Score mínimo (`--mutationThreshold`). Padrão 0 |

**`mutacaoAlterada` por dentro:** pega os arquivos de `src/main/java` alterados em relação à base (`git diff --name-only --relative`) e os não versionados (`git ls-files --others`), e roda o PIT pela linha de comando só nessas classes, contra os testes unitários do módulo (`--targetTests *Test,*Tests`, classpath do source set `test`). Relatório em `build/reports/pitest/` (XML e HTML). Sem classe alterada, termina sem mutar nada.

**Riscos:** a mutação usa só os testes unitários; o que só o integrado ou o funcional verifica aparece como mutante sobrevivente. Sem `git` ou sem a base no histórico, a tarefa falha.

**Fonte:** `framework/build-logic/src/main/java/qa/framework/buildlogic/` (`JavaConventionsPlugin.java`, `SpringServicePlugin.java`, `MutacaoAlteradaTask.java`).

## Catálogo de versões

`.qa/qa.versions.toml`, usado no build como catálogo `qa` (por exemplo, `integrationTestImplementation(qa.kit.infra)`). Gerenciado: não edite. As bibliotecas que o BOM do Spring Boot já gerencia (JUnit, AssertJ, Mockito, Awaitility, Testcontainers, Kafka, Flyway) não repetem a versão ([ADR-0014](../adr/0014-baseline-de-stack.md)).

| Versão | Valor na 1.0.0-rc.1 | Bibliotecas |
|---|---|---|
| `spring-boot` | 4.2.0 | `qa.spring.boot.bom`, `qa.spring.boot.gradle.plugin` |
| `jsonunit` | 6.4.1 | `qa.jsonunit.assertj` |
| `rest-assured` | 7.0.0 | `qa.rest.assured` |
| `json-schema-validator` | 3.0.9 | `qa.json.schema.validator` |
| `wiremock` | 3.13.2 | `qa.wiremock.standalone` |
| `qa-kit` | 1.0.0-rc.1 | `qa.kit.infra`, `qa.kit.postgresql`, `qa.kit.kafka` |
| `pitest`, `pitest-junit5` | 1.30.2, 1.2.3 | Usadas pela `mutacaoAlterada` |

Só vem com `--perfil`. Sem perfil, o time usa o próprio catálogo ou declara as versões no build.

**Fonte:** `framework/perfis/qa.versions.toml`.

## Packs

Conhecimento por tecnologia (camada N2, [ADR-0002](../adr/0002-camadas-e-precedencia.md)). O repositório escolhe os seus no `--packs` do `init` (fica em `packs=` no manifesto).

| Pack | Para quem | Requer | Skills que recebem | Arquivos de conhecimento |
|---|---|---|---|---|
| `java-spring` | Todo componente Java 21 + Spring Boot 4 com Gradle | — | `qa-planejar`, `qa-automacao`, `qa-revisao-suite`, `qa-refatoracao-testes` | `padroes.md` |
| `rest-api` | Expõe ou consome API REST com JSON (OpenAPI 3.1) | `java-spring` | `qa-planejar`, `qa-automacao`, `qa-revisao-suite` | `padroes.md` |
| `kafka` | Produz ou consome eventos Kafka em JSON | `java-spring`, `rest-api` | idem | `padroes.md`, `divergencias-embedded.md` |
| `postgresql` | PostgreSQL (JPA/JDBC, Flyway ou Liquibase) | `java-spring` | idem | `padroes.md`, `divergencias-embedded.md` |
| `mongodb` | MongoDB (Spring Data MongoDB) | `java-spring` | idem | `padroes.md`, `divergencias-embedded.md` |
| `redis` | Redis como cache, lock ou armazenamento curto | `java-spring` | idem | `padroes.md`, `divergencias-embedded.md` |
| `oracle` | Oracle, sem alternativa embedded | `java-spring` | idem | `padroes.md` |
| `qa-kit` | **Opcional.** O build do projeto usa o kit (infra por anotação, porta de eventos) | `java-spring` | `qa-automacao`, `qa-revisao-suite`, `qa-refatoracao-testes` | `padroes.md`, `diagnostico.md` |

Todos na `versao: 1.0.0-rc.1`. Nenhum pack traz regras próprias (`regras: []`).

**Como funciona:** o QaBuild copia cada arquivo de conhecimento para `references/pack-<pack>-<arquivo>.md` das skills listadas. Na instalação, o QaSync preenche no `SKILL.md` a lista das referências de pack que o repositório tem. A skill lê o arquivo do pack só quando a história toca a tecnologia (na `qa-planejar`, seções 3 e 4). O QaSync recusa um manifesto com pack que falta no `requer` (por exemplo, `kafka` sem `rest-api`).

**Kit por pack:** só `postgresql` e `kafka` têm módulo no kit (`kit-postgresql`, `kit-kafka`). Para `mongodb`, `redis` e `oracle`, o pack traz só conhecimento: o enum `Infra` não tem esses valores ([kit](kit.md)). Desde a 1.0.0-rc.1, os packs de tecnologia descrevem capacidades (infra compartilhada, pulo visível sem Docker, leitor de eventos) e não citam a API do kit; a forma com o kit fica no pack `qa-kit` ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md)). O `QaBuild` falha se a API do kit aparecer fora dele.

**Riscos:**

- Pack a mais custa contexto: cada referência de pack é lida quando a história toca a tecnologia. Escolha só os que o componente usa.
- As convenções de serialização (decimais, datas, `null`) estão em `rest-api/padroes.md` e valem também para os eventos. É uma suposição a revisar (registrada em `framework/packs/README.md`).
- Pack interno (overlay) pode especializar um pack público, mas não pode alterar o núcleo ([ADR-0005](../adr/0005-complemento-interno-overlay.md)).

**Fonte:** `framework/packs/<pack>/pack.yaml` e os `.md` ao lado; formato em `framework/packs/README.md`.

## Nomes provisórios

"lastro-qa", "qa-kit" e o grupo Maven são **provisórios**: o mantenedor revisa antes da 1.0.0 oficial ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md), seção 4). Esta tabela é o lugar único que diz onde cada nome mora, para a troca ser mecânica.

| Nome provisório | Fonte única | Onde mais aparece (trocar junto) |
|---|---|---|
| **lastro-qa** (o framework de IA) | Nome do repositório (`github.com/ttheusp/lastro-qa`) | `README.md`, `docs/`, CHANGELOG, a `--fonte` dos exemplos de `QaSync init` e `docs/adr/`. Os identificadores internos usam `qa-framework` e não dependem deste nome |
| **qa-kit** (o projeto separado) | `qaKitArtifactPrefix` no `gradle.properties` do qa-kit (**a criar na etapa 2** do ADR-0021) | Pack opcional: pasta `framework/packs/qa-kit/`, campos `id` e `biblioteca` e `versoes-conhecidas` do `pack.yaml`, a linha em `framework/packs/README.md`, a constante `KIT_PACK` e as mensagens do `tools/qa-build/QaBuild.java` (regra D2). Valor `qa-kit` da linha "Suporte de teste" que as skills gravam no `qa/contexto.md` dos times (`framework/skills/qa-planejar/assets/contexto-template.md`, `qa-automacao/SKILL.md`, `packs/java-spring/padroes.md`): **ao renomear, as skills precisam aceitar o valor antigo** nos repositórios que já o gravaram. Alias `qa-kit` do catálogo (`framework/perfis/qa.versions.toml`, `reference-app/gradle/libs.versions.toml`). A pasta `docs/qa-kit/` |
| **`qa.kit`** (grupo Maven do qa-kit; hoje o kit do lastro-qa usa `qa.framework.kit`) | `qaKitGroup` no `gradle.properties` do qa-kit (**a criar na etapa 2**) | O prefixo de pacote `qa.kit.` na lista de símbolos da regra D2 do `QaBuild`, se o pacote mudar junto; as coordenadas no catálogo |
| **`qa`** (nome do catálogo de versões) | `framework/perfis/qa.versions.toml` enquanto o catálogo estiver aqui; depois, o catálogo publicado pelo qa-kit | Os acessores `qa.kit.*` e `qa.spring.*` nos builds, nos perfis e no `padroes.md` do pack `qa-kit` |

**Como trocar:** `git grep -n -i -E "lastro-qa|qa-kit|qa\.kit|qa\.framework\.kit"` nos dois repositórios, excluindo `docs/adr/` e `docs/pesquisa/` (registro histórico) e `dist/` (gerado). Depois, `java tools/qa-build/QaBuild.java` e o `QaSync update` da reference-app.
