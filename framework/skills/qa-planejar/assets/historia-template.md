---
historia: <CHAVE>
componente: <componente>
status: em-aprovacao            # rascunho | em-aprovacao | aprovado | substituido
autores: []                     # quem gerou ou ajustou (dev, QA, agente)
versao: 1                       # incrementa a cada mudança de escopo depois de aprovado
aprovacao:                      # preenchida só depois de uma aprovação explícita (ADR-0022)
  modo: ""                      # local (na conversa com o agente) | mr (MR de plano, se o time preferir)
  por: ""                       # quem aprovou (git config user.name)
  data: ""                      # AAAA-MM-DDThh:mm
  versao:                       # a versão aprovada; se ficar diferente de versao, o plano precisa ser aprovado de novo
framework: 1.0.0-rc.3
---
# <CHAVE> – <título da história>

## 1. Itens da história

| ID | Texto original (literal ou resumido, preservando limites, tempo e estado) |
|---|---|
| REGRA-1 | … |
| CA-1 | `Cenário: …` |
| DT-1 | … |

Seções ausentes: <nenhuma | quais>

**Escopo:** muda <o quê>. Fora deste plano: <o quê e por quê | nada>.

## 2. Ambiguidades, lacunas e perguntas

| ID | Origem | Tipo | O que falta ou está ambíguo | Leituras possíveis | Impacto no teste |
|---|---|---|---|---|---|
| AMB-1 | REGRA-2 | ambiguidade | "no máximo" não diz se o valor igual ao limite é aceito | (a) igual é aceito; (b) igual é recusado | Define o resultado do valor limite |
| LAC-1 | DT-2 | lacuna | Não diz o que acontece com a transportadora fora do ar | — | Erro devolvido e efeito gravado (RS-09/RS-10) |
| RNF-1 | REGRA-5 | não funcional | Reenvio citado sem o comportamento esperado | — | Idempotência (RS-03) |

| ID | Origem | Para quem | Pergunta | Por que importa | Sugestão |
|---|---|---|---|---|---|
| P-1 | AMB-1 | PO | O pedido com valor **igual** ao limite é aceito? | Resultado do valor limite | Sim (leitura literal) |

## 3. Riscos

Mapa do sistema: <encontrado em … | não encontrado: RS-01, RS-04 e RS-05 viraram perguntas ao time>

**O que a história toca**

| Tipo | Item | Operação | Quem mais lê ou escreve |
|---|---|---|---|
| Entidade | Pedido.status | escreve ABERTO → CANCELADO | job de faturamento (Kafka) |

**Checklist** (uma linha por item; fonte: mapa, código arquivo:linha, história, contexto ou suposição; garantia só é "não" com mapa ou código)

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| RS-01 | sim | mapa + código (`FaturamentoJob.java:57`) | RISCO-1 |
| RS-02 | não sei | mapa (`concurrencyControl: unknown`) | P-4 |
| PF-01 | sim | código (migração V3, sem índice em `cliente_id, criado_em`) | RISCO-3 |

**Riscos**

| ID | O que pode dar errado | Disparador | RS/PF | Fonte | I × P | Prioridade | Tratamento | Perguntas |
|---|---|---|---|---|---|---|---|---|
| RISCO-1 | Um pedido cancelado volta a faturado | Cancelamento e faturamento quase juntos | RS-01, RS-02 | mapa + código | 3 × 3 = 9 | alta | Integrado concorrente + funcional | P-3 |

Performance: <achados> · Envolver o centro de performance: <sim (motivo) | não>
Mapa × código: <divergências | nenhuma>

## 4. Cenários por camada

| ID | Cenário (entrada, estado ou fluxo) | Verifica | Origem | Técnica | Camada | Por que esta camada |
|---|---|---|---|---|---|---|
| CEN-01 | Frete grátis no valor mínimo, mínimo − 0,01 e + 0,01 | Decisão de frete | REGRA-1 | valor-limite | unitário | Regra pura na política |
| CEN-05 | Consulta sem cache busca na origem externa (a origem devolve datas com offset −03:00) | Resposta inteira (dados, datas convertidas para UTC, origem `EXTERNA`), cache gravado | CA-1, CA-4, REGRA-3 | particao-equivalencia, valor-limite | funcional | Caixa-preta pela API, um fluxo |
| CEN-09 | Cancelamento concorrente com faturamento | Estado final cancelado, sem evento de faturado | RISCO-1 | risco | integrado | O risco está no UPDATE concorrente no banco real |

Ambiente integrado e E2E: <o que roda em `<componente>-api-test` e no E2E, e o que precisa existir lá>

**Rastreabilidade**

| Origem | Texto resumido | Riscos | Cenários | Camadas | Zephyr | Situação |
|---|---|---|---|---|---|---|
| REGRA-1 | Frete grátis acima do mínimo | — | CEN-01 | unitário | — | coberto |
| CA-1 | Consulta sem cache | RISCO-2 | CEN-05 | funcional | Caso 1 | coberto |
| CA-3 | Consulta paginada | — | CEN-07 | funcional | Caso 3 | parcial (falta a última página: P-5) |
| REGRA-4 | Expiração do cache | — | — | — | — | **não coberto: aguardando P-2** |

## 5. Casos do Zephyr

Resumo: <n> casos, <n> steps · <n> candidato · <n> manual

### Caso 1 – `[<componente>] GET /recurso - <resultado esperado>`

Crítico: sim · Regressivo: sim · Status: candidato · Stack: API · Tipo: funcional · Funcionalidade: <…> · Cenários: CEN-05

```gherkin
# language: pt
# Rastreabilidade: <CHAVE> | CA-1, CA-4 | REGRA-3 | RISCO-2 | Técnica: particao-equivalencia
# Automação prevista: <Classe>#<metodo>
Funcionalidade: <funcionalidade>

  Cenário: <descrição do fluxo>
    Dado …
    Quando …
    Então …
    E …
```

Cenários que não viram caso: CEN-01 (unitário), CEN-09 (integrado).

## 6. Suposições, lacunas e perguntas

- **Suposições:** …
- **Lacunas:** …
- **Perguntas:** ver a seção 2.
