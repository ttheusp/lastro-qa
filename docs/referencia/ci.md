# Templates de CI

O framework traz três templates de GitLab CI em `framework/ci/`. O time inclui o template pela tag e ajusta as variáveis; os jobs chamam as [ferramentas](ferramentas.md) do framework na mesma tag.

| Template | Onde se usa | Guia |
|---|---|---|
| `qa-framework.gitlab-ci.yml` | Repositório do componente | [02, item 5](../uso/02-componente-existente.md#5-ligar-os-gates-de-ci) |
| `qa-api-test.gitlab-ci.yml` | Projeto `<componente>-api-test` (ambiente integrado) | [04, item 4](../uso/04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat) |
| `qa-e2e.gitlab-ci.yml` | Projeto E2E do domínio, e o disparo a partir do componente | [ADR-0012](../adr/0012-localizacao-do-e2e.md) |

**Nenhum dos três rodou num GitLab real.** Disparo entre projetos, passagem do dotenv para o job de trigger e o acesso do `CI_JOB_TOKEN` ao projeto do framework são conferidos no piloto.

## Como os jobs acham as ferramentas

O `before_script` comum (`.qa-base` no componente, `.qa-api-test-base` no `-api-test`):

1. instala o `git` se a imagem não tiver;
2. se `QA_FRAMEWORK_DIR` estiver vazio, clona `QA_FRAMEWORK_REPO` na `QA_FRAMEWORK_REF` (`git clone --depth 1 --branch`) em `/tmp/qa-framework`;
3. define `QA_TOOLS="$QA_FRAMEWORK_DIR/tools/gradlew -p $QA_FRAMEWORK_DIR/tools -q"`.

Mantenha `ref` do `include` e `QA_FRAMEWORK_REF` **na mesma tag**. Template de uma versão com ferramentas de outra dá erro difícil de entender.

## `qa-framework.gitlab-ci.yml` (componente)

Todos os jobs ficam no stage `test` com `needs: []`: rodam em paralelo, sem esperar o build do time.

| Job | Quando roda | O que faz | Bloqueia |
|---|---|---|---|
| `qa-framework:check` | Sempre | `java .qa/bin/QaSync.java check`: arquivos do framework sem drift e na versão do manifesto. Usa o `CI_JOB_TOKEN` para clonar a fonte | Sim (drift). Versão nova só avisa |
| `qa:lint-testes` | Sempre | [test-lint](ferramentas.md#test-lint) em `QA_TEST_SOURCES`, com as exceções de `QA_EXCEPTIONS_FILE` | Sim, com ERRO |
| `qa:mapa-sistema` | Sempre | Extrai os fatos de cada pasta de `QA_COMPONENT_DIRS`, valida e desenha o mapa ([system-map](ferramentas.md#system-map)). Artefatos: `qa-reports/mapa-gerado.md` e `qa-reports/fatos/` | Sim, com ERRO. Sem mapa, sai com 3 (`allow_failure: exit_codes: [3]`): aviso amarelo |
| `qa:contratos` | Sempre | `examples` em `QA_CONTRACT_SCHEMAS` ([contracts](ferramentas.md#contracts)). Sem schema, termina com 0 | Sim |
| `qa:compat-contratos` | Sempre | `compat --ref ultima-tag` em `QA_CONTRACT_DIRS`. `GIT_DEPTH: "0"` e `git fetch --tags` para ter a última tag. Sem contrato ou sem tag, termina com 0 | Sim, com ERRO |
| `qa:testes` | Sempre | `./gradlew check` com Docker-in-Docker (`docker:27-dind`) e `CI=true`, que obriga o kit a usar Testcontainers. Publica o relatório JUnit e `build/reports/tests/` | Sim |
| `qa:plano-aprovado` | Só em MR | [gate-plano](ferramentas.md#toolsevidence-gate-plano) nos `.java` de teste adicionados ou alterados no MR. Lê o plano (`qa/historias/` ou um diagnóstico aprovado em `qa/diagnosticos/`) **na branch do próprio MR** e exige `status: aprovado` com `aprovacao.por`, `aprovacao.data` e `aprovacao.versao` igual a `versao` (ADR-0022). Com `QA_PLANO_NA_BRANCH_DE_DESTINO: "sim"`, lê em `origin/<branch de destino>`, para o time que mantém o MR de plano | Sim |
| `qa:mutacao` | Só em MR | `./gradlew mutacaoAlterada` (PIT só nas classes alteradas) com `-Pqa.mutacao.base=$CI_MERGE_REQUEST_DIFF_BASE_SHA` e `-Pqa.mutacao.limite=$QA_MUTATION_THRESHOLD`. Artefato: `build/reports/pitest/` | Não (`allow_failure: true`) até calibrar no piloto |

Job oculto, para o componente estender:

| Job | O que faz |
|---|---|
| `.qa-api-test-disparo` | Stage `deploy`. Dispara o pipeline de `QA_API_TEST_PROJETO` com `strategy: depend` e passa `QA_AMBIENTE=uat` e `QA_COMPONENTE_PIPELINE`. Use com `extends` e `needs` no job de deploy do time |

O job `qa:evidencias` da `arquivo/v1.0.0` saiu: a evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)).

### Variáveis

| Variável | Padrão | Para que serve |
|---|---|---|
| `QA_FRAMEWORK_DIR` | vazio | Pasta com o framework. Vazio = clonar |
| `QA_FRAMEWORK_REPO` | vazio | URL git do framework. Obrigatória se `QA_FRAMEWORK_DIR` estiver vazio |
| `QA_FRAMEWORK_REF` | `v1.0.0-rc.1` | Tag das ferramentas |
| `QA_APP_DIR` | `.` | Pasta da aplicação dentro do repositório |
| `QA_TEST_SOURCES` | `.` | Onde o lint procura testes (relativo a `QA_APP_DIR`, separado por espaço) |
| `QA_SYSTEM_MAP_PATHS` | `.qa/system-map` | Fragmento do componente e snapshot do domínio |
| `QA_COMPONENT_DIRS` | `.` | Pastas de componente de onde o extrator lê os fatos |
| `QA_CONTRACT_SCHEMAS` | `contracts/events/*.schema.json` | Schemas de evento para o `qa:contratos` |
| `QA_CONTRACT_DIRS` | `contracts` | OpenAPI e schemas comparados com a última tag |
| `QA_STORIES_DIR` | `qa/historias` | Planos das histórias, para o gate |
| `QA_PLANO_NA_BRANCH_DE_DESTINO` | vazio | `sim` = o gate lê o plano na branch de destino (time que mantém o MR de plano). Vazio = na branch do MR (ADR-0022) |
| `QA_EXCEPTIONS_FILE` | `.qa/local/excecoes.md` | Exceções registradas, para o lint |
| `QA_MUTATION_THRESHOLD` | `0` | Score mínimo de mutação (0 = só relatório) |
| `QA_JDK_IMAGE` | `eclipse-temurin:21-jdk` | Imagem dos jobs (JDK 21 e, de preferência, `git`) |
| `DOCKER_HOST`, `DOCKER_TLS_CERTDIR`, `TESTCONTAINERS_HOST_OVERRIDE` | `tcp://docker:2375`, vazio, `docker` | Docker-in-Docker do `qa:testes`. Se o runner monta o socket do Docker, sobrescreva e remova o `services` |
| `GRADLE_USER_HOME` | `$CI_PROJECT_DIR/.gradle-home` | Cache do Gradle entre jobs (chave `qa-gradle`) |

### Riscos

- **Imagem sem `git` e sem acesso à internet:** o `apt-get` do `before_script` falha. Use uma imagem da empresa com JDK 21 e `git`.
- **`qa:plano-aprovado`** usa `git diff "$CI_MERGE_REQUEST_DIFF_BASE_SHA"...HEAD`. Com o clone raso padrão do GitLab, a base pode não estar no histórico e o job falha. Se acontecer, ponha `GIT_DEPTH: "0"` (ou um valor maior) no job. Os falsos positivos e negativos do gate estão na [referência da ferramenta](ferramentas.md#toolsevidence-gate-plano).
- **`qa:mutacao`** depende do mesmo histórico (`git diff` contra a base). Como não bloqueia, a falha aparece só como job amarelo.
- **`qa:testes`** precisa de runner com Docker-in-Docker (modo privilegiado) ou do socket do Docker.
- **`qa-framework:check`** precisa que o projeto do framework aceite o `CI_JOB_TOKEN` do projeto do time ([00](../uso/00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)).

## `qa-api-test.gitlab-ci.yml` (projeto do ambiente integrado)

| Job | Quando roda | O que faz | Bloqueia |
|---|---|---|---|
| `qa-framework:check` | Sempre | Igual ao do componente | Sim |
| `qa:lint-testes` | Sempre | Lint no projeto inteiro | Sim, com ERRO |
| `qa:api-test` | Disparo de outro pipeline (`pipeline`, `trigger`), *Run pipeline* manual (`web`) ou agendamento (`schedule`) | `./gradlew test -Pambiente=$QA_AMBIENTE` contra o ambiente que já está de pé. Sem Docker. Publica o relatório JUnit e `build/reports/tests/` | Sim |

Variáveis: `QA_FRAMEWORK_DIR`, `QA_FRAMEWORK_REPO`, `QA_FRAMEWORK_REF` (`v1.0.0-rc.1`), `QA_AMBIENTE` (`uat`), `QA_EXCEPTIONS_FILE`, `QA_JDK_IMAGE`, `GRADLE_USER_HOME`. Os endereços do ambiente (`UAT_API_BASE_URL`, `UAT_KAFKA_BOOTSTRAP_SERVERS` e o que o `application-uat.yml` pedir) ficam nas variáveis do projeto, mascaradas quando forem sensíveis.

**Risco:** um push no `-api-test` não roda a suíte (só lint e check). Isso é intencional: a suíte depende de um ambiente com a versão certa do componente.

## `qa-e2e.gitlab-ci.yml` (projeto E2E do domínio)

| Job | Lado | O que faz |
|---|---|---|
| `qa:e2e` | Projeto E2E | Roda `./gradlew $QA_E2E_GRADLE_TASK -Pe2e.ambiente=$QA_E2E_AMBIENTE` com `-Pjornadas=$QA_E2E_JORNADAS` quando a lista não está vazia. Se veio de um componente (`QA_COMPONENTE`) com a lista vazia, termina sem rodar nada. Mesmas regras de disparo do `qa:api-test` |
| `.qa-e2e-calcular` | Componente (oculto) | Roda `system-map jornadas --componente $QA_COMPONENTE` e grava `QA_E2E_JORNADAS` num dotenv |
| `.qa-e2e-disparo` | Componente (oculto) | Dispara `QA_E2E_PROJETO` com `strategy: depend`, passando `QA_E2E_JORNADAS` e `QA_COMPONENTE` |

Variáveis: `QA_E2E_JORNADAS` (vazio = todas), `QA_E2E_AMBIENTE` (`uat`), `QA_E2E_GRADLE_TASK` (`e2eTest`), `QA_JDK_IMAGE`, `GRADLE_USER_HOME`. O `.qa-e2e-calcular` usa também `QA_FRAMEWORK_DIR`/`QA_FRAMEWORK_REPO`/`QA_FRAMEWORK_REF`, `QA_APP_DIR` e `QA_SYSTEM_MAP_PATHS` do template principal.

**Riscos:** a jornada só entra na lista se tiver `e2eTag` no mapa do domínio. O projeto E2E precisa ter a tarefa Gradle `e2eTest` e aceitar `-Pjornadas` e `-Pe2e.ambiente`: o framework não traz um perfil para ele.

## CI do próprio framework (`.gitlab-ci.yml` da raiz)

| Job | O que faz |
|---|---|
| `qa-framework:ferramentas` | `tools/gradlew -p tools test`: testes de todas as ferramentas (incluindo QaSync e QaBuild) |
| `qa-framework:dist` | `java tools/qa-build/QaBuild.java --verificar`: o `dist/` está em dia com `framework/` e `adapters/` |
| `qa-framework:kit` | `framework/kit/gradlew -p framework/kit check` com Docker-in-Docker: TCKs e infra nos dois modos |

Inclui também `reference-app/.gitlab-ci.yml`, que aplica o template do componente à aplicação de referência com `QA_FRAMEWORK_DIR=$CI_PROJECT_DIR` (sem clone).

**Fonte:** `framework/ci/qa-framework.gitlab-ci.yml`, `framework/ci/qa-api-test.gitlab-ci.yml`, `framework/ci/qa-e2e.gitlab-ci.yml`, `.gitlab-ci.yml` e `reference-app/.gitlab-ci.yml`.
