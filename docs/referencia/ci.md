# Templates de CI

O framework traz três templates de GitLab CI em `framework/ci/`. O time inclui o template pela tag e ajusta as variáveis; os jobs chamam as [ferramentas](ferramentas.md) do framework na mesma tag.

> **Desde a 1.0.0-rc.2, os gates de qualidade do código de teste não estão mais aqui** ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md), etapa 3). Os jobs `qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes` (com containers) e `qa:mutacao` (PIT no que mudou) são do **template de CI do qa-kit** (`ci/qualidade.gitlab-ci.yml` no repositório do qa-kit), com os mesmos nomes de job e uma variável `QA_<JOB>: "false"` para desligar cada um. Os dois templates se incluem lado a lado e não dependem um do outro. Os jobs que ficam aqui são os que leem artefatos das skills ou do `QaSync`: `qa-framework:check`, `qa:mapa-sistema` e `qa:plano-aprovado`.

| Template | Onde se usa | Guia |
|---|---|---|
| `qa-framework.gitlab-ci.yml` | Repositório do componente | [02, item 5](../uso/02-componente-existente.md#5-ligar-os-gates-de-ci) |
| `qa-api-test.gitlab-ci.yml` | Projeto `<componente>-api-test` (ambiente integrado) | [04, item 4](../uso/04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat) |
| `qa-e2e.gitlab-ci.yml` | Projeto E2E do domínio, e o disparo a partir do componente | [ADR-0012](../adr/0012-localizacao-do-e2e.md) |

**Nenhum dos três rodou num GitLab real.** Disparo entre projetos, passagem do dotenv para o job de trigger e o acesso do `CI_JOB_TOKEN` ao projeto do framework são conferidos no piloto.

## Como os jobs acham as ferramentas

O `before_script` comum (`.qa-framework-base` no componente, `.qa-api-test-base` no `-api-test`):

1. instala o `git` se a imagem não tiver;
2. se `QA_FRAMEWORK_DIR` estiver vazio, clona `QA_FRAMEWORK_REPO` na `QA_FRAMEWORK_REF` (`git clone --depth 1 --branch`) em `/tmp/qa-framework`;
3. define `QA_TOOLS="$QA_FRAMEWORK_DIR/tools/gradlew -p $QA_FRAMEWORK_DIR/tools -q"`.

Mantenha `ref` do `include` e `QA_FRAMEWORK_REF` **na mesma tag**. Template de uma versão com ferramentas de outra dá erro difícil de entender.

## `qa-framework.gitlab-ci.yml` (componente)

Todos os jobs ficam no stage `test` com `needs: []`: rodam em paralelo, sem esperar o build do time.

| Job | Quando roda | O que faz | Bloqueia |
|---|---|---|---|
| `qa-framework:check` | Sempre | `java .qa/bin/QaSync.java check`: arquivos do framework sem drift e na versão do manifesto. Usa o `CI_JOB_TOKEN` para clonar a fonte | Sim (drift). Versão nova só avisa |
| `qa:mapa-sistema` | Sempre | Extrai os fatos de cada pasta de `QA_COMPONENT_DIRS`, valida e desenha o mapa ([system-map](ferramentas.md#system-map)). Artefatos: `qa-reports/mapa-gerado.md` e `qa-reports/fatos/` | Sim, com ERRO. Sem mapa, sai com 3 (`allow_failure: exit_codes: [3]`): aviso amarelo |
| `qa:plano-aprovado` | Só em MR | [gate-plano](ferramentas.md#toolsevidence-gate-plano) nos `.java` de teste adicionados ou alterados no MR. Lê o plano (`qa/historias/` ou um diagnóstico aprovado em `qa/diagnosticos/`) **na branch do próprio MR** e exige `status: aprovado` com `aprovacao.por`, `aprovacao.data` e `aprovacao.versao` igual a `versao` (ADR-0022). Com `QA_PLANO_NA_BRANCH_DE_DESTINO: "sim"`, lê em `origin/<branch de destino>`, para o time que mantém o MR de plano | Sim |

Job oculto, para o componente estender:

| Job | O que faz |
|---|---|
| `.qa-api-test-disparo` | Stage `deploy`. Dispara o pipeline de `QA_API_TEST_PROJETO` com `strategy: depend` e passa `QA_AMBIENTE=uat` e `QA_COMPONENTE_PIPELINE`. Use com `extends` e `needs` no job de deploy do time |

O job `qa:evidencias` da `arquivo/v1.0.0` saiu: a evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)).

**Migração da 1.0.0-rc.1:** quem incluía `qa-framework.gitlab-ci.yml` e contava com os cinco jobs que saíram precisa incluir também o template do qa-kit, senão o pipeline perde lint, contratos, testes e mutação **sem erro nenhum**. Passo a passo no [guia 07](../uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).

### Variáveis

| Variável | Padrão | Para que serve |
|---|---|---|
| `QA_FRAMEWORK_DIR` | vazio | Pasta com o framework. Vazio = clonar |
| `QA_FRAMEWORK_REPO` | vazio | URL git do framework. Obrigatória se `QA_FRAMEWORK_DIR` estiver vazio |
| `QA_FRAMEWORK_REF` | `v1.0.0-rc.2` | Tag das ferramentas |
| `QA_APP_DIR` | `.` | Pasta da aplicação dentro do repositório |
| `QA_SYSTEM_MAP_PATHS` | `.qa/system-map` | Fragmento do componente e snapshot do domínio |
| `QA_COMPONENT_DIRS` | `.` | Pastas de componente de onde o extrator lê os fatos |
| `QA_STORIES_DIR` | `qa/historias` | Planos das histórias, para o gate |
| `QA_PLANO_NA_BRANCH_DE_DESTINO` | vazio | `sim` = o gate lê o plano na branch de destino (time que mantém o MR de plano). Vazio = na branch do MR (ADR-0022) |
| `QA_JDK_IMAGE` | `eclipse-temurin:21-jdk` | Imagem dos jobs (JDK 21 e, de preferência, `git`) |
| `GRADLE_USER_HOME` | `$CI_PROJECT_DIR/.gradle-home` | Cache do Gradle entre jobs (chave `qa-gradle`) |

### Riscos

- **Imagem sem `git` e sem acesso à internet:** o `apt-get` do `before_script` falha. Use uma imagem da empresa com JDK 21 e `git`.
- **`qa:plano-aprovado`** usa `git diff "$CI_MERGE_REQUEST_DIFF_BASE_SHA"...HEAD`. Com o clone raso padrão do GitLab, a base pode não estar no histórico e o job falha. Se acontecer, ponha `GIT_DEPTH: "0"` (ou um valor maior) no job. Os falsos positivos e negativos do gate estão na [referência da ferramenta](ferramentas.md#toolsevidence-gate-plano).
- Os riscos dos jobs que saíram (`qa:testes` com Docker-in-Docker, `qa:mutacao` com histórico do Git) estão na documentação do template do qa-kit.
- **`qa-framework:check`** precisa que o projeto do framework aceite o `CI_JOB_TOKEN` do projeto do time ([00](../uso/00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)).

## `qa-api-test.gitlab-ci.yml` (projeto do ambiente integrado)

| Job | Quando roda | O que faz | Bloqueia |
|---|---|---|---|
| `qa-framework:check` | Sempre | Igual ao do componente | Sim |
| `qa:api-test` | Disparo de outro pipeline (`pipeline`, `trigger`), *Run pipeline* manual (`web`) ou agendamento (`schedule`) | `./gradlew test -Pambiente=$QA_AMBIENTE` contra o ambiente que já está de pé. Sem Docker. Publica o relatório JUnit e `build/reports/tests/` | Sim |

O lint deste projeto (`qa:lint-testes`) vem do template do qa-kit, incluído ao lado, com `QA_TESTES`, `QA_MUTACAO`, `QA_CONTRATOS` e `QA_COMPAT_CONTRATOS` em `"false"` (o cabeçalho do template mostra o `include`). Variáveis deste template: `QA_AMBIENTE` (`uat`), `QA_JDK_IMAGE`, `GRADLE_USER_HOME`. Os endereços do ambiente (`UAT_API_BASE_URL`, `UAT_KAFKA_BOOTSTRAP_SERVERS` e o que o `application-uat.yml` pedir) ficam nas variáveis do projeto, mascaradas quando forem sensíveis.

**Risco:** um push no `-api-test` não roda a suíte (só o lint do qa-kit e o check). Isso é intencional: a suíte depende de um ambiente com a versão certa do componente.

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

Inclui também `reference-app/.gitlab-ci.yml`, que aplica o template do componente à aplicação de referência com `QA_FRAMEWORK_DIR=$CI_PROJECT_DIR` (sem clone). O job `qa-framework:kit` e o `qa:testes` da aplicação de referência saíram: os TCKs do kit são do CI do qa-kit, e a aplicação de referência agora depende de `qa.kit:qa-kit-*` no `mavenLocal`, que o runner não tem. **Lacuna:** nenhum CI deste repositório roda mais o `./gradlew check` da aplicação de referência; ele é rodado à mão (e na validação de cada RC) até haver repositório de artefatos corporativo.

**Fonte:** `framework/ci/qa-framework.gitlab-ci.yml`, `framework/ci/qa-api-test.gitlab-ci.yml`, `framework/ci/qa-e2e.gitlab-ci.yml`, `.gitlab-ci.yml` e `reference-app/.gitlab-ci.yml`.
