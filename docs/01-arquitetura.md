# Arquitetura do framework

> Status: **proposta da Fase 1, atualizada para a versão 2.0.0** (ADR-0017, ADR-0018 e ADR-0019). Cada decisão está justificada no ADR indicado. A pesquisa de base está em [docs/pesquisa/](pesquisa/).

## 1. Visão geral

O framework tem três partes, todas versionadas juntas neste repositório:

1. **Conhecimento:** princípios, padrões e checklists da seção 6, escritos como instruções para agentes.
2. **Workflows:** skills para as etapas do ciclo de qualidade (seção 11), com templates e pontos de aprovação. Desde a 2.0.0, as quatro etapas de planejamento são uma skill só ([ADR-0018](adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)).
3. **Kit:** código Java mínimo para o que o texto não resolve sozinho: a troca entre Testcontainers e embedded, a falha de rede, a porta de Kafka e a suíte de conformidade (TCK). A porta de evidência está em espera ([ADR-0017](adr/0017-evidencia-em-espera.md)).

Tudo nasce numa **fonte única neutra** (`framework/`). **Adaptadores** geram os arquivos no formato de cada agente (`dist/<agente>/`). Uma **CLI de sincronização** copia esses arquivos para o repositório de cada componente, na versão fixada por ele.

```mermaid
flowchart LR
  subgraph FW["Repositório do framework (público para a empresa, sem nada interno)"]
    SRC["framework/<br/>núcleo · packs · skills · templates · kit · schemas"]
    AD["adapters/<br/>copilot · claude · codex"]
    DIST["dist/&lt;agente&gt;/<br/>(gerado e versionado)"]
    SRC --> AD --> DIST
  end
  subgraph INT["Overlay interno (GitLab corporativo)"]
    OV["packs e adaptadores das libs internas<br/>mapas reais dos domínios"]
  end
  subgraph COMP["Repositório de um componente"]
    MAN[".qa/qa-framework.properties<br/>versão · alvos · packs"]
    FILES["AGENTS.md (bloco gerenciado)<br/>skills qa-* · regras por caminho<br/>.qa/bin · .qa/system-map"]
    LOCAL[".qa/local/ + conteúdo do time<br/>(camada do repositório)"]
  end
  DIST -- "QaSync (tag vX.Y.Z)" --> FILES
  OV -- "QaSync (2ª fonte)" --> FILES
  MAN -. define .-> FILES
  FILES --> AG["Copilot (IntelliJ / VS Code)<br/>Claude Code · Codex"]
  LOCAL --> AG
  MCP["MCP opcional<br/>Jira/Confluence · GitLab · Zephyr"] -.-> AG
```

## 2. Camadas e precedência ([ADR-0002](adr/0002-camadas-e-precedencia.md))

| Camada | Conteúdo | Onde fica no componente | Quem altera |
|---|---|---|---|
| **N1 – Núcleo corporativo** | Princípios da seção 6 e regras **inegociáveis** | Bloco gerenciado no `AGENTS.md`, skills `qa-*`, regras por caminho `qa-*` | Só o framework, via sync |
| **N2 – Packs** | Padrões por tecnologia ou domínio (java-spring, kafka, postgresql, rest-api…), incluindo os packs internos do overlay | Referências dentro das skills, regras por caminho do pack | Só o framework ou o overlay, via sync |
| **N3 – Repositório** | Convenções do time, exceções registradas, fragmento do mapa do sistema | Conteúdo fora do bloco gerenciado, `.qa/local/`, `.qa/system-map/component.yaml` | O time |

Regra de precedência, que vai escrita no núcleo:

1. Os **inegociáveis de N1** não podem ser relaxados. Um desvio só vale com uma exceção registrada em `.qa/local/excecoes.md`, e o agente cita essa exceção.
2. Fora dos inegociáveis, **o mais específico vence**: N3 > N2 > N1.
3. Se dois packs conflitam, o agente **para e pergunta**.

## 3. Mapeamento para os agentes ([ADR-0003](adr/0003-mapeamento-para-formatos-dos-agentes.md))

| Conteúdo canônico | Copilot (IntelliJ e VS Code) | Claude Code | Codex |
|---|---|---|---|
| Núcleo sempre presente (curto) | `AGENTS.md` (bloco gerenciado) | `CLAUDE.md` com `@AGENTS.md` | `AGENTS.md` |
| Regras por caminho | `.github/instructions/qa-*.instructions.md` | `.claude/rules/qa-*.md` | Versão resumida no núcleo |
| Workflows (skills) | Pasta escolhida pela regra de cobertura mínima (tabela no ADR-0003) | `.claude/skills/qa-*` | `.agents/skills/qa-*` |
| Conhecimento detalhado | `references/` de cada skill, carregado sob demanda | idem | idem |
| MCP (opcional) | `.mcp.json` (VS Code). No JetBrains, configuração do usuário | `.mcp.json` | `.codex/config.toml` |
| Custom agents e hooks | Extra opcional (Fase 5), nunca essencial | idem | idem |

**O essencial cabe no `AGENTS.md`.** Sem skills, o agente ainda conhece os inegociáveis, as camadas, as técnicas e os pontos de aprovação. As skills acrescentam o passo a passo e os templates.

## 4. Workflows (Fase 4, revistos na 2.0.0)

Cinco skills. Os nomes seguem a especificação Agent Skills: minúsculas, sem acento, com prefixo `qa-`. A tabela vem da seção 7 de [framework/nucleo/nucleo.md](../framework/nucleo/nucleo.md).

| # | Skill | Entrada | Saída | Aprovação humana |
|---|---|---|---|---|
| 1 | `qa-planejar` | História (via MCP ou colada), `qa/contexto.md`, mapa do sistema, código | `qa/historias/<CHAVE>.md`: itens, ambiguidades e perguntas, riscos (checklists RS e PF, impacto × probabilidade), cenários por camada com técnica, rastreabilidade e casos Gherkin para o Zephyr. Atualiza `qa/contexto.md` | **Sim: plano e casos, aprovados pelo desenvolvedor na conversa e registrados no arquivo (ADR-0022)** |
| 2 | `qa-automacao` | O plano aprovado | Código por camada, uma camada por vez | — |
| 3 | `qa-revisao-suite` | Diff ou suíte | Checklist de revisão (RV), cobertura de requisitos, mutação, performance da suíte, flakiness | **Sim: code review humano** |
| — | `qa-refatoracao-testes` | Testes existentes | Testes refatorados sem perder eficácia | **Sim** |
| — | `qa-mapa-sistema` | Código do componente | Fragmento do mapa criado ou atualizado ([ADR-0007](adr/0007-mapa-do-sistema.md)) | Revisão no MR |

**Uma conversa nova por etapa** (planejar → automatizar, uma camada por conversa → revisar): cada etapa lê o arquivo que a anterior produziu, e não o histórico da conversa ([ADR-0018](adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)).

**Contexto vivo:** `qa/contexto.md` guarda o conhecimento durável do componente (regras confirmadas, estados, índices, dependências, convenções de teste, riscos recorrentes, decisões). É lido no início de toda tarefa de QA (seção 6 do núcleo).

**Em espera:** as skills `qa-evidencias` e `qa-relatorio` saíram da distribuição ([ADR-0017](adr/0017-evidencia-em-espera.md), [framework/em-espera/](../framework/em-espera/README.md)).

A rastreabilidade (seção 6.5) atravessa todas as skills. Cada artefato carrega identificadores estáveis: `REGRA-n`, `CA-n`, `RISCO-n`, a técnica, a chave do Zephyr e o teste. No código, a ligação é `@Tag("<CHAVE>")` e os IDs dos CAs no começo do `@DisplayName` (regra T-19).

## 5. qa-kit: o código de qualidade, num projeto à parte ([ADR-0021](adr/0021-kit-de-qualidade-separado.md), [ADR-0009](adr/0009-kafka-em-testes.md), [ADR-0010](adr/0010-testcontainers-e-embedded.md))

O código de qualidade que não depende de IA **não mora mais neste repositório** (desde a 1.0.0-rc.2). Ele é o **qa-kit**, um projeto com versão e CI próprios, consumido pelo time como **dependência** (`qa.kit:qa-kit-*`, no `mavenLocal` enquanto não houver repositório de artefatos corporativo, [ADR-0024](adr/0024-versionamento-antes-da-1-0.md)):

- `@IntegrationTest`, `@FunctionalTest`, `@UsesInfra` e a troca `qa.infra.mode = auto | containers | embedded`, sem duplicar testes;
- a falha de rede (`FalhaDeRede`, Toxiproxy) para o PostgreSQL, só no modo containers;
- a porta `EventStreamTestSupport` (Kafka), com implementação pública e TCK;
- os plugins de Gradle (convenções de camada e a mutação incremental `mutacaoAlterada`), o lint de testes, a verificação de contratos e os perfis de projeto.

A regra de dependência é de mão única: **o lastro-qa não depende do qa-kit** (o `QaSync` não o instala) e **só o pack opcional `qa-kit` cita a API dele** (regra D2, verificada pelo `QaBuild --verificar`). A porta `EvidenceRecorder` (ADR-0011) está em espera ([ADR-0017](adr/0017-evidencia-em-espera.md)). Ponteiro para a documentação dele: [qa-kit](referencia/kit.md).

## 6. Distribuição pelo GitLab ([ADR-0004](adr/0004-distribuicao-e-sincronizacao-gitlab.md))

- O framework é versionado por **tags semver** no GitLab. O `dist/` de cada tag é o que vai para os times.
- A CLI é `java .qa/bin/QaSync.java init|update|check|diff`. Ela só precisa de JDK 21 e git, que todo dev Java já tem.
- O drift dos arquivos gerenciados se confere com `QaSync check`. O framework não distribui template de CI ([ADR-0026](adr/0026-sem-templates-de-ci.md)).

## 7. Complemento interno ([ADR-0005](adr/0005-complemento-interno-overlay.md))

Este repositório não contém nada interno (regra 2.8). O que é interno, como `<lib-kafka-interna>`, a lib do Zephyr, a lib de relatório, a nova lib de evidências, o `<plataforma-interna>` e os mapas reais, entra por um **overlay** num repositório do GitLab corporativo. O overlay implementa as **portas** do qa-kit, e os adaptadores precisam passar no **TCK** dele. Ele é produzido pelo mantenedor com o **Copilot em modo agente dentro da rede**, usando a skill de mantenedor `qa-complementar-framework`.

## 8. MCP ([ADR-0006](adr/0006-servidores-mcp.md))

- A ordem de adoção no piloto: **Atlassian Rovo MCP** (ler a história), depois **GitLab MCP** (MR, pipeline, artefatos, mapa central) e por último **SmartBear MCP para Zephyr** (criar casos depois da aprovação).
- Toda skill tem o caminho "sem MCP": o usuário cola o conteúdo.
- Escrita em sistema externo só acontece **depois de aprovação humana explícita** no próprio workflow.

## 9. Quality gates no CI (planejados)

> **Nota de 14/12/2026 ([ADR-0026](adr/0026-sem-templates-de-ci.md)):** o framework não distribui mais templates de CI. As linhas de drift, mapa e plano aprovado viraram verificações na máquina (`QaSync check`, `system-map validate`, `gate-plano`), e pô-las no pipeline é decisão do time. A tabela abaixo mostra onde cada verificação está hoje.

| Gate | Fase | Bloqueia? | Onde (14/12/2026) |
|---|---|---|---|
| Drift dos arquivos gerenciados | 5 | Na máquina | `QaSync check` (o job `qa-framework:check` saiu, ADR-0026) |
| Validação do mapa do sistema (schema + referências) | 3 | Na máquina | `system-map validate` (o job `qa:mapa-sistema` saiu, ADR-0026) |
| Validação de contrato no produtor e compatibilidade com a última tag | 4 | Sim | não há gate no framework; jobs `qa:contratos` e `qa:compat-contratos` do **template de CI do qa-kit** (opcional, regras CC) |
| Mutação incremental (PIT) no código alterado, com limite mínimo | 4 | A calibrar no piloto | tarefa `mutacaoAlterada` do build do time (ex.: a aplicação de referência) ou job `qa:mutacao` do template do qa-kit |
| Proibições da seção 6.9 detectáveis de forma estática (ex.: `Thread.sleep` em teste, teste sem asserção) | 4 | Sim | hook QaGuard no editor; o job `qa:lint-testes` só existe no template do qa-kit (opcional, regras QL) |
| Testes integrados sempre com Testcontainers no CI | 3 | Sim | job de testes do time com `CI=true` (ex.: `app:testes` da aplicação de referência) ou `qa:testes` do template do qa-kit |
| Evidência conforme o modelo + matriz de rastreabilidade | 4 | — | **Em espera** ([ADR-0017](adr/0017-evidencia-em-espera.md)): o job `qa:evidencias` saiu do template principal |
| Teste de história só com o plano aprovado (ADR-0015, ADR-0018) | 4 | Na máquina | `tools/evidence gate-plano` (o job `qa:plano-aprovado` saiu, ADR-0026): `@Tag("<CHAVE>")` exige `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`) aprovado |

Até a 1.0.0-rc.3, o template do framework (`qa-framework:check`, `qa:mapa-sistema`, `qa:plano-aprovado`) ficava em `framework/ci/`. Os demais gates de qualidade do código de teste são do pipeline do time (quem adota o qa-kit inclui o template dele). Como fazer as mesmas verificações hoje: [referência de CI](referencia/ci.md).

## 10. O que esta arquitetura não decide

- O texto das regras e dos exemplos, que é a Fase 2.
- O código da aplicação de referência, que é a Fase 3.
- Os limites numéricos dos gates (mutation score, tempo de suíte), que serão calibrados no piloto (Fase 6).
