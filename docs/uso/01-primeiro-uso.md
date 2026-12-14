# 01. Primeiro uso: instalar num repositório e conferir na IDE

Vale para qualquer repositório: componente existente, componente novo ou projeto de teste. As diferenças de cada caso estão nos guias [02](02-componente-existente.md), [03](03-componente-novo.md) e [04](04-projeto-de-teste-do-ambiente-integrado.md). Faça este primeiro.

**Pré-requisitos:**

- o framework já está no GitLab da empresa ([00](00-levar-para-a-empresa.md));
- a máquina tem JDK 21 e Git;
- qualquer mantenedor do repositório pode instalar.

## 1. Escolher alvos e packs

**Alvos** (`--alvos`): os agentes que o time usa. O framework gera os arquivos que cada um lê.

| Valor | Quando usar |
|---|---|
| `copilot` | GitHub Copilot no IntelliJ ou no VS Code. **É o padrão do piloto** |
| `copilot,claude` | Alguém do time também usa o Claude Code. As skills vão só para `.claude/skills/`, que o Copilot também lê (o sync não gera `.github/skills/` nesse caso) |
| `codex` | Só se um time pedir. Não foi validado |

**Packs** (`--packs`): as tecnologias do repositório. Cada pack traz padrões que as skills aplicam.

| Pack | Use quando | Precisa de |
|---|---|---|
| `java-spring` | Todo componente Java + Spring (base dos demais) | — |
| `rest-api` | Expõe ou consome API REST | `java-spring` |
| `kafka` | Produz ou consome eventos Kafka | `java-spring`, `rest-api` |
| `postgresql` | Usa PostgreSQL | `java-spring` |
| `oracle`, `mongodb`, `redis` | Usa o banco correspondente | `java-spring` |
| `qa-kit` | **Opcional.** O build do projeto usa o qa-kit (`qa.kit:qa-kit-*`): o agente passa a escrever com a API dele | `java-spring` |

Se um pack precisa de outro que faltou, o `QaSync` para e diz qual. O qa-kit (opcional, abaixo) tem infra de teste (Testcontainers × embedded) para PostgreSQL e Kafka. Para Oracle, MongoDB e Redis, o pack traz os padrões, mas o teste integrado usa a infra que o time já tem.

**Extras** (`--extras`, opcional):

| Extra | O que é |
|---|---|
| `agentes` (padrão) | Agent `qa-revisor`, um revisor só de leitura para o code review da suíte |
| `hooks` | Bloqueia o agente quando ele tenta gravar `Thread.sleep` num teste. **No Copilot, hooks estão em preview, e no IntelliJ não foram validados.** Deixe para depois do piloto |

## 2. Instalar

Baixe o framework uma vez, numa pasta ao lado dos seus repositórios:

```powershell
git clone -c core.longpaths=true --depth 1 --branch v1.0.0-rc.4 https://<gitlab-da-empresa>/<grupo>/qa-framework.git qa-framework
```

Na raiz do repositório do time, numa branch nova:

```powershell
git switch -c adota-qa-framework
```

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.4 --alvos copilot --packs java-spring,rest-api,kafka,postgresql
```

**Num repositório do time, use a URL do GitLab** em `--fonte`: ela fica gravada no manifesto (`.qa/qa-framework.properties`), e é por ela que o `update` e o `check` de cada pessoa buscam o framework. O `init` clona a tag `v1.0.0-rc.4` com as credenciais do Git que você já usa.

**Para experimentar sozinho, sem o framework no GitLab da empresa**, o `--fonte` aceita a pasta do framework (`--fonte C:\caminho\do\qa-framework`). O `QaSync` lê o `dist/` dela e confere se o `dist/VERSAO` bate com o `--versao`. Use uma cópia fixa na tag (um clone ou um `git worktree` na `v1.0.0-rc.4`), não a cópia em que você mexe no framework. O caminho da pasta fica gravado no manifesto e não funciona na máquina de outra pessoa: antes de levar ao time, troque para a URL ([07](07-manter-e-atualizar.md)).

O `init` instala só o framework de IA. O build é do time, também em **projeto novo** ([03](03-componente-novo.md), [04](04-projeto-de-teste-do-ambiente-integrado.md)); as opções `--perfil`, `--componente`, `--pacote` e `--sem-kit` do `init` saíram na 1.0.0-rc.2. Repositório que usava o kit da rc.1: [migração no guia 07](07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).

### O que aparece no repositório

| Arquivo ou pasta | O que é | De quem é |
|---|---|---|
| `AGENTS.md` | O núcleo do framework, entre `<!-- qa-framework:begin -->` e `<!-- qa-framework:end -->`. O Copilot lê sozinho | **Só o bloco** é do framework. O resto do arquivo é do time |
| `.github/instructions/qa-codigo-de-teste-java.instructions.md` | Regras do código de teste Java, aplicadas só aos arquivos de teste | Framework |
| `.github/skills/qa-*/` | As 5 skills: `qa-planejar`, `qa-automacao`, `qa-revisao-suite`, `qa-refatoracao-testes`, `qa-mapa-sistema` | Framework |
| `.github/agents/qa-revisor.agent.md` | O revisor só de leitura (extra `agentes`) | Framework |
| `.qa/qa-framework.properties` | O **manifesto**: versão, fonte, alvos, packs. Editável: depois de mudar, rode `update` | Time |
| `.qa/qa-framework.lock` | O sha256 de cada arquivo gerenciado, para detectar edição à mão | Framework |
| `.qa/bin/QaSync.java` | A própria CLI, para `update` e `check` sem baixar nada | Framework |
| `.qa/local/regras.md`, `.qa/local/excecoes.md` | Convenções do time e exceções aos inegociáveis. O framework **nunca** mexe aqui depois de criar | Time |

**Arquivo do framework não se edita à mão.** O `QaSync check` acusa a diferença, e o `update` se recusa a sobrescrever sem `--forcar`. Para personalizar, use `.qa/local/` ([07](07-manter-e-atualizar.md)).

### Commit e MR

Comite **tudo** o que o `init` criou, inclusive o lock, num MR próprio:

```powershell
git add -A; git commit -m "Adota qa-framework 1.0.0-rc.4"
```

Título sugerido: **"Adota qa-framework 1.0.0-rc.4"**. O time revisa o que entrou antes de passar a usar.

## 3. Conferir na IDE

1. Abra o repositório no IntelliJ e o chat do Copilot, em **modo agente** (*Agent*). Não há configuração: o Copilot lê o `AGENTS.md` sozinho.
2. **Pergunta de sanidade:** "quais regras de QA você segue neste repositório?". A resposta tem que citar o **qa-framework**, os inegociáveis (por exemplo: plano aprovado antes do código, sem espera fixa, asserção completa) e as skills `qa-*`.
3. Digite `/qa-` no chat. As 5 skills aparecem na lista.

| O que aconteceu | O que fazer |
|---|---|
| A resposta não cita o qa-framework | O plugin pode ser antigo e não ler o `AGENTS.md`. Atualize o plugin, ou use o modo de compatibilidade: `copilot.instrucoes=copilot-instructions` no manifesto e `update`. O núcleo passa a ir para `.github/copilot-instructions.md` |
| `/qa-` não lista as skills | No IntelliJ, as Agent Skills precisam ser ligadas nas configurações do plugin, e em planos Business ou Enterprise um administrador precisa liberar os recursos em preview ([guia rápido](00-guia-rapido.md#ligar-as-agent-skills-no-copilot-do-intellij)). Também pode ser versão antiga do plugin. **O essencial continua funcionando:** peça em linguagem natural ("planeje os testes desta história com o qa-framework"). O núcleo tem o roteiro das etapas |

## 4. Primeiro comando

Pegue uma história do sprint, de preferência uma pequena. **Abra uma conversa nova** e rode:

```text
/qa-planejar PROJ-123
```

- **Com o MCP do Jira:** o agente lê a história sozinho.
- **Sem MCP:** cole a história (Regras, Critérios de aceite e Definições técnicas) na mesma mensagem.

O agente grava **um arquivo**, `qa/historias/PROJ-123.md`, com:

- as regras e os critérios numerados (`REGRA-n`, `CA-n`, `DT-n`);
- as ambiguidades, as lacunas e as perguntas para o refinamento, com quem deve responder cada uma;
- os riscos (checklists RS e PF, cruzados com o mapa do sistema);
- os cenários por camada, com a técnica e a rastreabilidade;
- os casos em Gherkin para o Zephyr.

Ele também cria (ou atualiza) o `qa/contexto.md`, a memória do componente para as próximas histórias. No chat, mostra só o resumo e pede a aprovação.

Daqui em diante, siga o [guia rápido](00-guia-rapido.md) e o [ciclo da história](06-ciclo-da-historia.md).
