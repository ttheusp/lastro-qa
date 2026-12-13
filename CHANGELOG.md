# Changelog

Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/). Versionamento semântico: a versão do framework está em [framework/VERSAO](framework/VERSAO) e cada versão publicada é uma tag `vX.Y.Z`, que o `QaSync` clona ([ADR-0004](docs/adr/0004-distribuicao-e-sincronizacao-gitlab.md)). **Até a 1.0.0 oficial, as versões são RCs** (`1.0.0-rc.N`, tag `v1.0.0-rc.N`): entre RCs uma quebra é permitida, e cada item diz o que seria numa versão estável (**quebra**, **novo** ou **correção**). A 1.0.0 oficial sai depois do piloto com um time real e da revisão dos nomes provisórios ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md)).

## [1.0.0-rc.2] - 2026-12-12

Etapa 3 do [ADR-0021](docs/adr/0021-kit-de-qualidade-separado.md): o lastro-qa **deixa de carregar o código do kit**, que virou o **qa-kit** (projeto à parte e opcional). O framework não depende dele, e a reference-app também não. Entre RCs a quebra é permitida ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md)): cada item abaixo diz se é **quebra**, **novo** ou **correção**. Quem está na rc.1 segue o guia [Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2](docs/uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).

### Saiu do repositório

- **Quebra:** `framework/kit`, `framework/build-logic` e `framework/perfis` (kit de teste, plugins `qa.java-conventions` e `qa.spring-service`, catálogo `qa.versions.toml` e esqueletos `api` e `projeto-de-teste`) foram para o qa-kit. Os IDs dos plugins e os pacotes Java (`qa.framework.kit.*`) **não mudaram**.
- **Quebra:** `tools/test-lint` e `tools/contracts` (lint do código de teste e validação de contratos) foram para o qa-kit, junto com a documentação `docs/qa-kit/` (agora um ponteiro).
- **Quebra:** o `dist/` não traz mais `comum/kit`, `comum/build-logic`, `comum/perfis` nem o catálogo. O `QaSync` deixa de instalar `.qa/kit/`, `.qa/build-logic/` e `.qa/qa.versions.toml`.
- **Quebra:** os jobs `qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes` e `qa:mutacao` saíram dos templates de CI do framework. Eles estão no template `ci/qualidade.gitlab-ci.yml` do qa-kit. **Quem não incluir esse template perde os cinco gates sem erro.** O framework fica com `qa-framework:check`, `qa:plano-aprovado` e `qa:mapa-sistema`.
- **Correção:** o job oculto do template do framework passou de `.qa-base` para `.qa-framework-base`, para não colidir com o `.qa-base` do template do qa-kit quando os dois são incluídos.
- **Quebra (CI):** para ter de volta os testes, o lint, os contratos e a mutação no pipeline, o time cria os próprios jobs ou inclui o template do qa-kit (cujos jobs de teste não resolvem `qa.kit:*` num runner enquanto o qa-kit só existir no `mavenLocal`).
- **Quebra:** o `qa-api-test.gitlab-ci.yml` não roda mais o lint: o `qa:lint-testes` vem do template do qa-kit, incluído ao lado, com os outros jobs desligados (`QA_TESTES`, `QA_MUTACAO`, `QA_CONTRATOS`, `QA_COMPAT_CONTRATOS` em `"false"`). Escolhido em vez de duplicar o job porque o qa-kit já traz os desligadores `QA_*` e o lastro-qa continua sem depender dele (D1).

### QaSync

- **Quebra:** as opções `--sem-kit`, `--perfil`, `--componente` e `--pacote` saíram. Usá-las termina com código 2 e uma mensagem que aponta o guia de migração.
- **Novo (migração segura):** num repositório da rc.1, o `update` **não apaga** `.qa/kit/`, `.qa/build-logic/` nem `.qa/qa.versions.toml`: ele os tira do lock e imprime um AVISO com o guia. O `check` repete o aviso (sem falhar) enquanto as pastas existirem. As chaves `kit=` e `perfil=` do manifesto antigo geram aviso, são ignoradas e saem do manifesto no próximo `update`. Um arquivo do time em `.qa/kit/` que nunca esteve no lock não é apagado nem vira conflito.
- **Atenção (quebra de procedimento):** quem roda o `update` com o `QaSync` **da rc.1** apaga `.qa/kit/` (o kit some do `dist/`). Copie antes o `QaSync.java` da rc.2 para `.qa/bin/`. Recuperação: `git checkout -- .qa/kit`.
- **Correção:** os avisos do manifesto (`kit=`, `perfil=`) saem antes do plano, então não se perdem se o plano falhar.
- **Novo:** testes no `QaSyncTest` para o repositório vindo da rc.1 com kit e perfil.

### Pack `qa-kit`

- **Novo:** `versoes-conhecidas: "qa-kit 1.0.0-rc.1"`. O `padroes.md` e o `diagnostico.md` usam as coordenadas `qa.kit:qa-kit-*`, o `mavenLocal` restrito ao grupo `qa.kit` e o plugin com versão. Nenhuma menção a `.qa/kit`. A regra D2 do `QaBuild` continua valendo: a API do qa-kit só aparece nesse pack.

### reference-app

- **Quebra (só do exemplo):** os testes deixaram de usar o kit. Usam Testcontainers e Spring Boot direto, com o suporte da própria aplicação no módulo `apoio-de-teste` (`InfraDeTeste`, `@TesteIntegrado`, `@TesteFuncional`, `EventosKafka`), no padrão do pack `java-spring`. Classes e métodos de teste não mudaram de nome, e o resultado é o mesmo da rc.1 (106 testes, 87 passam, 18 falham pelos bugs plantados, 1 pulado). Como na rc.1, rodam com Testcontainers ou, sem Docker, com embedded (PostgreSQL zonky 17.12 e Kafka do `spring-kafka-test`); `-Pinfra=auto|containers|embedded` escolhe, `CI=true` força containers e `@SoComDocker` pula, com aviso, o que o embedded não reproduz.
- **Correção (suporte):** ler um tópico que o componente só cria ao publicar falhava com "Tópico sem partições"; o leitor agora espera até 30 s.
- **Novo:** o CI do repositório volta a rodar o `check` da aplicação, no job `app:testes`.

### Regras, packs e skills

- **Novo (quebra de comportamento do agente):** regra **T-28** e item **RV-28**: um teste que falha porque expõe um defeito **fica no `check`**; tirar (tag excluída, `@Disabled`, `assumeTrue`) só com exceção aprovada em `.qa/local/excecoes.md`. A N-06 e a `qa-automacao` citam a regra; antes a skill sugeria marcar o teste com `@Tag("defeito-<ID>")`, e o agente copiava a convenção do projeto de tirar essa tag do `check`.
- **Correção (quebra em relação às versões anteriores desta RC):** o pack `java-spring` volta a ensinar os **mesmos testes com Testcontainers ou embedded** (briefing, seção 7.2): um suporte pequeno no projeto escolhe o modo e o CI força containers. Saem o "sem Docker: pulado" e o "não construa um mecanismo de troca". Os packs `kafka`, `postgresql`, `mongodb` e `redis` foram alinhados; o `oracle` continua só Testcontainers. Exceção: suporte que o projeto já usa e que não tem embedded não é reescrito por causa de uma história.

### Benchmark

- **Novo:** `REAL-04` no gabarito: resultado de liquidação ausente ou desconhecido vira `REJECTED` e é publicado.
- **Novo:** `REAL-05` no gabarito: evento sem `eventId` (ou `SETTLED` sem `reason`), obrigatórios no contrato, é processado em vez de ir para a DLQ.
- **Quebra:** sobra um cenário de automação (`automacao-PAG-102`), agora sobre a reference-app sem o kit. O `-sem-kit` ficou redundante e saiu; o `-com-qa-kit` saiu e é pendência do projeto qa-kit.

### Documentação

- **Novo:** parágrafo de migração rc.1 → rc.2 no [07](docs/uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).
- **Quebra:** os guias de uso 00 a 05, 07 e 08 não usam mais `--perfil` nem `.qa/kit`. Nenhum passo exige o qa-kit: o build é do time ([03](docs/uso/03-componente-novo.md), [04](docs/uso/04-projeto-de-teste-do-ambiente-integrado.md)).
- **Novo:** `docs/referencia/kit.md` virou ponteiro para o qa-kit; as partes de lint e contratos do `ferramentas.md` e a de perfis, build-logic e catálogo do `perfis-e-packs.md` apontam para ele. A tabela de nomes provisórios continua em [perfis-e-packs](docs/referencia/perfis-e-packs.md#nomes-provisórios).
- **Novo:** notas nos ADRs 0004, 0009, 0010, 0014 e 0021.

### Pendências conhecidas

- As melhorias do qa-kit (etapas 4 e 5 do ADR-0021) passaram para o projeto dele: [próximos passos](docs/propostas/qa-kit-proximos-passos.md).
- Os templates de CI do framework e o job `app:testes` **não foram exercitados** num GitLab real.
- O `kit-evidence` continua em `framework/em-espera/` (o qa-kit rc.1 não o recebeu).

## [1.0.0-rc.1] - 2026-12-10

Primeira RC. O conteúdo é o que seria a 2.1.0: em relação à `arquivo/v2.0.0`, tudo é **novo** e compatível. O framework fica independente do kit de teste, ganha uma skill para componentes existentes e a aprovação do plano passa a valer na conversa. Nada é removido do time; a remoção do kit fica para a RC seguinte. Atualização: [07](docs/uso/07-manter-e-atualizar.md#vindo-de-antes-da-10).

### Versionamento antes da 1.0 ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md))

- **Quebra (só de numeração):** a 2.1.0 virou 1.0.0-rc.1, e as tags `v1.0.0` e `v2.0.0` viraram `arquivo/v1.0.0` e `arquivo/v2.0.0`. Quem estava numa versão arquivada segue o [guia 07](docs/uso/07-manter-e-atualizar.md#vindo-de-antes-da-10).
- **Novo:** o `QaSync` aceita pré-release (`--versao 1.0.0-rc.1`) com a precedência do semver (`1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0`). Recusa `v1.0.0` e metadado de build antes de clonar, com uma mensagem que diz o formato. O aviso de versão nova do `check` oferece primeiro a estável mais nova, só oferece RC a quem já está numa RC e ignora as tags `arquivo/*`.
- **Quebra:** na faixa `requer-publico` do overlay, uma pré-release só satisfaz se for exatamente a mínima (`^1.0.0-rc.1` recusa `1.0.0-rc.2`), e `^0.x` é recusada. Uma RC de outra MINOR também deixa de satisfazer (`^1.2` recusa `1.3.0-rc.1`).
- **Correção:** a T-20 deixa de citar números de versão antigos.
- **Nomes provisórios:** "lastro-qa", "qa-kit" e o grupo Maven ficam numa tabela só ([perfis-e-packs](docs/referencia/perfis-e-packs.md#nomes-provisórios)), para a revisão antes da 1.0.0 oficial.

### Componente existente ([ADR-0020](docs/adr/0020-redistribuicao-de-testes-entre-camadas.md))

- **Skill nova `qa-componente-existente`:** diagnostica um escopo de um componente existente e do seu projeto de uat (`<componente>-api-test`), mede a cobertura por camada, decide a camada de cada teste de uat (descer, dividir, manter, E2E, remover duplicado, a confirmar) e grava o diagnóstico em `qa/diagnosticos/` para aprovação, em lotes.
- **`QaInventario`** em `.qa/bin`: inventário dos testes por camada que a skill usa. O `QaSync` passa a instalar todo `.java` de `comum/bin`.
- **RV-06** no checklist de revisão: os testes seguem o plano ou o diagnóstico aprovado, e o teste de uat só sai depois de o substituto estar na branch principal.
- `qa-automacao` e `qa-refatoracao-testes` aceitam um lote de diagnóstico aprovado como plano.
- **Núcleo:** coluna "Modelo" na tabela das etapas (nível de modelo recomendado por skill).
- **qa-bench:** gabarito do tipo `componente-existente`; no cenário, `sem_ia` (ferramenta sem IA rodada na cópia antes do agente) e `entradas` por etapa (arquivos que só entram na cópia antes daquela etapa).

### Aprovação do plano na conversa ([ADR-0022](docs/adr/0022-aprovacao-local-do-plano.md))

- **N-01:** o desenvolvedor aprova o plano na conversa, e o agente grava o bloco `aprovacao` no plano (`modo`, `por`, `data`, `versao`). O MR só do plano deixa de ser obrigatório; quem preferir mantém o modo `mr`.
- **Gate do plano** (`qa:plano-aprovado`): lê o plano (ou o diagnóstico aprovado) na branch do próprio MR e exige `status: aprovado`; com o bloco `aprovacao`, exige também `por`, `data` e `versao` igual à do plano (plano alterado depois de aprovado falha). Plano da `arquivo/v2.0.0`, sem o bloco, passa só com o `status`. Com `QA_PLANO_NA_BRANCH_DE_DESTINO=sim`, lê na branch de destino, para o time que mantém o MR de plano.


### Framework independente do kit ([ADR-0021](docs/adr/0021-kit-de-qualidade-separado.md), etapa 1)

- **Núcleo, skills, exemplos e packs de tecnologia descrevem capacidades**, não a API do kit: infra compartilhada por JVM numa configuração comum, pulo visível sem Docker, leitor de eventos do projeto, prova de ausência com janela. As regras têm a mesma força.
- **Pack opcional `qa-kit`** (`padroes.md`, `diagnostico.md`): a forma de cada capacidade com o kit (`@UsesInfra`, `EventStreamTestSupport`, `FalhaDeRede`, `mutacaoAlterada`) e o diagnóstico das falhas dele. Instale-o só se o build do projeto usa o kit.
- **`qa-automacao`** passa a anotar, em `qa/contexto.md`, a linha "Suporte de teste", tirada do arquivo de build, e segue o pack desse suporte. O `kit/README.md` saiu das referências dela.
- **`QaBuild`** falha se a API do kit aparecer fora do pack `qa-kit` (regra D2).
- **qa-bench:** o campo `packs_adicionais` do cenário instala packs além dos do manifesto da referência. Há três cenários novos, `automacao-PAG-102*.yaml`, com os braços da validação.
- O kit, o `build-logic`, os perfis e o `--sem-kit` continuam nesta versão. A remoção fica para a RC seguinte (etapa 3).

## Antes da 1.0

Versões publicadas antes da decisão de sair em RCs ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md)). Os números abaixo são os originais. As tags `v2.0.0` e `v1.0.0` viraram `arquivo/v2.0.0` e `arquivo/v1.0.0` e saíram da fonte, então os comandos `--para 2.0.0` e `v2.0.0` destas seções não funcionam mais: para atualizar, use o [guia 07](docs/uso/07-manter-e-atualizar.md#vindo-de-antes-da-10). Quem tiver a tag `v1.0.0` antiga num clone local precisa apagá-la (`git tag -d v1.0.0`) antes de buscar a 1.0.0 oficial.

### 2.0.0 (`arquivo/v2.0.0`) - 2026-12-05

Revisão depois do primeiro uso num componente real. O objetivo é gastar menos créditos, gerar menos arquivos no repositório do time e produzir código de teste mais enxuto, **sem perder cobertura**. A versão é major porque há skills removidas, o plano mudou de caminho e o `kit-evidence` saiu da distribuição. Veja "Migração" abaixo.

#### Planejamento numa skill ([ADR-0018](docs/adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md))

- **`qa-planejar`** substitui `qa-analise-requisitos`, `qa-analise-risco`, `qa-estrategia-testes` e `qa-design-casos`. Ela faz as quatro etapas numa conversa e grava **um** arquivo, `qa/historias/<CHAVE>.md`. As checklists são as mesmas: ambiguidade, RS-01 a RS-16, PF-01 a PF-09, impacto × probabilidade, técnicas, camada e Zephyr.
- **Contexto vivo `qa/contexto.md`:** regras confirmadas, estados, índices, dependências e convenções de teste do projeto. É lido no início de toda tarefa de QA e atualizado só com conhecimento durável.
- **Granularidade por camada:** um cenário é uma entrada, um estado ou um fluxo diferente. Nas camadas funcional, de contrato e E2E, há **um teste e um caso do Zephyr por fluxo**, com todas as verificações; a coluna "Verifica" lista o que cada um confere. A camada de unidade continua granular.
- **Uma conversa por etapa:** planejar → automatizar (uma camada por conversa) → revisar. Está no núcleo e nas skills.
- **Núcleo enxuto** (de 11 KB para cerca de 9 KB): o detalhe foi para as skills, que só carregam quando usadas.

#### Código de teste enxuto ([ADR-0019](docs/adr/0019-codigo-de-teste-enxuto.md))

Regras novas:

- **T-23**, não reinventar: RestAssured, JsonUnit, AssertJ, Awaitility e WireMock. A lib que falta é adicionada.
- **T-24**, esperado vindo de uma fábrica reutilizável.
- **T-25**, a requisição esperada fica no stub, que casa pela chave do teste.
- **T-26**, Javadoc proporcional.
- **T-27**, granularidade por camada.

Regras revistas:

- **T-06**: o campo dinâmico é verificado dentro da comparação, com um matcher nomeado.
- **T-08**: verificar o efeito, não a chamada.
- **T-10**: classe de dependências por cenário.
- **T-19**: `@Tag` e IDs no `@DisplayName`.

Revisão da suíte: RV-21 a RV-24. Exemplos reescritos num domínio fictício de cotação de frete.

#### Evidência em espera ([ADR-0017](docs/adr/0017-evidencia-em-espera.md))

- Saíram da distribuição, guardados em `framework/em-espera/`: a skill `qa-evidencias`, a skill `qa-relatorio`, `kit-evidence`, `kit-evidence-tck`, o princípio `evidencias.md` e o schema. Vão voltar como biblioteca própria.
- Se o projeto já tem uma ferramenta de evidência ou de relatório, o agente segue o padrão dela. Se não tem, não escreve código de evidência (T-20).
- O job `qa:evidencias` saiu do template de CI. O gate `qa:plano-aprovado` reconhece `@Tag("<CHAVE>")` e o plano em `qa/historias/<CHAVE>.md`.

#### Migração de 1.0.0

1. Atualize com o `QaSync` para `v2.0.0`. As skills removidas somem de `.github/skills/` e `.claude/skills/`.
2. Planos antigos (`qa/historias/<CHAVE>/plano.md`) continuam valendo no gate e na `qa-automacao`. Planos novos usam o arquivo único.
3. Testes com `@QaEvidence`/`EvidenceRecorder` deixam de compilar sem o `kit-evidence`. Troque `@QaEvidence(historia = "X", ...)` por `@Tag("X")` com os IDs dos CAs no `@DisplayName`, e remova as chamadas ao gravador. Se o time ainda precisar do módulo, ele está em `framework/em-espera/` (veja o README de lá).

### 1.0.0 (`arquivo/v1.0.0`) - 2026-12-02

Primeira versão para o piloto (Fase 6), aprovada pelo mantenedor em 02/12/2026. Os times instalam pela tag `v1.0.0` ([docs/uso](docs/uso/README.md)). Os artefatos das histórias da aplicação de referência (`qa/historias/`) continuam marcados com a versão `0.1.0`, com que foram produzidos.

#### Núcleo, regras e conhecimento (Fase 2)

- Núcleo sempre presente no `AGENTS.md`.
- Regras de código de teste Java aplicadas por caminho.
- Princípios:
  - camadas de teste;
  - técnicas de design;
  - Zephyr;
  - rastreabilidade;
  - evidências;
  - garantias de confiança.
- Checklists:
  - riscos sistêmicos;
  - performance;
  - revisão da suíte (com severidade: parametrização que falta e camada errada sem outra cobertura são bloqueantes).
- Exemplos bons e ruins.
- Packs: `java-spring`, `rest-api`, `kafka`, `postgresql`, `oracle`, `mongodb`, `redis`.

#### Skills (Fase 4)

- As 10 skills do ciclo:
  - `qa-analise-requisitos`;
  - `qa-analise-risco`;
  - `qa-estrategia-testes`;
  - `qa-design-casos`;
  - `qa-automacao`;
  - `qa-evidencias`;
  - `qa-relatorio`;
  - `qa-revisao-suite`;
  - `qa-refatoracao-testes`;
  - `qa-mapa-sistema`.
- Todas foram validadas às cegas na aplicação de referência, com Opus e com Sonnet, por um executor separado de quem constrói.
- Os exemplos dentro das skills vêm de outro domínio, para não contaminar a validação.

#### Kit de teste (Fase 4)

- `kit-evidence`: modelo canônico de evidência ([ADR-0011](docs/adr/0011-modelo-de-evidencia.md)), integração com JUnit 5 e TestNG, e TCK.
- `kit-infra`:
  - Testcontainers × embedded, com o modo escolhido por `qa.infra.mode` ([ADR-0010](docs/adr/0010-testcontainers-e-embedded.md));
  - falha de rede (Toxiproxy);
  - `kit-postgresql`.
- `kit-kafka`: porta `EventStreamTestSupport` com TCK ([ADR-0009](docs/adr/0009-kafka-em-testes.md)).

#### Ferramentas e CI (Fase 4)

- `tools/test-lint`: lint estático das proibições da seção 6.9 do briefing.
- `tools/evidence`: validação de evidências e matriz de rastreabilidade plano × evidências.
- `tools/contracts`: contratos de eventos por JSON Schema e compatibilidade com a última tag. Campo opcional novo em objeto fechado é **erro** (CC-10).
- `tools/system-map`:
  - validação e renderização do mapa do sistema;
  - extrator do código (`ComponentFacts`);
  - regra de drift MAPA-008.
- Template de CI do GitLab, com os gates:
  - lint;
  - plano aprovado;
  - evidências;
  - contratos;
  - seleção de jornadas E2E pelo mapa.
- Mutação incremental: PIT só nas classes alteradas no MR.

#### Distribuição e adaptadores (Fase 5)

- `tools/qa-build`:
  - gera `dist/` para Copilot, Claude Code e Codex a partir da fonte única ([ADR-0001](docs/adr/0001-fonte-unica-e-adaptadores.md));
  - é determinístico e tem `--verificar` para o CI;
  - o build falha se o bloco do `AGENTS.md` passar de metade do limite do Codex.
- `tools/qa-sync`: CLI `init`, `update`, `check` e `diff`, com:
  - manifesto e lock com sha256;
  - blocos entre marcadores;
  - camada N3 (`.qa/local/`) intocada;
  - conflito que interrompe a gravação inteira;
  - validação de dependências entre packs;
  - complemento interno (overlay, [ADR-0005](docs/adr/0005-complemento-interno-overlay.md));
  - fonte por pasta local ou por tag git.
- **Perfis do `init`** (`api` e `projeto-de-teste`):
  - esqueleto de build com source sets por camada, `testFixtures`, kit e mutação;
  - build-logic e catálogo de versões gerenciados em `.qa/`;
  - o esqueleto só é criado em repositório sem build;
  - o `projeto-de-teste` usa Spring para a configuração por ambiente (`application-<ambiente>.yml`, escolhido por `-Pambiente`), com RestAssured, JsonUnit, validador de JSON Schema, Awaitility e o kit.
- **Repositório Maven trocável** (`qaMavenUrl`, `qaMavenUsuario`, `qaMavenSenha`, pelo `~/.gradle/gradle.properties` ou por `ORG_GRADLE_PROJECT_*` no CI): o kit, o build-logic, os perfis e as ferramentas trocam o Maven Central pelo proxy da empresa sem editar arquivo gerenciado.
- Propriedades `qa.infra.*` repassadas aos testes (imagens Docker e modo da infra por `-P`).
- Extras opcionais nos três agentes:
  - agent `qa-revisor`, só de leitura;
  - hook `QaGuard`, que bloqueia espera fixa em teste, salvo com exceção registrada.
- CI:
  - job `qa-framework:check` (drift) no template dos times;
  - template `qa-api-test.gitlab-ci.yml` para o projeto do ambiente integrado, e o job oculto `.qa-api-test-disparo` no template do componente, que dispara a suíte depois do deploy em uat;
  - CI do próprio framework (testes das ferramentas, `dist/` atualizado, kit).
- Bateria de validação contínua das skills ([ADR-0016](docs/adr/0016-validacao-continua-do-framework.md)):
  - gabarito em YAML;
  - checagem de pistas no framework;
  - executor headless com Claude Code.

#### Documentação de uso

- [docs/uso/](docs/uso/README.md): levar o framework para a empresa (o que levar, onde hospedar, rede), primeiro uso, componente existente, componente novo, projeto de teste do ambiente integrado, testes locais, ciclo da história, manter e atualizar, problemas comuns.

#### Corrigido

- O `qa:lint-testes` analisava o código do framework instalado em `.qa/` (o kit). Agora ignora esse caminho.
- No Windows, o `QaSync` com `--fonte` por URL (`https://...`) quebrava antes de clonar, porque tratava a URL como caminho. Agora a URL é reconhecida primeiro, e um teste instala por URL a partir de uma tag.

- A mutação incremental rodava os testes que o `check` exclui (quarentena, `expoe-bug-plantado`) e falhava por "suíte não verde". Agora recebe as mesmas tags excluídas.
- Avisos de depreciação do Gradle 10 no kit e no build-logic.
- Termos do gabarito que estavam nos exemplos do framework (8 pistas). Agora vêm de outro domínio, e a checagem de pistas fica sem erros.
- O N-04 só apontava `.qa/system-map/`. Agora cobre `system-map/` na raiz e o mapa de cada componente em repositório com vários componentes.

#### Limitações conhecidas (para o piloto)

- **Nenhum workflow foi executado no Copilot nem no Codex.** O que está provado:
  - os arquivos seguem a documentação oficial de 02/12/2026;
  - o `QaSync` os instala;
  - o plugin JetBrains da empresa lê o `AGENTS.md` e as skills.

  A primeira medição no Copilot é o primeiro passo do piloto.
- A bateria do ADR-0016 rodou só o spike (Haiku 1x, Sonnet 2x). Faltam N=3 no Sonnet e a execução do Opus, e a cota de 5 horas é o gargalo.
- A fonte git do `QaSync` e os jobs de CI não foram testados contra um GitLab real.
- Os hooks do Copilot estão em preview.
