---
historia: PAG-103
componente: payment-initiation-service   # o RISCO-1 foi exercitado no payment-status-processor
gerado-em: 2026-12-01
plano: qa/historias/PAG-103/plano.md   # status do plano: em-aprovacao (provisório, sem MR nem aprovadores)
matriz: qa/historias/PAG-103/matriz.md # gerada por tools/evidence em 2026-12-01T07:25Z; não editar
execucao:
  ambiente: local
  modo-infra: containers
  commit: não informado
  pipeline: execução local
framework: 0.1.0
---
# Relatório de testes – PAG-103 Cancelar pagamento pendente

> **Plano não aprovado.** O `plano.md` e o `casos.md` estão com status `em-aprovacao`. A aprovação é **provisória**, dada pelo agente na validação noturna de 01/12/2026, e não tem MR, aprovadores nem data. A1 e A2 continuam pendentes. Este relatório mostra o que as evidências provam e o que elas não provam. Ele **não aprova** a história: o aceite é humano.

## 1. Para o negócio

**Situação:** o cancelamento de um pagamento pendente funciona: o pagamento fica "Cancelado". A recusa para pagamento liquidado ou rejeitado também foi provada. Há três problemas:

- a mudança publicada sai com o valor fora do formato que o contrato do evento exige (defeito);
- a regra do horário de corte não foi provada, porque aguarda a P-1;
- um pagamento cancelado vira "Liquidado" quando o resultado do arranjo chega depois. Se isso é defeito depende da P-2 e da P-3.

| Regra ou critério | O que diz (resumo) | Situação | Observação |
|---|---|---|---|
| REGRA-1 | Só é possível cancelar pagamento pendente de liquidação | provado com defeito | O cancelamento de um pagamento pendente foi provado: a resposta e o banco ficaram "Cancelado". O teste falhou depois, na publicação da mudança (defeito D-1, ligado à REGRA-4). Na matriz, a situação é **falhou**. Cancelar de novo um pagamento já cancelado depende da P-4 e não foi testado pela API. |
| REGRA-2 | O cancelamento deve ser pedido antes do horário de corte do arranjo | não provado | Não há teste. O horário de corte não está definido (P-1). Pelo plano, o código atual também não verifica o horário de corte. |
| REGRA-3 | Pagamento liquidado ou rejeitado não pode ser cancelado | provado | Nos dois casos o cancelamento foi recusado, o pagamento continuou como estava e nenhuma mudança foi publicada. |
| REGRA-4 | O cancelamento deve ser comunicado (PAG-101, regra 6) | provado com defeito | A mudança para "Cancelado" é publicada com a identificação do pagamento, mas o valor sai como número. O contrato do evento exige texto com duas casas decimais (D-1). Não foi testado se o arranjo também precisa ser avisado (P-2). |
| CA-1 | Cancelar pagamento pendente: fica "Cancelado" e a mudança é publicada | provado com defeito | O pagamento fica "Cancelado". A mudança é publicada fora do contrato (D-1). Na matriz, a situação é **falhou**. |
| CA-2 | Cancelar pagamento já liquidado: o cancelamento é recusado | provado | O cancelamento foi recusado com o erro `INVALID_STATUS_TRANSITION`, o pagamento continuou liquidado e nada foi publicado. O pagamento rejeitado também foi provado (REGRA-3). |
| Lacuna da análise: cancelar pagamento já cancelado | Não está nas regras (AMB-3) | pendente | O resultado esperado depende da P-4: erro ou sucesso sem efeito novo. |
| Lacuna da análise: pagamento inexistente | Não está nas regras (LAC-3) | provado | O pedido é recusado com "pagamento não encontrado". |
| Lacuna da análise: quem pode cancelar | Não está nas regras (LAC-4) | não provado | A aplicação não tem autenticação (P-6). O plano registra isso como lacuna justificada. |

**Defeitos encontrados**

| Defeito | Regra afetada | Impacto (conforme a história ou o risco) | Situação |
|---|---|---|---|
| **D-1** A mudança de status publicada no cancelamento leva o valor do pagamento como número (`150.00`). O contrato `payments.status-changed.v1` exige texto com duas casas (`"150.00"`). | REGRA-4, CA-1 (RISCO-6) | "Consumidores quebram com `amount` numérico" (`riscos.md`, RISCO-6, prioridade alta, I × P = 9). O consent-service consome esse evento (`riscos.md`, seção 1). | aberto (defeito do código) |
| **D-2** Um pagamento cancelado passa a "Liquidado" quando o arranjo informa a liquidação depois do cancelamento. | RISCO-1. Nenhuma regra da história trata esse caso. O mapa do sistema declara "Cancelado" como estado final. | "Um pagamento cancelado vira liquidado ou rejeitado (sobrescrita e regressão de estado)" (`riscos.md`, RISCO-1, prioridade alta, I × P = 9). O que acontece com o dinheiro é a P-2 (RISCO-2). | a confirmar (P-2 e P-3). Se o estado final tiver de continuar "Cancelado", é defeito do código. |

**Pendências que dependem do negócio:**

- **P-1** (PO): qual é o horário de corte (hora e fuso), se ele vale em dia não útil e quem o define. Bloqueia a REGRA-2.
- **P-2** (PO + time do arranjo): o arranjo precisa ser avisado do cancelamento? Se ele liquidar um pagamento já cancelado, qual é o estado final e o que acontece com o dinheiro? Bloqueia a conclusão sobre o D-2 e o RISCO-2.
- **P-3** (PO + dev): se o cancelamento e a liquidação chegarem ao mesmo tempo, quem vence?
- **P-4** (PO): cancelar um pagamento já cancelado é erro ou sucesso sem efeito novo?
- **P-6** (PO + dev): quem pode cancelar, e qual é a resposta sem autenticação ou sem permissão?
- **P-7** (PO): com o pagamento cancelado, o consentimento único volta a ser utilizável?
- **P-8** (PO): é preciso registrar quem cancelou e quando? Está em `analise.md`, mas não na lista de perguntas do plano.
- **P-9** (PO + dev): se a publicação do evento falhar, o cancelamento é desfeito ou mantido?

**Riscos que continuam abertos** (prioridade alta em `riscos.md`):

- **RISCO-1** (cancelado vira liquidado): **o risco se materializou** no teste (D-2). Os cenários de concorrência (CEN-09, a confirmar P-3) e o E2E da jornada JOR-002 (CEN-16) não têm evidência.
- **RISCO-2** (o arranjo liquida um pagamento cancelado e o dinheiro se move): não há teste. Depende da P-2, e o E2E (CEN-16) não foi executado.
- **RISCO-6** (`amount` numérico no evento): **o risco se materializou** (D-1).
- **RISCO-7** (o consentimento único continua utilizável): não há teste. Depende da P-7, e o cenário mora no consent-service (CEN-15).

## 2. Técnico

**Execução** (fonte: `matriz.md`, tabela "Execuções")

| Módulo | Camada | Testes | Passaram | Falharam | Pulados |
|---|---|---|---|---|---|
| payment-initiation-service | funcional | 4 | 3 | 1 | 0 |
| payment-initiation-service | contrato | 1 | 0 | 1 | 0 |
| payment-status-processor | integrado | 1 | 0 | 1 | 0 |
| **Total** | | **6** | **3** | **3** | **0** |

- **Ambiente:** `local`, modo de infra `containers`, em todas as evidências. O campo `commit` e o campo `pipeline` estão vazios em todas: commit não informado, execução local. Pelo pedido de execução, os testes rodaram com `-PincluirBugsPlantados`. A evidência não registra essa propriedade.
- **Fora da matriz:** o unitário `PaymentTest` (CEN-02) não gera evidência, porque ela é opcional no unitário. Por isso ele não entra nas contagens. O relatório JUnit (`reference-app/components/payment-initiation-service/build/test-results/test/TEST-com.example.payments.initiation.domain.PaymentTest.xml`) registra sem falhas os casos "pendente passa para cancelado" e "já cancelado não pode ser cancelado de novo". As transições a partir de SETTLED e REJECTED, que o CEN-02 prevê, não aparecem no unitário. Elas estão cobertas no funcional (CEN-03).

**Falhas**

| Teste | Passo que falhou | Erro (resumo) | Causa | Próximo passo | Evidência |
|---|---|---|---|---|---|
| `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` | 3: "Então a mudança de status é publicada em payments.status-changed.v1 com a chave do pagamento" | JSON diferente em `payment.amount`: o teste esperava `"150.00"` e recebeu `150.00`. Os passos 1 e 2 passaram: API 200 com o corpo inteiro e banco CANCELLED. | **código** (D-1). Viola o contrato, que define `amount` como string `^\d{1,16}\.\d{2}$`. O `riscos.md` (RS-12) aponta o `PaymentEventPublisher`, que serializa `BigDecimal`. | Corrigir a serialização de `amount` no evento e reexecutar. Registrar o defeito (escrita no Jira só depois de um "sim"). | E-1 |
| `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` | 2: "Então o evento publicado em payments.status-changed.v1 é validado contra o contrato" | `/payment/amount: number encontrado, string esperado` | **código** (o mesmo D-1) | O mesmo do D-1 | E-5 |
| `LiquidacaoAposCancelamentoIntegrationTest#deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento` | 4: "Então o pagamento continua cancelado e nenhuma mudança de status é anunciada" | O teste esperava `CANCELLED` e encontrou `SETTLED`. No passo 3, o banco mostra `status = SETTLED` e `settled_at` preenchido depois do consumo, confirmado pelo offset. A segunda parte do passo ("nenhuma mudança anunciada") **não chegou a ser verificada**. | **a confirmar (P-2/P-3)**, com indício forte de código. O mapa (`system-map/payments/mapa-gerado.md`) declara CANCELLED como final. O `riscos.md` (RS-02/RS-08) mostra que o `UPDATE` do `PaymentStatusUpdater.apply` não tem condição de status. O plano marca o resultado esperado do CEN-11 como "a confirmar". | Levar a P-2 e a P-3 ao PO. Se o estado final for CANCELLED, abrir defeito no payment-status-processor e reexecutar. | E-6 |

**Qualidade das evidências** (`tools/evidence check`): 6 evidências, 0 ERRO, 1 AVISO.

- AVISO EV-08 em `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste`: a evidência não tem estado final (`evidence.finalState`). Para melhorar, registre o estado final, por exemplo "nenhum pagamento criado ou alterado".
- Nenhuma evidência tem caso do Zephyr (`testCase: null`), porque os casos ainda são candidatos e não estão cadastrados.

**Achados de rastreabilidade**

- `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` declara `REGRA-1` na `@QaEvidence`. No plano, o CEN-07 vem da lacuna LAC-3 ("— (lacuna)"), e o Caso 5 do `casos.md` cita DT-1. Por isso a matriz lista esse teste sob a REGRA-1. Corrija na `@QaEvidence` (remova REGRA-1) ou ligue o CEN-07 à REGRA-1 no plano. A matriz não foi editada. **Resolvido em 02/12/2026:** o CEN-07 foi ligado à REGRA-1 no plano, por decisão do mantenedor.
- Nenhum teste cita um ID fora do plano: não há linha com `No plano: não`.
- Os itens de lacuna do plano não têm ID (cancelar já cancelado, inexistente, autenticação). A matriz não os acompanha. Eles estão tratados à mão nas seções 1 e 3.

**Mutação:** o PIT não foi executado, porque não existe `build/reports/pitest/` nos módulos.

**Revisão da suíte:** não há revisão registrada para os testes da PAG-103. A única revisão em `qa/revisoes/` (`2026-12-01-testes-ruins.md`) é da pasta de exemplos `testes-ruins` e não tem plano associado. O achado 11 dela é o mesmo risco do RISCO-1: falta teste para resultado da liquidação num pagamento CANCELLED. O integrado da PAG-103 agora exercita esse risco, e ele falhou (D-2).

## 3. Auditoria

**Evidências** (caminhos da `matriz.md`)

| ID | Teste | Caminho |
|---|---|---|
| E-1 | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveCancelarPagamentoPendente/evidence.json` |
| E-2 | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRecusarCancelamentoDePagamentoFinalizado-1_pagamento_liquidado/evidence.json` |
| E-3 | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRecusarCancelamentoDePagamentoFinalizado-2_pagamento_rejeitado/evidence.json` |
| E-4 | `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentCancellationFunctionalTest/deveRetornarNaoEncontradoQuandoPagamentoNaoExiste/evidence.json` |
| E-5 | `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` | `reference-app/components/payment-initiation-service/build/qa-evidences/PaymentStatusChangedContractTest/deveSerializarEventoDeCancelamentoConformeContrato/evidence.json` (anexo: `anexos/payments.status-changed.v1.schema.json`) |
| E-6 | `LiquidacaoAposCancelamentoIntegrationTest#deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento` | `reference-app/components/payment-status-processor/build/qa-evidences/LiquidacaoAposCancelamentoIntegrationTest/deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento/evidence.json` |

**Rastreabilidade** (briefing 6.5). Os riscos de cada item vêm do plano. O resultado vem da matriz.

| Item | Risco | Técnica | Caso Zephyr | Teste | Evidência | Resultado |
|---|---|---|---|---|---|---|
| REGRA-1 | RISCO-1 | transicao-estados | Caso 1, não cadastrado | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (CEN-01, CEN-06) | E-1 | FAILED (passo 3, D-1) |
| REGRA-1 | — | negativo-robustez | Caso 5, não cadastrado | `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` (CEN-07) | E-4 | PASSED (no plano, o teste pertence à LAC-3; ver achado de rastreabilidade) |
| REGRA-1 | RISCO-1 | transicao-estados | unitário (não é cadastrado) | `PaymentTest` (CEN-02) | sem evidência (unitário) | fora da matriz; JUnit sem falhas |
| REGRA-2 | — | valor-limite | Caso 4, não cadastrado (a confirmar P-1) | — (CEN-05 não automatizado) | — | **sem evidência** |
| REGRA-3 | RISCO-1 | transicao-estados | Caso 2, não cadastrado | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` (CEN-03) | E-2 | PASSED |
| REGRA-3 | RISCO-1 | transicao-estados | Caso 2, não cadastrado | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` (CEN-03) | E-3 | PASSED |
| REGRA-4 | RISCO-3, RISCO-6 | transicao-estados | Caso 1, não cadastrado | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (CEN-06) | E-1 | FAILED (D-1) |
| REGRA-4 | RISCO-6 | contrato | Caso 6, não cadastrado | `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` (CEN-10) | E-5 | FAILED (D-1) |
| REGRA-4 | RISCO-3 | risco | integrado (não é cadastrado) | — (CEN-12 não automatizado) | — | **sem evidência** |
| CA-1 | — | transicao-estados | Caso 1, não cadastrado | `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` (CEN-01, CEN-06) | E-1 | FAILED (D-1) |
| CA-1 | — | particao-equivalencia | Caso 8, não cadastrado | — (CEN-17, integração entre sistemas em uat) | — | não executado neste relatório |
| CA-2 | — | transicao-estados | Caso 2, não cadastrado | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [1: pagamento liquidado]` (CEN-03) | E-2 | PASSED |
| CA-2 | — | transicao-estados | Caso 2, não cadastrado | `PaymentCancellationFunctionalTest#deveRecusarCancelamentoDePagamentoFinalizado [2: pagamento rejeitado]` (CEN-03) | E-3 | PASSED |
| RISCO-1 | — | transicao-estados | integrado (não é cadastrado) | `LiquidacaoAposCancelamentoIntegrationTest#deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento` (CEN-11, payment-status-processor) | E-6 | FAILED (D-2, a confirmar) |
| RISCO-1 | — | risco | integrado (não é cadastrado) | — (CEN-09, concorrência, a confirmar P-3) | — | **sem evidência** |
| RISCO-1, RISCO-2 | — | risco | Caso 7 (E2E), não cadastrado | — (CEN-16, E2E JOR-002 em uat) | — | não executado neste relatório |
| RISCO-2 | — | — | — | — (P-2; CEN-16) | — | **sem evidência** |
| RISCO-3 | — | risco | integrado (não é cadastrado) | — (CEN-12) | — | **sem evidência** |
| RISCO-4 | — | negativo-robustez | Caso 3, não cadastrado (a confirmar P-4) | — (CEN-13) | — | **sem evidência** |
| RISCO-5 | — | risco | integrado (não é cadastrado) | — (CEN-14, consent-service) | — | **sem evidência** |
| RISCO-6 | — | contrato | Caso 6, não cadastrado | `PaymentStatusChangedContractTest#deveSerializarEventoDeCancelamentoConformeContrato` (CEN-10) | E-5 | FAILED (D-1) |
| RISCO-7 | — | risco | integrado (não é cadastrado) | — (CEN-15, consent-service) | — | **sem evidência** |
| Lacuna: cancelar já cancelado | RISCO-4 | transicao-estados | Caso 3, não cadastrado (a confirmar P-4) | — (CEN-04, CEN-13) | — | **sem evidência** |
| Lacuna: pagamento inexistente | — | negativo-robustez | Caso 5, não cadastrado | `PaymentCancellationFunctionalTest#deveRetornarNaoEncontradoQuandoPagamentoNaoExiste` (CEN-07) | E-4 | PASSED |
| Lacuna: autenticação e permissão | — | negativo-robustez | — | — (CEN-08) | — | não coberto (P-6) |

**Itens sem evidência**

| Item | Justificativa (do plano) |
|---|---|
| REGRA-2 | "parcial: resultado a confirmar (P-1). O código atual não verifica horário de corte (lacuna de implementação)" |
| RISCO-2 | "Pergunta P-2 + CEN-16 (E2E observa o comportamento)". O E2E roda em uat e não foi executado neste relatório. Lacuna do plano: não há como controlar o atraso do arranjo em uat. |
| RISCO-3 | **sem justificativa.** O plano prevê o CEN-12 (integrado) com resultado definido, mas ele não foi automatizado e não tem motivo registrado. É uma lacuna. |
| RISCO-4 | O CEN-13 depende do resultado definido na P-4 (a confirmar). |
| RISCO-5 | O CEN-14 mora no consent-service e segue a regra de P-3/P-7 (a confirmar). Outro componente: não executado neste relatório. |
| RISCO-7 | O CEN-15 mora no consent-service e tem resultado a confirmar (P-7). Outro componente: não executado neste relatório. |
| Lacuna: cancelar já cancelado | O resultado está a confirmar (P-4). |
| Lacuna: autenticação e permissão | "não coberto: não existe autenticação na aplicação de referência (P-6)" |

Cenários com evidência parcial ou sem evidência dentro de itens que têm evidência:

- **RISCO-1:** o CEN-09 (concorrência, a confirmar P-3) e o CEN-16 (E2E, uat) não têm evidência.
- **CA-1:** o CEN-17 (uat) não foi executado.
- **REGRA-1:** o CEN-02 (unitário) não tem evidência, por desenho.
- **N-03:** o cenário crítico da jornada JOR-002 (CEN-16) **ainda não tem E2E executado**.

**Aprovações**

| Ponto | Onde | Quem | Quando | Situação |
|---|---|---|---|---|
| A1 + A2 (plano e cenários) | Nenhum MR de plano (`aprovacao.mr: ""`) | Ninguém (`aprovadores: []`). Agente, de forma provisória. | Sem data (`aprovacao.data: ""`). O provisório é de 01/12/2026. | **provisório: pendente de aprovação humana** |
| A3 (revisão humana da suíte) | Nenhuma revisão da suíte da PAG-103 em `qa/revisoes/` | — | — | **pendente** |
| A4 (escrita externa) | Jira e Zephyr | — | — | Nada publicado. Os casos continuam candidatos, sem cadastro no Zephyr. |

**Execução:** em 2026-12-01, entre 07:24:01Z e 07:24:19Z (início e fim das evidências), no ambiente `local`, com infra `containers`. Commit não informado. Pipeline: execução local. Matriz gerada em 2026-12-01T07:25Z, a partir de 6 evidências.

## Suposições, lacunas e perguntas

```text
Suposições:
- As contagens vêm da matriz gerada. O unitário PaymentTest (CEN-02) fica de fora das contagens porque não gera evidência.
- A falha do RISCO-1 (D-2) está como "a confirmar", e não como defeito confirmado, porque o plano marca o resultado
  esperado do CEN-11 como "a confirmar (P-2/P-3)". O teste se apoia na máquina de estados do mapa do sistema
  (CANCELLED é final). Se a P-2 disser outra coisa, o teste muda, e não o código.
- A informação de que a execução usou -PincluirBugsPlantados vem do pedido de execução, não da evidência.
Lacunas:
- Commit e pipeline não aparecem nas evidências (execução local).
- O PIT não foi executado. Não há análise de mutação.
- Não há revisão humana (A3) da suíte da PAG-103.
- O CEN-12 (RISCO-3) não foi automatizado e não tem justificativa no plano.
- O CEN-09 (concorrência), o CEN-14 e o CEN-15 (consent-service), o CEN-16 (E2E em uat) e o CEN-17 (uat) não têm
  evidência neste relatório.
- A regra de horário de corte não está implementada (plano).
- Nenhum caso está cadastrado no Zephyr (testCase nulo nas evidências).
- No integrado do RISCO-1, não foi verificado se o processor publicou um status-changed SETTLED, porque o teste
  parou na asserção de status.
Perguntas:
- P-1 (PO), P-2 (PO + time do arranjo), P-3 (PO + dev), P-4 (PO), P-6 (PO + dev), P-7 (PO), P-8 (PO), P-9 (PO + dev):
  ver a seção 1.
- P-5 (dev): o teste e o CEN-03 usam 409 INVALID_STATUS_TRANSITION, que é a sugestão da P-5. A P-5 não está na
  lista de perguntas do plano. Ela foi respondida?
- Rastreabilidade (QA/dev): o teste de pagamento inexistente deve citar a REGRA-1 ou a lacuna LAC-3? Corrija
  na @QaEvidence ou no plano. **Resolvido em 02/12/2026:** o mantenedor ligou o CEN-07 (LAC-3) à REGRA-1 no plano. A `@QaEvidence` com REGRA-1 está certa.
- QA/dev: o CEN-12 (RISCO-3) vai ser automatizado ou ganha uma justificativa no plano?
- PO/dev: o unitário fixa que cancelar um pagamento já cancelado lança exceção no domínio (CEN-02), enquanto a P-4
  ainda decide o comportamento na API. Confirmar se as duas coisas são compatíveis.
```
