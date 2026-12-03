# 0003 – Mapeamento para os formatos dos agentes e carregamento sob demanda

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 8.2 e 8.4. Base: [pesquisa de 30/11/2026](../pesquisa/2026-11-30-formatos-de-agentes.md)

## Contexto

Fatos que determinam a decisão:

- **`AGENTS.md` é lido por todos os alvos:** Copilot no VS Code, Copilot no JetBrains (desde mar/2026), Codex e Claude Code. No Claude Code, a leitura nativa só acontece se não houver `CLAUDE.md`. A doc recomenda um `CLAUDE.md` com `@AGENTS.md`. O Codex limita o total a **32 KiB**.
- **Skills:** o Copilot lê `.github/skills/`, `.claude/skills/` e `.agents/skills/`. O Claude Code só lê `.claude/skills/`. O Codex só lê `.agents/skills/`. No JetBrains, as skills estão em GA desde jun/2026.
- **Prompt files:** no VS Code, só rodam no harness Local, que está deprecated (remoção em fev/2027), e a doc manda converter para skills. No Codex, os custom prompts estão deprecated.
- **Regras por caminho:** existem no Copilot (`.instructions.md` + `applyTo`) e no Claude Code (`.claude/rules` + `paths`). O Codex não tem um equivalente que funcione com o cwd na raiz.
- **Requisito 8.2:** o essencial precisa funcionar só com o arquivo de instruções do repositório. Skills e agents são um extra.

## Opções

**Para o núcleo sempre presente:**

1. **`.github/copilot-instructions.md`:** é o suporte mais antigo no Copilot, mas não serve para Codex nem Claude. Para atender esses dois seria preciso duplicar o conteúdo em `AGENTS.md`, e o Copilot leria as duas cópias.
2. **`AGENTS.md` (bloco gerenciado):** serve para todos os alvos com um arquivo só. O risco é um plugin JetBrains anterior a mar/2026.

**Para os workflows:**

1. **Prompt files:** estão em extinção no VS Code e no Codex.
2. **Skills (Agent Skills):** padrão aberto, carregamento progressivo, invocáveis por `/nome` em todos os alvos.

## Decisão

1. **Núcleo em `AGENTS.md`**, dentro de `<!-- qa-framework:begin/end -->`. Meta: no máximo ~150 linhas e ~10 KB, para sobrar espaço do orçamento de 32 KiB do Codex para o conteúdo do time.
   - O núcleo contém: o propósito, os inegociáveis, a regra de precedência, as camadas de teste e a escolha da camada, as técnicas (só os nomes), os pontos de aprovação, o protocolo de suposições e perguntas e um **roteamento** ("para analisar uma história, use `qa-analise-requisitos`…"). Ele precisa funcionar sozinho.
   - **Claude Code:** `CLAUDE.md` com `@AGENTS.md` e um bloco gerenciado curto.
   - **Modo de compatibilidade:** `copilot.instrucoes=copilot-instructions` grava o núcleo em `.github/copilot-instructions.md`, para plugins do Copilot sem suporte a `AGENTS.md`. Esse arquivo não é gerado no modo padrão e, se existir, pertence ao time (N3).
2. **Regras por caminho** (ex.: código de teste Java) geram `.github/instructions/qa-<id>.instructions.md` (`applyTo`) e `.claude/rules/qa-<id>.md` (`paths`). Para o Codex, um resumo de cada regra vai para o núcleo.
3. **Workflows são skills `qa-*`.** Prompt files não são gerados. A pasta segue a **regra de cobertura mínima** (uma cópia que o maior número de alvos lê):

   | Alvos ativos | Pasta(s) gerada(s) | Quem lê |
   |---|---|---|
   | `copilot` | `.github/skills/` | Copilot (todas as IDEs) |
   | `copilot`, `claude` | `.claude/skills/` | Copilot e Claude Code |
   | `copilot`, `codex` | `.agents/skills/` | Copilot e Codex |
   | `copilot`, `claude`, `codex` | `.claude/skills/` + `.agents/skills/` | O Copilot vê duas cópias idênticas (validar na Fase 5) |

4. **O conhecimento detalhado** (checklists, técnicas, exemplos bons e ruins) vai para `references/` de cada skill e é copiado no build. Ele só é carregado quando a skill é usada. O SKILL.md fica abaixo de 500 linhas, como a especificação recomenda.
5. **Custom agents e hooks** ficam como extras da Fase 5. Exemplos: um agent `qa-revisor` sem ferramentas de escrita, e hooks de guarda contra `Thread.sleep` em teste. **Nada essencial depende deles.**
6. **Nomes:** prefixo `qa-`, kebab-case sem acento (o `name` da especificação aceita só `a-z0-9-`). As descrições das skills são escritas para disparar a seleção automática ("Use quando…").

## Implementação dos extras (Fase 5, 02/12/2026)

Formatos conferidos na documentação oficial em 02/12/2026 (VS Code, Claude Code e Codex; a doc do Codex mudou para learn.chatgpt.com). Os extras são **opcionais**: o manifesto escolhe com `extras=` (padrão: `agentes`).

| Extra | Copilot | Claude Code | Codex |
|---|---|---|---|
| Agent `qa-revisor` (só leitura) | `.github/agents/qa-revisor.agent.md`, `tools: ['read', 'search']` | `.claude/agents/qa-revisor.md`, `tools: Read, Glob, Grep` | `.codex/agents/qa-revisor.toml`. O Codex não restringe ferramentas no agente: o "só leitura" é só instrução |
| Hook contra espera fixa em teste (T-14) | `.github/hooks/qa-framework.json` (`preToolUse`), gerenciado. **Preview** no VS Code; exige pasta confiável | `.claude/settings.json` (`PreToolUse`, `Edit\|Write\|MultiEdit`). É arquivo do time: o sync só cria se não existir; senão, o `check` avisa o trecho a acrescentar | `.codex/hooks.json` (`PreToolUse`, `apply_patch\|Edit\|Write`), mesma regra do Claude. Só roda em projeto confiável e revisado |

- O hook chama `java .qa/bin/QaGuard.java`, que funciona igual no Windows e no Linux (o dev já tem o JDK). Ele bloqueia só a escrita que **acrescenta** `Thread.sleep`/`TimeUnit.X.sleep` num teste Java, e aceita a exceção registrada (`qa-excecao: EXC-n`), como o lint (QL-01). O lint no CI continua sendo o gate: o hook só antecipa o aviso.
- **Não confirmado na documentação:** os nomes dos campos de `toolArgs` do Copilot e se ele aceita sair com código 2. Por isso, o guarda lê qualquer campo de conteúdo novo e, no Copilot, responde com JSON (`permissionDecision: deny`) e código 0. O formato do `.codex/hooks.json` foi deduzido do `config.toml` documentado. **Validar nas três ferramentas no F5.7.**
- O VS Code também lê `.claude/agents/`: com `copilot` e `claude` no manifesto, o revisor aparece duas vezes no VS Code. Fica como as skills duplicadas: validar no F5.7, junto com o plugin JetBrains.

## Consequências

- Um repositório só com Copilot e sem skills habilitadas (política da organização) ainda recebe o essencial.
- A troca de pasta das skills quando um alvo é adicionado é automática, feita pelo sync, que remove os arquivos gerenciados da pasta antiga.
- Sem prompt files, quem está num JetBrains sem skills (versão antiga) perde a invocação por `/`. Isso é mitigado pelo roteamento escrito no núcleo: o usuário pede em linguagem natural.

## Suposições e pendências (Fase 5)

- [x] Confirmar, no plugin JetBrains da empresa, a leitura de `AGENTS.md`, `.claude/skills/` e `.agents/skills/`. **Confirmado pelo mantenedor em 02/12/2026:** o plugin lê o `AGENTS.md` e as pastas de skills.
- [ ] Comportamento do Copilot com skills duplicadas.
- [ ] **Risco:** a política `strictPluginOnlyCustomization` (Enterprise Cloud, nov/2026) restringe skills e agents a plugins. É preciso confirmar com os admins do Copilot que ela não está ligada. Em 02/12/2026, as skills do repositório funcionaram no plugin da empresa, então ela não está ligada hoje. O risco continua se os admins a ligarem no futuro.
