# Matriz de rastreabilidade

> Gerada por `tools/evidence` em 2026-12-01T07:25Z a partir de 6 evidência(s). **Não edite à mão:** gere de novo.

## PAG-103

Plano: `reference-app/qa/historias/PAG-103/plano.md` (status: `em-aprovacao`)

| Item | No plano | Resumo | Testes | Situação |
|---|---|---|---|---|
| REGRA-1 | sim | Só cancela pendente | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (funcional, FAILED)<br>`PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` (funcional, PASSED) | **falhou** |
| REGRA-2 | sim | Antes do horário de corte | — | **sem evidência** |
| REGRA-3 | sim | Liquidado ou rejeitado não cancela | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` (funcional, PASSED)<br>`PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` (funcional, PASSED) | passou |
| REGRA-4 | sim | Cancelamento comunicado | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (funcional, FAILED)<br>`PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` (contrato, FAILED) | **falhou** |
| CA-1 | sim | Cancelar pendente → Cancelado + publicado | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (funcional, FAILED) | **falhou** |
| CA-2 | sim | Cancelar liquidado → recusado | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` (funcional, PASSED)<br>`PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` (funcional, PASSED) | passou |
| RISCO-1 | sim | RS-01, RS-02, RS-08 | `LiquidacaoAposCancelamentoIntegrationTest#deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento` (integrado, FAILED) | **falhou** |
| RISCO-2 | sim | RS-14 | — | **sem evidência** |
| RISCO-6 | sim | RS-12 | `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` (contrato, FAILED) | **falhou** |
| RISCO-7 | sim | RS-13 | — | **sem evidência** |
| RISCO-3 | sim | RS-10, PF-09 | — | **sem evidência** |
| RISCO-4 | sim | RS-03 | — | **sem evidência** |
| RISCO-5 | sim | RS-05 | — | **sem evidência** |

### Execuções

| Teste | Camada | Técnica | Zephyr | Resultado | Passos | Estados | Evidência |
|---|---|---|---|---|---|---|---|
| `LiquidacaoAposCancelamentoIntegrationTest#deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento` | integrado | transicao-estados | — | FAILED | 4 | 5 | `reference-app/components/payment-status-processor/build/qa-evidences/LiquidacaoAposCancelamentoIntegrationTest/deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento/evidence.json` |
| `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` | funcional | transicao-estados | — | FAILED | 3 | 5 | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveCancelarPagamentoPendente/evidence.json` |
| `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` | funcional | transicao-estados | — | PASSED | 2 | 3 | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRecusarCancelamentoDePagamentoFinalizado-1_pagamento_liquidado/evidence.json` |
| `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` | funcional | transicao-estados | — | PASSED | 2 | 3 | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRecusarCancelamentoDePagamentoFinalizado-2_pagamento_rejeitado/evidence.json` |
| `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` | funcional | negativo-robustez | — | PASSED | 1 | 1 | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRetornarNaoEncontradoQuandoPagamentoNaoExiste/evidence.json` |
| `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` | contrato | contrato | — | FAILED | 2 | 2 | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentStatusChangedContractTest/deveSerializarEventoDeCancelamentoConformeContrato/evidence.json` |

Total: 6 execução(ões), 3 passaram, 3 falharam, 0 puladas.
