# 0014 – Baseline de stack (build, Spring Boot e bibliotecas de teste)

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 7.1 ("Kotlin DSL a confirmar", "verifique a versão do Spring Boot")

## Contexto

Estado de 30/11/2026 ([pesquisa](../pesquisa/2026-11-30-mcp-e-stack.md)):

- **Spring Boot 4.2.0:** é a versão atual. Exige Java 17+ (compatível até a 27) e Gradle 8.14+ ou 9.x. **Jackson 3 é o padrão** (`tools.jackson.*`), e o Jackson 2 está deprecated.
- **Gradle 9.9.3:** é a versão atual. O Kotlin DSL é o padrão do `gradle init` desde a 8.2.
- **Testcontainers 2.0.5:** os artefatos passaram a ter o prefixo `testcontainers-`, e o JUnit 4 foi removido.
- **JsonUnit 6.4.0** (`json-unit-assertj`). **networknt json-schema-validator 3.x** (Jackson 3).
- **gradle-pitest-plugin 1.19.0:** a compatibilidade com o Gradle 9 **não está documentada**.
- **A análise incremental do PIT** só reaproveita resultados. Ela não restringe a mutação ao código alterado.

## Opções

**Para o DSL do Gradle:**

1. **Groovy DSL:** é o mais comum em projetos antigos.
2. **Kotlin DSL:** é tipado, tem autocompletar no IntelliJ (a maioria da empresa) e é o padrão do Gradle para builds novos.

**Para o Spring Boot:**

1. **3.5.x:** familiar, com Jackson 2.
2. **4.2.x:** a estável mais recente, que o briefing pede.

## Decisão

| Item | Decisão |
|---|---|
| Java | 21 (toolchain do Gradle) |
| Build | **Gradle 9.x com Kotlin DSL** (`*.gradle.kts`) e **version catalog** (`gradle/libs.versions.toml`), mais *convention plugins* em `build-logic/` (included build) para o que é comum aos módulos |
| Spring Boot | **4.2.x**. Os testes de serialização e de contrato usam o `JsonMapper` (Jackson 3) da própria aplicação |
| Testes | JUnit Jupiter, AssertJ, Mockito, Awaitility, RestAssured e WireMock, nas versões gerenciadas pelo BOM do Boot sempre que possível |
| JSON | JsonUnit (`json-unit-assertj`) para comparar o documento inteiro. AssertJ `usingRecursiveComparison()` para objetos |
| Schema | networknt json-schema-validator 3.x, com `formatAssertionsEnabled` |
| Infra | Testcontainers 2.x + embedded ([ADR-0010](0010-testcontainers-e-embedded.md)) |
| Mutação | PIT (`info.solidsoft.pitest`) com o plugin JUnit 5. **Incremental no MR:** uma tarefa do kit calcula os `targetClasses` a partir do `git diff` com o branch de destino e reaproveita o histórico do PIT em cache do CI |

As versões exatas são fixadas no `libs.versions.toml` da Fase 3 e atualizadas por PATCH ou MINOR do framework.

## Consequências

- A aplicação de referência nasce na stack que os projetos novos devem usar.
- O Jackson 3 muda os pacotes e alguns padrões de serialização. Os exemplos de contrato (ADR-0008) ficam alinhados ao que os projetos novos vão ter. Projetos ainda no Boot 3.x vão precisar de notas de adaptação no pack `java-spring`.
- A mutação "só no código alterado" depende de uma tarefa própria, porque o PIT não oferece isso de graça.

> **Nota de 11/12/2026 (etapa 3 do [ADR-0021](0021-kit-de-qualidade-separado.md), lastro-qa 1.0.0-rc.2):** o build-logic (incluída a task `mutacaoAlterada`) e o catálogo de versões **moram no qa-kit** (plugins `qa.java-conventions` e `qa.spring-service`, `perfis/qa.versions.toml`). O baseline de versões segue valendo; a fonte dele passou a ser o catálogo do qa-kit ([ADR-0021](0021-kit-de-qualidade-separado.md)).

## Suposições e pendências (Fase 3)

- [x] Confirmar o gradle-pitest-plugin no Gradle 9.x. **Resolvido em 01/12/2026 (Fase 4), com mudança de decisão: ver a atualização abaixo.**
- [x] Confirmar a compatibilidade de RestAssured e WireMock com o Spring Boot 4.2 e o Jackson 3. RestAssured 7.0.0 já roda nos funcionais. WireMock: ver a atualização abaixo.
- [ ] Projetos antigos em Maven ou Boot 3 estão fora da aplicação de referência. O suporte a eles nos packs será avaliado no piloto.

## Atualização de 01/12/2026 (Fase 4)

**Mutação: PIT pela linha de comando, não pelo plugin.**

- A única versão do `gradle-pitest-plugin` no **Maven Central** é a 1.15.0 (set/2023), e ela **não aplica no Gradle 9**: `Could not get unknown property 'baseDir' for extension 'reporting'`. Isso foi testado num projeto isolado com o Gradle 9.9.3.
- As versões novas (1.19.x) só estão no Gradle Plugin Portal, que fica fora das fontes de download combinadas (Maven Central, distribuição do Gradle e imagens Docker).
- **Decisão (a revisar):** o build-logic do pack java-spring ganhou a task `mutacaoAlterada`. Ela roda o PIT 1.30.2 pela linha de comando (`pitest-command-line` + `pitest-junit5-plugin` 1.2.3, do Maven Central) **só nas classes de `src/main` alteradas** em relação à base do MR. Isso resolve também a "mutação só no código alterado", que o plugin não fazia.
- Detalhe técnico: com o `java-test-fixtures`, o classpath de teste traz o módulo como jar, e o PIT só muta código em pastas. A task passa as pastas de classes de `main` em `--mutableCodePaths`.
- **Se a empresa liberar o Plugin Portal**, vale reavaliar o plugin 1.19.x. A task continuaria sendo necessária para restringir às classes alteradas.

**WireMock 3.13.2 (`wiremock-standalone`).** É a última versão estável. A 4.0.0 está em beta (beta.44, 17/11/2026). O artefato standalone sombreia o Jetty e o Jackson 2, então não conflita com o Jackson 3 do Boot 4.2. Um smoke test com o `WireMockExtension` e o `RestClient` do Boot 4.2 rodou no source set `functionalTest`, com a JUnit 6 do BOM.
