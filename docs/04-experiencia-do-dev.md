# Experiência do dev: do primeiro uso à entrega de uma história

> Status: **proposta (30/11/2026), atualizada para a versão 2.0.0 (05/12/2026).** A coluna "Existe hoje?" mostra o que já foi construído. Os exemplos usam a aplicação de referência fictícia. O guia prático para o dev está em [docs/uso/00-guia-rapido.md](uso/00-guia-rapido.md).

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
  Dev->>IDE: conversa nova: /qa-planejar PAG-101
  IDE-->>Dev: qa/historias/PAG-101.md (análise, riscos, cenários, casos) + resumo com as perguntas
  Dev->>IDE: ✋ A1+A2: "aprovo" na conversa (ADR-0022)
  IDE-->>Repo: status aprovado e bloco aprovacao no arquivo → casos no Zephyr
  Dev->>IDE: conversa nova por camada: /qa-automacao PAG-101
  IDE-->>Repo: testes em src/test, integrationTest, functionalTest
  Dev->>Repo: ./gradlew check (sem Docker → embedded)
  Dev->>Repo: verificações na máquina: QaSync check, gate-plano, system-map validate
  Dev->>CI: abre o MR
  CI-->>Dev: pipeline do time: testes (contrato e mutação, com o qa-kit)
  Dev->>IDE: conversa nova: /qa-revisao-suite
  IDE-->>Dev: relatório de revisão
  Dev->>Dev: ✋ code review humano (A3) → merge
  CI->>CI: pipeline do time: deploy em uat → dispara <componente>-api-test e o E2E das jornadas afetadas
```

## Momento 0: instalar num componente que já existe (uma vez por componente, qualquer mantenedor)

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Baixar a CLI do repositório do framework no GitLab (link na página do framework) e rodar `java QaSync.java init --fonte <url do framework> --versao 2.0.0 --alvos copilot --packs java-spring,rest-api,kafka,postgresql` | Os arquivos do framework aparecem no repo: `AGENTS.md` (bloco gerenciado), skills `qa-*`, regras por caminho, `.qa/` | **Sim** (`tools/qa-sync/QaSync.java`, 02/12/2026; testado com fonte local, ainda não contra um GitLab real) |
| 2 | Escrever o fragmento do mapa: `/qa-mapa-sistema` no chat. A skill lê o código e propõe o `component.yaml` | `.qa/system-map/component.yaml` para revisão | **Sim** (skill `qa-mapa-sistema`, validada às cegas em 01/12/2026) |
| 3 | Rodar as verificações na máquina antes do push (`QaSync check`, `gate-plano`, `system-map validate`) | Drift do framework, plano aprovado e mapa conferidos | **Sim**. O template de CI saiu em 14/12/2026 ([ADR-0026](adr/0026-sem-templates-de-ci.md)) |
| 4 | Abrir o MR "Adota qa-framework 2.0.0" | O time revisa o que entrou | — |

**O dev não precisa instalar nada:** só JDK e Git, que já tem. O Docker é opcional (ADR-0010).

Se a automação existente usa **TestNG** ou outra organização de pastas, nada é migrado. O framework passa a valer para o código novo, e as melhorias no código antigo entram como sugestões da `qa-revisao-suite`.

## Momento 0b: componente que vai nascer

Dá para usar, e é o melhor caso: o framework entra **antes da primeira linha de código**, e a qualidade nasce junto. A diferença para um componente existente é que **ainda não há código para analisar**, então tudo parte das histórias e das definições técnicas.

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Criar o repositório com o projeto Spring do time e rodar `java QaSync.java init --packs java-spring,rest-api,kafka,postgresql` | Arquivos do framework. O build é do time: as camadas `test`, `integrationTest` e `functionalTest` e o suporte de teste seguem o pack `java-spring` (exemplo na aplicação de referência) | **Sim** (o framework não cria nem atualiza o build). Opcional: o esqueleto do perfil `api` do qa-kit |
| 2 | **Mapa primeiro:** `/qa-mapa-sistema` com as definições técnicas do épico (que APIs expõe, que tópicos publica e consome, de que entidades é dono, quem mais escreve nelas) | `component.yaml` **antes do código**. O validador já aponta riscos (ex.: outro componente que escreve a mesma entidade) e lacunas para o refinamento | **Sim** (skill `qa-mapa-sistema`, modo "antes do código") |
| 3 | **Contrato primeiro:** escrever o OpenAPI e os JSON Schemas dos eventos a partir das histórias, com o rigor do pack `rest-api` | Contrato aprovado antes da implementação. Consumidores e produtor trabalham em paralelo contra ele | Verificador de contrato: **não** no framework (o qa-kit, opcional, tem). Lint de rigor: não existe |
| 4 | Criar o **projeto do ambiente integrado** (Momento 0c) | Esqueleto pronto para receber os cenários de uat | Fase 4/5 |
| 5 | Seguir o ciclo normal por história (Momento 2). O plano da primeira história já define os testes de cada camada | Os testes nascem junto com o código | Fase 4 |

Para um componente novo, a análise de risco sai **mais forte**. Ela acontece no refinamento, quando mudar o desenho ainda é barato. Exemplo: o mapa mostra que outro componente também escreve o pagamento, e o time decide o controle de concorrência antes de codificar.

## Momento 0c: criar o projeto do ambiente integrado (`<componente>-api-test`)

O projeto separado roda em uat depois do deploy do componente (integração entre sistemas e funcional em uat). O nome segue o CoE: `<componente>-api-test`, ou `-bff-test` para BFF. Consumidores Kafka e batch também usam `-api-test`.

| Passo | O que fazer | Resultado | Existe hoje? |
|---|---|---|---|
| 1 | Criar o repositório `<componente>-api-test` no mesmo grupo do componente | Repositório vazio | — |
| 2 | Rodar `java QaSync.java init` (arquivos do framework) e criar o build do projeto de teste | Java 21 com JUnit 5, AssertJ, RestAssured, JsonUnit, validador de JSON Schema, Awaitility e cliente Kafka. Um arquivo de configuração por ambiente (`local` e `uat`), escolhido por parâmetro, **sem segredos** (valores por variável de ambiente; Consul, Vault e bancos via o pack interno do overlay, ADR-0005). Mais `AGENTS.md` e skills. Passo a passo em [docs/uso/04](uso/04-projeto-de-teste-do-ambiente-integrado.md) | **Sim** (manual; exemplo em `reference-app/e2e-pagamentos`). Opcional: o perfil `projeto-de-teste` do qa-kit |
| 3 | No `.gitlab-ci.yml` **do componente**, adicionar o job de disparo depois do deploy em uat (o time escreve o `trigger:`; exemplo no [guia 04](uso/04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat)) | Todo deploy do componente em uat roda a suíte do `-api-test` | Exemplo no guia; sem template ([ADR-0026](adr/0026-sem-templates-de-ci.md)) |
| 4 | Abrir **os dois projetos no mesmo workspace do IntelliJ** (componente + `-api-test`) | O agente lê o plano aprovado em `qa/historias/` do componente e escreve os testes de uat no projeto certo | Fase 4 |
| 5 | Rodar `/qa-automacao` para os cenários marcados como "integração entre sistemas" ou "funcional (uat)" no plano | Testes de uat com massa própria, sem espera fixa, com `@Tag` da história e os IDs dos CAs no `@DisplayName` | Fase 4 |

Projeto de teste **já existente** (ex.: em TestNG): o passo 2 é só o `init`, que instala os arquivos do framework (`AGENTS.md`, skills, regras) e não mexe no build.

## Momento 1: primeiro uso na IDE (uma vez por dev, ~5 min)

1. Abrir o projeto no IntelliJ com o plugin do Copilot. **Não há configuração.** O Copilot lê o `AGENTS.md` sozinho, e as skills `qa-*` aparecem ao digitar `/` no chat.
2. **Teste de sanidade:** perguntar no chat "quais regras de QA você segue neste repositório?". A resposta tem que citar o qa-framework e os inegociáveis. Se não citar, a versão do plugin pode não ler o `AGENTS.md` (veja o modo de compatibilidade no ADR-0003).
3. **Opcional:** conectar o MCP do Jira (Atlassian Rovo) nas configurações do Copilot (*Settings > Tools > GitHub Copilot > MCP*), seguindo a documentação do plugin (a geração dessa configuração pelo `QaSync`, `mcp=sim` no ADR-0006, ainda não existe). Sem isso, o dev cola o texto da história no chat.

## Momento 2: uma história do começo ao fim (exemplo: PAG-101)

Onde ficam os artefatos e como o plano é aprovado: [ADR-0015](adr/0015-artefatos-de-qa-e-aprovacao-do-plano.md), revisto pelo [ADR-0018](adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md) na localização.

- A análise, os riscos, os cenários e os casos ficam num arquivo só, `qa/historias/PAG-101.md`, no repositório do componente. O conhecimento que vale para as próximas histórias vai para `qa/contexto.md`.
- **Uma conversa nova por etapa:** planejar, automatizar (uma camada por conversa) e revisar. O arquivo da história leva o contexto de uma etapa para a outra.
- A aprovação (A1 + A2) é do desenvolvedor, **na conversa com o agente** ([ADR-0022](adr/0022-aprovacao-local-do-plano.md)). O agente grava no arquivo quem aprovou, quando e qual versão, e o plano vai no mesmo MR dos testes, onde o revisor o vê junto com o código. O time que quiser uma segunda pessoa antes do código continua livre para abrir um MR só com o plano.
- Um resumo vai para a história no Jira, e os casos vão para o Zephyr depois da aprovação.

| # | O dev digita | O agente devolve | Aprovação | Existe hoje? |
|---|---|---|---|---|
| 1 | Conversa nova: `/qa-planejar PAG-101` (ou cola a história) | Um arquivo, `qa/historias/PAG-101.md`: regras e CAs numerados (`REGRA-n`, `CA-n`), ambiguidades, lacunas e **perguntas para o refinamento**; riscos do checklist RS e PF cruzados com o **mapa do sistema** (ex.: "o status do pagamento também é alterado pelo payment-status-processor"), por impacto × probabilidade; cenários por camada com técnica e rastreabilidade; casos Gherkin agrupados para o Zephyr, com os campos Crítico, Regressivo, Status, Stack, Tipo de teste e Funcionalidade. No chat, só o resumo | ✋ **A1 e A2, na conversa** (ADR-0022). Depois da aprovação, o agente cria os casos no Zephyr via MCP (com confirmação) ou o dev cola | **Sim** (skill `qa-planejar`, 2.0.0) |
| 2 | Conversa nova por camada: `/qa-automacao PAG-101` | Os testes da camada nos source sets certos, com factories, fábrica de esperados, classe de dependências, `@Tag("PAG-101")` e os IDs no `@DisplayName` | — | **Sim** (kit + skill `qa-automacao`) |
| 3 | `./gradlew check` | Roda unitário → integrado → funcional. **Sem Docker, o kit usa embedded automaticamente** | — | **Sim** |
| 4 | Abre o MR | O CI roda o que o time pôs no pipeline: testes com Testcontainers e, com o qa-kit, contrato e mutação. Drift do framework, mapa e plano aprovado são conferidos na máquina antes do push | — | Template do framework: **não** ([ADR-0026](adr/0026-sem-templates-de-ci.md)) |
| 5 | Conversa nova: `/qa-revisao-suite` | Relatório com os IDs (RV, T): cobertura de requisitos, mutantes sobreviventes, flakiness, performance da suíte | ✋ **A3: o code review humano aprova** | **Sim** |
| 6 | (depois do deploy em uat) | O projeto `<componente>-api-test` roda a integração entre sistemas. O E2E do domínio roda as jornadas afetadas | — | **E2E: sim** (projeto `e2e-pagamentos`, seleção de jornadas pelo mapa com `system-map jornadas`; o disparo é do time). Integração entre sistemas: não (sem uat) |
| — | Relatório para negócio e auditoria | **Em espera** ([ADR-0017](adr/0017-evidencia-em-espera.md)): a skill `qa-relatorio` e a matriz voltam com a biblioteca de evidência. Até lá, a prova de execução é o relatório do JUnit do `qa:testes` | — | Em espera |

## Momento 3: sem skills ou sem MCP

- **Sem MCP:** o dev cola a história. Todo o resto funciona igual.
- **Sem skills** (versão antiga do plugin ou política da empresa): o `AGENTS.md` traz o ciclo resumido. O dev pede em linguagem natural ("planeje os testes desta história com o qa-framework"), e o agente segue os passos do núcleo. A diferença é que os templates detalhados ficam menos acessíveis.

## Momento 4: manter

| Situação | O que fazer |
|---|---|
| Saiu uma versão nova do framework | `java .qa/bin/QaSync.java update`. O diff aparece no MR. O `QaSync check` avisa quando a versão está desatualizada |
| O MR muda um tópico, um endpoint ou um estado | Atualizar o `component.yaml` no mesmo MR. O `system-map validate`, rodado na máquina, acusa o esquecimento (drift) |
| O time tem uma convenção própria | Registrar em `.qa/local/regras.md`. Ela vence os packs, mas não os inegociáveis |
| O time precisa desviar de um inegociável | Registrar em `.qa/local/excecoes.md`, com motivo, aprovador e validade |
| Automação existente em TestNG | Continua em TestNG. O agente revisa e estende sem migrar |

## O que o dev precisa saber × o que não precisa

- **Precisa:** os comandos `/qa-*`, os três pontos de aprovação (A1, A2, A3), onde ficam os artefatos (`qa/historias/<CHAVE>.md` e `qa/contexto.md`) e que cada etapa começa numa conversa nova.
- **Não precisa:** decorar regras, técnicas ou checklists. O agente aplica e cita os IDs. O dev aprende ao ler as justificativas.

## Decisões sobre a experiência

| Tema | Situação |
|---|---|
| Quem instala o framework num repositório | Qualquer mantenedor do repositório (resposta de 01/12/2026) |
| Onde ficam os artefatos e quem aprova o plano | [ADR-0015](adr/0015-artefatos-de-qa-e-aprovacao-do-plano.md) (rito do MR de plano; status do ADR: proposto), revisto pelo [ADR-0018](adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md) (um arquivo por história e `qa/contexto.md`) |
