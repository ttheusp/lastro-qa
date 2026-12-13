# 0021 – Kit de qualidade num projeto separado, e o lastro-qa independente dele

- **Status:** Aceito em 10/12/2026
- **Data:** 2026-12-09
- **Origem:** briefing 6.9, 7.1, 7.2, 8.1 (agnóstico), D3, D4, D7; pedido do mantenedor em 09/12/2026. Revê, quando aceito, partes dos ADRs [0004](0004-distribuicao-e-sincronizacao-gitlab.md) (o QaSync distribui o kit), [0009](0009-kafka-em-testes.md) e [0010](0010-testcontainers-e-embedded.md) (onde o kit mora) e [0014](0014-baseline-de-stack.md) (mutação "do kit").
- **Revisto em 10/12/2026 pelo [ADR-0024](0024-versionamento-antes-da-1-0.md):** as versões deste ADR passam a ser RCs (`1.0.0-rc.N`) nos dois projetos até a 1.0.0 oficial; as pendências 2 a 4 foram respondidas pelo mantenedor (ver o fim deste ADR).
- **Documentação técnica do que muda de lugar:** [docs/qa-kit/](../qa-kit/README.md)

## Contexto

### O pedido

O lastro-qa nasceu como um framework de IA: regras, skills e conhecimento para os agentes planejarem, escreverem e revisarem testes. No caminho, ganhou **código que não depende de IA nenhuma**: anotações Java, providers de infra, uma porta de eventos com TCK, plugins de Gradle, um lint de testes e um verificador de contratos. O mantenedor quer:

| # | Requisito (09/12/2026) |
|---|---|
| R1 | Levar esse código para um **projeto corporativo separado e modular**, que abstraia e encapsule ferramentas de qualidade **sem prender os times a um fornecedor** |
| R2 | O lastro-qa **funciona sem esse projeto**. Um time que não quer `@UsesInfra` continua tendo o framework completo |
| R3 | O lastro-qa **conhece** o projeto novo: quando o time o usa, o agente escreve com ele. Mas **não depende** dele |
| R4 | Documentação que explique o que cada peça resolve e abstrai e como funciona por dentro, para evoluir e dar suporte |

Neste ADR, o projeto novo se chama **qa-kit**, nome provisório (pendência 1).

### O que existe hoje e não depende de IA

| Peça | Linhas (main) | Onde está | Quem consome hoje |
|---|---|---|---|
| `kit-infra` (`@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`, `@RequiresDocker`, `InfraMode`, `FalhaDeRede`, SPI `InfraProvider`) | ~350 | `framework/kit/kit-infra` | Testes dos times, aplicação de referência |
| `kit-postgresql` | ~150 | `framework/kit/kit-postgresql` | idem |
| `kit-kafka` (`EventStreamTestSupport` e implementação pública) | ~260 | `framework/kit/kit-kafka` | idem |
| `kit-kafka-tck` | ~120 | `framework/kit/kit-kafka-tck` | Adaptador da `<lib-kafka-interna>` (ADR-0005) |
| `kit-evidence` e TCK (em espera) | ~1.200 | `framework/em-espera/kit` | Ninguém ([ADR-0017](0017-evidencia-em-espera.md)) |
| Convention plugins e `mutacaoAlterada` | ~330 | `framework/build-logic` | Perfil `api`, job `qa:mutacao` |
| Catálogo `qa.versions.toml` e perfis `api` / `projeto-de-teste` | — | `framework/perfis` | `QaSync --perfil` |
| `test-lint` (QL-01 a QL-08) | ~340 | `tools/test-lint` | Job `qa:lint-testes` |
| `contracts` (`examples`, `payloads`, `compat`) | ~640 | `tools/contracts` | Jobs `qa:contratos` e `qa:compat-contratos` |
| `@DependenciasHttpSimuladas` + `ServicosSimulados` (WireMock por anotação) | ~100 | `reference-app/.../testsupport/dependencias` | Só a aplicação de referência |
| `ContratoOpenApi` (asserção de payload contra OpenAPI por JSON Pointer) | ~80 | `reference-app/.../testsupport/contratos` | idem |

### Onde o lastro-qa depende do kit hoje

O framework de IA **manda** usar o kit em vários pontos. Sem o kit, o agente escreve código que não compila ou que contraria o pack:

| Arquivo | Dependência |
|---|---|
| `framework/nucleo/nucleo.md:38` | Camada integrada definida como "`@IntegrationTest` + `@UsesInfra`" |
| `framework/nucleo/regras/codigo-de-teste-java.md` (T-16) | "use `EventStreamTestSupport.assertNone(...)`" |
| `framework/skills/qa-automacao/SKILL.md` (seções 2, 3.7, 4 e a descrição) | Tabela de camadas com as anotações do kit; "sem Docker, o kit usa embedded"; `kit/README.md` como referência |
| `framework/skills/qa-refatoracao-testes/SKILL.md:34` | Mudança de camada com a infra do kit |
| `framework/conhecimento/exemplos/02, 04, 06, 07` | Exemplos escritos com `@IntegrationTest`, `@UsesInfra`, `events.awaitOne/assertNone` |
| `framework/packs/java-spring/padroes.md:51` | "`@IntegrationTest` + `@UsesInfra(...)`. **Não use `@SpringBootTest` direto**" |
| `framework/packs/postgresql`, `kafka`, `mongodb`, `redis` | `@UsesInfra(...)`, `@RequiresDocker`, "toda interação com Kafka passa pela porta". O pack `mongodb` cita `@UsesInfra(MONGODB)`, que não existe |
| `tools/qa-sync/QaSync.java` | Instala `.qa/kit`, `.qa/build-logic` e o catálogo; `--perfil` exige o kit |
| `framework/ci/qa-framework.gitlab-ci.yml` | Os jobs chamam as ferramentas de `tools/` do framework, e `qa:mutacao` chama a `mutacaoAlterada` |
| ADR-0004 | O semver do lastro-qa inclui "quebra a API do kit" |

### O caminho contrário: o kit conhece o lastro-qa

O código do kit também aponta para o framework de IA. Uma biblioteca independente não pode carregar isso:

- mensagens de erro e Javadoc citam regras e ADRs do lastro-qa ("CI=true exige Testcontainers (ADR-0010)", T-22, RS-09);
- o `test-lint` lê as exceções de `.qa/local/excecoes.md` (formato do ADR-0002) e reconhece `awaitOne`/`assertNone` como asserção;
- o `JavaConventionsPlugin` exige um catálogo chamado `qa` com as libs do PIT;
- o kit é distribuído como **código-fonte** em `.qa/kit` (ADR-0004), sem artefato publicado.

### Fatos da empresa que pesam

- Componentes **todos Gradle**; projetos de uat **Maven ou Gradle, majoritariamente Maven + TestNG** ([ADR-0020](0020-redistribuicao-de-testes-entre-camadas.md), fatos corrigidos pelo mantenedor em 09/12/2026). Hoje o kit e os plugins atendem só **Gradle + JUnit 5 + Spring TestContext**.
- Existem bibliotecas internas (`<lib-kafka-interna>`, a lib de evidência que o mantenedor está desenvolvendo).

## Opções

### A. Onde passa a fronteira

1. **Tudo fica no lastro-qa; o kit só vira opcional.**
   - Prós: nenhuma migração.
   - Contras: não atende R1. O projeto de IA continua versionando código de runtime, e a cadência dos dois fica presa uma à outra.
2. **Sai só o kit de runtime** (`kit-*`).
   - Prós: corte pequeno.
   - Contras: os plugins de build, o lint e o verificador de contratos continuam no projeto de IA, embora não usem IA.
3. **Sai tudo o que não depende de IA, exceto o que consome artefatos das skills** (recomendada). Saem o kit, a evidência, o build, o lint, os contratos e os dois padrões da aplicação de referência. Ficam as peças que leem o que as skills produzem ou que falam com os agentes: `system-map`, `gate-plano`, `QaGuard`, `QaSync`, `QaBuild` e `qa-bench`.
   - Prós: cada peça mora com quem a entende. O qa-kit vira uma caixa de ferramentas de qualidade completa, e o lastro-qa fica só com o que é de IA.
   - Contras: dois repositórios, duas cadências e uma matriz de compatibilidade.
4. **Sai tudo, inclusive o `system-map`.**
   - Prós: o validador do mapa é estático.
   - Contras: o schema do mapa evolui junto com a `qa-planejar` e a `qa-mapa-sistema`, e os campos semânticos só são preenchidos pela skill. Separar agora cria acoplamento entre os dois projetos.

### B. Como o lastro-qa conhece o qa-kit sem depender dele

1. **Condicional espalhado:** cada regra, skill e exemplo traz "com o kit, faça X; sem ele, faça Y".
   - Contras: o núcleo, sempre carregado, cresce. O ADR-0018 já mostrou que texto longo faz o modelo pular etapas.
2. **Núcleo neutro + pack opcional `qa-kit`** (recomendada). O núcleo, as skills e os exemplos falam em **capacidades** ("infra real compartilhada por JVM", "provar ausência com janela"). Um pack opcional traduz cada capacidade para a API do qa-kit. É a camada N2 do [ADR-0002](0002-camadas-e-precedencia.md), carregada sob demanda.
   - Prós: sem o pack, nenhum token fala do kit. Com o pack, o agente escreve no padrão do kit. Segue o mesmo mecanismo que os packs de tecnologia já usam.
   - Contras: os exemplos precisam ser reescritos em forma neutra, e é preciso um verificador que impeça a API do kit de voltar ao núcleo.
3. **Exemplos em dobro** (com e sem kit, lado a lado).
   - Contras: dobra o contexto lido e a manutenção.

## Decisão

**A3 + B2.**

### 1. O que vai para o qa-kit

| Módulo do qa-kit (proposto) | Vem de | Observação |
|---|---|---|
| `qa-kit-infra-core` | `kit-infra` (sem Spring) | `InfraMode`, SPI `InfraProvider`, identificador de infra **aberto**, registro de `FalhaDeRede` |
| `qa-kit-infra-spring` | `kit-infra` (parte Spring) | `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`, `InfraContextCustomizerFactory` |
| `qa-kit-infra-junit` / `qa-kit-infra-testng` | `@RequiresDocker` | Hoje só JUnit 5. TestNG é novo (projetos de uat) |
| `qa-kit-postgresql`, `qa-kit-kafka` | `kit-postgresql`, `kit-kafka` (providers) | Mesmo comportamento da 2.0.0 |
| `qa-kit-events` + `qa-kit-events-kafka` + `qa-kit-events-tck` | `kit-kafka` (porta) e `kit-kafka-tck` | A porta separada da implementação Kafka: o adaptador da lib interna depende só da porta e do TCK |
| `qa-kit-http-stubs` | `@DependenciasHttpSimuladas` + `ServicosSimulados` | Generalizado: servidores nomeados e propriedades declaradas na anotação |
| `qa-kit-contracts` | `ContratoOpenApi` + `tools/contracts` | Asserção em tempo de teste e CLI `examples`/`payloads`/`compat` |
| `qa-kit-evidence` + TCK | `framework/em-espera/kit` | Atende o ADR-0017: a evidência sai do lastro-qa. Volta só quando a biblioteca de evidência for desenhada |
| `qa-kit-lint` | `tools/test-lint` | CLI (atende Gradle e Maven) agora; plugin Gradle depois. Arquivo de exceções configurável |
| `qa-kit-gradle-plugins` | `framework/build-logic` | Convenções e `mutacaoAlterada`, sem exigir um catálogo chamado `qa` |
| `qa-kit-bom` | `framework/perfis/qa.versions.toml` | BOM Maven (importável por projeto de uat Maven) e catálogo Gradle publicados |
| Perfis `api` e `projeto-de-teste` | `framework/perfis` | Viram o gerador de projeto do qa-kit |
| Templates de CI de qualidade | `framework/ci` (jobs `qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes`, `qa:mutacao`) | Cada job é opcional e não depende do lastro-qa |

**Ficam no lastro-qa:** núcleo, regras, skills, conhecimento, packs, adaptadores, `QaSync`, `QaBuild`, `QaGuard`, `qa-bench`, `benchmark/`, `system-map`, `gate-plano` e os jobs `qa-framework:check`, `qa:plano-aprovado` e `qa:mapa-sistema`. A aplicação de referência também fica: ela é o ambiente de validação das skills e passa a **consumir** o qa-kit como qualquer time.

### 2. A regra de dependência

```mermaid
flowchart LR
    subgraph lastro["lastro-qa (IA)"]
        N["Núcleo, regras, skills, exemplos<br/>(neutros)"]
        P["Pack opcional qa-kit<br/>(tradução para a API)"]
        T["Packs de tecnologia<br/>(neutros)"]
    end
    subgraph kit["qa-kit (código)"]
        K["Bibliotecas, plugins, CLIs"]
    end
    Time["Repositório do time"]
    N -.->|nunca cita| K
    P -- "conhece uma faixa de versões" --> K
    Time -- "depende, se quiser" --> K
    Time -- "instala" --> N
    Time -- "instala, se usa o kit" --> P
```

| Regra | Como é garantida |
|---|---|
| **D1.** Nada no lastro-qa depende do qa-kit em tempo de build ou de execução | O lastro-qa não publica nem baixa artefato do qa-kit; o `QaSync` deixa de instalar `.qa/kit` e `.qa/build-logic` |
| **D2.** Fora do pack `qa-kit`, o lastro-qa não cita a API do qa-kit | Verificação nova no `QaBuild --verificar`: uma lista de símbolos proibidos (`@UsesInfra`, `@IntegrationTest`, `@FunctionalTest`, `@RequiresDocker`, `FalhaDeRede`, `EventStreamTestSupport` e o adaptador Kafka, `awaitOne`, `awaitAll`, `assertNone`, `InfraMode`, `qa.kit.`, `qa.framework.kit`, `mutacaoAlterada`, `qa.infra.mode`, `@QaEvidence`, `EvidenceRecorder`) em `framework/nucleo`, `skills`, `conhecimento` e nos outros packs. Achado é erro de build |
| **D3.** O qa-kit não cita o lastro-qa | Revisão do código na extração: mensagens e Javadoc sem IDs de regra (T-nn, RS-nn) nem de ADR do lastro-qa; caminho de exceções do lint configurável; nenhum caminho `.qa/` fixo |
| **D4.** As regras do lastro-qa não mudam de força | O que era obrigatório continua obrigatório, descrito como capacidade: infra real, nunca H2 (pack de banco); infra reutilizada por JVM (T-22); sem espera fixa (T-14); ausência provada com janela (T-16) |

### 3. Como o lastro-qa trabalha sem o qa-kit

O agente descobre o **suporte de teste** do projeto e escreve no padrão dele. A ordem de preferência segue a T-23: o que o projeto já usa, depois o qa-kit (se o pack estiver instalado), depois o padrão público.

| Capacidade (requisito neutro) | Com o qa-kit (pack `qa-kit`) | Sem o qa-kit (padrão público) |
|---|---|---|
| Teste integrado com infra real, reutilizada entre classes (T-22) | `@IntegrationTest` + `@UsesInfra(...)` | Uma classe de configuração de teste compartilhada com os containers como beans e `@ServiceConnection` (Spring Boot), herdada ou importada por todos os testes integrados. Nunca um container declarado por classe |
| Mesmo teste com Testcontainers **ou** embedded, sem duplicar | `qa.infra.mode` | **Não há troca automática.** O agente usa o que o projeto tem e registra a lacuna em `qa/contexto.md` (sem Docker local, o integrado só roda no CI). Ele **não** cria um mecanismo de troca dentro do código de teste do time (T-23) |
| Pular o teste que só faz sentido com Docker, com motivo visível | `@RequiresDocker("motivo")` | `@Testcontainers(disabledWithoutDocker = true)` do Testcontainers (JUnit 5), ou o mecanismo do projeto |
| Falha de rede entre o componente e a infra | `@UsesInfra(falhaDeRede = ...)` + `FalhaDeRede` | Módulo Toxiproxy do Testcontainers numa classe de suporte do projeto |
| Publicar e esperar eventos; provar ausência com janela (T-14, T-16) | `EventStreamTestSupport` (`awaitOne`, `assertNone`) | Uma classe de suporte **do projeto** (uma vez, em `testFixtures`), com consumidor de *group* único, leitura desde o início e Awaitility (`during(janela)` para ausência). Se o projeto usa a `<lib-kafka-interna>`, ela |
| Dependências HTTP simuladas com contexto reaproveitado | `qa-kit-http-stubs` | WireMock numa classe de dependências (T-10), servidores únicos por JVM e propriedades no `@DynamicPropertySource` de uma base comum |
| Payload real validado contra o contrato (ADR-0008) | `qa-kit-contracts` | `json-schema-validator` direto, numa classe de suporte |
| Camadas com tarefas próprias | Plugins do qa-kit | A organização que o projeto já tem (`packs/java-spring` já aceita isso) |
| Mutação no código alterado | `mutacaoAlterada` | PIT (plugin do projeto) no pacote alterado. Sem PIT, o agente sinaliza a lacuna na revisão |

**Detecção.** O passo "Conhecer o projeto" da `qa-automacao` (e o equivalente na `qa-refatoracao-testes` e na `qa-revisao-suite`) lê o build (`build.gradle(.kts)`, `pom.xml`) e registra em `qa/contexto.md`, seção "Convenções de teste do projeto", uma linha nova:

```text
Suporte de teste: qa-kit 1.2.0 (infra, events) | Testcontainers direto | <lib-interna> | nenhum
```

A fonte da verdade é a dependência no build, não o pack instalado. Com o pack instalado e o build sem o qa-kit, o agente pergunta antes de adicionar a dependência (T-23: biblioteca nova é decisão do MR).

### 4. O pack `qa-kit` no lastro-qa

- `framework/packs/qa-kit/pack.yaml` declara a faixa conhecida (`biblioteca: qa-kit`, `versoes-conhecidas`) e as skills que o recebem (`qa-automacao`, `qa-refatoracao-testes`, `qa-revisao-suite`). A `qa-planejar` não o recebe: o plano escolhe a camada e a capacidade, não a anotação. O pack `requer` o `java-spring`, e nenhum outro pack o `requer`.
- Conteúdo:
  - `padroes.md`: a tabela da seção 3, só a coluna "com o qa-kit", com exemplos curtos;
  - as divergências do modo embedded continuam nos `divergencias-embedded.md` de cada tecnologia, porque valem para qualquer embedded (com ou sem kit); o que é só do kit (modo `auto`, `CI=true`) está no `padroes.md` e no `diagnostico.md`;
  - `diagnostico.md`: as falhas típicas do kit que o agente deve reconhecer (resumo de [docs/qa-kit/](../qa-kit/README.md)).
- Os packs de tecnologia (`postgresql`, `kafka`, `mongodb`, `redis`, `oracle`) ficam neutros: dizem **o que** o teste precisa (banco real, nunca H2; broker real; replica set para transação), não **com que anotação**.
- O `kit/README.md` sai da lista de referências da `qa-automacao`.

### 5. Distribuição e versões

- O qa-kit é publicado como **artefatos Maven** no repositório corporativo (pendência 2; até ele existir, só `mavenLocal`, ADR-0024), com semver próprio e um BOM. Acaba a distribuição como fonte (`.qa/kit`, *included build*).
- A RC seguinte do lastro-qa (1.0.0-rc.2 ou posterior; [ADR-0024](0024-versionamento-antes-da-1-0.md); antes era "3.0.0") tira do `QaSync` a instalação do kit, do build-logic e do catálogo, além das opções `--sem-kit` e `--perfil`. O gerador de projeto passa a ser do qa-kit.
- A compatibilidade fica num lugar só: o `pack.yaml` do pack `qa-kit` declara as versões do qa-kit que as instruções conhecem. Versão do qa-kit fora da faixa gera aviso no `QaSync check`, não erro.
- A linha "quebra a API do kit = MAJOR" sai do semver do lastro-qa e vai para o do qa-kit, valendo a partir da 1.0.0 oficial dos dois projetos.

### 6. Correções feitas na extração

Estas correções vêm da análise do código. As que mudam a API entram nas RCs do qa-kit; a forma antiga convive ou sai conforme a lista de quebras aprovada, e a remoção entra numa RC do qa-kit, com a lista de quebras aprovada pelo mantenedor ([ADR-0024](0024-versionamento-antes-da-1-0.md); antes era "a 2.0 do qa-kit") (`docs/06-evoluir-e-dar-suporte.md` do qa-kit):

| # | Correção | Por quê |
|---|---|---|
| C1 | Separar o núcleo de infra do Spring TestContext | Usar a infra fora do Spring (projetos de teste sem contexto, TestNG puro) |
| C2 | Suporte a TestNG (`@RequiresDocker`, infra, evidência) | Projetos de uat majoritariamente TestNG |
| C3 | Consumo por projeto de uat Maven: BOM Maven publicado e um `pom.xml` de exemplo no gerador de projeto. **Sem** convenções de camada nem mutação incremental em Maven | Os componentes são todos Gradle; só os projetos de uat variam, majoritariamente Maven + TestNG. Num projeto de uat não há camadas locais nem mutação a configurar: o que ele precisa é o BOM, a porta de eventos e o TestNG (C2) |
| C4 | Identificador de infra aberto no lugar do `enum Infra` | Hoje uma infra nova (MongoDB, Redis, Oracle, provider interno) exige mudar o `kit-infra` |
| C5 | Trava de inicialização correta nos providers | Hoje o `synchronized` é de instância, mas protege campo `static`, e o `ServiceLoader` cria uma instância nova a cada busca. Com classes de teste em paralelo, dois contextos podem subir duas infras |
| C6 | Remover as referências ao lastro-qa (regra D3) | Independência nos dois sentidos |
| C7 | Nome e idioma da API pública | Hoje a API mistura português e inglês (`FalhaDeRede`, `UsesInfra`) (pendência 3) |
| C8 | Testar os convention plugins com o Gradle TestKit | Hoje nenhum job compila nem executa o `framework/build-logic`: a aplicação de referência usa uma cópia divergente (`reference-app/build-logic`) |

### 7. Ordem de execução

| Etapa | O quê | Pronto quando |
|---|---|---|
| 0 | Aprovar este ADR e as pendências 1 a 3 | Mantenedor |
| 1 | **Neutralizar o lastro-qa** com o kit ainda no repositório: pack `qa-kit`, núcleo, skills, exemplos e packs de tecnologia neutros, verificação D2 no `QaBuild` | `QaBuild --verificar` passa; bateria A/B (item 8) sem regressão |
| 2 | **Criar o repositório do qa-kit** com o código atual e o histórico (`git filter-repo` dos caminhos), publicar a **1.0.0-rc.1** (no `mavenLocal`, ADR-0024) com **a mesma API** do kit atual | A aplicação de referência roda contra o artefato publicado |
| 3 | lastro-qa, RC seguinte (ADR-0024): remover `framework/kit`, `framework/build-logic`, `framework/perfis`, `tools/test-lint`, `tools/contracts` e os jobs que mudaram de projeto | Tudo verde; `docs/qa-kit/` movido para o repositório novo |
| 4 | qa-kit, RCs seguintes (ADR-0024): C1 a C6 e C8, módulos novos (`http-stubs`, `contracts`, BOM Maven, TestNG) | TCKs nos dois modos e nas duas engines de teste |
| 5 | qa-kit, RC com a lista de quebras aprovada (ADR-0024): remover o que foi substituído (C4, C7) | Matriz de compatibilidade atualizada no pack |

A etapa 1 já entrega R2 e R3 e não depende da 2: dá para fazê-la antes de existir o repositório novo.

**Etapa 3 feita em 11/12/2026 (lastro-qa 1.0.0-rc.2).** Saíram `framework/kit`, `framework/build-logic`, `framework/perfis`, `tools/test-lint` e `tools/contracts`; o `dist/` não gera mais `comum/kit`, `comum/build-logic`, `comum/perfis` nem o catálogo; o `QaSync` perdeu `--sem-kit`, `--perfil`, `--componente` e `--pacote`; os jobs `qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes` e `qa:mutacao` saíram dos templates (estão no `ci/qualidade.gitlab-ci.yml` do qa-kit); a reference-app consome `qa.kit:qa-kit-*:1.0.0-rc.1` do `mavenLocal`. Decisões da etapa:

- **Migração segura:** num repositório da rc.1, o `update` **não apaga** `.qa/kit`, `.qa/build-logic` nem `.qa/qa.versions.toml`: tira-os do lock e avisa (guia no [docs/uso/07](../uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2)). As chaves `kit=` e `perfil=` do manifesto viram aviso.
- **`qa-api-test.gitlab-ci.yml`:** o lint vem do template de CI do qa-kit, incluído ao lado, com os outros jobs desligados por `QA_*`. Escolhido em vez de duplicar o job: o qa-kit já traz os desligadores, e o lastro-qa só documenta o `include` (D1).
- **`docs/qa-kit/`** virou um ponteiro; a documentação técnica está no repositório do qa-kit.
- **D4:** a regra não muda; o gate dela vira opcional. A verificação automática da N-05 (lint QL) só existe para quem inclui o template de CI do qa-kit; sem ele sobra o hook de espera fixa (extra `hooks`).
- **`framework/em-espera/kit`** (`kit-evidence`) **fica** no lastro-qa: o qa-kit rc.1 não o recebeu.
- A validação da etapa está em [docs/pesquisa/2026-12-11-validacao-adr-0021-etapa-3.md](../pesquisa/2026-12-11-validacao-adr-0021-etapa-3.md).

**Nota de 12/12/2026 (decisão do mantenedor).** Nenhum time usa o lastro-qa ainda, e o mantenedor vai começar a usá-lo **sem** o qa-kit. Com isso:

- **O lado do lastro-qa está concluído na 1.0.0-rc.2.**
- **A aplicação de referência não depende do qa-kit:** a D1 vale também para ela. Os testes usam Testcontainers e Spring Boot direto, com o suporte dela (`reference-app/apoio-de-teste`). Isso substitui, nas seções 1 e 7, "a aplicação de referência passa a consumir o qa-kit".
- **As etapas 4 e 5 passam para o projeto qa-kit**, numa sessão própria: [próximos passos](../propostas/qa-kit-proximos-passos.md).
- **O lastro-qa continua conhecendo o qa-kit** só pelo pack opcional. A validação com o qa-kit (braço Y do item 8) deixa de rodar aqui.

**Nota de 13/12/2026.** Sem o qa-kit, o requisito 7.2 do briefing (os mesmos testes com Testcontainers ou embedded) tinha ficado só no kit. Ele volta para o lastro-qa como capacidade, coerente com a D4: o pack `java-spring` ensina o suporte com os dois modos e a aplicação de referência o implementa ([ADR-0010](0010-testcontainers-e-embedded.md)). Substitui, na tabela da seção 3, as linhas "Mesmo teste com Testcontainers **ou** embedded" e "Pular o teste que só faz sentido com Docker"; na linha da infra reutilizada (T-22), no lugar de containers como beans vale uma infra única por JVM, como no pack.

### 8. Validação (ADR-0016)

- **Independência:** cada cenário do `benchmark/` roda em dois braços: (X) repositório **sem** o pack `qa-kit` e sem o kit no build, e (Y) **com** os dois. O gabarito aceita as duas formas de código. A régua é a do ADR-0016: cobertura, riscos, granularidade, invenção e usabilidade, com juiz cego que não sabe qual braço é qual.
- **Não regressão:** o braço Y comparado com a linha de base da 2.0.0.
- **Critério de aceite:** nenhum braço perde cobertura em relação à linha de base, e o braço X não contém nenhum símbolo da lista D2.
- O cenário de **projeto de uat Maven + TestNG** entra no benchmark junto com o ADR-0020, que tem o mesmo público.

## Consequências

**Fica mais fácil:**

- Usar o lastro-qa num projeto que não quer (ou não pode) adotar o kit: projeto de uat Maven + TestNG, lib interna de infra.
- Evoluir o kit com cadência própria: um provider novo não exige release do framework de IA.
- Dar suporte: cada repositório tem um dono e uma documentação ([docs/qa-kit/](../qa-kit/README.md) segue para o qa-kit).
- Trocar de fornecedor por baixo das portas: o TCK continua sendo o critério para aceitar um adaptador (Kafka interna, evidência corporativa).

**Fica mais difícil:**

- Duas versões para combinar. A matriz fica no `pack.yaml`, mas o time precisa atualizar as duas coisas.
- Os exemplos neutros são um pouco mais longos que os com kit: a classe de configuração compartilhada aparece no exemplo.
- Sem o qa-kit, o time perde a troca automática entre containers e embedded. É uma perda aceita e sinalizada: a capacidade existe no kit para quem quiser.

**O que precisa ser feito (etapa 1):**

| Arquivo | Mudança |
|---|---|
| `framework/nucleo/nucleo.md` | Camada integrada descrita pela capacidade |
| `framework/nucleo/regras/codigo-de-teste-java.md` | T-16 sem nome de API; T-22 cita "mecanismo de infra compartilhado do projeto" |
| `framework/skills/qa-automacao/SKILL.md` | Tabela de camadas neutra; detecção do suporte de teste; "sem Docker" condicionado ao suporte; `kit/README.md` fora das referências |
| `framework/skills/qa-refatoracao-testes/SKILL.md`, `qa-revisao-suite/SKILL.md` | Detecção do suporte de teste |
| `framework/conhecimento/exemplos/02, 04, 06, 07` e o `README.md` deles | Exemplos neutros. A versão com kit vai para o pack |
| `framework/packs/java-spring/padroes.md` | A linha 51 vira "use o mecanismo de infra compartilhado do projeto; nunca um container por classe" |
| `framework/packs/{postgresql,kafka,mongodb,redis,oracle}/*.md` | Neutros. O que depende do kit vai para `packs/qa-kit/` |
| `framework/packs/qa-kit/` | Novo pack |
| `tools/qa-build/QaBuild.java` | Verificação D2 |
| `benchmark/` | Braços X e Y; cenário Maven + TestNG |
| `docs/referencia/kit.md`, `ferramentas.md` (lint, contracts), `perfis-e-packs.md` (perfis, build-logic, catálogo) | Apontam para [docs/qa-kit/](../qa-kit/README.md); vão para o repositório novo na etapa 3 |

## Suposições e pendências

0. **Nota de 09/12/2026 (correção de fato, feita na sessão do ADR-0020 a pedido do mantenedor):** os componentes são **todos Gradle**; só os projetos de uat variam entre Maven e Gradle (majoritariamente Maven + TestNG). O texto do contexto, a C3 e a validação foram corrigidos. **Não foi reavaliado** se o `qa-kit-maven` (C3) e o "Maven" da etapa 4 continuam valendo: num projeto de uat não há camadas locais nem mutação incremental a configurar, e o que ele mais precisaria é o BOM e o suporte a TestNG (C2). Decisão do dono deste ADR.
   **Resolvido (09/12/2026):** o módulo `qa-kit-maven` saiu da proposta. A C3 ficou só com o BOM Maven e o `pom.xml` de exemplo, e o que o projeto de uat precisa vem da C2 (TestNG). Convenções e mutação em Maven voltam só se um componente Maven aparecer.
1. **Nome do projeto** e dos módulos. "qa-kit" é provisório. Pergunta ao mantenedor.
2. **Repositório de artefatos corporativo** (Nexus, Artifactory, GitLab Package Registry) e o grupo Maven. Não sabemos qual a empresa usa. Pergunta ao mantenedor.
   **Decidido em parte (10/12/2026):** até haver o repositório corporativo, só `mavenLocal`. Grupo Maven provisório `qa.kit`, a revisar com os nomes (ADR-0024).
3. **Idioma da API pública** do qa-kit (hoje mistura `FalhaDeRede` e `UsesInfra`). Recomendação: inglês nos identificadores e português na documentação, como a regra 1 do briefing permite.
   **Decidido (10/12/2026):** **português**, por escolha do mantenedor, contra a recomendação. Os nomes novos vão na lista de quebras da etapa 5 (ADR-0024).
4. **Donos e processo de contribuição** do qa-kit (briefing 8.6). Pergunta ao mantenedor.
   **10/12/2026:** o mantenedor deixou em aberto.
5. **`system-map`** fica no lastro-qa. Reavaliar se outro consumidor aparecer (portal de arquitetura, catálogo de serviços).
6. **Divergência já existente entre o ADR-0010 e o código:** o ADR fala em containers como beans com `@ServiceConnection` e em modo na chave de cache. O código publica propriedades num `PropertySource` e resolve o modo uma vez por JVM. A documentação (`docs/01-infra.md` do qa-kit) descreve o código. O ADR-0010 ganha uma nota quando este for aceito.
7. **Os templates de CI nunca rodaram num GitLab real** ([docs/referencia/ci.md](../referencia/ci.md)). A divisão dos jobs entre os dois projetos herda esse risco.
8. A etapa 1 supõe que os exemplos neutros mantêm a cobertura. É o que a bateria A/B do item 8 verifica antes do merge.
