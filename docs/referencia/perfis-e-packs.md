# Packs (e onde foram parar os perfis, o build-logic e o catálogo)

O que o QaSync instala além das regras e das skills são os **packs** (conhecimento por tecnologia). Até a 1.0.0-rc.1 ele também instalava o **perfil** (esqueleto de um repositório novo), o **build-logic** (convention plugins) e o **catálogo de versões**. Isso **saiu na 1.0.0-rc.2** ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md), etapa 3) e passou para o qa-kit.

## Perfis, build-logic e catálogo: agora no qa-kit

| Antes (até a 1.0.0-rc.1) | Agora |
|---|---|
| `QaSync init --perfil api\|projeto-de-teste --componente X --pacote Y` criava o esqueleto | Copie a pasta do perfil do qa-kit (`perfis/api` ou `perfis/projeto-de-teste`) e troque os marcadores `{{componente}}`, `{{pacote}}` e `__pacote__`. Passo a passo em `perfis/README.md` do qa-kit |
| `.qa/build-logic/` (plugins `qa.java-conventions` e `qa.spring-service`), gerenciado pelo sync, ligado por `includeBuild` | Plugins publicados: `id("qa.spring-service") version "<versão do qa-kit>"` (artefato `qa.kit:qa-kit-gradle-plugins`). O `pluginManagement` do projeto resolve do `mavenLocal` enquanto não há repositório corporativo |
| `.qa/qa.versions.toml`, catálogo `qa` gerenciado pelo sync | `perfis/qa.versions.toml` do qa-kit, **copiado** para `gradle/qa.versions.toml` do projeto (é do time depois de copiado, sem sincronização de volta) |
| `.qa/kit/`, ligado por `includeBuild(".qa/kit")` | Dependências `qa.kit:qa-kit-infra`, `qa-kit-postgresql`, `qa-kit-kafka` (e `qa-kit-kafka-tck`, se escrever um adaptador) |

Para a troca num repositório que já usa a rc.1: [guia 07, "Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2"](../uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2). Mais sobre o qa-kit: [kit.md](kit.md).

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
| `qa-kit` | **Opcional.** O build do projeto usa o qa-kit (infra por anotação, porta de eventos) | `java-spring` | `qa-automacao`, `qa-revisao-suite`, `qa-refatoracao-testes` | `padroes.md`, `diagnostico.md` |

Todos na `versao: 1.0.0-rc.2`. Nenhum pack traz regras próprias (`regras: []`).

**Como funciona:** o QaBuild copia cada arquivo de conhecimento para `references/pack-<pack>-<arquivo>.md` das skills listadas. Na instalação, o QaSync preenche no `SKILL.md` a lista das referências de pack que o repositório tem. A skill lê o arquivo do pack só quando a história toca a tecnologia (na `qa-planejar`, seções 3 e 4). O QaSync recusa um manifesto com pack que falta no `requer` (por exemplo, `kafka` sem `rest-api`).

**qa-kit por pack:** só `postgresql` e `kafka` têm módulo no qa-kit (`qa-kit-postgresql`, `qa-kit-kafka`). Para `mongodb`, `redis` e `oracle`, o pack traz só conhecimento: o enum `Infra` do qa-kit não tem esses valores ([kit](kit.md)). Desde a 1.0.0-rc.1, os packs de tecnologia descrevem capacidades (infra compartilhada, pulo visível sem Docker, leitor de eventos) e não citam a API do kit; a forma com o kit fica no pack `qa-kit` ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md)). O `QaBuild` falha se a API do kit aparecer fora dele.

**Riscos:**

- Pack a mais custa contexto: cada referência de pack é lida quando a história toca a tecnologia. Escolha só os que o componente usa.
- As convenções de serialização (decimais, datas, `null`) estão em `rest-api/padroes.md` e valem também para os eventos. É uma suposição a revisar (registrada em `framework/packs/README.md`).
- Pack interno (overlay) pode especializar um pack público, mas não pode alterar o núcleo ([ADR-0005](../adr/0005-complemento-interno-overlay.md)).

**Fonte:** `framework/packs/<pack>/pack.yaml` e os `.md` ao lado; formato em `framework/packs/README.md`.

## Nomes provisórios

"lastro-qa", "qa-kit" e o grupo Maven são **provisórios**: o mantenedor revisa antes da 1.0.0 oficial ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md), seção 4). Esta tabela é o lugar único que diz onde cada nome mora, para a troca ser mecânica. Desde a 1.0.0-rc.2 o qa-kit é um repositório próprio, e a coluna "Fonte única" aponta para ele.

| Nome provisório | Fonte única | Onde mais aparece (trocar junto) |
|---|---|---|
| **lastro-qa** (o framework de IA) | Nome do repositório (`github.com/ttheusp/lastro-qa`) | `README.md`, `docs/`, CHANGELOG, a `--fonte` dos exemplos de `QaSync init` e `docs/adr/`. Os identificadores internos usam `qa-framework` e não dependem deste nome |
| **qa-kit** (o projeto separado) | `qaKitArtifactPrefix` no `gradle.properties` do qa-kit | Neste repositório: o pack opcional, ou seja, a pasta `framework/packs/qa-kit/` e, no `pack.yaml`, os campos `id`, `biblioteca` e `versoes-conhecidas`; a linha em `framework/packs/README.md`; a constante `KIT_PACK` e as mensagens do `tools/qa-build/QaBuild.java` (regra D2); as coordenadas `qa.kit:qa-kit-*` e o alias `qa-kit` em `reference-app/gradle/libs.versions.toml`; o ponteiro `docs/referencia/kit.md`. Valor `qa-kit` da linha "Suporte de teste" que as skills gravam no `qa/contexto.md` dos times (`framework/skills/qa-planejar/assets/contexto-template.md`, `qa-automacao/SKILL.md`, `packs/java-spring/padroes.md`): **ao renomear, as skills precisam aceitar o valor antigo** nos repositórios que já o gravaram |
| **`qa.kit`** (grupo Maven do qa-kit) | `qaKitGroup` no `gradle.properties` do qa-kit | O prefixo de pacote `qa.kit.` na lista de símbolos da regra D2 do `QaBuild`, se o pacote mudar junto; o `includeGroup("qa.kit")` do `mavenLocal` em `reference-app/settings.gradle.kts` e nos exemplos do pack `qa-kit` e dos guias; o `includeGroupByRegex("qa\\..*")` do `pluginManagement` nos guias 02, 07 e 08; as coordenadas no catálogo. Os pacotes Java (`qa.framework.kit.*`) e os IDs de plugin (`qa.java-conventions`, `qa.spring-service`) **não** mudaram na extração (quebra de API: etapa 5 do ADR-0021) |
| **`qa`** (nome do catálogo de versões) | `perfis/qa.versions.toml` do qa-kit | Os acessores `qa.kit.*` e `qa.spring.*` nos builds dos perfis e nos guias |

**Como trocar:** `git grep -n -i -E "lastro-qa|qa-kit|qa\.kit|qa\.framework\.kit"` nos dois repositórios, excluindo `docs/adr/` e `docs/pesquisa/` (registro histórico) e `dist/` (gerado). Depois, `java tools/qa-build/QaBuild.java` e o `QaSync update` da reference-app.
