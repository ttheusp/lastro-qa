# Experiência do dev: do primeiro uso à entrega de uma história

> Status: **proposta (30/11/2026)**, para validar com o mantenedor. A coluna "Existe hoje?" mostra o que já foi construído e o que depende das Fases 4 e 5. Os exemplos usam a aplicação de referência fictícia.

## Visão em uma tela

```mermaid
sequenceDiagram
  actor QA as QA / tech lead (uma vez)
  actor Dev as Dev do time
  participant Repo as Repo do componente
  participant IDE as IntelliJ + Copilot
  participant CI as GitLab CI
  QA->>Repo: java QaSync.java init → MR com os arquivos do framework
  Dev->>IDE: abre o projeto (AGENTS.md é lido sozinho)
  Dev->>IDE: /qa-analise-requisitos PAG-101
  IDE-->>Dev: ambiguidades + perguntas para o refinamento
  Dev->>IDE: /qa-analise-risco → /qa-estrategia-testes
  IDE-->>Dev: plano por camada (salvo no repo)
  Dev->>IDE: /qa-design-casos
  IDE-->>Dev: casos Gherkin + campos do Zephyr
  Dev->>CI: MR de plano (qa/historias/PAG-101)
  Dev->>Dev: ✋ A1+A2 aprovadas no MR de plano (ADR-0015) → casos no Zephyr
  Dev->>IDE: /qa-automacao
  IDE-->>Repo: testes em src/test, integrationTest, functionalTest
  Dev->>Repo: ./gradlew check (sem Docker → embedded)
  Dev->>CI: abre o MR
  CI-->>Dev: gates: drift, testes, contrato, mapa, mutação
  Dev->>IDE: /qa-revisao-suite
  IDE-->>Dev: relatório de revisão
  Dev->>Dev: ✋ code review humano (A3) → merge
  CI->>CI: deploy em uat → dispara <componente>-api-test e o E2E das jornadas afetadas
```

## Momento 0: instalar num componente que já existe (uma vez por componente, qualquer mantenedor)

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Baixar a CLI do repositório do framework no GitLab (link na página do framework) e rodar `java QaSync.java init --fonte <url do framework> --versao 1.0.0 --alvos copilot --packs java-spring,rest-api,kafka,postgresql` | Os arquivos do framework aparecem no repo: `AGENTS.md` (bloco gerenciado), skills `qa-*`, regras por caminho, `.qa/` | **Sim** (`tools/qa-sync/QaSync.java`, 02/12/2026; testado com fonte local, ainda não contra um GitLab real) |
| 2 | Escrever o fragmento do mapa: `/qa-mapa-sistema` no chat. A skill lê o código e propõe o `component.yaml` | `.qa/system-map/component.yaml` para revisão | **Sim** (skill `qa-mapa-sistema`, validada às cegas em 01/12/2026) |
| 3 | Adicionar ao `.gitlab-ci.yml` o `include:` do template do framework | Os gates passam a rodar no MR | Template: **sim** (`framework/ci/`). Include pela tag do GitLab: Fase 5 |
| 4 | Abrir o MR "Adota qa-framework 1.0.0" | O time revisa o que entrou | — |

**O dev não precisa instalar nada:** só JDK e Git, que já tem. O Docker é opcional (ADR-0010).

Se a automação existente usa **TestNG** ou outra organização de pastas, nada é migrado. O framework passa a valer para o código novo, e as melhorias no código antigo entram como sugestões da `qa-revisao-suite`.

## Momento 0b: componente que vai nascer

Dá para usar, e é o melhor caso: o framework entra **antes da primeira linha de código**, e a qualidade nasce junto. A diferença para um componente existente é que **ainda não há código para analisar**, então tudo parte das histórias e das definições técnicas.

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Criar o repositório e rodar `java QaSync.java init` com o perfil do tipo de componente (ex.: `--perfil api --packs java-spring,rest-api,kafka,postgresql`) | Arquivos do framework + **esqueleto de build** pronto: source sets `test`, `integrationTest` e `functionalTest`, `testFixtures`, kit, Testcontainers/embedded e PIT | **Sim** (Fase 5): `init --perfil api --componente <nome> --pacote <pacote>`. O build-logic e o catálogo de versões ficam em `.qa/` e são atualizados pelo `update`; o esqueleto é do time |
| 2 | **Mapa primeiro:** `/qa-mapa-sistema` com as definições técnicas do épico (que APIs expõe, que tópicos publica e consome, de que entidades é dono, quem mais escreve nelas) | `component.yaml` **antes do código**. O validador já aponta riscos (ex.: outro componente que escreve a mesma entidade) e lacunas para o refinamento | **Sim** (skill `qa-mapa-sistema`, modo "antes do código") |
| 3 | **Contrato primeiro:** escrever o OpenAPI e os JSON Schemas dos eventos a partir das histórias, com o rigor do pack `rest-api` | Contrato aprovado antes da implementação. Consumidores e produtor trabalham em paralelo contra ele | Verificador de contrato: **sim**. Lint de rigor: Fase 4 |
| 4 | Criar o **projeto do ambiente integrado** (Momento 0c) | Esqueleto pronto para receber os cenários de uat | Fase 4/5 |
| 5 | Seguir o ciclo normal por história (Momento 2). O plano da primeira história já define os testes de cada camada | Os testes nascem junto com o código | Fase 4 |

Para um componente novo, a análise de risco sai **mais forte**. Ela acontece no refinamento, quando mudar o desenho ainda é barato. Exemplo: o mapa mostra que outro componente também escreve o pagamento, e o time decide o controle de concorrência antes de codificar.

## Momento 0c: criar o projeto do ambiente integrado (`<componente>-api-test`)

O projeto separado roda em uat depois do deploy do componente (integração entre sistemas e funcional em uat). O nome segue o CoE: `<componente>-api-test`, ou `-bff-test` para BFF. Consumidores Kafka e batch também usam `-api-test`.

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Criar o repositório `<componente>-api-test` no mesmo grupo do componente | Repositório vazio | — |
| 2 | Rodar `java QaSync.java init --perfil projeto-de-teste --componente <componente> --pacote <pacote>` | Esqueleto: Gradle Kotlin DSL com Spring (`spring-boot-starter-test`: JUnit 5, AssertJ e configuração por ambiente), RestAssured, JsonUnit, validador de JSON Schema, Awaitility, `EventStreamTestSupport`, `EvidenceRecorder`. Um `application-<ambiente>.yml` por ambiente (`local` e `uat`), escolhido por `-Pambiente`, **sem segredos** (valores por variável de ambiente; Consul, Vault e bancos via o pack interno do overlay, ADR-0005). Mais `AGENTS.md` e skills. Passo a passo em [docs/uso/04](uso/04-projeto-de-teste-do-ambiente-integrado.md) | **Sim** (Fase 5). Mesmo formato do projeto E2E de referência (`reference-app/e2e-pagamentos`) |
| 3 | No `.gitlab-ci.yml` **do componente**, adicionar o job de disparo depois do deploy em uat (o template do framework traz o `trigger:` pronto) | Todo deploy do componente em uat roda a suíte do `-api-test` | Fase 4 |
| 4 | Abrir **os dois projetos no mesmo workspace do IntelliJ** (componente + `-api-test`) | O agente lê o plano aprovado em `qa/historias/` do componente e escreve os testes de uat no projeto certo | Fase 4 |
| 5 | Rodar `/qa-automacao` para os cenários marcados como "integração entre sistemas" ou "funcional (uat)" no plano | Testes de uat com massa própria, sem espera fixa e com evidência dos estados intermediários | Fase 4 |

Projeto de teste **já existente** (ex.: em TestNG): o passo 2 só instala os arquivos do framework (`AGENTS.md`, skills, regras). Se o repositório já tem build (Gradle ou Maven), o `init` não cria esqueleto nenhum e avisa: nada do build é alterado.

## Momento 1: primeiro uso na IDE (uma vez por dev, ~5 min)

1. Abrir o projeto no IntelliJ com o plugin do Copilot. **Não há configuração.** O Copilot lê o `AGENTS.md` sozinho, e as skills `qa-*` aparecem ao digitar `/` no chat.
2. **Teste de sanidade:** perguntar no chat "quais regras de QA você segue neste repositório?". A resposta tem que citar o qa-framework e os inegociáveis. Se não citar, a versão do plugin pode não ler o `AGENTS.md` (veja o modo de compatibilidade no ADR-0003).
3. **Opcional:** conectar o MCP do Jira (Atlassian Rovo) nas configurações do Copilot (*Settings > Tools > GitHub Copilot > MCP*), seguindo a documentação do plugin (a geração dessa configuração pelo `QaSync`, `mcp=sim` no ADR-0006, ainda não existe). Sem isso, o dev cola o texto da história no chat.

## Momento 2: uma história do começo ao fim (exemplo: PAG-101)

Onde ficam os artefatos e como o plano é aprovado: [ADR-0015](adr/0015-artefatos-de-qa-e-aprovacao-do-plano.md), que é uma proposta.

- A análise, os riscos e o plano ficam em `qa/historias/PAG-101/`, no repositório do componente.
- A aprovação (A1 + A2) acontece num **MR de plano**, aberto no refinamento técnico e aprovado por quem não é o autor:
  - hoje: o QA do time;
  - na transição: o tech lead ou outro dev, com o QA da vertical revisando por amostragem.
- Um resumo vai para a história no Jira, e os casos vão para o Zephyr depois do merge.

| # | O dev digita | O agente devolve | Aprovação | Existe hoje? |
|---|---|---|---|---|
| 1 | `/qa-analise-requisitos PAG-101` (ou cola a história) | Regras e CAs numerados (`REGRA-n`, `CA-n`), ambiguidades, lacunas, requisitos não funcionais esquecidos e **perguntas para o refinamento**, com quem deve responder | — (leva as perguntas ao PO) | **Sim** |
| 2 | `/qa-analise-risco` | Riscos do checklist RS e PF, cruzados com o **mapa do sistema** (ex.: "o status do pagamento também é alterado pelo payment-status-processor"), classificados por impacto × probabilidade | — | **Sim** |
| 3 | `/qa-estrategia-testes` | O plano: cada cenário com a camada, a técnica, a justificativa e a rastreabilidade | ✋ **A1, no MR de plano** (ADR-0015). O agente prepara o resumo para o Jira | **Sim** |
| 4 | `/qa-design-casos` | Casos Gherkin agrupados (regra do Zephyr), com título no padrão do CoE e os campos Crítico, Regressivo, Status, Stack, Tipo de teste e Funcionalidade | ✋ **A2, no mesmo MR de plano.** Depois do merge, o agente cria os casos no Zephyr via MCP (com confirmação) ou o dev cola. Status `candidato` (Regressivo = sim) ou `manual` | **Sim** |
| 5 | `/qa-automacao` | Os testes por camada nos source sets certos, com builders e factories, `@QaEvidence` e os padrões do pack | — | **Sim** (kit + skills `qa-automacao` e `qa-evidencias`) |
| 6 | `./gradlew check` | Roda unitário → integrado → funcional. **Sem Docker, o kit usa embedded automaticamente.** Evidências em `build/qa-evidences/` | — | **Sim** |
| 7 | Abre o MR | O CI roda os gates: arquivos do framework intactos, testes com Testcontainers, contrato estrito + diff de compatibilidade, mapa válido, mutação no código alterado | — | **Sim** (template `framework/ci/`; não testado num GitLab real) |
| 8 | `/qa-revisao-suite` | Relatório com os IDs (RV, T): cobertura de requisitos, mutantes sobreviventes, flakiness, performance da suíte | ✋ **A3: o code review humano aprova** | **Sim** |
| 9 | (depois do deploy em uat) | O projeto `<componente>-api-test` roda a integração entre sistemas. O E2E do domínio roda as jornadas afetadas | — | **E2E: sim** (projeto `e2e-pagamentos`, seleção de jornadas pelo mapa e template `qa-e2e`; não testado num GitLab real). Integração entre sistemas: não (sem uat) |
| 10 | `/qa-relatorio` | O relatório para negócio e auditoria, montado a partir da matriz de rastreabilidade e das evidências | — | **Sim** (skill `qa-relatorio` + `tools/evidence matrix`) |

## Momento 3: sem skills ou sem MCP

- **Sem MCP:** o dev cola a história. Todo o resto funciona igual.
- **Sem skills** (versão antiga do plugin ou política da empresa): o `AGENTS.md` traz o ciclo resumido. O dev pede em linguagem natural ("analise os requisitos desta história"), e o agente segue os passos do núcleo. A diferença é que os templates detalhados ficam menos acessíveis.

## Momento 4: manter

| Situação | O que fazer |
|---|---|
| Saiu uma versão nova do framework | `java .qa/bin/QaSync.java update`. O diff aparece no MR. O CI avisa quando a versão está desatualizada |
| O MR muda um tópico, um endpoint ou um estado | Atualizar o `component.yaml` no mesmo MR. O CI acusa o esquecimento (drift) |
| O time tem uma convenção própria | Registrar em `.qa/local/regras.md`. Ela vence os packs, mas não os inegociáveis |
| O time precisa desviar de um inegociável | Registrar em `.qa/local/excecoes.md`, com motivo, aprovador e validade |
| Automação existente em TestNG | Continua em TestNG. O agente revisa e estende sem migrar |

## O que o dev precisa saber × o que não precisa

- **Precisa:** os comandos `/qa-*`, os três pontos de aprovação (A1, A2, A3) e onde ficam os artefatos (`qa/historias/`).
- **Não precisa:** decorar regras, técnicas ou checklists. O agente aplica e cita os IDs. O dev aprende ao ler as justificativas.

## Decisões sobre a experiência

| Tema | Situação |
|---|---|
| Quem instala o framework num repositório | Qualquer mantenedor do repositório (resposta de 01/12/2026) |
| Onde ficam os artefatos e quem aprova o plano | Proposta no [ADR-0015](adr/0015-artefatos-de-qa-e-aprovacao-do-plano.md), aguardando aprovação |
