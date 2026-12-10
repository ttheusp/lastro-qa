# 06 – Evoluir e dar suporte

[← qa-kit](README.md)

Como mudar o kit sem quebrar quem usa, o roteiro de correções do [ADR-0021](../adr/0021-kit-de-qualidade-separado.md) e como atender um chamado.

## O que é API pública

Mudar qualquer item desta lista afeta o código ou o build dos times. Por isso segue o semver do kit.

| Tipo | Itens |
|---|---|
| Anotações e atributos | `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra(value, falhaDeRede)`, `@RequiresDocker(value)`, `@QaEvidence(...)` |
| Tipos usados no teste | `Infra`, `InfraMode`, `FalhaDeRede`, `EventStreamTestSupport`, `ReceivedEvent`, `EvidenceRecorder`, `Evidence` |
| SPIs | `InfraProvider`, `EvidenceRecorderProvider`, `EvidenceSession` e os arquivos `META-INF/services` correspondentes |
| TCKs | `EventStreamTestSupportContract`, `EvidenceRecorderContract`: um caso novo pode reprovar um adaptador que hoje passa |
| Propriedades | `qa.infra.mode`, `QA_INFRA_MODE`, `CI`, `qa.infra.*.image`, `qa.evidence.dir`, `qa.evidence.redact-keys`, as propriedades `qa.testes.*` e `qa.mutacao.*` do build |
| Propriedades publicadas | As chaves `spring.*` que cada provider devolve |
| Plugins e tarefas | IDs `qa.java-conventions` e `qa.spring-service`; source sets `integrationTest` e `functionalTest`; tarefa `mutacaoAlterada` |
| Saídas lidas por máquina | Formato canônico da evidência (`schemaVersion`); códigos de saída e formato das linhas do `test-lint` e do `contracts` (o CI depende deles) |
| Comportamento | Infra única por JVM; `CI=true` força containers; `@RequiresDocker` pula no embedded; semântica dos cinco verbos da porta de eventos |

**Não é API:** classes internas (`InfraContextCustomizer`, `Capture`, `SimpleEvidenceSession`, `HtmlRenderer`), nomes de *threads* e de `PropertySource`, o texto das mensagens de erro (desde que continuem dizendo o que fazer) e as imagens padrão.

## Regras de versão

| Mudança | Versão |
|---|---|
| Remove ou renomeia qualquer item da API; muda o comportamento da tabela; caso novo de TCK que endurece a semântica | **MAJOR** |
| Provider, porta, módulo, anotação ou atributo novo, retrocompatível; forma nova ao lado da antiga, que fica depreciada | **MINOR** |
| Correção que preserva a API; imagem padrão nova da mesma versão principal | **PATCH** |

**Imagem padrão** (`postgres:17.12`, `apache/kafka:4.4.0`): subir a versão principal do banco ou do broker é MINOR, com nota, porque pode mudar o resultado dos testes. Os times fixam a imagem por `-Pqa.infra.*.image` se precisarem.

**Depreciação:** `@Deprecated(since = "x.y")` com a substituta no Javadoc, uma MINOR inteira de convivência e remoção só na MAJOR seguinte.

## Checklist de uma mudança

- [ ] A ideia de projeto que a mudança toca (as cinco do [README](README.md#as-cinco-ideias-que-atravessam-o-kit)) continua valendo, ou há ADR que a muda.
- [ ] Testes nos **dois modos** (`test` e `testEmbedded`) para infra e eventos.
- [ ] TCK atualizado se a semântica de uma porta mudou, e os adaptadores conhecidos (lib interna, evidência corporativa) avisados **antes** da release.
- [ ] Mensagem de erro nova diz **o que fazer**, sem citar regra ou ADR do lastro-qa.
- [ ] Página desta documentação e [docs/referencia](../referencia/README.md) atualizadas.
- [ ] Linha no CHANGELOG com o tipo de versão.
- [ ] Se a API que o pack `qa-kit` do lastro-qa ensina mudou: a faixa `versoes` do `pack.yaml` e o `padroes.md` do pack (matriz abaixo).

## Compatibilidade com o lastro-qa

O lastro-qa não depende do qa-kit; o pack `qa-kit` dele **conhece** uma faixa de versões ([ADR-0021, seção 4](../adr/0021-kit-de-qualidade-separado.md#4-o-pack-qa-kit-no-lastro-qa)).

| qa-kit | Pack `qa-kit` do lastro-qa | Observação |
|---|---|---|
| 1.0.0-rc.1 | `versoes-conhecidas: qa-kit 1.0.0-rc.1` | Mesma API do kit do lastro-qa 1.0.0-rc.1 |
| RCs seguintes (C1 a C8, módulos novos) | Cada RC entra na lista quando o `padroes.md` for conferido contra ela | Formas antigas podem conviver ou sair direto, conforme a lista de quebras aprovada |
| RC com as quebras (etapa 5) | A lista passa a ter só as RCs com a API nova | Remove o que foi substituído (C4, C7) |
| 1.0.0 oficial | `^1.0` | Depois do piloto e da revisão dos nomes; a partir daqui valem as regras de versão acima |

**Antes da 1.0.0 oficial** ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)): o qa-kit sai em RCs (`1.0.0-rc.N`). Entre RCs, uma quebra é permitida sem passar por depreciação, desde que o mantenedor aprove a lista de quebras; o CHANGELOG marca cada item como quebra, novo ou correção. As regras de versão acima valem a partir da 1.0.0 oficial.

Uma MINOR do qa-kit que acrescenta capacidade (ex.: `qa-kit-http-stubs`) **não** exige release do lastro-qa: o agente só passa a usá-la quando o pack for atualizado.

## Roteiro de correções (ADR-0021, seção 6)

| # | Correção | Esboço técnico | Versão |
|---|---|---|---|
| C1 | Núcleo sem Spring | `qa-kit-infra-core` com `InfraMode`, SPI e registro; `qa-kit-infra-spring` com as anotações e o `ContextCustomizerFactory`. O customizador só chama o núcleo | RC (pacote novo; o antigo vira fachada depreciada) |
| C2 | TestNG | `qa-kit-infra-testng`: listener que sobe a infra e publica propriedades de sistema; `@RequiresDocker` por `IInvokedMethodListener`. Evidência já tinha listener | RC |
| C3 | Projeto de uat Maven | `qa-kit-bom` publicado como BOM Maven e um `pom.xml` de exemplo no gerador de projeto (RestAssured, JsonUnit, Awaitility, `qa-kit-events-kafka`, TestNG). Sem convenções de camada nem mutação em Maven: os componentes são todos Gradle | RC |
| C4 | Infra aberta | `@UsesInfra(providers = PostgresInfra.class)` ou identificador `String`; o `enum` continua aceito e mapeado | RC; remoção do `enum` na RC das quebras (etapa 5) |
| C5 | Concorrência dos providers | Trava estática por provider (`static synchronized` ou `ReentrantLock` estático) e cache dos providers carregados; `FalhaDeRede.Registro` com `ConcurrentHashMap` | RC |
| C6 | Sem referências ao lastro-qa | Mensagens, Javadoc, caminho de exceções do lint, catálogo `qa` obrigatório (B2) | RC |
| C7 | Nome e idioma da API | **Português** (decisão do mantenedor, 10/12/2026; [ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)). Nomes novos na lista de quebras da etapa 5 | RC com a lista de quebras aprovada |
| C8 | Testar os convention plugins | Gradle TestKit (`GradleRunner`) com um projeto de exemplo: source sets, ordem do `check`, exclusão de tags, repasse de `qa.infra.*`, `mutacaoAlterada` num repositório git temporário | RC |

Pendências que não são correção, mas capacidade nova: falha de rede no Kafka (L4), providers MongoDB, Redis e Oracle, `qa-kit-http-stubs`, `qa-kit-contracts` em tempo de teste.

## Atender um chamado

```mermaid
flowchart TD
    A["Chamado"] --> B{"Onde falha?"}
    B -- "subida do contexto Spring" --> C["01 – Infra: tabela de suporte"]
    B -- "espera de evento" --> D["02 – Eventos: tabela de suporte"]
    B -- "build / mutação" --> E["04 – Build: tabela de suporte"]
    B -- "job de lint ou de contrato" --> F["05 – Lint e contratos"]
    C --> G{"Reproduz com<br/>-Pqa.infra.mode=containers?"}
    G -- "não, só no embedded" --> H["Divergência do embedded:<br/>documentar no pack e usar @RequiresDocker"]
    G -- sim --> I{"Reproduz num teste<br/>mínimo do próprio kit?"}
    I -- sim --> J["Defeito do kit:<br/>teste que falha + correção + PATCH"]
    I -- não --> K["Uso: responder com a página<br/>e melhorar a mensagem de erro"]
```

**Peça sempre:**

1. versão do kit e do Spring Boot;
2. modo resolvido (`qa.infra.mode.resolved` ou o log) e o valor de `CI`;
3. `docker info` (ou "sem Docker") e o sistema operacional;
4. a tarefa Gradle e o comando exato;
5. o stack trace completo, não só a última linha;
6. para eventos, o tópico, a chave e o resultado de `drain(topic)`.

**Regra de ouro do suporte:** toda pergunta respondida duas vezes vira uma mensagem de erro melhor ou uma linha numa tabela de suporte.

## Testes e CI do kit

| O quê | Comando | Onde roda hoje |
|---|---|---|
| Kit (TCK de eventos, providers nos dois modos) | `framework/kit/gradlew -p framework/kit check` | Job `qa-framework:kit` (Docker-in-Docker) |
| Evidência (em espera) | Fora do build | — |
| Build-logic | **Nenhum.** A aplicação de referência usa uma versão própria e divergente (`reference-app/build-logic`, com a tag `expoe-bug-plantado` no lugar da quarentena). O `QaSyncTest` só confere que os arquivos são copiados (dívida B7) | — |
| `test-lint`, `contracts` | `tools/gradlew -p tools test` | Job `qa-framework:ferramentas` |

No repositório novo, cada módulo terá o próprio `check`. A aplicação de referência do lastro-qa passa a ser **um consumidor**: ela prova que o kit publicado funciona num projeto real.
