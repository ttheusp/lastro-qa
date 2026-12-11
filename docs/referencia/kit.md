# Kit de teste (agora o qa-kit)

> **Esta página é só um ponteiro desde a 1.0.0-rc.2.** O código de suporte a testes (infra de teste, porta de eventos, plugins de Gradle, lint, contratos, perfis de projeto) **saiu do lastro-qa** e mora no **qa-kit**, um projeto separado ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md), etapa 3). A referência da API, o "como usar" e a documentação de quem mantém o código estão no repositório do qa-kit.

## Onde está cada coisa

| Quero... | Vá para (no repositório do qa-kit) |
|---|---|
| Saber o que o qa-kit é, os módulos e como consumi-lo | `README.md` |
| A API da infra (`@IntegrationTest`, `@UsesInfra`, `@RequiresDocker`, `InfraMode`, `FalhaDeRede`) e dos providers de PostgreSQL e Kafka | `docs/01-infra.md` |
| A porta de eventos (`EventStreamTestSupport`) e o TCK que um adaptador precisa passar | `docs/02-eventos.md` |
| Plugins de Gradle (`qa.java-conventions`, `qa.spring-service`) e a mutação no que mudou | `docs/04-build-e-mutacao.md` |
| O lint de testes (QL-01 a QL-08) e a verificação de contratos | `docs/05-lint-contratos-e-padroes.md` |
| Criar um projeto novo com as convenções (perfis `api` e `projeto-de-teste`, catálogo de versões) | `perfis/README.md` |
| Os jobs de CI de qualidade (lint, contratos, testes, mutação) | `ci/qualidade.gitlab-ci.yml` |
| Evoluir o qa-kit, publicar e dar suporte | `docs/06-evoluir-e-dar-suporte.md` |

Até haver um repositório corporativo do qa-kit, ele vive numa pasta git local e publica **só no `mavenLocal`** ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

## Como o lastro-qa se relaciona com ele

- **O lastro-qa não depende do qa-kit** e não o instala: o `QaSync` não distribui mais `.qa/kit`, `.qa/build-logic` nem o catálogo (regra D1 do ADR-0021). Um time que não quer o qa-kit tem o framework completo.
- **O lastro-qa o conhece, em um lugar só:** o pack opcional `qa-kit` (`framework/packs/qa-kit/`) ensina o agente a escrever com a API dele quando o **build do projeto** declara `qa.kit:qa-kit-*`. Fora desse pack, nenhuma regra, skill ou exemplo cita a API (regra D2, verificada pelo `QaBuild --verificar`).
- **Compatibilidade:** o `pack.yaml` do pack declara as versões do qa-kit que as instruções conhecem (`versoes-conhecidas`, hoje `qa-kit 1.0.0-rc.1`). Entre RCs pode haver quebra, então cada RC do qa-kit é listada.
- **Consumir no build** (Gradle, enquanto só há `mavenLocal`):

  ```kotlin
  // settings.gradle.kts
  dependencyResolutionManagement {
      repositories {
          mavenLocal { content { includeGroup("qa.kit") } }
          mavenCentral()
      }
  }
  // build.gradle.kts
  dependencies {
      integrationTestImplementation("qa.kit:qa-kit-infra:1.0.0-rc.1")
      integrationTestImplementation("qa.kit:qa-kit-postgresql:1.0.0-rc.1")
      integrationTestImplementation("qa.kit:qa-kit-kafka:1.0.0-rc.1")
  }
  ```

- **Quem vinha da 1.0.0-rc.1** e ligava `.qa/kit` por `includeBuild` precisa migrar: [guia 07, "Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2"](../uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).
- **A aplicação de referência** é o exemplo vivo: `reference-app/settings.gradle.kts` e `reference-app/gradle/libs.versions.toml`.

## Nomes

"qa-kit" e o grupo Maven `qa.kit` são provisórios (tabela em [perfis-e-packs](perfis-e-packs.md#nomes-provisórios)).
