---
historia: PAG-101
componente: payment-initiation-service
etapa: design-de-casos
status: em-aprovacao        # aprovado junto com o plano (MR de plano, ADR-0015); aprovação PROVISÓRIA na validação da orquestração de 01/12/2026, a revisar pelo mantenedor
gerado-em: 2026-12-01
framework: 0.1.0
---
# Casos de teste (Zephyr) – PAG-101 Iniciar pagamento com consentimento

> **Aprovação (A2): PROVISÓRIA**, dada na validação da orquestração de 01/12/2026, **a revisar pelo mantenedor.** Nada foi cadastrado no Zephyr. Os casos entram no MR de plano junto com o [`plano.md`](plano.md).

Resumo: **24 casos, 86 steps** · 15 automatizado · 9 candidato · 0 manual. Os casos marcados "(a confirmar P-n)" têm resultado pendente de resposta ao PO e não foram resolvidos aqui.

> **Automação (skill qa-automacao, 01/12/2026), com a aprovação PROVISÓRIA:** os casos com resultado definido estão com Status `automatizado` e a linha `# Automação:` com `Classe#metodo` (módulo `components/payment-initiation-service`, `src/functionalTest`). Nos casos "pendentes em parte", só a parte definida foi automatizada, e a linha diz o que ficou de fora. Os casos "a confirmar" inteiros continuam `candidato`. Nada foi gravado no Zephyr (N-08). Os unitários e integrados estão na seção "Cenários do plano que não viraram caso".

**Critério do campo Crítico:** sim quando o caso cobre:

- o passo "iniciar o pagamento" da jornada crítica JOR-001 no que mexe com dinheiro ou consentimento (REGRA-1, REGRA-2, REGRA-5); ou
- um risco de prioridade alta (RISCO-1 a RISCO-8).

**Stack:** `API` para os casos de `POST /payments` e para as jornadas; `Mensageria` para os casos do tópico (título com `WRITE`).

---

## Caso 1

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento criado pendente de liquidação e enviado ao arranjo` |
| Crítico | sim (JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-08, CEN-19 (140/40), CEN-21 (100) |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1 | REGRA-2, REGRA-3, REGRA-4, REGRA-5 | RISCO-5 | Técnica: particao-equivalencia, valor-limite
# Automação: PaymentCreationFunctionalTest#deveCriarPagamentoPendenteEEnviarAoArranjoQuandoConsentimentoAutorizado
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento válido é criado pendente de liquidação e enviado ao arranjo
    Dado um consentimento autorizado e não expirado, com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de <valor> para <credor>, com <chave de idempotência>
    Então o pagamento é criado com status "Pendente de liquidação", o valor <valor>, a moeda BRL e o credor informado
    E o pagamento recebe um identificador fim a fim no padrão do arranjo
    E o pagamento fica gravado com os mesmos dados
    E um único pedido de liquidação desse pagamento é enviado ao arranjo

    Exemplos:
      | valor     | credor                             | chave de idempotência       |
      | R$ 500,00 | um credor com nome e conta típicos | uma chave típica            |
      | R$ 0,01   | um credor com nome e conta típicos | uma chave típica            |
      | R$ 999,99 | um credor com nome e conta típicos | uma chave típica            |
      | R$ 500,00 | um credor com nome de 140 letras   | uma chave típica            |
      | R$ 500,00 | um credor com conta de 40 posições | uma chave típica            |
      | R$ 500,00 | um credor com nome e conta típicos | uma chave com 100 caracteres |
```

## Caso 2

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] WRITE payments.status-changed.v1 - Criação publicada como pendente de liquidação (a confirmar P-12)` |
| Crítico | não (RISCO-14, baixa) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | Mensageria |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-09 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1 | REGRA-6, DT-4 | RISCO-14 | Técnica: transicao-estados
# Automação prevista: PaymentCreationFunctionalTest#devePublicarCriacaoComoPendenteDeLiquidacao
# A confirmar (P-12): a criação conta como mudança de status? Hoje o evento é publicado.
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: A criação do pagamento é publicada como pendente de liquidação
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 500,00
    Então é publicada uma única mudança de status do pagamento, com status "Pendente de liquidação" e os dados do pagamento <a confirmar P-12>
    E a mudança é publicada com a chave do pagamento, o identificador do evento, o tipo "PaymentStatusChanged" e a versão 1
```

## Caso 3

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento aguardando autorização` |
| Crítico | sim (REGRA-1, JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-10 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-2 | REGRA-1 | — | Técnica: particao-equivalencia
# Automação: PaymentCreationFunctionalTest#deveRecusarPagamentoQuandoConsentimentoAguardandoAutorizacao (parcial: o registro e o aviso da recusa aguardam a P-4)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento com consentimento aguardando autorização é recusado
    Dado um consentimento aguardando autorização
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o pagamento é recusado com o erro "CONSENT_NOT_AUTHORISED" (422), apontando o consentimento
    E nenhum pedido de liquidação é enviado ao arranjo
    E o registro e o aviso da recusa seguem a resposta de P-4 <a confirmar P-4>
```

## Caso 4

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento não utilizável (código a confirmar P-5)` |
| Crítico | sim (REGRA-1, JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-11 |

O caso **vira mais de um** quando P-5 for respondida: um caso por código de erro. Os exemplos que ficarem com `CONSENT_NOT_AUTHORISED` passam a ser steps do Caso 3.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-2 | REGRA-1 | RISCO-8 | Técnica: tabela-decisao
# Automação: PaymentCreationFunctionalTest#deveRecusarPagamentoQuandoConsentimentoNaoUtilizavel (parcial: 422, formato de erro do contrato e nenhum pedido ao arranjo; o código aguarda a P-5)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento com consentimento que não pode ser usado é recusado
    Dado um consentimento <situação>
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o pagamento é recusado (422) com o código <a confirmar P-5>
    E nenhum pedido de liquidação é enviado ao arranjo

    Exemplos:
      | situação                                       |
      | rejeitado pelo cliente                         |
      | revogado                                       |
      | expirado                                       |
      | consumido                                      |
      | autorizado, com a data de expiração já vencida |
```

## Caso 5

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento recusado para consentimento inexistente` |
| Crítico | sim (REGRA-1, JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-12 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | LAC-2 (DT-2) | REGRA-1 | — | Técnica: negativo-robustez
# Automação: PaymentCreationFunctionalTest#deveRecusarPagamentoQuandoConsentimentoInexistente (parcial: o registro e o aviso da recusa aguardam a P-4)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento com consentimento inexistente é recusado
    Dado um consentimento que não existe no serviço de consentimentos
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o pagamento é recusado com o erro "CONSENT_NOT_FOUND" (422), apontando o consentimento
    E nenhum pedido de liquidação é enviado ao arranjo
    E o registro e o aviso da recusa seguem a resposta de P-4 <a confirmar P-4>
```

## Caso 6

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento recusado com valor acima do máximo do consentimento` |
| Crítico | sim (REGRA-2, RISCO-1) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-13 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-3 | REGRA-2 | RISCO-1 | Técnica: particao-equivalencia, valor-limite
# Automação: PaymentCreationFunctionalTest#deveRecusarPagamentoQuandoValorAcimaDoMaximoDoConsentimento (parcial: o registro e o aviso da recusa aguardam a P-4)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento acima do valor máximo do consentimento é recusado
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de <valor>
    Então o pagamento é recusado com o erro "AMOUNT_ABOVE_CONSENT_LIMIT" (422), apontando o valor
    E nenhum pedido de liquidação é enviado ao arranjo
    E o registro e o aviso da recusa seguem a resposta de P-4 <a confirmar P-4>

    Exemplos:
      | valor       |
      | R$ 1.500,00 |
      | R$ 1.000,01 |
```

## Caso 7

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento com valor igual ao máximo do consentimento (a confirmar P-1)` |
| Crítico | sim (RISCO-1) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-14 |

Quando P-1 for respondida, este step **migra**: se o valor igual for aceito, vai para o Caso 1; se for recusado, vai para o Caso 6. Hoje o código recusa.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-3 | REGRA-2 | RISCO-1 | Técnica: valor-limite
# Automação prevista: PaymentCreationFunctionalTest#deveTratarValorIgualAoMaximo
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento com valor igual ao máximo do consentimento
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 1.000,00
    Então <a confirmar P-1>: o pagamento é criado "Pendente de liquidação" e enviado ao arranjo, ou é recusado com "AMOUNT_ABOVE_CONSENT_LIMIT"
```

## Caso 8

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Segundo pagamento que soma acima do máximo (a confirmar P-2)` |
| Crítico | sim (REGRA-2) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-15 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-2 | — | Técnica: risco
# Automação prevista: PaymentCreationFunctionalTest#deveTratarSegundoPagamentoAcimaDoAcumulado
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Segundo pagamento no mesmo consentimento recorrente que, somado, passa do máximo
    Dado um consentimento recorrente autorizado com valor máximo de R$ 1.000,00
    E um pagamento de R$ 600,00 já iniciado com esse consentimento
    Quando a empresa inicia outro pagamento de R$ 600,00, com outra chave de idempotência
    Então <a confirmar P-2>: o pagamento é criado (máximo por pagamento) ou recusado com "AMOUNT_ABOVE_CONSENT_LIMIT" (máximo acumulado)
```

## Caso 9

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento recusado com valor zero` |
| Crítico | não |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-16 |

O valor negativo (−1,00) depende de P-17: se a resposta for 422 `AMOUNT_NOT_POSITIVE`, ele vira step deste caso; se for 400, vira step do Caso 10.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-3 | RISCO-10 | Técnica: valor-limite
# Automação: PaymentCreationFunctionalTest#deveRecusarPagamentoQuandoValorZero (parcial: o registro e o aviso da recusa aguardam a P-4)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento com valor zero é recusado
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 0,00
    Então o pagamento é recusado com o erro "AMOUNT_NOT_POSITIVE" (422), apontando o valor
    E nenhum pedido de liquidação é enviado ao arranjo
    E o registro e o aviso da recusa seguem a resposta de P-4 <a confirmar P-4>
```

## Caso 10

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Requisição inválida recusada sem criar pagamento` |
| Crítico | sim (RISCO-5: tamanho e chave longa geram aviso de pagamento inexistente hoje) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-17, CEN-18, CEN-19 (141/41), CEN-20, CEN-21 (ausente, vazia, 101) |

Todos os exemplos têm o mesmo resultado (400 `INVALID_REQUEST`, nenhum efeito) e cabem num teste parametrizado. O campo apontado em `details` é um parâmetro do teste.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | LAC-5, LAC-6 (DT-1) | REGRA-3, REGRA-5 | RISCO-5, RISCO-10 | Técnica: negativo-robustez, valor-limite
# Automação: PaymentCreationValidationFunctionalTest#deveRecusarSemCriarPagamentoQuandoRequisicaoInvalida (30 exemplos), #deveRecusarSemCriarPagamentoQuandoValorEnviadoComoNumero (defeito PAG-101-D1), #deveRecusarSemCriarPagamentoQuandoCampoAcimaDoTamanhoDoContrato (141, 41 e 101; defeito PAG-101-D2) e #deveRecusarSemCriarPagamentoQuandoChaveDeIdempotenciaVazia (defeito PAG-101-D3)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Requisição inválida é recusada sem criar pagamento
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento com <campo> <situação>
    Então a requisição é recusada com o erro "INVALID_REQUEST" (400), apontando o campo quando o problema é de um campo
    E nenhum pagamento é gravado, nenhuma mudança de status é publicada e nenhum pedido de liquidação é enviado ao arranjo

    Exemplos:
      | campo                 | situação                              |
      | valor                 | com 3 casas decimais (10.001)         |
      | valor                 | sem casas decimais (10)               |
      | valor                 | com 1 casa decimal (10.5)             |
      | valor                 | enviado como número, e não como texto |
      | valor                 | com texto (abc)                       |
      | valor                 | com 17 dígitos inteiros               |
      | valor                 | ausente                               |
      | valor                 | nulo                                  |
      | valor                 | vazio                                 |
      | valor                 | só com espaços                        |
      | consentimento         | ausente                               |
      | consentimento         | nulo                                  |
      | consentimento         | vazio                                 |
      | moeda                 | ausente                               |
      | moeda                 | nula                                  |
      | moeda                 | vazia                                 |
      | moeda                 | em minúsculas (brl)                   |
      | moeda                 | com 2 letras (BR)                     |
      | moeda                 | com 4 letras (BRLL)                   |
      | credor                | ausente                               |
      | credor                | nulo                                  |
      | credor                | sem nome nem conta                    |
      | nome do credor        | ausente                               |
      | nome do credor        | nulo                                  |
      | nome do credor        | vazio                                 |
      | nome do credor        | com 141 caracteres                    |
      | conta do credor       | ausente                               |
      | conta do credor       | nula                                  |
      | conta do credor       | vazia                                 |
      | conta do credor       | com 41 caracteres                     |
      | corpo                 | vazio                                 |
      | corpo                 | com JSON malformado                   |
      | chave de idempotência | ausente                               |
      | chave de idempotência | vazia                                 |
      | chave de idempotência | com 101 caracteres                    |
```

## Caso 11

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Espaços, Content-Type errado e campo extra (a confirmar P-15)` |
| Crítico | não |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-18 (espaços), CEN-20 (`Content-Type`, campo extra), CEN-21 (chave só com espaços) |

O caso **vira mais de um** quando P-15 for respondida. Os exemplos com resultado 400 `INVALID_REQUEST` passam para o Caso 10. Hoje: os campos do corpo só com espaços são recusados com 400, e a chave só com espaços é aceita. `Content-Type` e campo extra não foram verificados.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | LAC-5, LAC-6 (DT-1) | — | RISCO-10 | Técnica: negativo-robustez
# Automação prevista: PaymentCreationValidationFunctionalTest#deveTratarEspacosContentTypeECampoExtra
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Requisição com espaços, Content-Type errado ou campo extra
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento com <situação>
    Então <a confirmar P-15>

    Exemplos:
      | situação                                  |
      | o consentimento só com espaços            |
      | a moeda só com espaços                    |
      | o nome do credor só com espaços           |
      | a conta do credor só com espaços          |
      | a chave de idempotência só com espaços    |
      | o corpo enviado em formato diferente de JSON |
      | um campo a mais no corpo                  |
```

## Caso 12

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Reenvio com a mesma chave devolve o mesmo pagamento sem duplicar` |
| Crítico | sim (REGRA-5, RISCO-2) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-22 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-5 | RISCO-2 | Técnica: negativo-robustez
# Automação: PaymentIdempotencyFunctionalTest#deveDevolverMesmoPagamentoSemDuplicarQuandoReenvioComMesmaChave (parcial: o status HTTP e o corpo do reenvio aguardam a P-8; o evento é "no máximo um" até a P-12)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Reenvio da mesma solicitação devolve o mesmo pagamento
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    E um pagamento de R$ 500,00 já criado com a chave de idempotência "K"
    Quando a empresa reenvia a mesma solicitação com a chave "K"
    Então a resposta traz o mesmo pagamento <status HTTP da resposta e status do pagamento devolvido: a confirmar P-8>
    E existe um único pagamento para a chave "K"
    E houve um único pedido de liquidação e uma única mudança de status publicada
```

## Caso 13

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Reenvio depois de uma recusa (a confirmar P-8)` |
| Crítico | sim (REGRA-5) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-22 (reenvio depois da recusa) |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-2 | REGRA-5, REGRA-1 | RISCO-2 | Técnica: negativo-robustez
# Automação prevista: PaymentIdempotencyFunctionalTest#deveTratarReenvioDepoisDeRecusa
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Reenvio de uma solicitação que foi recusada
    Dado uma solicitação de R$ 500,00 com a chave "K" recusada porque o consentimento aguardava autorização
    E o consentimento foi autorizado depois da recusa
    Quando a empresa reenvia a mesma solicitação com a chave "K"
    Então <a confirmar P-8>: a recusa se repete, ou a solicitação é reavaliada e o pagamento é criado
```

## Caso 14

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Reenvios simultâneos com a mesma chave geram um único pagamento e uma única liquidação` |
| Crítico | sim (RISCO-2, RISCO-4) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-23, CEN-29 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-5, REGRA-4 | RISCO-2, RISCO-4, RISCO-9 | Técnica: risco
# Automação: PaymentIdempotencyFunctionalTest#deveGerarUmUnicoPagamentoEUmUnicoPedidoAoArranjoQuandoReenviosSimultaneosComMesmaChave (exemplo 1) e #deveGerarNoMaximoUmPagamentoEUmaLiquidacaoQuandoReenvioEnquantoArranjoDemora (exemplo 2), defeito PAG-101-D4 (parcial: as respostas aguardam a P-8 e a P-9; o exemplo 3, depois do timeout, aguarda a P-10 e a P-23)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Reenvios simultâneos da mesma solicitação geram um único pagamento
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    E que <situação>
    Quando a empresa envia a mesma solicitação de R$ 500,00 com a chave "K" <envios>
    Então existe um único pagamento para a chave "K"
    E no máximo uma liquidação é pedida ao arranjo para essa solicitação
    E as respostas de sucesso trazem o mesmo pagamento <resposta das requisições concorrentes: a confirmar P-8, P-9>

    Exemplos:
      | situação                                               | envios                                                     |
      | o serviço de consentimentos está lento                 | 5 vezes ao mesmo tempo                                     |
      | o arranjo demora a responder                           | 2 vezes, a segunda enquanto a primeira espera o arranjo    |
      | o arranjo responde depois do tempo limite <a confirmar P-10, P-23> | 2 vezes, a segunda depois que a primeira falhou por tempo |
```

## Caso 15

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Mesma chave com corpo diferente (a confirmar P-7)` |
| Crítico | sim (RISCO-7) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-24 |

O caso vira mais de um se P-7 der resultados diferentes por tipo de diferença. Hoje: 201 com o pagamento original, sem aviso.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-5 | RISCO-7 | Técnica: negativo-robustez
# Automação prevista: PaymentIdempotencyFunctionalTest#deveTratarMesmaChaveComCorpoDiferente
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Mesma chave de idempotência com solicitação diferente
    Dado um pagamento de R$ 500,00 já criado com a chave "K"
    Quando a empresa envia com a chave "K" uma solicitação com <diferença>
    Então <a confirmar P-7>
    E o pagamento original não é alterado

    Exemplos:
      | diferença                |
      | outro valor (R$ 600,00)  |
      | outro consentimento      |
      | outro credor             |
```

## Caso 16

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Chaves diferentes geram pagamentos distintos (a confirmar P-7)` |
| Crítico | sim (RISCO-7) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-25 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-5, DT-1 | RISCO-7 | Técnica: particao-equivalencia
# Automação prevista: PaymentIdempotencyFunctionalTest#deveGerarPagamentosDistintosComChavesDiferentes
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Chaves diferentes geram pagamentos distintos
    Dado um consentimento recorrente autorizado com valor máximo de R$ 1.000,00
    E um pagamento de R$ 100,00 já criado com a chave "K1"
    Quando a empresa envia a mesma solicitação de R$ 100,00 com a chave "K2"
    Então <a confirmar P-7>: um segundo pagamento, distinto do primeiro, é criado e enviado ao arranjo
```

## Caso 17

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Consentimento único com pagamento pendente (a confirmar P-3)` |
| Crítico | sim (RISCO-6, JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-26 |

Hoje os dois pagamentos são aceitos.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-1, REGRA-2 | RISCO-6 | Técnica: risco
# Automação prevista: PaymentCreationFunctionalTest#deveTratarConsentimentoUnicoComPagamentoPendente
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Consentimento único com outro pagamento em andamento
    Dado um consentimento único autorizado com valor máximo de R$ 1.000,00
    E <primeiro pagamento>
    Quando a empresa inicia um pagamento de R$ 500,00 com outra chave de idempotência
    Então <a confirmar P-3>: o pagamento é recusado, ou é criado e enviado ao arranjo

    Exemplos:
      | primeiro pagamento                                            |
      | um pagamento de R$ 500,00 já criado e pendente de liquidação  |
      | outro pagamento de R$ 500,00 sendo iniciado ao mesmo tempo    |
```

## Caso 18

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento não criado com consent-service indisponível` |
| Crítico | não (RISCO-9, média) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-27 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | LAC-1 (DT-2) | REGRA-1 | RISCO-9, RISCO-10 | Técnica: negativo-robustez
# Automação: PaymentDependenciesFunctionalTest#deveTerminarSemEfeitoQuandoConsentServiceFalha (parcial: exemplos 5xx, conexão recusada e corpo inválido; o exemplo "depois do tempo limite" e o status, o código e o tempo da resposta aguardam a P-11)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento não é criado quando o serviço de consentimentos falha
    Dado que o serviço de consentimentos <falha>
    Quando a empresa inicia um pagamento de R$ 500,00
    Então nenhum pagamento é gravado, nenhuma mudança de status é publicada e nenhum pedido de liquidação é enviado ao arranjo
    E a resposta é um erro no formato de erro do contrato <status HTTP, código e tempo máximo de resposta: a confirmar P-11>

    Exemplos:
      | falha                                       |
      | responde depois do tempo limite             |
      | responde com erro 5xx                       |
      | recusa a conexão                            |
      | responde um consentimento com dados inválidos |
```

## Caso 19

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Falha do arranjo não deixa aviso de pagamento inexistente` |
| Crítico | sim (RISCO-5) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-28 |

O caso vira mais de um se P-10 der resultados diferentes por tipo de falha.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | LAC-3 (DT-3) | REGRA-4, REGRA-6 | RISCO-5, RISCO-4 | Técnica: negativo-robustez, risco
# Automação: PaymentDependenciesFunctionalTest#deveNaoAvisarPagamentoInexistenteQuandoArranjoFalha, defeito PAG-101-D5 (parcial: só "nenhum aviso de pagamento não gravado"; o resultado aguarda a P-10 e o aviso do pagamento gravado, a P-12)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Falha do arranjo não deixa aviso de pagamento inexistente
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    E que o arranjo <falha>
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o resultado segue a resposta de P-10 <a confirmar P-10>: pagamento não criado, ou criado pendente para reenvio
    E a mudança de status "Pendente de liquidação" só é publicada se o pagamento ficou gravado

    Exemplos:
      | falha                    |
      | responde com erro 5xx    |
      | recusa o pedido (400)    |
      | recusa a conexão         |
```

## Caso 20

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] WRITE payments.status-changed.v1 - Evento de criação conforme o contrato` |
| Crítico | sim (RISCO-3) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | Mensageria |
| Tipo de teste | contrato |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-30 |

Hoje falha: `amount` sai como número. Se P-12 disser que a criação não publica, o caso usa o evento de outra mudança de status.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1 | REGRA-6, DT-4 | RISCO-3 | Técnica: risco
# Automação: PaymentStatusChangedContractTest#deveSerializarEventoDeCriacaoConformeContrato (defeito PAG-103-D1: amount numérico)
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: A mudança de status publicada na criação segue o contrato
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 500,00
    Então a mudança de status publicada é válida contra o contrato "payments.status-changed.v1" e igual ao exemplo, com os campos dinâmicos verificados
    E o valor é publicado como texto com duas casas decimais ("500.00")
```

## Caso 21

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Respostas de criação e recusa conformes ao contrato` |
| Crítico | não (RISCO-10, média) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado |
| Stack | API |
| Tipo de teste | contrato |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-31 |

**Lacuna:** o `payments-api.yaml` ainda não tem exemplos de resposta (achado de lint). Até lá, a comparação inteira usa o resultado esperado montado no teste. As respostas de falha de dependência e do reenvio entram quando P-8 e P-11 forem respondidas.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1, CA-2, CA-3 | DT-1 | RISCO-10 | Técnica: risco
# Automação: CreatePaymentContractTest#deveResponderConformeContratoQuandoCriaOuRecusaPagamento
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: As respostas da criação seguem o contrato
    Dado um consentimento autorizado com valor máximo de R$ 1.000,00
    Quando a empresa envia <solicitação>
    Então a resposta <resposta> é válida contra o contrato "payments-api" e igual ao exemplo do contrato

    Exemplos:
      | solicitação                         | resposta |
      | um pagamento válido de R$ 500,00    | 201      |
      | um pagamento sem o valor            | 400      |
      | um pagamento de R$ 1.500,00         | 422      |
```

## Caso 22

| Campo | Valor |
|---|---|
| Título | `[payment-initiation-service] POST /payments - Pagamento criado em ambiente integrado e enviado ao arranjo` |
| Crítico | sim (JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | Iniciar pagamento com consentimento |
| Cenários do plano | CEN-37 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1 | REGRA-4, DT-2, DT-3, DT-4 | — | Técnica: particao-equivalencia
# Automação prevista: payment-initiation-service-api-test: PaymentCreationApiTest#deveCriarPagamentoEmAmbienteIntegrado
Funcionalidade: Iniciar pagamento com consentimento

  Cenário: Pagamento criado em ambiente integrado é enviado ao arranjo
    Dado um consentimento criado e autorizado no ambiente integrado, com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o pagamento é criado com status "Pendente de liquidação"
    E o arranjo do ambiente integrado aceita o pedido, e o pagamento deixa "Pendente de liquidação" dentro da janela configurada
    E a mudança de status é observada no tópico do ambiente integrado, com a chave do pagamento
```

## Caso 23

| Campo | Valor |
|---|---|
| Título | `[Pagamentos] Pagamento com consentimento único - Pagamento liquidado e consentimento consumido` |
| Crítico | sim (JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `JornadaPagamentoConsentimentoUnicoE2ETest#deveLiquidarPagamentoEConsumirConsentimentoQuandoConsentimentoUnicoAutorizado` (@Tag `jornada-pagamento-consentimento-unico`). Parcial: a publicação de "Pendente de liquidação" (P-12) não é verificada |
| Stack | API |
| Tipo de teste | aceitação |
| Funcionalidade | Pagamentos com consentimento |
| Cenários do plano | CEN-38 |

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | CA-1 | REGRA-4, REGRA-6 | JOR-001 | Técnica: risco
# Automação: JornadaPagamentoConsentimentoUnicoE2ETest#deveLiquidarPagamentoEConsumirConsentimentoQuandoConsentimentoUnicoAutorizado (E2E, @Tag("jornada-pagamento-consentimento-unico"))
Funcionalidade: Pagamentos com consentimento

  Cenário: Pagamento com consentimento único é liquidado e consome o consentimento
    Dado um consentimento único criado pela empresa e autorizado pelo cliente, com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento de R$ 500,00
    Então o pagamento é criado com status "Pendente de liquidação"
    E o arranjo liquida o pagamento, que passa a "Liquidado", com a data de liquidação
    E o consentimento passa a "Consumido"
    E a mudança para "Liquidado" é publicada com a chave do pagamento <publicação de "Pendente de liquidação": a confirmar P-12>
```

## Caso 24

| Campo | Valor |
|---|---|
| Título | `[Pagamentos] Pagamento com consentimento único - Pagamento rejeitado pelo arranjo e consentimento continua autorizado` |
| Crítico | sim (JOR-001) |
| Regressivo | sim |
| Status (pós-aprovação) | automatizado: `JornadaPagamentoConsentimentoUnicoE2ETest#deveRejeitarPagamentoEManterConsentimentoAutorizadoQuandoArranjoRejeita` (@Tag `jornada-pagamento-consentimento-unico`). Roda onde o simulador permite forçar a rejeição (local) |
| Stack | API |
| Tipo de teste | aceitação |
| Funcionalidade | Pagamentos com consentimento |
| Cenários do plano | CEN-39 |

**Lacuna:** depende de o arranjo de uat permitir forçar a rejeição. No simulador, isso é feito com o valor terminado em ,99.

```gherkin
# language: pt
# Rastreabilidade: História PAG-101 | — | REGRA-4, REGRA-6 | JOR-001 | Técnica: risco
# Automação: JornadaPagamentoConsentimentoUnicoE2ETest#deveRejeitarPagamentoEManterConsentimentoAutorizadoQuandoArranjoRejeita (E2E, @Tag("jornada-pagamento-consentimento-unico"))
Funcionalidade: Pagamentos com consentimento

  Cenário: Pagamento rejeitado pelo arranjo mantém o consentimento autorizado
    Dado um consentimento único autorizado com valor máximo de R$ 1.000,00
    Quando a empresa inicia um pagamento que o arranjo rejeita por saldo insuficiente
    Então o pagamento passa a "Rejeitado", com o motivo da rejeição
    E o consentimento continua "Autorizado"
    E a mudança para "Rejeitado" é publicada com a chave do pagamento
```

---

## Cenários do plano que não viraram caso

| Cenário | Camada | Motivo | Automação (01/12/2026) |
|---|---|---|---|
| CEN-01 a CEN-07 | unitário | Unitários não são cadastrados. Cobrem REGRA-1, REGRA-2, REGRA-3, REGRA-4, CA-1, CA-2 e CA-3 no plano | `PaymentPolicyTest` (CEN-01 a CEN-05, só a parte definida: fora o código de recusa por status, P-5; a expiração exata, P-6; o valor igual ao máximo, P-1; a outra moeda, P-14) e `PaymentTest#deveCriarPendenteDeLiquidacaoQuandoPagamentoNovo` e `#deveGerarIdentificadorNovoQuandoCriaOutroPagamento` (CEN-07). CEN-06 não automatizado (P-18) |
| CEN-32, CEN-33, CEN-34, CEN-35 | integrado | Integrados não são cadastrados (suposição da skill, a confirmar com o time) | `PaymentCreationIntegrationTest#deveNaoPublicarEventoNemPedirLiquidacaoQuandoCommitDoPagamentoFalha` (CEN-32, defeito PAG-101-D5) e `#deveUsarIndiceQuandoBuscaPagamentoPelaChaveDeIdempotencia` (CEN-34, defeito PAG-101-D6). CEN-33 (P-21) e CEN-35 (P-13) não automatizados |
| CEN-36 | integrado, **no consent-service** | Integrado, e mora em outro componente: entra no plano do consent-service, e o time precisa ser avisado (P-22) | `components/consent-service`: `ConsentCreationIntegrationTest#deveDevolverMesmoInstanteDeExpiracaoQuandoCriadoComOffsetDiferenteDeUtc` (defeito PAG-101-D7). Avisar o time do consent-service |
| CEN-40 | — | Não coberto: não existe autenticação na aplicação de referência (P-16) | — |

## Suposições, lacunas e perguntas

- **Suposições:**
  - Os integrados locais não são cadastrados (suposição da skill).
  - `Mensageria` é o Stack dos casos `WRITE`, embora o componente seja tratado como API no projeto de teste (suposição da skill).
  - O Crítico segue o critério do topo deste arquivo.
  - Os nomes das classes de automação são propostas, a confirmar na `qa-automacao`.
- **Lacunas:**
  - Sem MCP do Zephyr, não foi possível procurar casos existentes que cubram o mesmo comportamento. A pergunta vai para o QA, abaixo.
  - O contrato não tem exemplos (Caso 21).
  - A rejeição pode não ser controlável em uat (Caso 24).
- **Perguntas:**
  - As da história seguem abertas. As que mudam casos: P-1, P-2, P-3, P-4, P-5, P-7, P-8, P-9, P-10, P-11, P-12, P-15, P-17 e P-23.
  - **Nova, para o QA:** já existem casos no Zephyr para `POST /payments` ou para a JOR-001? Se existirem, os steps daqui são acrescentados neles, em vez de criar casos novos.
- **Rito:**
  - os arquivos de `qa/historias/PAG-101/` entram no MR de plano;
  - depois do merge, sem MCP do Zephyr, este arquivo está pronto para copiar;
  - com MCP, o conteúdo exato é mostrado antes e só é gravado depois de um "sim" (N-08).
