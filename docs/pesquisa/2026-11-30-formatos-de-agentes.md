# Pesquisa: formatos de customização dos agentes (30/11/2026)

> Registro da pesquisa exigida pela regra 7 do briefing. Ela é a base dos ADRs [0001](../adr/0001-fonte-unica-e-adaptadores.md), [0003](../adr/0003-mapeamento-para-formatos-dos-agentes.md) e [0004](../adr/0004-distribuicao-e-sincronizacao-gitlab.md).
> **Validade:** estes formatos mudam a cada poucos meses. Refaça esta pesquisa antes da Fase 5 e a cada versão MAJOR do framework.

## Método

- Fontes: documentação oficial (docs.github.com, code.visualstudio.com, code.claude.com, developers.openai.com/learn.chatgpt.com, agentskills.io) e os changelogs oficiais do GitHub. Blogs de terceiros só serviram para localizar páginas.
- As páginas de referência do GitHub não têm data, e várias estão desatualizadas em relação aos changelogs. Quando há conflito, vale o changelog mais recente, e o conflito fica registrado abaixo.
- Nada aqui foi testado no ambiente da empresa. A versão do plugin do Copilot e as políticas da organização são desconhecidas. A validação prática acontece na Fase 5.

## 1. Instruções sempre presentes

| Arquivo | Copilot VS Code | Copilot JetBrains | Claude Code | Codex |
|---|---|---|---|---|
| `.github/copilot-instructions.md` | Sim | Sim | Não | Não |
| `AGENTS.md` na raiz | Sim | Sim, desde mar/2026 | Sim, de forma nativa (v2.1.277+), **mas só quando não existe `CLAUDE.md`**. A doc recomenda um `CLAUDE.md` com `@AGENTS.md` | Sim (formato principal) |
| `AGENTS.md` aninhado | Sim (combina os aplicáveis) | Opcional em *Settings > GitHub Copilot > Customizations* | Não (usa `CLAUDE.md` aninhado, carregado sob demanda) | Sim, **da raiz até o diretório de trabalho**. Um arquivo abaixo do cwd não é lido |
| `CLAUDE.md` | Lido pelo harness Claude | Sim (raiz), desde mar/2026 | Sim | Só via `project_doc_fallback_filenames` |

Detalhes relevantes:

- **Codex:** concatena da raiz para o cwd. O mais próximo do cwd vem depois e prevalece. Para de ler quando o total atinge `project_doc_max_bytes` (padrão de **32 KiB**). Também existe `AGENTS.override.md`.
- **Claude Code:** a ordem de carga vai de managed policy para usuário, projeto e local. Faz import com `@caminho` (até 4 níveis). Regras por caminho ficam em `.claude/rules/*.md`, com frontmatter `paths`.
- **VS Code:** existem harnesses diferentes (Copilot, Claude, Codex e "Local"). O harness **Local está marcado como deprecated, com remoção em fev/2027**. As configurações `chat.useAgentsMdFile` e `chat.useClaudeMdFile` só valem para o Local. A doc não define uma precedência geral entre os arquivos de instruções do Copilot: os aplicáveis são combinados.

## 2. Instruções por caminho

| Mecanismo | Copilot VS Code | Copilot JetBrains | Claude Code | Codex |
|---|---|---|---|---|
| `.github/instructions/**/*.instructions.md` (`applyTo`, `name`, `description`) | Sim | Sim (listado na página de suporte) | Não | Não |
| `.claude/rules/**/*.md` (`paths`) | Lido pelo harness Claude | — | Sim | Não |
| Equivalente no Codex | — | — | — | Não há. Só `AGENTS.md` por diretório, e com o cwd na raiz eles não são lidos |

## 3. Agent Skills (padrão aberto agentskills.io)

| Pasta de projeto | Copilot (VS Code, JetBrains, CLI) | Claude Code | Codex |
|---|---|---|---|
| `.github/skills/` | Sim | Não | Não (só a integração Codex dentro do VS Code) |
| `.claude/skills/` | Sim | **Sim (a única pasta de projeto)** | Não |
| `.agents/skills/` | Sim | **Não** (há feature requests abertos) | **Sim (a única pasta de projeto)** |

- **Status no JetBrains:** skills em GA desde 02/06/2026, segundo o changelog. O cheat sheet ainda mostra "preview" e está desatualizado.
- **Especificação:** `name` é obrigatório, com 1–64 caracteres `a-z0-9-` e igual ao nome da pasta. `description` é obrigatória (1–1024 caracteres). Os campos `license`, `compatibility`, `metadata` (mapa string→string) e `allowed-tools` são opcionais. As pastas opcionais são `scripts/`, `references/` e `assets/`. A recomendação é manter o SKILL.md com menos de 500 linhas e menos de 5000 tokens, com referências a um nível de profundidade. Há um validador: `skills-ref validate`.
- **Carregamento progressivo:** todos os agentes carregam só `name` e `description` no início e o corpo quando a skill é escolhida. No Codex, o orçamento das descrições é de cerca de 2% da janela de contexto.
- **Invocação explícita:** `/nome` no Copilot e no Claude Code, `$nome` ou `/skills` no Codex.
- **Campos extras por agente:** são ignorados pelos outros. O Copilot tem `argument-hint`, `user-invocable`, `disable-model-invocation` e `context: fork`. O Claude Code tem `allowed-tools`, `paths`, `model`, `context`, `agent` e outros. O Codex usa um arquivo opcional `agents/openai.yaml`.

## 4. Prompt files e comandos

| Agente | Situação |
|---|---|
| Copilot VS Code | `.github/prompts/*.prompt.md` **só roda no harness Local (deprecated)**. A doc recomenda converter para skills. |
| Copilot JetBrains | GA desde jun/2026. |
| Claude Code | `.claude/commands/*.md` foi fundido com as skills. |
| Codex | Custom prompts estão **deprecated**. Use skills. |

**Conclusão:** skills substituem os prompt files em todos os alvos.

## 5. Custom agents, hooks e plugins

| Recurso | Copilot | Claude Code | Codex |
|---|---|---|---|
| Custom agents | `.github/agents/*.agent.md` (o VS Code também lê `.claude/agents/`). JetBrains em GA desde mar/2026 | `.claude/agents/*.md` | `agents.<nome>` no `config.toml` |
| Hooks | `.github/hooks/*.json` (preview no VS Code, GA no JetBrains desde jun/2026) | `hooks` no `.claude/settings.json` | `[hooks]` no `config.toml`. Ignorados em projeto não confiável |
| Plugins/marketplaces | Agent plugins no VS Code (preview). Aceitam o formato `.claude-plugin/plugin.json` e repositórios git. Repo privado via login do GitHub; **GitLab não é citado**. Suporte no JetBrains não encontrado | Marketplace em qualquer URL git (`source: url`), com `extraKnownMarketplaces` e `enabledPlugins` em `.claude/settings.json` | Marketplaces git em `[marketplaces]` no `config.toml` |

## 6. MCP (configuração no projeto)

| Agente | Arquivo |
|---|---|
| Copilot VS Code (harness Copilot) | `.mcp.json` na raiz (chave `mcpServers`). O `.vscode/mcp.json` (chave `servers`) é só do harness Local |
| Copilot JetBrains | Configurado em *Settings > Tools > GitHub Copilot > MCP*, em um arquivo do usuário. Não há caminho de projeto documentado oficialmente |
| Claude Code | `.mcp.json` na raiz (chave `mcpServers`), com expansão `${VAR}` |
| Codex | `~/.codex/config.toml` ou `.codex/config.toml` (só em projeto confiável) |

O `.mcp.json` com `mcpServers` atende o Copilot no VS Code e o Claude Code com um único arquivo.

## 7. Políticas corporativas do Copilot que podem bloquear recursos

- **"Editor preview features"** (Business/Enterprise): libera recursos em preview no JetBrains, por exemplo os providers Claude e Codex.
- **Política de MCP** da organização (no VS Code, `chat.mcp.access`).
- Em configurações gerenciadas pela empresa, os harnesses Claude e Codex ficam desabilitados, a menos que um admin permita (17/11/2026).
- **`strictPluginOnlyCustomization`** (16/11/2026, Enterprise Cloud): restringe skills, custom agents, hooks e MCP a plugins e configurações gerenciadas. **Se a empresa ligar essa política, as skills do repositório deixam de valer.** É um risco a confirmar com os admins do Copilot.
- Plugins padrão por time (18/11/2026): dependem de organização ou enterprise no GitHub. A seção 8.5 do briefing exclui esse caminho hoje.

## 8. Contradições encontradas

1. O cheat sheet marca prompt files, skills e custom agents no JetBrains como preview e hooks como não suportados. Os changelogs de mar/2026 e jun/2026 dizem GA. Prevalece o changelog.
2. A página de suporte a instruções não lista AGENTS.md e CLAUDE.md no JetBrains. O changelog de mar/2026 e a ajuda da JetBrains dizem que eles são suportados.
3. A primeira busca sobre o JetBrains citou só `.github/skills/` e `.claude/skills/`. O cheat sheet lista também `.agents/skills/` para o Copilot. **Validar no plugin da empresa.**

## 9. Pendências de validação (Fase 5)

- [ ] Versão do plugin do Copilot no IntelliJ da empresa e se ela lê `AGENTS.md`, `.claude/skills/` e `.agents/skills/`.
- [ ] O que o Copilot faz quando há duas skills com o mesmo nome em pastas diferentes.
- [ ] Políticas ligadas na organização do Copilot (preview features, MCP, `strictPluginOnlyCustomization`).
- [ ] Caminho e formato do `mcp.json` no JetBrains.

## Fontes

- [Copilot customization cheat sheet](https://docs.github.com/en/copilot/reference/customization-cheat-sheet)
- [Custom instructions support](https://docs.github.com/en/copilot/reference/custom-instructions-support)
- Changelogs do Copilot no JetBrains: [11/03/2026](https://github.blog/changelog/2026-03-11-major-agentic-capabilities-improvements-in-github-copilot-for-jetbrains-ides/), [02/06/2026](https://github.blog/changelog/2026-06-02-introducing-copilot-cli-and-agentic-capabilities-enhancements-in-jetbrains-ides/), [07/07/2026](https://github.blog/changelog/2026-07-07-codex-as-agent-provider-and-agentic-enhancements-in-jetbrains-ides/), [17/11/2026](https://github.blog/changelog/2026-11-17-github-copilot-in-jetbrains-ignite-releases)
- [Control where GitHub Copilot customizations come from (16/11/2026)](https://github.blog/changelog/2026-11-16-control-where-github-copilot-customizations-come-from) e [Customize GitHub Copilot for your team (18/11/2026)](https://github.blog/changelog/2026-11-18-customize-github-copilot-for-your-team)
- [JetBrains AI Assistant: Copilot agent](https://www.jetbrains.com/help/ai-assistant/copilot-agent.html)
- VS Code: [overview](https://code.visualstudio.com/docs/copilot/customization/overview), [custom instructions](https://code.visualstudio.com/docs/copilot/customization/custom-instructions), [agent skills](https://code.visualstudio.com/docs/copilot/customization/agent-skills), [custom agents](https://code.visualstudio.com/docs/copilot/customization/custom-agents), [prompt files](https://code.visualstudio.com/docs/copilot/customization/prompt-files), [hooks](https://code.visualstudio.com/docs/copilot/customization/hooks), [agent plugins](https://code.visualstudio.com/docs/copilot/customization/agent-plugins), [MCP configuration](https://code.visualstudio.com/docs/agents/reference/mcp-configuration)
- Claude Code: [memory](https://code.claude.com/docs/en/memory), [skills](https://code.claude.com/docs/en/skills), [sub-agents](https://code.claude.com/docs/en/sub-agents), [plugin marketplaces](https://code.claude.com/docs/en/plugin-marketplaces), [MCP](https://code.claude.com/docs/en/mcp), [hooks](https://code.claude.com/docs/en/hooks), [settings](https://code.claude.com/docs/en/settings)
- Codex: [AGENTS.md](https://developers.openai.com/codex/guides/agents-md), [skills](https://developers.openai.com/codex/skills), [customization](https://developers.openai.com/codex/concepts/customization), [MCP](https://developers.openai.com/codex/mcp), [custom prompts](https://developers.openai.com/codex/custom-prompts)
- [Agent Skills specification](https://agentskills.io/specification)
