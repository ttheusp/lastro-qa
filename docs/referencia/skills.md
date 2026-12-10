# Skills

As skills da 1.0.0-rc.1. Cada uma é uma pasta com `SKILL.md` (as instruções), `references/` (o que ela lê sob demanda) e, em algumas, `assets/` (modelos). A fonte fica em `framework/skills/<skill>/`; o QaBuild copia as referências de `framework/conhecimento/` e dos packs para dentro de cada skill no `dist/`.

| Skill | Etapa | Entrada | Saída | Aprovação humana |
|---|---|---|---|---|
| [`qa-planejar`](#qa-planejar) | Planejar | História, `qa/contexto.md`, mapa, código | `qa/historias/<CHAVE>.md` e `qa/contexto.md` | **Sim**: MR de plano (N-01) |
| [`qa-automacao`](#qa-automacao) | Automatizar, uma camada por vez | O plano aprovado | Testes; o plano e o contexto atualizados | Na revisão do MR |
| [`qa-revisao-suite`](#qa-revisao-suite) | Revisar | O MR, um módulo ou uma pasta | Relatório de achados | **Sim**: a aprovação é humana (N-09) |
| [`qa-refatoracao-testes`](#qa-refatoracao-testes) | Fora do ciclo | Testes existentes | Testes mais fortes, sem perder eficácia | **Sim**: o plano de refatoração, antes de mexer |
| [`qa-mapa-sistema`](#qa-mapa-sistema) | Fora do ciclo (antes do planejar, se não há mapa) | Código, configuração, contratos | `.qa/system-map/component.yaml` | Na revisão do MR |

**Uma conversa nova por etapa** ([ADR-0018](../adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)). Cada etapa lê o arquivo que a anterior gravou, não o histórico. O [guia rápido](../uso/00-guia-rapido.md) traz os prompts; o [ciclo da história](../uso/06-ciclo-da-historia.md), o passo a passo.

**Onde ficam no repositório do time:** `.claude/skills/` (Claude Code e, quando instalado junto, também o Copilot), `.github/skills/` (Copilot sozinho) e `.agents/skills/` (Codex). Sem a skill disponível no chat, o agente lê o `SKILL.md` da pasta e segue o mesmo passo (núcleo, seção 7).

## Tamanho e custo

O que a skill carrega pesa no contexto e, no Copilot, em créditos. O `SKILL.md` é lido sempre que a skill roda; as referências, só quando a seção pede.

| Skill | `SKILL.md` | Skill inteira (com referências, sem packs) |
|---|---|---|
| `qa-planejar` | 20.180 bytes | 59.468 bytes |
| `qa-automacao` | 8.658 bytes | 48.901 bytes |
| `qa-revisao-suite` | 7.352 bytes | 51.868 bytes |
| `qa-refatoracao-testes` | 6.937 bytes | 41.465 bytes |
| `qa-mapa-sistema` | 12.030 bytes | 44.809 bytes |

Medido em `dist/claude/base/.claude/skills/` da `arquivo/v2.0.0`. Os packs acrescentam `references/pack-<pack>-*.md`. O bloco do núcleo no `AGENTS.md` (`dist/comum/nucleo/AGENTS.bloco.md`) tem 8.877 bytes e vai em toda conversa.

## qa-planejar

**Quando usar:** analisar ou refinar uma história, levantar riscos, montar o plano ou a estratégia de testes, escrever os casos. Não escreve código de teste.

**O que faz**, numa conversa só:

1. **Itens da história:** numera `REGRA-n`, `CA-n` e `DT-n` e registra o escopo (o que muda e o que fica fora).
2. **Ambiguidades, lacunas e requisitos não funcionais:** `AMB-n` (com as leituras possíveis), `LAC-n`, `RNF-n` e as perguntas `P-n`, com para quem e uma sugestão.
3. **Riscos sistêmicos e de performance:** uma linha para **cada** RS-01 a RS-16 e PF-01 a PF-09 (sim, não ou não sei), sempre com a fonte (`mapa`, `código`, `história`, `contexto` ou `suposição`). Garantia (idempotência, lock, ordem, retry, timeout) só vale como "não há risco" com prova no mapa ou no código. Cada `RISCO-n` tem impacto × probabilidade.
4. **Cenários por camada:** técnica explícita para cada um; a camada mais baixa em que o risco aparece; toda camada pertinente tem cenário ou justificativa; jornada crítica tem E2E. Pergunta sem resposta vira "a confirmar (P-n)", nunca um resultado escolhido.
5. **Casos do Zephyr** em Gherkin: um caso por fluxo, variações como steps. Unitários e integrados não viram caso (suposição a confirmar). O campo Stack também é suposição a confirmar.
6. **Grava** `qa/historias/<CHAVE>.md` com `status: em-aprovacao` e atualiza `qa/contexto.md` só com conhecimento durável.
7. **Apresenta só o resumo** no chat e pede a aprovação.

**Replanejar:** rodar de novo com as respostas atualiza o mesmo arquivo. Se ele estava `aprovado`, a `versao` sobe e o `status` volta para `em-aprovacao`.

**O que lê:** a história (pelo MCP do Jira, por arquivo ou colada), `qa/contexto.md`, o mapa do sistema, o código que a história toca (por busca dirigida). Referências, só na seção que pede: `riscos-sistemicos.md` e `performance.md` (seção 3), `tecnicas-de-design.md` e `escolha-de-camada.md` (seção 4), `zephyr-gherkin.md` (seção 5), `rastreabilidade.md` e `garantias-de-confianca.md` (só em dúvida), e o `pack-*` da tecnologia que a história toca.

**Modelos:** `assets/historia-template.md` (o arquivo da história) e `assets/contexto-template.md`.

**Riscos:** é a skill mais pesada. História grande, mapa extenso e muitos packs enchem o contexto; abra sempre numa conversa nova. A qualidade das perguntas depende do mapa: sem ele, RS-01, RS-04 e RS-05 viram perguntas ao time. A validação às cegas da `qa-planejar` ainda não está registrada no [ADR-0018](../adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md#validação).

**Fonte:** `framework/skills/qa-planejar/`.

## qa-automacao

**Quando usar:** automatizar os testes de uma história a partir do plano aprovado, de preferência uma camada por conversa ("só os testes unitários").

**O que faz:**

1. **Pré-condição (N-01):** lê `qa/historias/<CHAVE>.md` (ou o formato antigo). Se o `status` não é `aprovado`, **para** e pede o link do MR de plano. Cenário "a confirmar" não é automatizado.
2. **Conhece o projeto:** lê a seção "Convenções de teste do projeto" do `qa/contexto.md`; reutiliza o suporte que existe; biblioteca que falta entra pelo catálogo, no mesmo MR (T-23).
3. **Escreve cada teste:** `deve<Resultado>Quando<Condição>`, `@DisplayName` começando pelos IDs, `@Tag("<CHAVE>")` (T-19), AAA, massa por factory com IDs únicos, stubs numa classe de dependências, asserção do JSON inteiro, Awaitility ou `EventStreamTestSupport` no assíncrono, parametrização das variações. Sem código de evidência, a não ser o da ferramenta que o projeto já usa (T-20). Sem Javadoc no método de teste (T-26).
4. **Roda e trata as falhas (N-06):** erro no teste é corrigido e explicado; erro no código **não** muda o teste, vira defeito reportado (com `@Tag("defeito-<ID>")` se o time decidir não corrigir no mesmo MR); dúvida de regra, para e pergunta.
5. **Entrega:** resumo por camada, defeitos, pendências; atualiza o plano (status dos casos e `Classe#metodo`) e o `qa/contexto.md`.

**O que lê:** o plano, o `qa/contexto.md`, as regras `codigo-de-teste-java`, os exemplos 01 a 07, `escolha-de-camada.md`, o `kit-readme.md` e os `pack-*`.

**Riscos:** o agente pode querer "ajustar" o esperado quando o teste falha; a skill proíbe, mas a revisão do MR confirma. Rodar o integrado sem Docker usa o embedded, que diverge do real nos pontos listados nos `divergencias-embedded.md` dos packs.

**Fonte:** `framework/skills/qa-automacao/SKILL.md`.

## qa-revisao-suite

**Quando usar:** code review de testes: um MR, um módulo ou uma pasta.

**O que faz:** lê cada teste com o código que ele testa, procura o que o teste **não** verifica e percorre os cenários obrigatórios por tecnologia. Classifica cada achado:

| Severidade | Quando |
|---|---|
| **bloqueante** | Viola N-05 ou N-06, dá falsa confiança, deixa risco alto sem teste, parametrização que falta (T-17) ou camada errada que deixa um risco descoberto |
| **importante** | Reduz a confiança ou a manutenibilidade |
| **sugestão** | Legibilidade ou organização |

Com relatório do PIT, lista os mutantes sobreviventes e a asserção que os mataria. Aponta problemas de performance da suíte (Spring no unitário, variação de contexto, infra por classe). Entrega resumo, tabela de achados (severidade, RV + T, arquivo:linha, correção), cobertura de requisitos (com plano), o que falta testar e as perguntas. **Não aprova** a suíte (N-09).

**Projeto em TestNG:** aplica as mesmas regras pela tabela de equivalência e não sugere migrar como correção.

**O que lê:** o diff (MCP do GitLab ou `git diff`), o plano da história se houver, o mapa, o checklist `revisao-suite.md` (RV-01 a RV-44), `riscos-sistemicos.md`, `escolha-de-camada.md` e os exemplos 01 a 06.

**Agente `qa-revisor`** (extra `agentes`): roda esta skill sem permissão de alterar nada. Fonte: `framework/extras/agentes/qa-revisor.md`.

**Riscos:** MR grande gera relatório longo e caro; revise por módulo. Sem plano, a cobertura de requisitos fica de fora.

**Fonte:** `framework/skills/qa-revisao-suite/SKILL.md`.

## qa-refatoracao-testes

**Quando usar:** refatorar, limpar ou padronizar testes existentes, ou aplicar os achados de uma revisão.

**O que faz:**

1. **Antes de mexer:** diagnóstico (achados da revisão), linha de base (o que passa, o que falha, o mutation score) e um **plano de refatoração** em três grupos (forma, força, camada), que o humano aprova.
2. **Regras:** mantém o framework de teste (TestNG continua TestNG); uma intenção por passo; **nunca enfraquece uma asserção**. Asserção nova que falha é achado: defeito (`@Tag("defeito-<ID>")`) ou pergunta. Comportamento duvidoso fica executável com `@Tag("a-confirmar")`. Camada errada vira teste novo no integrado ou funcional, sem apagar o antigo antes.
3. **Depois:** compara com a linha de base; com PIT, o mutation score não pode cair.

**O que lê:** `revisao-suite.md`, `escolha-de-camada.md` e os exemplos 01 a 05.

**Riscos:** uma refatoração "de forma" pode esconder uma perda de força; por isso a ordem forma → força e a comparação com a linha de base.

**Fonte:** `framework/skills/qa-refatoracao-testes/SKILL.md`.

## qa-mapa-sistema

**Quando usar:** criar ou atualizar o fragmento do mapa do sistema de um componente; quando um MR muda tópicos, endpoints, entidades ou estados; antes de planejar num componente sem mapa.

**O que faz:**

1. Escolhe o modo: **criar** (não há `component.yaml`), **atualizar** (o código mudou) ou **antes do código** (só as definições técnicas).
2. Levanta os fatos com evidência (`arquivo:linha`): endpoints, clients HTTP (timeout e retries), tópicos consumidos e produzidos, stores e entidades, índices e consultas, jobs, estados e transições, e as condições (`guard`) das transições conferidas contra as histórias.
3. Declara a semântica (concorrência, idempotência, ordem, retries, timeouts) **só com prova**; o resto fica `unknown`.
4. Escreve o `component.yaml` e roda o validador ([system-map](ferramentas.md#system-map)).
5. Entrega o arquivo, o inventário de fatos, a tabela de semântica com a prova, a saída do validador e as divergências. Cada RISCO e LACUNA vira pergunta.

**O que lê:** o código, a configuração, `contracts/`, o snapshot do domínio (`.qa/system-map/dominio/` ou `system-map/`), `formato-do-mapa.md`, `riscos-sistemicos.md` e o `system-map.schema.json`. Modelo: `assets/component-template.yaml`.

**Riscos:** semântica declarada sem prova dá falsa segurança à `qa-planejar`; o validador acusa `unknown` (MAPA-007), mas não um valor errado.

**Fonte:** `framework/skills/qa-mapa-sistema/`. Formato do mapa: [docs/03](../03-mapa-do-sistema.md).

## qa-componente-existente

**Quando usar:** num componente que já existe, com testes e um projeto de uat (`<componente>-api-test`), para decidir onde cada teste deve morar antes de escrever teste novo ([ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md)).

**O que faz:** parte do inventário de testes por camada (`QaInventario`, em `.qa/bin`), levanta os comportamentos a partir do código e dos testes, aplica os checklists de risco e decide a camada de cada teste de uat (descer, dividir, manter, E2E, remover duplicado, a confirmar). Propõe os cenários que faltam e as perguntas, e grava tudo em `qa/diagnosticos/<componente>.md` para aprovação na conversa (N-01). Depois, cada lote aprovado vai para a `qa-refatoracao-testes` e a `qa-automacao`.

**Fonte:** `framework/skills/qa-componente-existente/`. Ferramenta: [QaInventario](ferramentas.md).

## Skills que saíram na `arquivo/v2.0.0`

`qa-analise-requisitos`, `qa-analise-risco`, `qa-estrategia-testes` e `qa-design-casos` viraram a `qa-planejar`. `qa-evidencias` e `qa-relatorio` estão em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md), [framework/em-espera/](../../framework/em-espera/README.md)). Migração: [07](../uso/07-manter-e-atualizar.md#vindo-de-antes-da-10).
