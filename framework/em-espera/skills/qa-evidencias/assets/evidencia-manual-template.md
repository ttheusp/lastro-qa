---
# Evidência de teste MANUAL (ambiente integrado, exploratório). Mesmo modelo da evidência automatizada
# (framework/schemas/evidence.schema.json, ADR-0011), para o relatório tratar os dois juntos.
schemaVersion: "1.0"
traceability:
  story: <CHAVE-JIRA>
  rules: [<REGRA-n>]
  acceptanceCriteria: [<CA-n>]
  risks: [<RISCO-n>]
  technique: <tecnica>            # particao-equivalencia | valor-limite | tabela-decisao | transicao-estados | pairwise | negativo-robustez | risco | contrato
  testCase: <CHAVE-ZEPHYR ou vazio>
  test:
    className: manual
    methodName: <identificador-curto-do-roteiro>
    displayName: <frase do cenário em linguagem de negócio>
    parameters: <variação executada ou vazio>
  layer: <integracao-sistemas | e2e | funcional>
execution:
  environment: <uat | dev | stress>
  infraMode: nao-se-aplica
  commit: <versão ou commit implantado no ambiente>
  pipeline: <link do deploy, se houver>
  startedAt: <AAAA-MM-DDThh:mm:ssZ>
  finishedAt: <AAAA-MM-DDThh:mm:ssZ>
  result: <PASSED | FAILED | SKIPPED>
  executedBy: <nome de quem executou>     # campo extra do registro manual
---
# <displayName>

## Objetivo

<Por que este teste existe, em linguagem de negócio: a regra ou o risco que ele prova.>

## Entradas

| Nome | Valor ou anexo |
|---|---|
| <massa criada> | `anexos/<arquivo>.json` |
| <requisição enviada> | `anexos/<arquivo>.json` |

## Passos

### Passo 1: <Dado/Quando/Então, em linguagem de negócio>

- **Ação:** <o que foi feito: chamada, tela, comando>.
- **Estados depois do passo:**

  | Origem | Conteúdo |
  |---|---|
  | <ex.: payments-db: payment> | `anexos/<arquivo>.json` (consulta usada: `<SELECT …>`) |
  | <ex.: tópico payments.status-changed.v1> | `anexos/<arquivo>.json` |

- **Verificações:** <o que foi comparado e o resultado: PASSED/FAILED>.

### Passo 2: <…>

## Resultado final

| Entidade | Estado final |
|---|---|
| <ex.: payments-db: payment> | `anexos/<arquivo>.json` |

## Observações e desvios

<Comportamento inesperado, defeito aberto (chave), dado que não pôde ser verificado.>
