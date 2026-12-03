# 06. O ciclo de uma história

Do refinamento ao relatório, com as skills `qa-*` no chat do Copilot. Cada skill grava um arquivo em `qa/historias/<CHAVE>/`, no repositório do componente, e a próxima lê o que a anterior gravou. **Rode sempre no mesmo repositório**, com a mesma chave da história.

## Visão geral

| # | Quando | Comando | Grava | Quem decide |
|---|---|---|---|---|
| 1 | Refinamento | `/qa-analise-requisitos PROJ-123` | `analise.md` | O time responde às perguntas |
| 2 | Refinamento técnico | `/qa-analise-risco PROJ-123` | `riscos.md` | — |
| 3 | Refinamento técnico | `/qa-estrategia-testes PROJ-123` | `plano.md` (`status: em-aprovacao`) | **A1** no MR de plano |
| 4 | Refinamento técnico | `/qa-design-casos PROJ-123` | `casos.md` | **A2** no MR de plano |
| — | | **Merge do MR de plano** | `status: aprovado` | |
| 5 | Desenvolvimento | `/qa-automacao PROJ-123` | Código de teste | **A3**: code review |
| 6 | Desenvolvimento | `/qa-evidencias PROJ-123` | Evidências revisadas | — |
| 7 | Fim da história | `/qa-relatorio PROJ-123` | `relatorio.md`, `matriz.md` | — |

Fora do ciclo de cada história: `/qa-mapa-sistema` ([02, item 4](02-componente-existente.md#4-mapa-do-sistema)), `/qa-revisao-suite` e `/qa-refatoracao-testes` ([02, item 6](02-componente-existente.md#6-testes-que-já-existem)).

**Sem `/` no chat?** Peça em linguagem natural, por exemplo "faça a análise de risco da PROJ-123 com o qa-framework". O núcleo tem o roteiro das etapas.

## 1. Análise de requisitos

```text
/qa-analise-requisitos PROJ-123
```

Com o MCP do Jira, o agente lê a história. Sem ele, cole a história (Regras, Critérios de aceite e Definições técnicas) na mesma mensagem.

O `analise.md` numera as regras e os critérios (`REGRA-n`, `CA-n`) e lista as ambiguidades, as lacunas, os requisitos não funcionais esquecidos e as **perguntas para o refinamento**, cada uma com quem deve responder. **Leve as perguntas ao refinamento.** As respostas voltam para a história, e o agente atualiza a análise se você pedir.

## 2. Análise de risco

```text
/qa-analise-risco PROJ-123
```

Cruza a análise com o checklist de riscos do framework e com o **mapa do sistema** (`.qa/system-map/`): quem mais escreve na mesma entidade, que eventos chegam fora de ordem, que estados são terminais. Classifica cada `RISCO-n` por impacto × probabilidade e aponta o trecho de código que sustenta cada um.

Sem mapa, a análise sai mais pobre e avisa. Num componente sem mapa, rode antes o `/qa-mapa-sistema`.

## 3. Estratégia e 4. Casos: o plano

```text
/qa-estrategia-testes PROJ-123
```

```text
/qa-design-casos PROJ-123
```

- O **`plano.md`** distribui os cenários pelas camadas (unitário, integrado, funcional, contrato, integração entre sistemas, E2E), com a justificativa de cada camada, a técnica de design e a rastreabilidade (`REGRA-n` / `CA-n` → `RISCO-n` → cenário). Cenários de "integração entre sistemas" e "funcional (uat)" vão para o `<componente>-api-test` ([04](04-projeto-de-teste-do-ambiente-integrado.md)).
- O **`casos.md`** transforma os cenários que viram caso do Zephyr em Gherkin, com as variações do mesmo resultado agrupadas num caso só. Unitários e integrados ficam só no plano.

**O agente para e pede aprovação** depois de cada um (N-01). Revise na conversa, peça ajustes e só então siga.

## O MR de plano (A1 e A2)

O plano é aprovado **antes do código de teste**, num MR que só tem os arquivos da história:

1. Numa branch nova, comite `qa/historias/PROJ-123/` (`analise.md`, `riscos.md`, `plano.md`, `casos.md`).
2. Abra o MR com o título **`QA: plano PROJ-123`**.
3. Peça ao agente o **resumo para o Jira** (perguntas abertas, riscos altos, cenários por camada, link do MR). Ele mostra o texto e só publica com o seu "sim" (N-08). Sem MCP, cole você.
4. **Quem aprova:** o QA do time. Na transição, um dev que **não** é o autor (de preferência o tech lead), com o QA da vertical revisando por amostragem. Use a aprovação de MR do GitLab.
5. Com as aprovações, peça ao agente para mudar o `status` do plano para `aprovado` (ou edite a linha) e faça o **merge**. O merge é o registro da aprovação: quem, quando e o quê.
6. **Zephyr:** depois do merge, cadastre os casos do `casos.md`. Com o MCP do Zephyr, o agente mostra o que vai criar e espera o "sim". Sem ele, cadastre à mão. Anote as chaves no `casos.md`.

**Por que um MR separado:** o gate `qa:plano-aprovado` recusa um MR com teste de `@QaEvidence(historia = "PROJ-123")` se a branch de destino não tiver o `plano.md` com `status: aprovado`. Plano e código no mesmo MR não passam.

**Mudou o escopo depois?** Atualize o plano no MR do código. A revisão vê a diferença.

**Sugestão de processo** (decisão da empresa, não do framework): "plano de testes aprovado" na DoR e "casos do Zephyr como `automatizado` ou `manual`" na DoD.

## 5. Automação

```text
/qa-automacao PROJ-123
```

- O agente lê o `plano.md`. Se o `status` não for `aprovado`, **ele para** e pede o link do MR de plano.
- Implementa **exatamente** os cenários do plano, cada um na camada decidida, com `@QaEvidence` (história, regras, critérios, riscos, técnica, caso do Zephyr, camada), massa própria, sem espera fixa e com asserção completa.
- Atualiza o `casos.md`: Status `automatizado` e `Classe#metodo`.
- Cenários do `-api-test`: abra os dois projetos no mesmo workspace e peça só esses cenários lá.

Rode os testes e os gates na máquina ([05](05-testes-locais.md)) e abra o MR. O **code review é a A3**: o revisor confere o código contra o plano aprovado. O agent `qa-revisor` ajuda nisso, só lendo.

## 6. Evidências

```text
/qa-evidencias PROJ-123
```

Revisa as evidências que os testes geraram (`build/qa-evidences/`): a rastreabilidade copiada do plano, o estado intermediário de cada passo, títulos em linguagem de negócio, credenciais mascaradas (dado de negócio não é mascarado). Aponta o teste que não prova o efeito. No CI, o `qa:evidencias` faz a parte determinística disso e gera a matriz.

## 7. Relatório

```text
/qa-relatorio PROJ-123
```

Um documento, três seções: **negócio** (o que foi provado e o que ficou de fora), **técnico** (camadas, falhas, achados) e **auditoria** (a cadeia regra → risco → técnica → caso → teste → evidência → resultado). Os números vêm da **matriz** que o `qa:evidencias` gera como artefato do pipeline: baixe o `matriz.md` do job e salve em `qa/historias/PROJ-123/`. O relatório não inventa número.

Publicar no Jira ou anexar no Zephyr, só depois de ver o texto e dizer "sim".

## Atalhos e cuidados

- **História pequena** (uma regra, sem integração): faça todas as etapas, mas peça ao agente um plano enxuto. A aprovação continua obrigatória.
- **O agente pulou uma etapa ou escreveu teste sem plano aprovado:** diga "siga o qa-framework" e registre o caso no piloto ([07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto)).
- **Uma conversa por etapa** funciona melhor que uma conversa longa: os arquivos em `qa/historias/` levam o contexto de uma etapa à outra.
