# 0001 – Fonte única neutra e adaptadores por agente

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 8.1 e 8.2

## Contexto

- O alvo principal é o Copilot (IntelliJ e VS Code). O projeto é construído com Claude Code, e o Codex e outros vêm depois. Cada agente lê arquivos diferentes ([pesquisa](../pesquisa/2026-11-30-formatos-de-agentes.md)). Por exemplo, o Claude Code só lê skills em `.claude/skills/`, e o Codex só em `.agents/skills/`.
- Esses formatos mudaram várias vezes em 2026. Um exemplo: os prompt files do VS Code passaram a rodar só no harness Local, que está deprecated.
- O conteúdo (princípios, workflows, checklists) é o mesmo para todos os agentes. Só o lugar e o envelope mudam.

## Opções

1. **Escrever à mão os arquivos nativos de cada agente.** É simples no início, mas duplica o conteúdo e as cópias divergem com o tempo. Cada mudança de formato exige editar tudo.
2. **Usar só os padrões abertos (`AGENTS.md` + Agent Skills), sem gerador.** O conteúdo fica num lugar só, mas não resolve o lugar das skills (cada agente lê uma pasta) nem as regras por caminho (`applyTo` no Copilot, `paths` no Claude Code). Também não há um ponto para absorver mudanças de formato.
3. **Fonte canônica neutra + adaptadores declarativos que geram `dist/<agente>/`.** Tem um custo de build, mas a mudança de formato fica confinada ao adaptador.

## Decisão

**Opção 3.**

- `framework/` é a **única** pasta editada por humanos. O conteúdo é Markdown com um frontmatter neutro mínimo:

  ```yaml
  ---
  id: codigo-de-teste-java          # estável; é usado para rastrear e gerar nomes
  camada: nucleo                    # nucleo | pack
  pack: kafka                       # só quando camada = pack
  descricao: Regras para escrever e revisar código de teste Java.
  escopo:
    caminhos: ["**/src/test/**/*.java", "**/src/integrationTest/**/*.java"]  # vazio = sempre presente
  alvos: [copilot, claude, codex]   # padrão: todos
  ---
  ```

- As skills já são escritas no **formato Agent Skills**, porque o padrão em si é multiagente. O adaptador só decide a pasta, copia as referências compartilhadas para `references/` e remove os campos que o alvo não usa.
- `adapters/<agente>/mapping.yaml` declara o destino de cada tipo de conteúdo. O `tools/qa-build` aplica o mapeamento.
- **`dist/` é gerado e versionado** em cada tag. Assim, o revisor de um MR do framework vê exatamente o que vai chegar aos times. O CI do framework falha se `dist/` estiver desatualizado em relação a `framework/`.

## Consequências

- Uma mudança de formato de agente vira uma mudança em `adapters/` mais um novo build, sem tocar no conteúdo.
- Um novo agente vira um novo `mapping.yaml`.
- O conteúdo aparece duplicado em `dist/`. É aceitável, porque é gerado e nunca editado à mão. O cabeçalho dos arquivos diz isso.
- `tools/qa-build` precisa ser construído (Fase 5). Até lá, a aplicação de referência pode receber os arquivos copiados à mão a partir de `framework/`.

## Suposições e pendências

- O `qa-build` é escrito em Java, para não exigir Node ou Python dos mantenedores. Isso pode mudar se o mantenedor preferir outra coisa.
