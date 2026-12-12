# Benchmark

Material para validar os workflows (Fase 4) e comparar agentes, com e sem o framework (Fase 5). O desenho da bateria está no [ADR-0016](../docs/adr/0016-validacao-continua-do-framework.md).

- `gabarito/`: respostas esperadas, como as ambiguidades plantadas nas histórias e os bugs plantados no código. **Nunca deixe esta pasta no workspace em que o agente avaliado trabalha.**
  - **A fonte é o YAML** (`analise.yaml`, `revisao-suite.yaml`, `bugs.yaml`), validado por `gabarito.schema.json`.
  - Os Markdown (`ambiguidades.md`, `testes-ruins.md`, `bugs-plantados.md`) são **gerados** e nunca editados à mão.
- `pistas-permitidas.yaml`: exceções da checagem de pistas no framework, cada uma aprovada pelo mantenedor.
- `cenarios/`: tarefas padronizadas (etapas, prompts, saídas esperadas, o que sai da cópia, os packs além dos do manifesto da referência em `packs_adicionais` e os marcadores proibidos). O primeiro foi `analise-PAG-102.yaml` (spike, 1.0.0); desde a 2.0.0 os cenários são `planejamento-PAG-101.yaml`, `planejamento-PAG-102.yaml` e `planejamento-PAG-105.yaml`, uma etapa com a `qa-planejar`. O cenário `automacao-PAG-102.yaml` automatiza a camada integrada na aplicação de referência, que não depende do `qa-kit` (ADR-0021). Um cenário com o `qa-kit` é pendência do projeto dele ([qa-kit-proximos-passos](../docs/propostas/qa-kit-proximos-passos.md)).

> **Atenção, mantenedores:** as histórias de `reference-app/historias/` têm **ambiguidades e lacunas de propósito**, para exercitar a análise de requisitos da `qa-planejar`. Não aponte as ambiguidades na pasta das histórias nem em comentários do código, senão o benchmark perde o valor. Este aviso ficava no `README.md` das histórias e foi movido para cá (ADR-0016, resposta 8).

## Ferramenta (`tools/qa-bench`)

Rode a partir da raiz do repositório:

| Comando | O que faz |
|---|---|
| `tools/gradlew -p tools :qa-bench:run --args="gerar"` | Regrava os Markdown do gabarito a partir dos YAML |
| `tools/gradlew -p tools :qa-bench:run --args="verificar"` | Schema, consistência (IDs únicos, seções, referências) e Markdown em dia. Sai com 1 se algo falhar |
| `tools/gradlew -p tools :qa-bench:run --args="pistas"` | Checagem de pistas no framework. **Erro** (barra a bateria): ID do gabarito, a palavra "gabarito" ou um `termos` de item em `framework/`. **Aviso** (não barra): classes, tópicos, componentes e chaves de história da aplicação de referência. `--avisos` lista cada aviso |
| `tools/gradlew -p tools :qa-bench:run --args="executar benchmark/cenarios/X.yaml"` | Roda o cenário N vezes numa cópia isolada em `%TEMP%/qa-bateria/`, com o Claude Code em modo headless. Precisa de `QA_BATERIA_CLAUDE_EXE` (ou `--claude`) e do token em `CLAUDE_CODE_OAUTH_TOKEN` (gerado com `claude setup-token`, como variável de usuário). O token vai só para o processo do executor, que não herda as demais variáveis `CLAUDE*` e `ANTHROPIC*` e usa um `CLAUDE_CONFIG_DIR` próprio. `--preparar-so` só monta e confere as cópias, sem gastar cota. Para se a checagem de pistas achar erro (`--aceitar-pistas` só em spike). Para com código 3 se a conta atingir o limite de uso (a execução cortada não conta). Opções: `--n`, `--modelo`, `--saida`. O resultado do spike está no ADR-0016 |
| `tools/gradlew -p tools :qa-bench:test` | Testes da ferramenta e do gabarito real (inclui a comparação YAML × Markdown) |

**Para mudar o gabarito:** edite o YAML, rode `gerar` e confira com `verificar`. Os dois arquivos vão no mesmo commit.

## Como rodar um benchmark manual (até a bateria do ADR-0016 existir)

1. Copie `reference-app/` para um diretório temporário, sem `benchmark/`.
   - **Com o framework:** copie como está (inclui `AGENTS.md`, `CLAUDE.md`, `.github/`, `.claude/` e `.qa/`, instalados pelo `QaSync` a partir do `dist/`).
   - **Sem o framework:** apague `AGENTS.md`, `CLAUDE.md`, `.github/instructions`, `.claude/` e `.qa/qa-framework.*` da cópia.
2. Abra no agente avaliado, com o framework sincronizado ou sem ele.
3. Execute a tarefa do cenário.
4. Compare a saída com o gabarito.
