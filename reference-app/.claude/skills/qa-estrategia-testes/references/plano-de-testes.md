---
# Template do plano de testes (ADR-0015). A skill qa-estrategia-testes preenche; o MR de plano aprova.
historia: PAG-000               # chave do Jira
componente: nome-do-componente
status: em-aprovacao            # rascunho | em-aprovacao | aprovado | substituido
versao: 1                       # incrementa a cada mudança de escopo depois de aprovado
autores: []                     # quem gerou/ajustou (dev + agente)
aprovacao:
  mr: ""                        # link do MR de plano
  aprovadores: []               # preenchido no merge
  data: ""
framework: 1.0.0                # versão do qa-framework usada
---
# Plano de testes – <CHAVE> <título da história>

## 1. Escopo

O que esta história muda (resumo) e o que **não** será testado aqui, com o motivo.

## 2. Rastreabilidade

| Origem | Texto resumido | Riscos | Cenários | Camadas | Situação |
|---|---|---|---|---|---|
| REGRA-1 | … | RISCO-1 | CEN-01, CEN-02 | unitário, funcional | coberto |
| CA-1 | … | — | CEN-03 | funcional | coberto |
| REGRA-4 | … | — | — | — | **não coberto: aguardando P-2** |

## 3. Riscos (de `riscos.md`)

| ID | Checklist | Impacto × Prob. | Resumo | Tratamento |
|---|---|---|---|---|
| RISCO-1 | RS-01, RS-02 | 3 × 2 = 6 (alta) | … | CEN-07 (integrado) |

## 4. Cenários por camada

| ID | Cenário | Técnica | Camada | Por que esta camada | Zephyr (título) | Status Zephyr |
|---|---|---|---|---|---|---|
| CEN-01 | … | valor-limite | unitário | regra pura em PaymentPolicy | — (unitário não é cadastrado) | — |
| CEN-03 | … | particao-equivalencia | funcional | caixa-preta pela API | `[componente] POST /recurso - …` | candidato |
| CEN-09 | … | risco | E2E | jornada crítica JOR-001 | `[Plataforma] … - …` | candidato |

## 5. Ambiente integrado e E2E

O que roda no projeto `<componente>-api-test` (uat) e no E2E do domínio, e o que precisa existir lá (massa, configuração, acesso).

## 6. Performance (checklist PF)

Achados e a necessidade (ou não) de envolver o centro de performance.

## 7. Suposições, lacunas e perguntas

- **Suposições:** …
- **Lacunas:** …
- **Perguntas:** P-1 (PO): … · P-2 (time X): …
