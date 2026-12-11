---
escopo: <escopo>                # ex.: pedidos-cancelamento
componente: <componente>
projeto-uat: <componente>-api-test
status: em-aprovacao            # rascunho | em-aprovacao | aprovado | concluido | substituido
historias: []                   # chaves citadas pelos testes do escopo (o gate qa:plano-aprovado as aceita daqui)
versao: 1
aprovacao:                      # ADR-0022: preenchido só depois de uma aprovação explícita na conversa
  modo: ""                      # local | mr
  por: ""
  data: ""
  versao: ""
framework: 1.0.0-rc.2
---
# Diagnóstico – <componente> – <escopo>

## 0. Entradas

| Entrada | Situação |
|---|---|
| Componente | Gradle · <JUnit 5/TestNG> · suporte de teste: <biblioteca que o projeto já usa / padrão público> |
| Projeto de uat | <caminho> · <Maven/Gradle> · <TestNG/JUnit 5> |
| Inventário | <qa/diagnosticos/inventario.md de AAAA-MM-DD / não gerado> |
| Mapa do sistema | <encontrado em … / não encontrado> |
| `qa/contexto.md` | <lido / não existe> |
| Histórias | <chaves / nenhuma> |
| Zephyr | <MCP / exportação / sem ligação: lacuna> |
| Histórico de execução | <pipeline … / não sei> |

## 1. Comportamentos

| ID | Comportamento | Origem | Onde no código |
|---|---|---|---|
| COMP-1 | Pedido aberto é cancelado | LOJ-20 CA-1 | `CancelamentoService.java:42` |
| COMP-2 | Pedido faturado não pode ser cancelado | comportamento atual | `CancelamentoService.java:47` |
| COMP-3 | Cancelamento devolve o crédito no mesmo dia | confirmado por Ana Souza (2026-12-09) | `EstornoService.java:18` |

## 2. Cobertura atual

| COMP | Testes (projeto · camada) | Força | O que falta |
|---|---|---|---|
| COMP-1 | `CancelamentoFunctionalTest#deveCancelarPedidoAberto` (componente · funcional); `CancelamentoTest#cancelaPedido` (uat) | completa | — |
| COMP-2 | `CancelamentoTest#naoCancelaFaturado` (uat) | parcial | Só o status 422; corpo do erro e estado não verificados |

## 3. Riscos

| Item | Resposta | Fonte | Observação |
|---|---|---|---|
| RS-01 | sim | mapa + código (`FaturamentoListener.java:31`) | RISCO-1 |
| RS-02 | não sei | código sem `@Version` nem `UPDATE … WHERE status` | P-2 |
| PF-01 | não | migração V4 (índice `pedido(cliente_id, criado_em)`) | — |

| ID | O que pode dar errado | RS/PF | Fonte | I × P | Prioridade |
|---|---|---|---|---|---|
| RISCO-1 | Cancelamento e faturamento quase juntos deixam o pedido faturado depois de cancelado | RS-01, RS-02, RS-05 | mapa + código | 3 × 2 = 6 | alta |

## 4. Dúvidas para o desenvolvedor (uma rodada)

| # | Sobre | O que o código e os testes mostram | Leituras possíveis | Sugestão | Resposta |
|---|---|---|---|---|---|
| 1 | COMP-3 | O código estorna na hora; o teste de uat espera D+1 | (a) mesmo dia; (b) D+1 | (a) | (a), confirmado por Ana Souza |
| 2 | RS-02 | Sem `@Version` nem `UPDATE … WHERE status` | (a) há controle em outro lugar; (b) não há | — | não sabe → P-2 |

## 5. Decisões por teste de uat

| Teste de uat | Risco que elimina | Camada mais baixa | Só o uat revela? | Decisão | Destino | Fonte |
|---|---|---|---|---|---|---|
| `CancelamentoTest#cancelaPedido` | Transição ABERTO → CANCELADO | funcional | não | `remover:duplicado` | fica `CancelamentoFunctionalTest#deveCancelarPedidoAberto` | código + teste local |
| `TransportadoraTest#cotaFrete` | Rota e timeout reais da transportadora | uat | sim: rota do ambiente | `manter` | — | `application-uat.yml` |

**Duplicados: prova**

| Teste removido | Asserção do removido | Coberta por |
|---|---|---|
| `CancelamentoTest#cancelaPedido` | `status = CANCELADO` | `deveCancelarPedidoAberto`: resposta comparada inteira (`Esperados.pedidoCancelado`) |

## 6. Lacunas

| ID | Cenário | Verifica | Origem | Técnica | Camada | Por quê | Prioridade | Lote |
|---|---|---|---|---|---|---|---|---|
| CEN-01 | Cancelamento concorrente com o evento de faturamento | Estado final válido, sem regressão | RISCO-1 | risco | integrado | Duas escritas reais no banco | alta | L2 |
| CEN-02 | Cancelar pedido faturado | Comportamento atual: 422 com corpo inteiro e estado inalterado (P-1) | COMP-2 | transicao-estados | funcional | Caixa-preta pela API | média | L3 |
| CEN-03 | Cancelar com motivo de 500 caracteres | … | COMP-1 | valor-limite | unitário | Regra pura | baixa | fora |

## 7. Perguntas e Zephyr

| ID | Origem | Para quem | Pergunta | Sugestão | Bloqueia |
|---|---|---|---|---|---|
| P-1 | COMP-2 | PO | Pedido faturado pode ser cancelado com estorno? O código recusa | Manter a recusa | CEN-02 (o resultado esperado) |
| P-2 | RS-02 | Dev | Existe controle de concorrência no status do pedido? | — | CEN-01 (o resultado esperado) |

| Caso | Título | Tipo | Teste hoje | Destino do teste | Destino do caso | Quando |
|---|---|---|---|---|---|---|
| LOJ-T41 | `[pedidos] POST /pedidos/{id}/cancelamento - Pedido cancelado` | funcional | `CancelamentoTest#cancelaPedido` | duplicado de funcional local | mantido → `CancelamentoFunctionalTest#deveCancelarPedidoAberto` | L4, passo c |

**Casos novos (lacunas)**

<Gherkin de cada caso novo, como em `zephyr-gherkin.md`, com Status: draft>

## 8. Lotes

| Lote | Itens | a. Componente | b. `-api-test` | c. Zephyr | Situação |
|---|---|---|---|---|---|
| L1 | `CancelamentoTest#limite*` (4 testes) | 1 unitário parametrizado em `PoliticaDeCancelamentoTest` | remover os 4 | LOJ-T43..46 → deprecated | pendente |
| L2 | CEN-01 | 1 integrado concorrente | — | — | pendente (P-2) |

Fora dos lotes: <CEN-n de prioridade baixa; itens a-confirmar (P-n)>.

## 9. Antes e depois

| Camada | Hoje | Depois |
|---|---|---|
| Unitário | | |
| Integrado | | |
| Funcional local | | |
| Contrato | | |
| uat (`-api-test`) | | |
| E2E | | |

Duração de uat que sai (estimada): <minutos / não sei>

## 10. Suposições, lacunas e perguntas

- **Suposições:** …
- **Lacunas:** …
- **Perguntas:** ver a seção 7.
