# 04 – Build e mutação: convention plugins, `mutacaoAlterada`, catálogo e perfis

[← qa-kit](README.md)

Código: [JavaConventionsPlugin](../../framework/build-logic/src/main/java/qa/framework/buildlogic/JavaConventionsPlugin.java), [SpringServicePlugin](../../framework/build-logic/src/main/java/qa/framework/buildlogic/SpringServicePlugin.java), [MutacaoAlteradaTask](../../framework/build-logic/src/main/java/qa/framework/buildlogic/MutacaoAlteradaTask.java), [qa.versions.toml](../../framework/perfis/qa.versions.toml), [perfis](../../framework/perfis). Referência de uso: [perfis-e-packs.md](../referencia/perfis-e-packs.md).

## O problema

- Cada componente organiza os testes de um jeito: tudo em `src/test`, sufixos diferentes, nenhuma separação entre camadas. Não dá para rodar "só o integrado", nem medir quanto custa cada camada (briefing 14).
- O gate de cobertura mede linha executada, não teste que pega defeito (dor 3). O briefing (7.1) pede **mutação**, idealmente **só no código alterado**, porque mutar o componente inteiro a cada MR é caro demais.
- As versões das bibliotecas de teste divergem entre os times.

## A abstração

```kotlin
plugins { id("qa.spring-service") }      // ou qa.java-conventions, sem Spring Boot
```

Com uma linha, o componente ganha:

- as camadas como source sets com tarefas próprias;
- a ordem `test → integrationTest → functionalTest` no `check`;
- a exclusão da quarentena;
- o repasse das propriedades do kit para a JVM de teste;
- a tarefa `mutacaoAlterada`.

## `qa.java-conventions`

```mermaid
flowchart LR
    main["main"] --> test["test<br/>(unitário)"]
    main --> it["integrationTest"]
    main --> ft["functionalTest"]
    tf["testFixtures<br/>(factories, esperados, dependências)"] --> it
    tf --> ft
    tf --> test
    test -.->|shouldRunAfter| it
    it -.->|shouldRunAfter| ft
    check(("check")) --> test
    check --> it
    check --> ft
```

| Convenção | Como é feita |
|---|---|
| Java 21, UTF-8, `-parameters` | Toolchain e `JavaCompile` |
| `testFixtures` | Plugin `java-test-fixtures` |
| Source sets `integrationTest` e `functionalTest` | `testLayer(...)`: classpath com a saída do `main`; `implementation` e `runtimeOnly` estendem os de `test`; recebem os `testFixtures` do próprio projeto |
| Tarefa por camada | `Test` com `shouldRunAfter` da camada anterior; o `check` depende das três |
| JUnit Platform em toda tarefa de teste | `useJUnitPlatform`. O TestNG roda pela engine da plataforma, se o projeto a declarar |
| Quarentena | `-Pqa.testes.excluirTags=a,b` (padrão `quarentena`; vazio = nenhuma), aplicada a todas as tarefas de teste e à mutação |
| Extensões por autodetecção | `junit.jupiter.extensions.autodetection.enabled=true` |
| Propriedades do kit | Toda propriedade Gradle `qa.infra.*` vira propriedade de sistema na JVM de teste. É assim que `-Pqa.infra.mode` e as imagens do registry da empresa chegam ao kit |

**Por que `shouldRunAfter` e não `dependsOn`:** `./gradlew integrationTest` roda só o integrado. No `check`, as camadas mais baratas rodam primeiro e falham mais cedo.

## `qa.spring-service`

Aplica `qa.java-conventions` e o plugin do Spring Boot. Põe o BOM do Spring Boot (do catálogo `qa`) em `implementation`, `annotationProcessor`, `testImplementation`, `testFixturesImplementation`, `integrationTestImplementation` e `functionalTestImplementation`. Adiciona os *starters* comuns: `webmvc`, `actuator`, `validation`, `jackson` e, no teste, `spring-boot-starter-test` e o *launcher* da JUnit Platform.

## `mutacaoAlterada`

```mermaid
flowchart TD
    A["./gradlew :modulo:mutacaoAlterada"] --> B{"-Pqa.mutacao.classes?"}
    B -- sim --> T["alvos = lista informada"]
    B -- não --> C["base = -Pqa.mutacao.base<br/>ou CI_MERGE_REQUEST_DIFF_BASE_SHA<br/>ou origin/main"]
    C --> D["git diff --name-only --relative base -- src/main/java<br/>+ git ls-files --others (não versionados)"]
    D --> E["só .java que existem, sem package-info<br/>→ nomes de classe"]
    E --> T
    T --> F{"vazio?"}
    F -- sim --> G["'Nada a mutar' (sucesso)"]
    F -- não --> H["PIT pela linha de comando<br/>targetClasses = Classe e Classe$*<br/>targetTests = *Test,*Tests<br/>excludedGroups = tags da quarentena<br/>mutationThreshold = -Pqa.mutacao.limite"]
    H --> I["build/reports/pitest (XML e HTML)"]
```

Decisões:

| Decisão | Por quê |
|---|---|
| PIT pela **linha de comando** (`MutationCoverageReport` via `javaexec`), não o plugin Gradle | A única versão do gradle-pitest-plugin no Maven Central (1.15.0) não aplica no Gradle 9, e as versões novas estão só no Gradle Plugin Portal, fora das fontes de download permitidas |
| `Classe$*` junto de cada alvo | Inclui as classes internas e anônimas |
| Pastas de classes em `--mutableCodePaths` | O PIT só muta código em pasta; com `java-test-fixtures`, o módulo pode aparecer como jar no classpath |
| Jars do PIT também no `--classPath` | O PIT procura as próprias classes (o agente HotSwap) no classpath de análise |
| Mesmas tags excluídas do `check` | O PIT exige suíte verde; teste em quarentena pode falhar de propósito |
| Arquivos não versionados entram | O dev roda antes de commitar |

Limite padrão 0: só relatório. O job `qa:mutacao` não bloqueia até a calibração no piloto ([ci.md](../referencia/ci.md)).

## Catálogo de versões e perfis

- `qa.versions.toml` é o catálogo `qa`: o BOM do Spring Boot, as libs que o BOM não gerencia (JsonUnit, RestAssured, json-schema-validator, WireMock), o PIT e as coordenadas do kit. Versões na 1.0.0-rc.1: [perfis-e-packs.md](../referencia/perfis-e-packs.md#catálogo-de-versões).
- Perfil **`api`**: esqueleto Spring Boot com `qa.spring-service`, `kit-infra` no integrado e no funcional, PostgreSQL e Kafka comentados.
- Perfil **`projeto-de-teste`**: projeto `<componente>-api-test` em Java puro, sem build-logic; Spring só para configuração (`@SpringBootTest(webEnvironment = NONE)` numa anotação própria), RestAssured e `kit-kafka`; ambiente por `-Pambiente`.

Pelo [ADR-0021](../adr/0021-kit-de-qualidade-separado.md), o catálogo vira um **BOM publicado** e os perfis viram o **gerador de projeto** do qa-kit.

## Limitações e dívidas

| # | Limitação | Impacto | Correção prevista |
|---|---|---|---|
| B1 | Só Gradle | Projetos de uat em Maven ficam fora (os componentes são todos Gradle; fato corrigido em 09/12/2026) | Nenhuma para os plugins: o projeto de uat não tem camadas locais nem mutação. Ele recebe o BOM Maven e o suporte a TestNG (C2, C3 do ADR-0021) |
| B2 | `registerMutation` exige um catálogo chamado **`qa`** com `pitest-command-line` e `pitest-junit5-plugin` | Aplicar o plugin num projeto com outro catálogo falha na configuração | Versões do PIT como padrão do plugin, sobrescrevíveis por extensão |
| B3 | Mutação só contra os testes unitários (`*Test,*Tests`, classpath de `test`) | O que só o integrado ou o funcional verifica aparece como mutante sobrevivente | Documentado. Mutar contra o integrado é caro; avaliar no piloto |
| B4 | Sem `git` ou com clone raso, a tarefa falha | Job amarelo no CI | `GIT_DEPTH: "0"`, ou `-Pqa.mutacao.classes` |
| B5 | `qa.infra.mode` é repassado duas vezes (no `testLayer` e no `configureEach` de `qa.infra.*`) | Nenhum (mesmo valor) | Limpeza |
| B6 | O esqueleto do perfil não é atualizado depois do `init` | Melhorias chegam só a repositórios novos | Gerador de projeto com instruções de migração por versão |
| B7 | **Os plugins distribuídos não são testados.** A aplicação de referência usa uma cópia divergente em `reference-app/build-logic` (exclui `expoe-bug-plantado`, não a quarentena), e o `QaSyncTest` só confere a cópia dos arquivos | Um erro no plugin só aparece no repositório do time | Testes com o Gradle TestKit (`GradleRunner`) num projeto de exemplo; a aplicação de referência passa a aplicar o plugin publicado, com a tag do benchmark em `-Pqa.testes.excluirTags` |

## Suporte

| Sintoma | Causa | O que fazer |
|---|---|---|
| `mutacaoAlterada: git diff ... falhou` | Base fora do histórico (clone raso) ou sem `git` | `GIT_DEPTH: "0"` no job, ou `-Pqa.mutacao.base=<ref existente>`, ou `-Pqa.mutacao.classes=...` |
| `Nada a mutar` num MR que mudou código | O código mudou fora de `src/main/java` do módulo, ou a base está errada | Rode no módulo certo; confira a base |
| PIT falha com "tests did not pass without mutation" | Suíte unitária vermelha ou dependente de ordem | Corrija a suíte; a quarentena já é excluída |
| `-Pqa.infra.mode` não tem efeito | Passado como `-D` na linha do Gradle | Use `-P` |
| `Catalog named 'qa' not found` (ou `findLibrary(...).orElseThrow`) ao aplicar o plugin | B2 | Declare o catálogo `qa` (`.qa/qa.versions.toml`) |
| `integrationTest` não acha uma factory | A classe está em `src/test`, não em `src/testFixtures` | Mova para `testFixtures`: é o que as três camadas compartilham |
