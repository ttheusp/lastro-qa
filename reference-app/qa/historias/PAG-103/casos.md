---
historia: PAG-103
componente: payment-initiation-service
etapa: design-de-casos
status: em-aprovacao        # aprovação PROVISÓRIA do agente (validação noturna); revisar no MR de plano
gerado-em: 2026-12-01
framework: 0.1.0
---
# Casos de teste (Zephyr) – PAG-103 Cancelar pagamento pendente

Resumo: **8 casos, 11 steps** · 1 automatizado em 01/12/2026 (Caso 7, E2E) · 7 candidato · 0 manual · 3 casos com resultado **a confirmar** (P-1, P-4 e parte do E2E)

## Caso 1

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - Pagamento pendente fica cancelado` |
| Crítico | sim (JOR-002 é crítica) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente`. **Falha hoje: expõe defeito no evento (`amount` numérico)** |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-01, CEN-06 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | CA-1 | REGRA-1, REGRA-4 | Técnica: transicao-estados
# Automação prevista: PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente
Funcionalidade: Cancelamento de pagamento

  Cenário: Cancelar pagamento pendente de liquidação
    Dado um pagamento pendente de liquidação
    Quando a empresa cancela o pagamento
    Então o pagamento fica com status "Cancelado"
    E a mudança de status para "Cancelado" é publicada para o pagamento
```

## Caso 2

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - Cancelamento recusado para pagamento finalizado` |
| Crítico | sim |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado` (2 steps) |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-03 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | CA-2 | REGRA-3 | Técnica: transicao-estados, negativo-robustez
# Automação prevista: PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado
Funcionalidade: Cancelamento de pagamento

  Cenário: Recusar cancelamento de pagamento já finalizado
    Dado um pagamento com status "<status>"
    Quando a empresa tenta cancelar o pagamento
    Então o cancelamento é recusado com o erro "INVALID_STATUS_TRANSITION"
    E o pagamento continua com status "<status>"

    Exemplos:
      | status    |
      | Liquidado |
      | Rejeitado |
```

## Caso 3: resultado a confirmar (P-4)

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - <a confirmar P-4: recusado ou aceito sem efeito novo>` |
| Crítico | não |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-04, CEN-13 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | REGRA-1, REGRA-3 | RISCO-4 | Técnica: transicao-estados, negativo-robustez
Funcionalidade: Cancelamento de pagamento

  Cenário: Cancelar novamente um pagamento já cancelado
    Dado um pagamento cancelado
    Quando a empresa cancela o pagamento novamente
    Então <a confirmar P-4>
    E nenhuma nova mudança de status é publicada
```

## Caso 4: resultado a confirmar (P-1)

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - <a confirmar P-1: cancelamento após o horário de corte>` |
| Crítico | sim |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-05 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | REGRA-2 | Técnica: valor-limite
Funcionalidade: Cancelamento de pagamento

  Cenário: Cancelar pagamento depois do horário de corte
    Dado o horário de corte do arranjo <a confirmar P-1>
    E um pagamento pendente de liquidação
    Quando a empresa cancela o pagamento <momento>
    Então <a confirmar P-1>

    Exemplos:
      | momento                    |
      | 1 minuto antes do corte    |
      | exatamente no corte        |
      | 1 minuto depois do corte   |
```

> Os momentos têm resultados diferentes (antes = aceito; depois = recusado). Por isso, depois da resposta à P-1, este caso **vira dois**: "aceito até o corte" e "recusado após o corte". O limite exato vai para o caso cujo resultado a P-1 definir.

## Caso 5

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - Pagamento inexistente não encontrado` |
| Crítico | não |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-07 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | LAC-3 (DT-1) | REGRA-1 | Técnica: negativo-robustez
Funcionalidade: Cancelamento de pagamento

  Cenário: Cancelar pagamento que não existe
    Dado um identificador de pagamento que não existe
    Quando a empresa tenta cancelar o pagamento
    Então o cancelamento é recusado com o erro "PAYMENT_NOT_FOUND"
```

## Caso 6

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] WRITE payments.status-changed.v1 - Evento de cancelamento conforme contrato` |
| Crítico | sim |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato`. **Falha hoje: `amount` numérico viola o contrato** |
| Stack | Mensageria |
| Tipo de teste | contrato |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-10 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | REGRA-4, DT-3 | RISCO-6 | Técnica: contrato
# Automação prevista: PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato
Funcionalidade: Contrato do evento de mudança de status

  Cenário: Evento de cancelamento respeita o contrato
    Dado um pagamento pendente de liquidação
    Quando a empresa cancela o pagamento
    Então o evento de mudança de status publicado respeita integralmente o contrato "payments.status-changed.v1"
    E o valor do pagamento é publicado como texto com duas casas decimais
```

## Caso 7 (E2E)

| Campo | Valor |
|---|---|
| Título | `[Pagamentos] Cancelamento de pagamento pendente - Pagamento termina cancelado mesmo com liquidação posterior` |
| Crítico | sim |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `JornadaCancelamentoPagamentoE2ETest#deveTerminarCanceladoQuandoResultadoDoArranjoChegaDepoisDoCancelamento` (@Tag `jornada-cancelamento-pagamento`). **Falha hoje: expõe o defeito D-2 (`defeito-PAG-103-D2`): o processor sobrescreve CANCELLED por SETTLED.** Parcial: o consentimento (P-7) e a reação do arranjo (P-2) não são verificados. Pulado com motivo se o ambiente não tem atraso do arranjo controlável (uat) |
| Stack | API |
| Tipo de teste | aceitação |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-16 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | REGRA-1, REGRA-4 | RISCO-1, RISCO-2 | Técnica: risco | Jornada JOR-002
Funcionalidade: Jornada de cancelamento de pagamento

  Cenário: Pagamento cancelado antes da liquidação
    Dado um consentimento autorizado
    E um pagamento iniciado com esse consentimento
    Quando a empresa cancela o pagamento antes do resultado do arranjo
    E o arranjo informa o resultado da liquidação
    Então o pagamento termina com status "Cancelado"
    E o consentimento fica <a confirmar P-7>
```

## Caso 8 (ambiente integrado)

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments/{id}/cancel - Cancelamento em ambiente integrado publica evento` |
| Crítico | não |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Cancelamento de pagamento |
| Cenários do plano | CEN-17 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-103 | CA-1 | REGRA-4 | Técnica: particao-equivalencia
Funcionalidade: Cancelamento de pagamento (ambiente integrado)

  Cenário: Cancelar pagamento com os componentes reais
    Dado um pagamento pendente criado no ambiente integrado
    Quando a empresa cancela o pagamento
    Então o pagamento fica com status "Cancelado"
    E a mudança de status é publicada no tópico do ambiente
```

## Cenários do plano que não viraram caso

| Cenário | Camada | Motivo |
|---|---|---|
| CEN-02 | unitário | Unitários não são cadastrados |
| CEN-09, CEN-11, CEN-12, CEN-14, CEN-15 | integrado | Integrados locais não são cadastrados (suposição a confirmar). CEN-11, CEN-14 e CEN-15 moram em outros componentes (processor, consent) |
| CEN-08 | — | Sem autenticação na aplicação de referência (P-6) |

## Suposições, lacunas e perguntas

- **Suposições:**
  - integrados locais não vão ao Zephyr;
  - Stack `Mensageria` para o caso de tópico (Caso 6);
  - Stack `API` para o E2E, porque é a plataforma de pagamentos via API.
- **Lacunas:** os resultados de P-1, P-4 e P-7 estão pendentes nos Casos 3, 4 e 7.
- **Perguntas:** as mesmas do plano.
