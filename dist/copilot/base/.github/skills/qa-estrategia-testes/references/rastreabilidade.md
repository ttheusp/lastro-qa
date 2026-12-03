---
id: rastreabilidade
camada: nucleo
descricao: Identificadores e matriz de rastreabilidade da história à evidência.
---
# Rastreabilidade

## Cadeia

**História → Regra / Critério de aceite → Risco → Técnica → Caso de teste (Zephyr) → Código do teste → Evidência**

Toda Regra e todo CA precisa estar **coberto ou justificado** (N-02).

## Identificadores

| Elemento | Formato | Origem |
|---|---|---|
| História | Chave do Jira (ex.: `PAG-101`) | Jira |
| Regra | `REGRA-n` (ordem na seção Regras da história) | Atribuído na análise, quando a história não numera |
| Critério de aceite | `CA-n` (ordem na seção Critérios) | Idem |
| Requisito não funcional levantado | `RNF-n` | Análise de requisitos |
| Risco | `RISCO-n` | Análise de risco |
| Cenário | `CEN-n` | Estratégia e design |
| Caso do Zephyr | Chave do Zephyr (ex.: `PAG-T123`) | Zephyr |
| Teste | `Classe#metodo` (+ parâmetros) | Código |
| Evidência | Caminho do artefato (`qa-evidences/<teste>/evidence.json`) | Pipeline |

Se a numeração foi atribuída pelo agente, **mostre-a junto do texto original** no começo da análise, para todos usarem a mesma.

## Matriz (formato do plano e do relatório)

```markdown
| Origem | Texto resumido | Riscos | Cenários | Camadas | Zephyr | Situação |
|---|---|---|---|---|---|---|
| REGRA-1 | Frete grátis a partir do valor mínimo do pedido | RISCO-1 | CEN-02, CEN-03 | unit, func | LOJ-T12 | coberto |
| CA-3 | Troca de endereço antes do despacho | RISCO-2 | CEN-09 | func, int | LOJ-T15 | coberto |
| REGRA-4 | Prazo de devolução | — | — | — | — | **não coberto: aguardando definição (pergunta P-2)** |
```

`Situação` aceita os valores: `coberto`, `parcial (o que falta)`, `não coberto: <justificativa>`.

## No código

- Os testes funcional, de contrato, de integração e E2E têm `@QaEvidence(historia, criterios, riscos, tecnica)` (T-19).
- No Gherkin do Zephyr, a primeira linha de comentário traz a história, os CAs, as regras e os riscos, e cada cenário cita a `Classe#metodo`.
- O relatório (`qa-relatorio`) é montado a partir da matriz e dos metadados das evidências, sem digitação manual.
