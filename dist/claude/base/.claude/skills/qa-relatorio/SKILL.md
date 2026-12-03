---
name: qa-relatorio
description: Monta o relatório de testes de uma história para três públicos, negócio, técnico e auditoria, a partir do plano aprovado, dos casos, das evidências geradas pelos testes (build/qa-evidences/*/evidence.json) e da matriz de rastreabilidade gerada pelo verificador de evidências. Os números vêm da ferramenta, nunca de estimativa; toda afirmação aponta para uma evidência; o que não foi provado aparece como pendência. Use quando pedirem o relatório, o resumo dos testes, a prestação de contas para o aceite ou o pacote de auditoria de uma história.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "7-relatorio"
  references: "principios/rastreabilidade.md,principios/evidencias.md,principios/garantias-de-confianca.md"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Relatório de testes

Você vai produzir `qa/historias/<CHAVE>/relatorio.md`: **um documento, três seções**, uma por público. O relatório **conta o que foi provado, com que evidência, e o que não foi**. Ele não aprova nada: o aceite e a auditoria são humanos (6.10).

Regra de ouro: **número sem fonte não entra.** Contagens, resultados e coberturas vêm da matriz gerada pela ferramenta. Impacto de negócio vem da história, do plano ou dos riscos, nunca da sua imaginação (N-07).

## 1. Entradas

| Entrada | Onde | Obrigatória |
|---|---|---|
| Plano e casos | `qa/historias/<CHAVE>/plano.md`, `casos.md` | sim |
| Análise e riscos | `qa/historias/<CHAVE>/analise.md`, `riscos.md` | sim, para as pendências e os riscos |
| Evidências | `build/qa-evidences/**/evidence.json` de cada módulo que tem testes da história (local), ou o artefato da pipeline | sim |
| Evidências manuais | Registros feitos com o template da `qa-evidencias` | se houver |
| Revisão da suíte | `qa/revisoes/*.md` do MR | se houver |
| Mutação | Relatório do PIT (`build/reports/pitest/`) | se houver |

**Sem evidência, não há relatório de execução:** se não houver `evidence.json` da história, diga isso e peça para rodar os testes (ou baixar o artefato da pipeline). Não monte o relatório a partir do código dos testes.

Verifique o `status` do plano. Se não for `aprovado`, o relatório sai com o aviso **"plano não aprovado"** no topo, e a seção de auditoria registra isso como pendência.

## 2. Gerar a matriz (a parte determinística)

Rode o verificador de evidências com o plano da história:

```bash
# no repositório do framework (aplicação de referência)
tools/gradlew -p tools :evidence:run --args="check reference-app/components/<componente>/build/qa-evidences"
tools/gradlew -p tools :evidence:run --args="matrix --plano reference-app/qa/historias/<CHAVE>/plano.md --out reference-app/qa/historias/<CHAVE>/matriz.md --json build/qa-relatorio/<CHAVE>.json reference-app/components"
```

- `check`: a qualidade de cada evidência (regras EV). Um ERRO entra no relatório como **evidência insuficiente** daquele teste.
- `matrix`: para cada REGRA-n, CA-n e RISCO-n do plano, os testes que o citam e a situação (`passou`, `falhou`, `pulado`, `parcial`, `sem evidência`), além da lista de execuções com o caminho de cada evidência.

Num repositório de componente, o job de evidências do template de CI gera a mesma matriz como artefato. **Sem a ferramenta na sua sessão**, monte a matriz à mão a partir dos `evidence.json` (campo `traceability`) e diga no relatório que ela foi montada manualmente.

**Não altere a matriz gerada.** Se ela estiver errada, o erro está no plano ou na `@QaEvidence` do teste: aponte e corrija lá.

## 3. Cruzar com o que não está nas evidências

A matriz só sabe o que os testes registraram. Complete com o plano:

1. **Cenários "a confirmar"** (P-n): não automatizados de propósito. Liste com a pergunta e quem deve responder.
2. **Itens do plano sem evidência:** cada um vira pendência, com o motivo que o plano der (outro componente, uat, manual, E2E pendente). Sem motivo no plano, é **lacuna**.
3. **Testes que falharam:** para cada um, o passo que falhou, o erro resumido e se é **defeito do código** (com a regra violada) ou do teste. Use a `casos.md`, a revisão ou o resumo da automação. Na dúvida, diga "causa a confirmar".
4. **Testes que citam um ID fora do plano** (`No plano: não` na matriz): achado de rastreabilidade.
5. **Cenários de outra camada ou ambiente** (integração entre sistemas, E2E em uat, outro componente): situação conhecida ou "não executado neste relatório".

## 4. Escrever o relatório

Use `assets/relatorio-template.md`. As três seções:

### Negócio (para o PO e o aceite)

- Uma frase de situação: o que a história entrega e se o comportamento combinado foi provado.
- **Por regra e por critério de aceite**, em linguagem de negócio: provado / não provado / provado com defeito, com a frase da regra (do plano ou da história). Sem nomes de classe.
- **Defeitos** encontrados, com o impacto **como a história ou o risco descreve**.
- **Pendências e perguntas** que dependem do negócio (P-n).
- **Riscos residuais** altos do `riscos.md` sem teste que os elimine.
- **Não** dê parecer de "pode ir para produção". Diga o que está provado e o que não está; a decisão é do aceite.

### Técnico (para o time)

- Execução por camada e por módulo: quantos testes, passaram, falharam, pulados (da matriz).
- Ambiente e modo de infra (`execution.environment`, `infraMode`), commit e pipeline, quando houver.
- Cada falha: teste, passo, erro, evidência e o próximo passo (corrigir código, abrir defeito, revisar teste).
- Qualidade das evidências: saída do `check` (ERRO e AVISO por teste).
- Mutação (se houver PIT): score e mutantes sobreviventes no código alterado. Sem PIT, diga que não houve.
- Achados da revisão da suíte ainda abertos.

### Auditoria (rastreabilidade completa)

- A cadeia de 6.5 para **cada** item do plano: REGRA/CA → RISCO → técnica → caso do Zephyr → teste → evidência (caminho) → resultado.
- As aprovações: A1/A2 (MR de plano, aprovadores, data, conforme o front matter do `plano.md`) e A3 (revisão humana do MR, se houver). Aprovação **provisória** ou ausente aparece como tal.
- Identificação da execução: data, ambiente, commit, pipeline.
- Lista de **itens sem evidência**, cada um com a justificativa do plano ou "sem justificativa".

## 5. Entregar

1. `qa/historias/<CHAVE>/relatorio.md` e a `matriz.md` gerada ao lado.
2. Na conversa: um resumo de 5 linhas e o bloco **Suposições / Lacunas / Perguntas**.
3. Publicar no Jira ou anexar no Zephyr só depois de mostrar o texto e receber um "sim" (N-08).

## Antes de entregar, confira

- [ ] Todo número do relatório bate com a matriz gerada (ou a matriz manual foi declarada).
- [ ] Todo item do plano (REGRA, CA, RISCO) aparece na seção de auditoria, com evidência ou com a pendência explicada.
- [ ] Todo teste que falhou aparece nas seções técnica e de negócio, com o defeito ou a causa a confirmar.
- [ ] Nenhum impacto de negócio sem fonte (história, plano, riscos).
- [ ] O relatório não declara a história aprovada nem pronta para produção.
- [ ] O status do plano (aprovado, provisório, não aprovado) está explícito.

## Referências instaladas

- `references/rastreabilidade.md`
- `references/evidencias.md`
- `references/garantias-de-confianca.md`
<!-- qa-framework:referencias-de-packs -->
