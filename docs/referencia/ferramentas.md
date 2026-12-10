# Ferramentas

As ferramentas de linha de comando do framework. Todas são Java 21, sem servidor e sem banco. Cada seção traz o comando, o que a ferramenta faz, como funciona por dentro, os riscos e o arquivo-fonte.

| Ferramenta | Para que serve | Onde roda | Fonte |
|---|---|---|---|
| [QaSync](#qasync) | Instala, atualiza e confere o framework num repositório | Máquina do dev e job `qa-framework:check` | `tools/qa-sync/QaSync.java` |
| [QaBuild](#qabuild) | Gera o `dist/` a partir de `framework/` e `adapters/` | Mantenedor e CI do framework | `tools/qa-build/QaBuild.java` |
| [test-lint](#test-lint) | Proibições do código de teste que uma ferramenta enxerga (QL) | Job `qa:lint-testes` e máquina do dev | `tools/test-lint/` |
| [QaInventario](#qainventario) | Inventário dos testes de um componente e do seu projeto de uat, e triagem do passivo, sem IA | Máquina do dev, antes da `qa-componente-existente` | `tools/qa-inventario/QaInventario.java` |
| [`tools/evidence` (gate-plano)](#toolsevidence-gate-plano) | Teste de história só com plano aprovado | Job `qa:plano-aprovado` | `tools/evidence/` |
| [contracts](#contracts) | Exemplos dos JSON Schemas e compatibilidade com a última tag | Jobs `qa:contratos` e `qa:compat-contratos` | `tools/contracts/` |
| [system-map](#system-map) | Valida, desenha e extrai o mapa do sistema | Job `qa:mapa-sistema` e skill `qa-mapa-sistema` | `tools/system-map/` |
| [QaGuard](#qaguard) | Hook que bloqueia espera fixa no teste antes de o agente gravar | Agente (extra `hooks`) | `framework/extras/hooks/QaGuard.java` |
| [qa-bench](#qa-bench) | Bateria de validação das skills contra o gabarito | Mantenedor | `tools/qa-bench/` |

**Como rodar as que ficam em `tools/` (todas menos QaSync, QaBuild, QaInventario e QaGuard):** pelo Gradle do próprio framework, com caminhos **absolutos**. O `run` executa na raiz do repositório do framework (`workingDir = rootDir.parentFile` em cada `build.gradle.kts`), então caminho relativo aponta para o lugar errado.

```powershell
# Na raiz do repositório do framework
.\tools\gradlew.bat -p tools :test-lint:run --args="check C:\caminho\do\componente"
```

O CI faz o mesmo: clona o framework na tag de `QA_FRAMEWORK_REF` e chama `$QA_FRAMEWORK_DIR/tools/gradlew -p $QA_FRAMEWORK_DIR/tools -q :<ferramenta>:run` ([referência de CI](ci.md)).

## QaSync

**Comando** (na raiz do repositório do time; a cópia instalada fica em `.qa/bin/QaSync.java`):

```text
java .qa/bin/QaSync.java init   --fonte <url git | pasta> --versao 1.0.0-rc.1 [--alvos copilot,claude,codex] [--packs java-spring,...]
                                [--fonte-interna <url | pasta> --versao-interna X.Y.Z] [--extras agentes,hooks]
                                [--sem-kit] [--forcar] [--copilot-instrucoes agents-md|copilot-instructions]
                                [--perfil api|projeto-de-teste --componente nome-em-kebab --pacote br.com.x]
java .qa/bin/QaSync.java update [--para X.Y.Z] [--forcar]
java .qa/bin/QaSync.java check
java .qa/bin/QaSync.java diff   [--para X.Y.Z]
# opção comum: --repo <pasta> (padrão: a pasta atual)
```

No primeiro `init`, a CLI ainda não está no repositório: rode a do clone do framework (`java ..\qa-framework\tools\qa-sync\QaSync.java init ...`). Padrões: `--alvos copilot`, `--extras agentes`, `--copilot-instrucoes agents-md`, kit ligado.

**O que faz:**

| Comando | Efeito |
|---|---|
| `init` | Grava os arquivos da versão pedida, o manifesto `.qa/qa-framework.properties` e o lock `.qa/qa-framework.lock`. Recusa se o manifesto já existe |
| `update` | Aplica a versão do manifesto (ou a de `--para`) e atualiza manifesto e lock. Apaga arquivo gerenciado que saiu da versão, se ele estiver igual ao lock |
| `check` | Falha se falta arquivo, se um arquivo gerenciado foi alterado, se sobra arquivo do lock ou se a versão do manifesto difere da do lock. Avisa, sem falhar, quando há versão mais nova na fonte |
| `diff` | Mostra o que o `update` faria, sem gravar |

**Como funciona:**

- **Fonte.** Com URL git, faz `git clone --depth 1 --branch v<versão>` com as credenciais que o dev já tem (e `core.longpaths` ligado). Com pasta, lê a pasta. Nos dois casos, o `dist/VERSAO` da fonte tem de ser igual à versão pedida. A CLI lê só o `dist/` da fonte.
- **O que instala**, por alvo: as regras do núcleo e as skills (`dist/<alvo>/base`), o que cada pack acrescenta (`dist/<alvo>/packs/<pack>`), o bloco gerenciado do `AGENTS.md` (mais `CLAUDE.md` no Claude Code e, com `--copilot-instrucoes copilot-instructions`, `.github/copilot-instructions.md`), os modelos de `.qa/local/` (só se não existirem), o kit em `.qa/kit/` e a própria CLI em `.qa/bin/`. Com `--perfil`, também `.qa/build-logic/` e `.qa/qa.versions.toml`, e o esqueleto do perfil ([perfis](perfis-e-packs.md)).
- **Skills dispensáveis.** Com `copilot` junto de `claude` ou `codex`, as skills não vão para `.github/skills/`: o Copilot lê as de `.claude/skills/` (`skills.dispensavel-com=claude,codex` em `dist/copilot/adaptador.properties`).
- **Packs.** Cada pack declara o que `requer`. Pack faltando no `--packs` é erro ("packs incompletos no manifesto"); a CLI não completa a lista sozinha.
- **Blocos.** Em `AGENTS.md`, `CLAUDE.md` e `.github/copilot-instructions.md`, só o trecho entre `<!-- qa-framework:begin -->` e `<!-- qa-framework:end -->` é do framework. O resto é do time.
- **Conflitos.** Arquivo gerenciado editado à mão, ou arquivo do time no caminho de um gerenciado: a CLI lista os conflitos e **não grava nada**. `--forcar` sobrescreve.
- **Nunca toca:** `.qa/local/` depois de criado e o esqueleto do perfil depois do `init` (não entra no lock). O esqueleto só é criado em repositório **sem** build (`build.gradle(.kts)`, `settings.gradle(.kts)` ou `pom.xml`).
- **Overlay interno** (`--fonte-interna`): acrescenta packs e arquivos de pack (N2). Não pode ter `<alvo>/base` nem sobrescrever arquivo do núcleo (N1), e declara em `dist/overlay.properties` a faixa do público que aceita (`requer-publico=^1.0.0-rc.1`).
- **Versões** ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)): `MAJOR.MINOR.PATCH` com pré-release opcional (`1.0.0-rc.1`), sem `v` na frente e sem metadado de build; o formato é conferido antes de clonar. A ordem segue o semver (`1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0-rc.10 < 1.0.0`). Na faixa `^X.Y[.Z][-pré]`, uma versão estável satisfaz se tiver a mesma MAJOR e não for menor que a mínima, e uma pré-release só satisfaz se for **exatamente** a mínima (entre RCs pode haver quebra). `^0.x` é recusada. O `check` avisa da estável mais nova; RC só para quem já está numa RC; tags `arquivo/*` não contam.
- **Limite do Codex.** Se o `AGENTS.md` passar de 32.768 bytes com o alvo `codex`, a CLI avisa: o Codex ignora o que passa do limite.
- **Extras.** `agentes` instala os agentes do alvo. `hooks` instala o [QaGuard](#qaguard) em `.qa/bin/` e a configuração do hook; no Claude Code e no Codex, a configuração só é criada se o arquivo não existir (se existir e não chamar o QaGuard, a CLI avisa o que acrescentar).

**Riscos:**

- `--forcar` apaga a edição local sem perguntar. Use só depois de levar a mudança para `.qa/local/` ou para o framework.
- O `check` do CI precisa clonar a fonte do manifesto: o projeto do framework tem de aceitar o `CI_JOB_TOKEN` do projeto do time ([00](../uso/00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)).
- Fonte por pasta: a CLI confere o `dist/VERSAO` da pasta e recusa versão diferente da pedida, mas não confere o conteúdo contra a tag. Uma pasta com `dist/` editado e não commitado é instalada como está.
- Não existe comando `status`. Para ver a versão instalada, leia `.qa/qa-framework.properties` ou rode `check`.

**Fonte:** `tools/qa-sync/QaSync.java` (cópia distribuída em `dist/comum/bin/QaSync.java`). Testes em `tools/qa-sync/src/test/`. Guias: [01](../uso/01-primeiro-uso.md) e [07](../uso/07-manter-e-atualizar.md).

## QaBuild

**Comando** (na raiz do repositório do framework):

```text
java tools/qa-build/QaBuild.java              # gera dist/ a partir de framework/ e adapters/
java tools/qa-build/QaBuild.java --verificar  # falha se dist/ estiver desatualizado
# opção: --repo <pasta>
```

**O que faz:** transforma a fonte única (`framework/`) no que cada alvo lê (`dist/claude`, `dist/copilot`, `dist/codex`, `dist/comum`), seguindo o `adapters/<alvo>/mapping.yaml`. Só `framework/` é editado por humanos; `dist/` é gerado e versionado.

**Como funciona:**

- Saída **determinística**: ordem alfabética, sem data, fim de linha LF. Gerar duas vezes dá o mesmo resultado, por isso o `--verificar` compara byte a byte.
- Copia as referências de cada skill (`metadata.references` do `SKILL.md`) para `references/` da skill, e as referências dos packs como `references/pack-<pack>-*.md`.
- Monta o bloco do núcleo (`dist/comum/nucleo/AGENTS.bloco.md`) e **falha se ele passar da metade do limite** do alvo que tem limite (o Codex, 32.768 bytes).
- Não lê `framework/em-espera/`: o que está em espera não vai para o `dist/`.

**Riscos:** editar `dist/` à mão some no próximo build. O job `qa-framework:dist` falha se alguém esquecer de rodar o QaBuild depois de mudar `framework/`.

**Fonte:** `tools/qa-build/QaBuild.java`. Testes em `tools/qa-build/src/test/`.

## test-lint

**Comando:**

```text
:test-lint:run --args="check [--excecoes <arquivo excecoes.md>] [--avisos-falham] caminho..."
```

**O que faz:** lê os `.java` de teste e aponta as proibições do código de teste que uma ferramenta consegue ver sem rodar nada. Sai com 1 se houver ERRO (ou AVISO, com `--avisos-falham`).

| Regra | Severidade | O que pega | Regra relacionada |
|---|---|---|---|
| QL-00 | AVISO | Arquivo que o parser não conseguiu ler | — |
| QL-01 | ERRO | Espera fixa: `Thread.sleep`, `TimeUnit.X.sleep` | T-14 |
| QL-02 | ERRO | Asserção que sempre passa: `assertTrue(true)`, `assertEquals(x, x)`, `assertThat(true).isTrue()` | T-05 |
| QL-03 | ERRO / AVISO | `@Disabled`, `@Ignore` ou `enabled = false` sem motivo (ERRO); motivo sem ticket nem data (AVISO) | RV-43 |
| QL-04 | ERRO | `catch` que engole a exceção (vazio, só comentário ou só log) | T-07 |
| QL-05 | AVISO | Teste sem nenhuma asserção ou verificação aparente | T-05 |
| QL-06 | AVISO | Ordem de execução definida (`@Order`, `@TestMethodOrder`, `dependsOnMethods`) | T-12 |
| QL-07 | AVISO | Cliente HTTP do JDK no teste (`java.net.http`, `HttpURLConnection`): use RestAssured | T-23 |
| QL-08 | AVISO | Javadoc em método de teste | T-26 |

**Como funciona:**

- Analisa os `.java` que estão sob `/src/` e **fora** de `src/main/` e de `build/`. Ignora `.qa/` (código do framework, com testes próprios).
- Usa o JavaParser (árvore sintática), não busca por texto. A QL-05 decide "sem asserção" pelo nome dos métodos chamados (`assert*`, `verify*`, `then`, `untilAsserted`, `awaitOne`, `assertNone`...).
- **Exceção registrada:** um comentário `qa-excecao: EXC-n` na linha do achado ou na anterior, com o ID na primeira coluna da tabela de `.qa/local/excecoes.md`. ID que não está na tabela vira ERRO.

**Riscos:**

- A QL-05 erra nos dois sentidos: asserção num helper com nome fora do padrão vira falso positivo; um `verify` qualquer esconde um teste que não verifica o que importa. Por isso é AVISO.
- A validade da exceção (coluna "Validade") não é conferida: exceção vencida continua liberando.
- O lint não substitui a revisão: asserção parcial, mock demais e massa fixa (N-05) não são estáticos. A `qa-revisao-suite` cobre o resto.

**Fonte:** `tools/test-lint/src/main/java/qa/framework/tools/testlint/TestLint.java` (regras, no Javadoc da classe) e `TestLintCli.java`.

## QaInventario

**Comando** (na raiz do componente; nos times, a ferramenta fica em `.qa/bin/`):

```text
java .qa/bin/QaInventario.java <componente> [--uat <projeto-de-uat>] [--saida qa/diagnosticos/inventario.md]
java .qa/bin/QaInventario.java triagem <pasta>... [--saida triagem.md]
```

**O que faz** ([ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md)): a leitura mecânica que a `qa-componente-existente` usaria créditos para fazer. Sem IA e sem dependências.

| Modo | Saída |
|---|---|
| Inventário | Projetos (build Maven ou Gradle, JUnit 5, JUnit 4 ou TestNG), testes por camada, cada teste de uat (o que dispara, `groups` ou `@Tag`, se está desligado, asserções, sinais, descrição), os testes do componente por classe e os pontos de entrada do componente com os testes que os citam |
| Triagem | Uma linha por componente das pastas: testes por camada, testes de uat, proporção em uat, uat desligados e uat com espera fixa. Uma pasta `<nome>-api-test` ou `<nome>-bff-test` se junta ao componente `<nome>` |

Sem `--uat`, procura uma pasta irmã `<componente>-api-test` ou `<componente>-bff-test`.

**Como funciona:**

- Lê os `.java` sob `src/<source set>/java/` (fora de `build/`, `target/`, `.gradle/` e `.qa/`) e tira os comentários antes de procurar, preservando strings e text blocks.
- **Camada:** tudo no projeto de uat é `uat`. No componente, pelo source set (`integrationTest`, `functionalTest`, `contractTest`); em `src/test`, com Spring, Testcontainers ou chamada HTTP, vira `integrado?` ou `funcional?`; sem isso, `unitário`. `testFixtures` fica de fora.
- **Testes:** `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate` e o `@Test` de classe do TestNG (métodos públicos).
- **O que o teste dispara:** chamadas `get/post/put/patch/delete("/caminho")` (e por constante `static final String`; concatenação aparece como `/caminho…`) e literais de tópico em linhas de Kafka, envio ou espera. Os métodos auxiliares que o teste chama, até dois níveis e achados pelo nome, contam para o teste.
- **Sinais:** espera fixa, dependência entre testes, ordem, ID literal (UUID, ID numérico atribuído, número no caminho), sem asserção, só status, asserção que sempre passa, parametrizado e retry.
- **Pontos de entrada:** `@*Mapping` (com o prefixo do `@RequestMapping` da classe) e `@KafkaListener(topics = …)`. Um ponto sem teste que cite o caminho ou o tópico aparece como **nenhum**.

**Riscos:**

- Detecção por padrão de texto, sem compilar. O que ela não reconhece fica com `?` ou "não detectado", e a skill confere no código.
- **Falso "nenhum":** um teste unitário que chama a classe direto, ou uma URL montada fora do padrão (`String.format`, builder de URI), não cita o caminho. A saída avisa para conferir antes de tratar como lacuna.
- Métodos auxiliares com o mesmo nome em classes diferentes se misturam na expansão.
- Tópico vindo de propriedade (`${...}`) é comparado só pelo último segmento da chave.

**Fonte:** `tools/qa-inventario/QaInventario.java`; testes em `tools/qa-inventario/src/test/java/QaInventarioTest.java`.

## `tools/evidence` (gate-plano)

**Comando:**

```text
:evidence:run --args="gate-plano --historias <pasta qa/historias> [--ref origin/main] caminho..."
```

**O que faz:** garante a N-01 no CI. Um teste ligado à história `X` só entra se o plano de `X` existir com `status: aprovado` e com a aprovação registrada ([ADR-0022](../adr/0022-aprovacao-local-do-plano.md)). Sem `--ref` (o padrão do job), o plano é lido na branch do próprio MR, onde ele vai junto com os testes. Com `--ref`, é lido na branch de destino, para o time que mantém o MR de plano ([ADR-0015](../adr/0015-artefatos-de-qa-e-aprovacao-do-plano.md)).

**Como funciona:**

- Lê os `.java` dos caminhos (sob `/src/`, fora de `src/main/` e de `build/`).
- Liga o teste à história por `@Tag("X")` (T-19) ou, nos testes antigos, `@QaEvidence(historia = "X")`. **Só conta tag que é uma chave inteira**, no formato `[A-Z][A-Z0-9]+-<número>` (`PAG-101`). `defeito-PAG-9`, `quarentena` e a chave de caso do Zephyr (`PAG-T12`) não contam.
- Procura o plano em `qa/historias/X.md`, depois em `qa/historias/X/plano.md` (formato da `arquivo/v1.0.0`) e, por fim, num diagnóstico de componente existente (`qa/diagnosticos/*.md`, pasta irmã de `qa/historias`, exceto `inventario.md`) que liste `X` em `historias:` ([ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md)). Com `--ref`, lê pelo `git show <ref>:./<caminho>`.
- Lê o frontmatter (entre os `---` do começo do arquivo). Só `status: aprovado` passa e, se o arquivo tiver o bloco `aprovacao`:
  - `aprovacao.modo` vazio falha (a aprovação não foi registrada);
  - `modo: local` exige `aprovacao.por` e `aprovacao.data`, e `aprovacao.versao` igual a `versao`. Plano que mudou depois de aprovado falha com "aprove de novo".
  - Plano sem o bloco `aprovacao` (formato da `arquivo/v2.0.0`) passa só com o `status`.
- No CI, o job passa só os `.java` **adicionados ou alterados** no MR (`git diff --diff-filter=AM` contra `CI_MERGE_REQUEST_DIFF_BASE_SHA`).

**Riscos:**

- **Falso positivo:** qualquer `@Tag` no formato de chave conta como história. Uma tag `ABC-123` que não é história (por exemplo, a chave de um defeito ou de outro sistema) exige um plano que não existe. Use o prefixo `defeito-` para defeitos.
- **Falso negativo:** tag montada por constante (`@Tag(Historias.PAG_101)`) não casa com a expressão e passa sem conferir. Teste removido ou só renomeado (filtro `AM`) também não é conferido.
- **O gate não sabe quem aprovou de fato:** ele confere que a aprovação foi registrada no arquivo, não que a pessoa disse "aprovo". A garantia é a regra do núcleo (N-01) e a revisão do MR, onde o plano aparece junto com o código.
- O job depende do histórico do MR no clone: com `GIT_DEPTH` raso demais, o `git diff` contra a base pode falhar.

**Em espera:** os comandos `check` (valida `evidence.json` com as regras EV) e `matrix` (matriz plano × evidências) continuam no código, mas não são usados por nenhum template nem skill ([ADR-0017](../adr/0017-evidencia-em-espera.md), [framework/em-espera/](../../framework/em-espera/README.md)). O schema padrão do `check` é `framework/em-espera/schemas/evidence.schema.json`.

**Fonte:** `tools/evidence/src/main/java/qa/framework/tools/evidence/PlanGate.java` e `EvidenceCli.java`.

## contracts

**Comando:**

```text
:contracts:run --args="examples <schema.json>..."
:contracts:run --args="payloads <schema.json> <arquivo.jsonl>"
:contracts:run --args="compat --ref <ref|ultima-tag> <arquivo|pasta>..."
:contracts:run --args="compat-arquivos <anterior> <atual>"
```

**O que faz:**

| Comando | Efeito |
|---|---|
| `examples` | Valida cada item de `examples` do schema contra o próprio schema (JSON Schema 2020-12, com `format` verificado). Schema sem `examples` gera AVISO |
| `payloads` | Valida cada linha de um `.jsonl` (por exemplo, mensagens capturadas do tópico) |
| `compat` | Compara cada contrato (OpenAPI ou JSON Schema) com a versão do `--ref`. `ultima-tag` usa `git describe --tags --abbrev=0`. Sem tag, não há o que comparar e sai com 0 |
| `compat-arquivos` | Compara dois arquivos do mesmo contrato |

Regras do `compat` ([ADR-0008](../adr/0008-testes-de-contrato.md), item 5):

| Regra | Severidade | Mudança |
|---|---|---|
| CC-01 | ERRO | Campo removido (ou tipo de conteúdo removido no OpenAPI) |
| CC-02 | ERRO | Tipo estreitado: tipo, `null` retirado, `format`, `pattern` novo, limite mais restrito, `additionalProperties` fechado |
| CC-03 | ERRO | Campo ou parâmetro obrigatório novo, opcional que virou obrigatório, corpo obrigatório novo |
| CC-04 | ERRO | Valores de `enum` (ou `const`) alterados |
| CC-05 | ERRO | Operação removida (OpenAPI) ou contrato removido |
| CC-06 | AVISO | Status de resposta removido (OpenAPI) |
| CC-07 | AVISO | `pattern` alterado |
| CC-08 | AVISO | `oneOf`/`anyOf`/`allOf` com número de ramos diferente |
| CC-09 | AVISO | Ampliação que afeta quem lê: obrigatório que virou opcional, tipo ampliado |
| CC-10 | ERRO | Campo opcional novo num objeto fechado |

**Como funciona:** o arquivo conta como contrato se tiver `openapi`, `$schema` ou `properties`. Num OpenAPI, se o MAJOR de `info.version` subiu, os ERROs viram AVISO (quebra assumida numa versão nova). Sai com 1 se houver ERRO.

**Riscos:**

- `ultima-tag` é a tag mais próxima no histórico do commit, não a última criada no projeto. Com tags de outra natureza (por exemplo, de release do serviço e de contrato no mesmo repositório), a comparação pode usar uma referência inesperada.
- Sem histórico completo no clone, não há tag: o job do CI usa `GIT_DEPTH: "0"` por isso.
- `oneOf`/`anyOf`/`allOf` com o mesmo número de ramos são comparados pela posição (reordenar os ramos gera achados falsos). Com número diferente, só o CC-08, para revisão manual.

**Fonte:** `tools/contracts/src/main/java/qa/framework/tools/contracts/ContractCheckCli.java`, `ContractCompat.java` (regras no Javadoc) e `ContractCompatCli.java`.

## system-map

Recomendado para todo componente: o mapa do sistema é o que permite à `qa-planejar` responder RS-01, RS-04 e RS-05 com prova, em vez de virar pergunta ao time. Sem mapa, o CI só avisa.

**Comando:**

```text
:system-map:run --args="validate [--schema arquivo] caminho..."
:system-map:run --args="render [--schema arquivo] --out mapa-gerado.md caminho..."
:system-map:run --args="extract [--name componente] [--out arquivo.yaml] pasta-do-componente"
:system-map:run --args="jornadas --componente nome caminho..."
```

**O que faz:**

| Comando | Efeito |
|---|---|
| `validate` | Schema (`framework/schemas/system-map.schema.json`) e regras MAPA-001 a MAPA-011 sobre todos os documentos juntos. Sai com 1 se houver ERRO |
| `render` | O mesmo, mais um Markdown com os diagramas Mermaid e os achados |
| `extract` | Lê o código do componente e grava os fatos (`ComponentFacts`) em `.qa/system-map/component.generated.yaml`: entidades, índices, operações REST, clientes HTTP, tópicos produzidos e consumidos. Com esse arquivo ao lado do `component.yaml`, o `validate` aplica a MAPA-008 (drift entre código e mapa) |
| `jornadas` | Lista as `e2eTag` das jornadas em que o componente aparece, para o disparo do E2E |

Os achados saem como ERRO (corrigir o mapa), RISCO (tratar na análise) ou LACUNA (perguntar ao time). As regras estão em [docs/03, seção 4](../03-mapa-do-sistema.md#4-regras-de-validação).

**Como funciona:** as regras semânticas só rodam se o schema passar em todos os documentos. O extrator lê o código-fonte (não executa nada) e não deve ser versionado à mão: o CI o gera a cada pipeline.

**Riscos:**

- O extrator só vê o que segue os padrões que ele conhece (anotações do Spring, migrações). Cliente HTTP ou consulta montados de outro jeito não aparecem, e a MAPA-008 não acusa.
- Semântica (concorrência, idempotência, ordem) não é extraída: é declarada pela skill `qa-mapa-sistema` só com prova, e `unknown` vira LACUNA (MAPA-007).
- Sem mapa, o job `qa:mapa-sistema` termina com código 3 (aviso, não bloqueia).

**Fonte:** `tools/system-map/src/main/java/qa/framework/tools/systemmap/` (`SystemMapCli.java`, `MapRules.java`, `DriftCheck.java`, `FactsExtractor.java`). Formato: [docs/03](../03-mapa-do-sistema.md).

## QaGuard

**Comando** (o agente chama; ninguém roda à mão):

```text
java .qa/bin/QaGuard.java --formato claude|codex|copilot   # lê o JSON da ferramenta no stdin
```

**O que faz:** antes de o agente gravar um arquivo, bloqueia a escrita que põe uma espera fixa (`Thread.sleep`, `TimeUnit.X.sleep`, `SECONDS.sleep`...) num teste Java, citando a T-14. Sem teste Java na entrada, ou sem espera fixa, libera em silêncio.

**Como funciona:**

- Lê do JSON os campos de conteúdo novo (`content`, `new_string`, `newString`, `newContent`, `text`) e as linhas `+` de um patch. Ignora o que sai (`old_string`).
- Considera teste o `.java` cujo caminho tem `src/test/`, `src/integrationTest/`, `src/functionalTest/`, `-api-test/`, `-bff-test/`, `e2e-tests/` ou `e2e-`.
- Bloqueio: no Claude Code e no Codex, código de saída 2 com o motivo no stderr; no Copilot, `{"permissionDecision":"deny",...}` no stdout.
- Exceção: `qa-excecao:` na linha ou na anterior, como no lint.
- Instalação: extra `hooks` do QaSync. Configuração em `.claude/settings.json` (`PreToolUse` em `Edit|Write|MultiEdit`), `.codex/hooks.json` e `.github/hooks/qa-framework.json`.

**Riscos:**

- É uma segunda barreira, não a primeira: o lint (QL-01) no CI é o que garante.
- O guarda aceita qualquer `qa-excecao:` sem conferir o ID em `.qa/local/excecoes.md`. O lint confere.
- Precisa de `java` no PATH da máquina do dev. Cada escrita do agente paga a partida da JVM.
- O formato do JSON de cada agente muda com as versões: confira o hook depois de atualizar o agente.

**Fonte:** `framework/extras/hooks/QaGuard.java` (cópia em `dist/comum/extras/hooks/bin/QaGuard.java`); configurações em `dist/claude/extras/hooks-se-ausente/`, `dist/codex/extras/hooks-se-ausente/` e `dist/copilot/extras/hooks/`.

## qa-bench

Ferramenta do mantenedor, não vai para os times.

**Comando** (na raiz do repositório do framework):

```text
:qa-bench:run --args="gerar [pasta]"
:qa-bench:run --args="verificar [pasta]"
:qa-bench:run --args="pistas [--framework pasta] [--gabarito pasta] [--permitidas arquivo] [--referencia pasta] [--avisos]"
:qa-bench:run --args="executar cenario.yaml [--n N] [--modelo id] [--claude exe] [--saida pasta] [--preparar-so] [--aceitar-pistas]"
```

**O que faz** ([ADR-0016](../adr/0016-validacao-continua-do-framework.md)):

| Comando | Efeito |
|---|---|
| `gerar` | Regrava cada Markdown do gabarito a partir do YAML (padrão `benchmark/gabarito`) |
| `verificar` | Schema, consistência e Markdown em dia com o YAML |
| `pistas` | Procura no `framework/` trechos do gabarito (respostas vazadas). ERRO barra; o domínio da aplicação de referência aparece como AVISO |
| `executar` | Roda a bateria de um cenário (`benchmark/cenarios/*.yaml`) com o Claude Code em modo headless, `N` vezes, em cópias isoladas |

**Como funciona:** o `executar` roda a checagem de pistas antes e **recusa** se houver ERRO (salvo `--aceitar-pistas`, só para teste). O executável vem de `--claude` ou de `QA_BATERIA_CLAUDE_EXE`; o token, de `CLAUDE_CODE_OAUTH_TOKEN`. `--preparar-so` só cria e confere as cópias, sem gastar cota. No cenário, `sem_ia` lista ferramentas de arquivo único que rodam na cópia antes do agente (ex.: o QaInventario) e entram no commit base; `entradas` numa etapa copia arquivos do repositório para a cópia só antes dela (ex.: as respostas simuladas do desenvolvedor, que a etapa anterior não pode ver). O modelo padrão está no código (`QaBenchCli.java`).

**Riscos:** cada execução gasta cota do Claude Code. Resultado com `--aceitar-pistas` pode estar contaminado (fica registrado no manifesto da execução).

**Fonte:** `tools/qa-bench/src/main/java/qa/framework/tools/qabench/`. Cenários e gabarito em `benchmark/` ([benchmark/README.md](../../benchmark/README.md)).
