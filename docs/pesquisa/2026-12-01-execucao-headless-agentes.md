# Pesquisa: execução sem interface (headless) dos agentes (01/12/2026)

> Registro da pesquisa exigida pela regra 7 do briefing. Ela é a base do [ADR-0016](../adr/0016-validacao-continua-do-framework.md) (validação contínua do framework).
> **Validade:** as CLIs dos agentes mudam a cada poucas semanas. Refaça esta pesquisa antes de construir a bateria de validação, antes da Fase 5 e sempre que uma flag citada aqui falhar.

## Método

- **Fontes:** só documentação oficial: code.claude.com, docs.github.com e learn.chatgpt.com. Em 01/12/2026, as URLs `developers.openai.com/codex/*` respondem com **308** para `learn.chatgpt.com/docs/*`; as duas formas estão nas fontes.
- **Leitura parcial:** algumas páginas são longas e foram lidas só em parte. As informações que vieram dessas partes estão marcadas com **(parcial)** e precisam ser reconfirmadas no spike, antes do uso:
  - Claude Code: o fim da referência da CLI e a maior parte das páginas de subagentes e de skills;
  - Copilot CLI: a tabela completa da referência de comandos (as flags abaixo vêm da referência do modo programático, que foi lida);
  - Codex: a lista de flags dos comandos e a referência de configuração.
- **Datas:** nenhuma página mostra a data da última atualização.
- **Nada foi executado.** No ambiente local, em 01/12/2026, só o `codex-cli 0.149.0` está instalado. `claude` e `copilot` não estão no PATH.
- **Não inventei flags.** O que não está na documentação lida aparece como **"não documentado"** e entra nas pendências da seção 7.

## 1. Comparação para o uso numa bateria de validação

| Necessidade | Claude Code | GitHub Copilot CLI | Codex |
|---|---|---|---|
| Rodar sem interface | `claude -p "<prompt>"` (`--print`). Também lê o prompt do stdin (até 10 MB). Código de saída ≠ 0 em falha | `copilot -p "<prompt>"` (`--prompt`). Termina ao concluir. O stdin é ignorado quando há `-p` | `codex exec "<prompt>"`. Com `-`, lê o prompt do stdin. A mensagem final vai para o stdout, e o progresso para o stderr |
| Saída legível por máquina | `--output-format text \| json \| stream-json` | `--output-format text \| json` (JSONL). **Os campos do JSONL no modo `-p` não estão documentados** | `--json` (JSONL de eventos: `thread.started`, `turn.started`, `turn.completed`, `turn.failed`, `item.*`, `error`) |
| Saída validada por schema | `--json-schema '<schema>'` → campo `structured_output` | Não documentado | `--output-schema <arquivo>`, com `-o <arquivo>` para gravar a mensagem final |
| Custo e uso na saída | `total_cost_usd` e custo por modelo. A doc diz que são **estimativas do cliente** | Não documentado no `-p`. O `/usage` (interativo) mostra créditos e tokens. A doc fala em "AI credits" | `usage` no evento `turn.completed`: `input_tokens`, `cached_input_tokens`, `output_tokens`, `reasoning_output_tokens` |
| Lê `AGENTS.md` | Lê o `CLAUDE.md`, como na sessão interativa. A `reference-app` já tem `CLAUDE.md` com `@AGENTS.md` (ADR-0003) | Sim: `AGENTS.md`, `CLAUDE.md` (também `.claude/CLAUDE.md`), `.github/copilot-instructions.md` e `.github/instructions/**/*.instructions.md`. Os arquivos são **combinados**, sem precedência definida | Sim: cadeia da raiz do projeto (git) até o cwd, com `AGENTS.override.md` e limite `project_doc_max_bytes` (32 KiB). A página não diz explicitamente que o `exec` usa a mesma cadeia, mas o exemplo dela usa `codex exec` |
| Pastas de skills do projeto | `.claude/skills/` | `.github/skills/`, `.claude/skills/`, `.agents/skills/` | `.agents/skills/` (do cwd até a raiz do repositório) |
| **Invocar uma skill sem interface** | **Documentado:** `/nome-da-skill` no texto do prompt é expandido antes da execução. Skills vindas de MCP não funcionam. Com `-p`, só a **primeira** skill da linha é carregada (parcial) | **Não documentado para `-p`.** Na sessão, o prompt pode citar `/nome` ("Use the /nome skill…") | **Não documentado para `exec`.** No CLI e na IDE, `$nome` ou `/skills` |
| Fixar o modelo | `--model` (alias ou ID completo), `--fallback-model` | `--model`, `COPILOT_MODEL`. Um agente com `model-policy: required` tem precedência | `--model`/`-m`. Na configuração: `model_reasoning_effort` |
| **Temperatura ou seed** | **Não documentado** | **Não documentado** | **Não documentado** |
| Limitar a execução | `--max-turns`, `--max-budget-usd` (só no `-p`) | Não encontrado | Não encontrado |
| Permissões sem interação | `--permission-mode` (`default`, `acceptEdits`, `plan`, `auto`, `dontAsk`, `bypassPermissions`, `manual`), `--allowedTools`, `--disallowedTools`. **Desde a v2.1.302, o `-p` sem modo definido roda em Manual** | `--allow-tool`, `--deny-tool` (a negação vence), `--available-tools`, `--excluded-tools`, `--allow-all-tools`, `--no-ask-user`. **Sem essas flags, os pedidos de permissão são negados** | `--sandbox read-only \| workspace-write \| danger-full-access` (padrão: read-only), `--ask-for-approval` |
| Não guardar a sessão | `--no-session-persistence` | Não documentado (`--share` exporta a transcrição em Markdown) | `--ephemeral` |
| Agente customizado como agente principal | `--agent <nome>`; `--agents '<json>'` | `--agent <nome>`, que funciona com `-p`. Os agentes ficam em `.github/agents/` | Tabela `agents.*` da configuração (subagentes). A página dedicada não foi lida |
| Diretório de trabalho | cwd; `--add-dir` (dá acesso, mas **não** descobre a configuração `.claude/` do diretório extra) | cwd; `--add-dir` | `--cd`/`-C`, `--add-dir`, `--skip-git-repo-check` |
| Autenticação em automação | `ANTHROPIC_API_KEY` é exigida no modo `--bare`. Fora dele: não pesquisado | `COPILOT_GITHUB_TOKEN` > `GH_TOKEN` > `GITHUB_TOKEN`. PAT *fine-grained* com a permissão "Copilot Requests". Tokens clássicos `ghp_` **não** funcionam | `CODEX_API_KEY` na própria execução. Por padrão, reaproveita o login salvo. A doc alerta contra deixar a chave como variável do job inteiro |
| Fixar a versão da CLI | Não pesquisado | `npm install -g @github/copilot@VERSION` + `--no-auto-update` ou `COPILOT_AUTO_UPDATE=false` | Não pesquisado |
| Configuração do usuário que pode vazar para a execução | `~/.claude/` (CLAUDE.md, skills, memória). `--setting-sources` aceita `user`, `project`, `local` (parcial). **Não está documentado** se omitir `user` deixa de carregar o `CLAUDE.md` do usuário | `~/.copilot/` (instruções, skills, agentes). `COPILOT_HOME` troca a pasta | `~/.codex/` (`AGENTS.md` global, configuração). `CODEX_HOME` troca a pasta |

## 2. Claude Code

- **Modo não interativo:** `claude -p "<prompt>"` ou `cat arquivo | claude -p "<prompt>"`.
- **JSON de saída:** os campos confirmados são `result`, `session_id`, `total_cost_usd` (+ custo por modelo) e `structured_output` (com `--json-schema`). Com `stream-json`, a mensagem final `result` traz o texto, o custo acumulado, os metadados e, se houver, `permission_denials`. **Outros campos, como `is_error`, `num_turns` e `duration_ms`, não aparecem nas páginas lidas.**
- **`--bare`** pula a descoberta de hooks, **skills**, comandos, subagentes, plugins, MCP, memória automática e **CLAUDE.md**, e exige `ANTHROPIC_API_KEY`. A doc diz que ele deve virar o padrão do `-p` numa versão futura. **Para a bateria, isso é um risco:** o `--bare` desliga justamente o que se quer validar (skills e instruções). As execuções precisam declarar o modo de forma explícita.
- **Skills em `-p`:** "User-invoked skills and custom commands work. Include `/skill-name` in the prompt string" (página *headless*). As skills sincronizadas do claude.ai podem não ter baixado numa execução curta (`CLAUDE_CODE_SYNC_SKILLS=1` faz esperar). Isso não afeta skills de projeto.
- **Subagentes (`.claude/agents/<nome>.md`):**
  - frontmatter com `name` e `description` obrigatórios;
  - opcionais: `tools`, `disallowedTools`, `model` (alias, ID ou `inherit`), `permissionMode`, `maxTurns`, `skills`, `mcpServers`, `hooks`, `memory` (`user`, `project`, `local`), `background`, `omitClaudeMd`, `effort`, `isolation: worktree` e outros (parcial);
  - campo desconhecido é ignorado sem erro;
  - **precedência:** managed settings > `--agents` > `.claude/agents/` do projeto > `~/.claude/agents/` > plugin;
  - um subagente pode rodar como **agente principal** com `claude --agent <nome>`;
  - um subagente pode criar outros, até 3 níveis por padrão (`CLAUDE_CODE_MAX_SUBAGENT_SPAWN_DEPTH`) (parcial).
- **Isolamento:**
  - `isolation: worktree` no subagente: a cópia parte do branch padrão, e não do `HEAD` da sessão;
  - `--worktree`/`-w` na CLI (parcial).
- **Outras flags úteis:**
  - `--append-system-prompt` e `--append-system-prompt-file`;
  - `--system-prompt` (parcial);
  - `--settings` (arquivo ou JSON);
  - `--mcp-config` e `--strict-mcp-config` (parcial);
  - `--session-id` (UUID) (parcial);
  - `--resume`, `--continue`;
  - `--input-format stream-json`, `--include-partial-messages`.

## 3. GitHub Copilot CLI

- **Modo programático:** `copilot -p "<prompt>"`, com:
  - `-s`, que deixa só a resposta do agente (sem estatísticas);
  - `--share=PATH`, que grava a transcrição em Markdown;
  - `--share-gist`, que **não** está disponível para *Enterprise Managed Users*.
- **Permissões:**
  - `--allow-tool='shell(git:*)'`, `write`, `url(…)`;
  - `--deny-tool`, que vence as permissões;
  - `--allow-all` (= `--yolo`);
  - `--assisted-approval` (revisão automática por modelo, só sem interface);
  - `--trust-folder` (confia em hooks e MCP do repositório só nesta execução);
  - `--secret-env-vars`.
- **Instruções:** lê `AGENTS.md`, `CLAUDE.md` e `.github/…` (lista na tabela). `COPILOT_CUSTOM_INSTRUCTIONS_DIRS` acrescenta pastas. `--no-custom-instructions` existe (citada na página de custom agents), mas o comportamento não está descrito.
- **Skills:** são lidas em `.github/skills`, `.claude/skills`, `.agents/skills`, `~/.copilot/skills` e `~/.agents/skills`. Os comandos `/skills …` são da sessão interativa. O comando de terminal `copilot skill list|add|enable|disable` existe. **A doc não diz se uma skill pode ser invocada no `-p`.**
- **Custom agents:** em `.github/agents/` (projeto), `~/.copilot/agents/` (usuário) ou no repositório `.github-private` da organização. Frontmatter citado: `name`, `description`, `tools`, `model`, `model-policy`, `strict-tools-list`, `include-custom-instructions`. Exemplo da doc: `copilot -p "…" --allow-tool='shell' --agent code-review`.
- **Saída JSON:** `--output-format json` gera JSONL. Os campos só estão documentados para `copilot workflow run` (`type: workflow.result`, `data.run.status`…). **Para o `-p`, não estão.**
- **Custo:** a doc fala em "AI credits", consumidos por token. Não há campo de custo documentado na saída do `-p`.
- **Relação com a IDE:** a CLI usa as mesmas customizações do repositório, mas **não é o plugin do IntelliJ**. Um resultado na CLI não prova o comportamento no plugin (versão, modelo e políticas podem ser diferentes).

## 4. Codex

- **Modo não interativo:** `codex exec "<prompt>"`. Se houver stdin **e** argumento, o argumento é a instrução e o stdin é o contexto.
- **Saída:**
  - `--json` (alias `--experimental-json`);
  - `-o`/`--output-last-message <arquivo>`;
  - `--output-schema <arquivo>`.
- **Execução:**
  - `--sandbox` (padrão read-only no `exec`);
  - `--ask-for-approval on-request|never`;
  - `--cd`/`-C`, `--skip-git-repo-check`, `--ephemeral`, `--profile`, `-c chave=valor` (TOML), `--add-dir`;
  - `--dangerously-bypass-approvals-and-sandbox` (`--yolo`), recomendado só "em ambiente controlado";
  - `codex exec resume --last | <SESSION_ID>`.
- **`--full-auto`:** a página do modo não interativo diz que **não é mais suportado**. As alternativas são `--sandbox workspace-write` ou `--approve-for-me`. **Não usar.**
- **`AGENTS.md`:**
  - global: em `~/.codex` (ou `CODEX_HOME`), vale o primeiro arquivo não vazio (`AGENTS.override.md` ou `AGENTS.md`);
  - projeto: um arquivo por diretório, da raiz até o cwd, concatenados; o mais próximo do cwd prevalece;
  - `project_doc_fallback_filenames` e `project_doc_max_bytes` (padrão de 32 KiB).
- **Skills:** são lidas em `.agents/skills` (do cwd até a raiz do repositório), `~/.agents/skills` e `/etc/codex/skills`. Invocação com `$nome` ou `/skills`. **O uso no `exec` não está documentado.**
- **Raciocínio:** `model_reasoning_effort` (`low` … `max`/`ultra`, conforme o modelo), `model_verbosity` e `model_reasoning_summary` na configuração.

## 5. O que isso muda para a validação do framework

1. **Nenhum dos três agentes permite fixar temperatura ou seed.** O determinismo não se obtém por configuração: ele precisa ser **medido** (execuções repetidas) e **construído** (ferramentas e checklists que tiram do agente o que é verificável). Essa é a premissa do ADR-0016.
2. **O Claude Code é o único com invocação de skill sem interface documentada,** com custo na saída, teto de gasto (`--max-budget-usd`) e de turnos (`--max-turns`). Ele é o primeiro executor viável.
3. **O Copilot CLI é o mais próximo do alvo real** (o Copilot dos times) e lê as três pastas de skills e o `AGENTS.md`. Mas a invocação de skill no `-p` e os campos da saída não estão documentados. Isso exige um **spike** antes de colocá-lo na bateria.
4. **O Codex lê só `.agents/skills/`.** A instalação atual da `reference-app` (alvos copilot e claude) não gera essa pasta. Ele entra com a Fase 5.
5. **Isolamento:**
   - o Codex monta as instruções da raiz do git até o cwd;
   - o Copilot e o Claude Code também procuram instruções no repositório;
   - uma cópia **dentro** do repositório do framework herdaria o `CLAUDE.md` de quem constrói o framework e deixaria `benchmark/gabarito/` ao alcance.
   
   Por isso a cópia avaliada fica **fora** do repositório, com `git init` próprio.
6. **A configuração do usuário vaza para a execução** (`~/.claude`, `~/.copilot`, `~/.codex`). As execuções oficiais da bateria rodam num ambiente limpo (container ou runner de CI), ou com `COPILOT_HOME`/`CODEX_HOME` apontando para pastas vazias. O equivalente no Claude Code não foi confirmado.
7. **Modelo e versão da CLI precisam ser fixados e registrados** em cada execução:
   - os aliases de modelo mudam;
   - o Copilot CLI se atualiza sozinho, a menos que se use `COPILOT_AUTO_UPDATE=false`.
8. **Permissões explícitas.** Sem interface, o Claude Code roda em modo Manual e o Copilot nega os pedidos de permissão. A bateria passa uma lista fechada de ferramentas (ler, buscar, escrever só nas pastas de saída) e nega a web.

## 6. Contradições e cuidados

1. **Codex, `--full-auto`:** a página do modo não interativo diz que não é mais suportado. A página de comandos não o lista. Vale a ausência.
2. **Codex, URLs:** a pesquisa de 30/11 citou `developers.openai.com/codex/…`. Hoje essas URLs redirecionam para `learn.chatgpt.com/docs/…`. A página `…/codex/security` passou a tratar do produto *Codex Security* (scanner), e não do sandbox da CLI.
3. **Claude Code, `--bare`:** a doc anuncia que ele vai virar o padrão do `-p`. Se isso acontecer, uma bateria que não declare o modo deixa de carregar skills e `CLAUDE.md` **sem dar erro**. A checagem determinística de "a skill foi usada" (ADR-0016) pega esse caso.
4. **Custo:** o `total_cost_usd` do Claude Code é uma estimativa do cliente, e não o valor faturado.

## 7. Pendências para o spike (antes de construir a bateria)

- [x] **Claude Code** (spike de 02/12; veja o resultado no adendo):
  - instalar a CLI (`claude` não está no PATH);
  - confirmar os campos do JSON além de `result`, `session_id`, `total_cost_usd` e `structured_output`;
  - confirmar se `--setting-sources project` isola o `CLAUDE.md` e a memória do usuário;
  - confirmar a autenticação fora do `--bare` (caminho documentado: adendo de 02/12).
- [ ] **Copilot CLI:**
  - instalar (`copilot` não está no PATH);
  - verificar se `/qa-analise-requisitos` funciona com `-p` e quais são os campos do JSONL;
  - medir o consumo por execução;
  - confirmar se o token da empresa tem a permissão "Copilot Requests".
- [ ] **Codex:** skills no `exec`; ler a página de subagentes, a de sandbox e aprovações, e a de variáveis de ambiente.
- [ ] **Instalação das CLIs:** elas vêm do npm, que está fora das fontes de download autorizadas nesta fase (Maven Central, Gradle e imagens Docker). **Depende de aprovação do mantenedor.**
- [ ] **Política da empresa:** chaves de API e tokens de agentes na máquina do mantenedor e no CI.
- [ ] **Ferramentas prontas de avaliação** (por exemplo, `claude plugin eval`) **não foram avaliadas** nesta pesquisa.

## Adendo de 02/12/2026: Claude Code com a conta do mantenedor

O mantenedor não assina o Copilot nem o Codex (resposta 2 do ADR-0016). Então o executor do spike é o Claude Code com a conta Claude que ele já usa. O que a doc oficial diz, lida em 02/12/2026:

| Ponto | O que a doc diz | Fonte |
|---|---|---|
| Planos | O Claude Code exige conta Pro, Max, Ultra, Team, Enterprise ou Console. O plano gratuito não inclui | [Setup](https://code.claude.com/docs/en/setup) |
| Login por assinatura | Pro, Max e Ultra entram com a conta do claude.ai. Team e Enterprise também | [Authentication](https://code.claude.com/docs/en/authentication) |
| `-p` com assinatura | Não está dito com todas as letras. A doc só diz que, no `-p`, a chave de API sempre vence quando existe. Sem chave, vale a credencial da assinatura (fim da ordem de precedência) | [Authentication](https://code.claude.com/docs/en/authentication) |
| Token para scripts | `claude setup-token` gera um token OAuth de um ano, que não é gravado e vai na variável `CLAUDE_CODE_OAUTH_TOKEN`. O `--bare` não lê essa variável | [Authentication](https://code.claude.com/docs/en/authentication) |
| Configuração separada | `CLAUDE_CONFIG_DIR` aponta para outro diretório, com configurações, histórico e login próprios | [Authentication](https://code.claude.com/docs/en/authentication), [Settings](https://code.claude.com/docs/en/settings) |
| Instalação no Windows | Recomendado: instalador nativo (`irm https://claude.ai/install.ps1 \| iex`). O pacote npm global continua suportado (Node.js 22 ou mais). Também há o WinGet | [Setup](https://code.claude.com/docs/en/setup) |
| Cota de uso | **Não encontrado:** as páginas lidas não dizem se a cota do Claude Code é a mesma do app ou da web | — |
| Ignorar o `CLAUDE.md` e as skills do usuário | **Não confirmado.** O resumo (não literal) da página de variáveis cita `CLAUDE_CODE_DISABLE_CLAUDE_MDS`, que desligaria **todos** os `CLAUDE.md`, inclusive o do projeto. Isso não serve para a bateria. O efeito de `--setting-sources` sobre o `CLAUDE.md` e as skills do usuário não foi encontrado | [Env vars](https://code.claude.com/docs/en/env-vars) (parcial) |

**Para o spike:** usar um `CLAUDE_CONFIG_DIR` só da bateria, autenticado com `CLAUDE_CODE_OAUTH_TOKEN`. Depois, conferir que nenhuma memória, instrução ou skill do usuário aparece na execução, e medir a cota gasta por execução.

**Resultado (02/12/2026, Claude Code 2.1.334):** as respostas abaixo foram medidas, não lidas na doc. - **`-p` com assinatura:** funciona com `CLAUDE_CODE_OAUTH_TOKEN`. O evento `init` mostra `apiKeySource: none`.
- **Isolamento:** com `CLAUDE_CONFIG_DIR` próprio, `--setting-sources project,local` e `--strict-mcp-config`, nada do usuário entra: nenhum `CLAUDE.md`, memória, skill ou MCP. Entram as skills embutidas no próprio CLI.
- **Ferramentas:** `--tools` limita o que o modelo vê. Só `--allowedTools` com `dontAsk` nega, mas ainda mostra `Task`, `SendMessage`, `Cron*` etc.
- **Campos úteis do `stream-json`:**
  - no evento `init`: `tools`, `skills`, `agents`, `mcp_servers`, `memory_paths` e `apiKeySource`;
  - no evento `result`: `total_cost_usd`, `num_turns`, `duration_ms`, `usage`, `modelUsage` e `permission_denials`;
  - no evento `rate_limit_event`: utilização e estado da janela de 5 horas.
- **Cota:** a janela de 5 horas é compartilhada com o uso normal da conta. Uma execução das duas etapas de análise gasta cerca de 1 ponto percentual com Haiku e até cerca de 14 com Sonnet. Ao estourar, o `-p` devolve `You've hit your 5-hour limit`.

## Fontes (consultadas em 01/12/2026)

- **Claude Code:**
  - [Run Claude Code programmatically (headless)](https://code.claude.com/docs/en/headless)
  - [CLI reference](https://code.claude.com/docs/en/cli-reference)
  - [Subagents](https://code.claude.com/docs/en/sub-agents)
  - [Skills](https://code.claude.com/docs/en/skills)
  - [Settings](https://code.claude.com/docs/en/settings)
- **GitHub Copilot CLI:**
  - [About Copilot CLI](https://docs.github.com/en/copilot/concepts/agents/about-copilot-cli)
  - [Use Copilot CLI](https://docs.github.com/en/copilot/how-tos/use-copilot-agents/use-copilot-cli)
  - [Copilot CLI](https://docs.github.com/en/copilot/how-tos/copilot-cli)
  - [CLI command reference](https://docs.github.com/en/copilot/reference/cli-command-reference)
  - [CLI programmatic reference](https://docs.github.com/en/copilot/reference/copilot-cli-reference/cli-programmatic-reference)
  - [Run Copilot CLI programmatically](https://docs.github.com/en/copilot/how-tos/copilot-cli/automate-copilot-cli/run-cli-programmatically)
  - [Custom instructions support](https://docs.github.com/en/copilot/reference/custom-instructions-support)
  - [Add custom instructions (CLI)](https://docs.github.com/en/copilot/how-tos/copilot-cli/customize-copilot/add-custom-instructions)
  - [About agent skills](https://docs.github.com/en/copilot/concepts/agents/about-agent-skills)
  - [Add skills (CLI)](https://docs.github.com/en/copilot/how-tos/copilot-cli/customize-copilot/add-skills)
  - [Create custom agents for CLI](https://docs.github.com/en/copilot/how-tos/copilot-cli/customize-copilot/create-custom-agents-for-cli)
- **Codex** (URL pedida → destino do redirecionamento):
  - [developers.openai.com/codex/noninteractive](https://developers.openai.com/codex/noninteractive) → [Non-interactive mode](https://learn.chatgpt.com/docs/non-interactive-mode)
  - [developers.openai.com/codex/cli/reference](https://developers.openai.com/codex/cli/reference) → [Developer commands (CLI)](https://learn.chatgpt.com/docs/developer-commands?surface=cli)
  - [developers.openai.com/codex/guides/agents-md](https://developers.openai.com/codex/guides/agents-md) → [AGENTS.md](https://learn.chatgpt.com/docs/agent-configuration/agents-md)
  - [developers.openai.com/codex/skills](https://developers.openai.com/codex/skills) → [Build skills](https://learn.chatgpt.com/docs/build-skills)
  - [developers.openai.com/codex/config-reference](https://developers.openai.com/codex/config-reference) → [Config reference](https://learn.chatgpt.com/docs/config-file/config-reference)
  - [developers.openai.com/codex/security](https://developers.openai.com/codex/security) → [Security](https://learn.chatgpt.com/docs/security) (é sobre o *Codex Security*, não sobre o sandbox)
