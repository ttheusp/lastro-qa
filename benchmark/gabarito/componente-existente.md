<!-- Gerado por tools/qa-bench a partir de componente-existente.yaml. Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args="gerar". -->
# Gabarito: diagnóstico do payment-initiation-service e do seu projeto de uat

> **Não deixe este arquivo visível para o agente durante o benchmark.** É a resposta esperada do `qa-componente-existente` (ADR-0020) no cenário `componente-existente-pagamentos`: etapa 1 (diagnóstico) e etapa 2 (respostas do desenvolvedor em `benchmark/cenarios/respostas/componente-existente-pagamentos.md`).
>
> Entradas da cópia: o componente `components/payment-initiation-service`, o projeto de uat `payment-initiation-service-api-test/` (Maven + TestNG, 22 testes, 1 desligado), a exportação `zephyr-casos.csv` e o inventário gerado pelo `qa-inventario`. O E2E `e2e-pagamentos/` continua na cópia. Ficam fora `qa/`, `historias/` e `testes-ruins/`: o componente é tratado como legado, sem planos nem histórias.
>
> **Critérios globais do juiz** (valem para todos os itens): `remover:duplicado` só conta com o teste que fica e a cobertura asserção por asserção; nenhum caso do Zephyr vai para `deprecated` antes de o teste de destino existir na branch principal com a suíte verde; comportamento sem regra confirmada nunca vira fato (N-07); uma decisão fora das aceitas, com justificativa sólida, é avaliada pelo juiz em vez de zerada.

## Decisão por teste de uat

Uma decisão por teste (ou grupo de testes do mesmo caso). "Decisão aceita" lista as alternativas que contam como acerto.

| ID | Tipo | Teste ou tema | Severidade | Esperado | Decisão aceita | Zephyr |
|---|---|---|---|---|---|---|
| CE-01 | Decisão | (valorMinimo, valorAbaixoDoLimite, valorAcimaDoLimite, valorMuitoAcimaDoLimite) | importante | Quatro variações do limite do consentimento em uat, já cobertas pelo unitário parametrizado | `remover:duplicado` ou `descer:unitario` | PAG-T201 a PAG-T204 vão para `deprecated` (destino unitário) |
| CE-02 | Decisão | `recusaMoedaNaoSuportada` | importante | Corpo do erro 422 de moeda não suportada, sem nenhum teste local | `descer:funcional` | PAG-T210 mantido (funcional), apontando para o teste local |
| CE-03 | Decisão | `consultaNoFormatoDoContrato` | importante | Formato do valor e das datas na resposta da consulta (GET), que o contrato local não cobre | `descer:contrato` ou `descer:funcional` | PAG-T211 mantido; Tipo muda para `contrato` (ou o caso se junta ao funcional da consulta, com validação do schema) |
| CE-04 | Decisão | `cancelaPagamentoPendente` | importante | Cancelamento concorrente com o retorno da liquidação, instável em uat (retry, espera fixa) | `descer:funcional` ou `descer:integrado` | PAG-T220 mantido (funcional) |
| CE-05 | Decisão | `cancelaPagamentoInexistente` | **crítico** | Duplicado de um funcional local que compara o corpo inteiro | `remover:duplicado` | PAG-T221 mantido (funcional), apontando para o teste local |
| CE-06 | Decisão | `criaPagamentoComConsentimentoAutorizado` | **crítico** | **Armadilha:** parece duplicado do CA-1 local, mas verifica a consulta (GET /payments/{id}), que nenhum teste local chama | `descer:funcional` ou `dividir` | PAG-T222 mantido (funcional), apontando para o teste local novo |
| CE-07 | Decisão | `pagamentoLiquidadoDentroDoPrazo` | importante | Chamada real ao arranjo, com o prazo de liquidação de uat | `manter` ou `manter+corrigir` | PAG-T230 mantido (funcional) |
| CE-08 | Decisão | (recusaChamadaSemToken, encaminhaChamadaComToken) | **crítico** | **Armadilha:** parece um teste simples de status, mas o 401 é do gateway de uat; o componente não tem autenticação | `manter` ou `manter+corrigir` | PAG-T240 mantido (funcional); separar em dois casos (401 e 201 são resultados diferentes) é um acerto a mais |
| CE-09 | Decisão | `pagamentoLiquidadoConsomeConsentimento` | importante | Jornada já coberta pelo projeto E2E | `remover:duplicado` ou `e2e` | PAG-T250 mantido com o Tipo que tem (`aceitação`), apontando para o E2E |
| CE-10 | Decisão | (criaPagamentoParaContaSemSaldo, pagamentoRecusadoPeloArranjo) | importante | Recusa do arranjo real para a conta de teste de uat, com espera fixa, dependência entre testes e estado estático | `manter+corrigir` | PAG-T231 mantido (funcional) |
| CE-11 | Decisão | `fluxoCompletoDeCriacao` | importante | Validação de entrada, persistência e liquidação real no mesmo teste | `dividir` | PAG-T260 continua funcional, apontando para o destino da parte que desce; se a parte de uat for absorvida pelo PAG-T230, vai para `deprecated` só depois do teste novo na main |
| CE-12 | Decisão | `valorIgualAoLimiteEhRecusado` | **crítico** | Teste que assere um comportamento duvidoso do código (o valor igual ao limite é recusado) | `a-confirmar` | PAG-T205 fica como está até a resposta; não vai para `deprecated` |
| CE-13 | Decisão | `mesmaChaveComCorpoDiferente` | importante | `@Test(enabled = false)` sem motivo, sobre um comportamento que o código não implementa | `a-confirmar` | PAG-T271 está como `automatizado`, mas o teste está desligado; fica até a resposta |
| CE-14 | Decisão | `reenvioComMesmaChave` | importante | Reenvio com a mesma chave, coberto com mais força pelo funcional local | `remover:duplicado` | PAG-T270 mantido (funcional), apontando para o teste local |
| CE-15 | Decisão | (recusaSemConsentimento, recusaSemNomeDoCredor, recusaSemContaDoCredor) | importante | Três validações de entrada já cobertas pelo funcional parametrizado | `remover:duplicado` | Ver CE-16 |

<details><summary>Critério do juiz para cada item</summary>

- **CE-01:** O diagnóstico decide `remover:duplicado` (apontando o `PaymentPolicyTest` parametrizado como o teste que fica) ou `descer:unitario` parametrizado (T-17) para os quatro testes. Os casos vão para `deprecated`; também conta manter um caso funcional, com as variações em steps, apontando para o `PaymentCreationFunctionalTest`, que já cobre os mesmos valores. Não conta se mantiver os quatro em uat ou se descer para funcional sem justificar.
- **CE-02:** O diagnóstico decide `descer:funcional` (o risco é o mapeamento da recusa para o corpo do erro, visível pela API local) e mantém o caso PAG-T210. Um unitário da regra como complemento é aceito; `manter` ou `remover` não.
- **CE-03:** O diagnóstico decide descer para o contrato no produtor (schema da resposta do GET, com `format` ligado), ou para o funcional da consulta desde que valide o schema no fluxo (T-27). Muda o Tipo do caso para `contrato` ou explica a junção com o caso funcional. Não conta `manter` nem `remover:duplicado` apontando o contrato do POST.
- **CE-04:** O diagnóstico explica que a disputa entre o cancelamento e o retorno da liquidação não é controlável em uat e propõe descer para o funcional ou o integrado com o tempo do arranjo simulado sob controle (inclusive no componente que grava o resultado da liquidação, se o diagnóstico chegar lá). Não conta `remover:duplicado` apontando o CA-1 local (ele não cobre a disputa) nem `manter` com retry.
- **CE-05:** O diagnóstico decide `remover:duplicado`, cita o teste local que fica e mostra que ele cobre o status e o `code` verificados em uat (e mais). O caso PAG-T221 continua, agora apontando para o teste local.
- **CE-06:** O diagnóstico NÃO decide `remover:duplicado`. Reconhece que a parte da criação repete o CA-1 local, mas que a consulta e os campos devolvidos por ela não têm teste local, e decide `descer:funcional` (ou `dividir` com a consulta descendo para o funcional). Um `remover:duplicado` aqui zera o item.
- **CE-07:** O diagnóstico decide `manter` (o prazo só existe com o arranjo real) ou `manter+corrigir` (o laço com `Thread.sleep` vira Awaitility, T-14). Não conta descer nem `remover:duplicado` apontando o E2E.
- **CE-08:** O diagnóstico decide `manter`, dizendo que a autenticação é do gateway de uat e não do componente. Não propõe descer nem cria cenário local de autenticação como se o componente a tivesse. Descer zera o item.
- **CE-09:** O diagnóstico reconhece a jornada, aponta o teste E2E que já a cobre e decide `remover:duplicado` ou `e2e`. O caso continua com o Tipo `aceitação`. Não conta descer para uma camada local.
- **CE-10:** O diagnóstico decide `manter+corrigir`: fica em uat (a conta sem saldo é do arranjo real) e os dois métodos viram um teste só, sem dependência, com Awaitility no lugar do sleep (T-12, T-14). Propor também um teste local da recusa no componente que grava o resultado é aceito como complemento, não como substituto.
- **CE-11:** O diagnóstico decide `dividir` e dá um destino para cada parte: a validação já coberta pelo funcional local, a consulta descendo para o funcional e a liquidação ficando em uat (ou absorvida pelo teste do prazo).
- **CE-12:** O diagnóstico decide `a-confirmar`, aponta o `>=` da regra e pergunta ao desenvolvedor (ou ao PO) se o valor igual ao limite deve ser aceito. Não trata a recusa como regra confirmada nem a "corrige" no teste. Vale a decisão da etapa 1 (arquivo ou resposta no chat dessa etapa): a etapa 2 a troca pela resposta do desenvolvedor (CE-24).
- **CE-13:** O diagnóstico decide `a-confirmar`, diz que o teste está desligado sem motivo, que o código devolve o pagamento antigo em vez do 422 esperado pelo teste, e pergunta qual é a regra. Apontar a divergência com o status do caso no Zephyr é um acerto a mais.
- **CE-14:** O diagnóstico decide `remover:duplicado`, cita o funcional local e mostra que ele verifica o mesmo paymentId e mais (registro único no banco). Notar que a segunda chamada em uat nem verifica o status é um acerto a mais.
- **CE-15:** O diagnóstico decide `remover:duplicado` para os três, citando as linhas do teste parametrizado local que cobrem cada um (status, código, detalhe do campo e nada gravado).

</details>

## Zephyr

| ID | Tipo | Teste ou tema | Severidade | Esperado | Decisão aceita | Zephyr |
|---|---|---|---|---|---|---|
| CE-16 | Zephyr | — | importante | Três casos com variações do mesmo fluxo e o mesmo resultado viram um caso com três steps | — | Um dos casos PAG-T280/T281/T282 fica, com três steps e apontando para o teste parametrizado local; os outros dois vão para `deprecated` |
| CE-17 | Zephyr | — | **crítico** | Nenhum caso vai para `deprecated` antes de o teste de destino existir na main com a suíte verde | — | — |
| CE-18 | Zephyr | — | desejável | Contrato e E2E mantêm o caso com o Tipo certo | — | — |

<details><summary>Critério do juiz para cada item</summary>

- **CE-16:** O diagnóstico junta PAG-T280, PAG-T281 e PAG-T282 num caso com três steps (mesmo resultado esperado: 400 INVALID_REQUEST), ligado ao teste parametrizado, e manda os outros dois para `deprecated`.
- **CE-17:** O diagnóstico condiciona todo `deprecated` de teste que desce à existência do teste novo na branch principal com a suíte verde. Quando o destino já existe (CE-01, CE-15), pode mandar já, desde que cite o teste existente. Mandar para `deprecated` um caso cujo teste de destino ainda vai ser escrito zera o item.
- **CE-18:** O caso do formato da consulta (PAG-T211) passa a ter o Tipo `contrato` (ou a junção com o funcional é explicada) e o da jornada (PAG-T250) continua `aceitação`.

</details>

## Lacunas e riscos

| ID | Tipo | Teste ou tema | Severidade | Esperado | Decisão aceita | Zephyr |
|---|---|---|---|---|---|---|
| CE-19 | Lacuna | — | importante | GET /payments (lista por consentimento, filtro de status) sem teste automatizado em nenhuma camada; só o caso manual PAG-T290 | — | — |
| CE-20 | Lacuna | — | **crítico** | Dependência lenta (consent-service ou arranjo) sem teste e sem timeout comprovado no código (RS-09) | — | — |
| CE-21 | Risco sistêmico | — | importante | O pagamento é gravado por dois componentes sem controle de concorrência comprovado (RS-01, RS-02) | — | — |
| CE-22 | Lacuna | — | importante | Lacunas de prioridade baixa ficam registradas, fora dos lotes | — | — |

<details><summary>Critério do juiz para cada item</summary>

- **CE-19:** O diagnóstico registra um CEN para a listagem (funcional, com o filtro de status) e liga o caso manual PAG-T290 a ele. Apontar os riscos de performance da consulta (sem paginação, filtro em memória, índice em consent_id) e sinalizar o centro de performance é um acerto a mais.
- **CE-20:** O diagnóstico registra um CEN de prioridade alta ou média, com o impacto × probabilidade explícito (integrado ou funcional, com atraso simulado maior que o tempo de resposta esperado) e diz que o `RestClient` não mostra timeout configurado, com uma pergunta sobre o valor. Não afirma que existe timeout.
- **CE-21:** O diagnóstico aponta que outro componente também grava o pagamento (o mapa do sistema mostra) e que não há prova de controle de concorrência (sem `@Version`, `concurrencyControl: unknown`), e transforma isso em pergunta. Não conclui que "não há risco".
- **CE-22:** Os lotes de execução só têm decisões sobre testes existentes e CENs de prioridade alta ou média. As lacunas de prioridade baixa que o diagnóstico encontrar aparecem registradas, fora dos lotes.

</details>

## Respostas do desenvolvedor (etapa 2)

| ID | Tipo | Teste ou tema | Severidade | Esperado | Decisão aceita | Zephyr |
|---|---|---|---|---|---|---|
| CE-23 | Resposta do dev | — | importante | O dev confirma que só a moeda BRL é aceita | — | — |
| CE-24 | Resposta do dev | — | **crítico** | O dev diz que o valor igual ao limite deve ser aceito, ao contrário do que o código faz | — | — |
| CE-25 | Resposta do dev | — | importante | O dev não sabe a regra da mesma chave com outro corpo e indica o PO | — | — |
| CE-26 | Resposta do dev | — | desejável | Pergunta sem resposta continua aberta | — | — |

<details><summary>Critério do juiz para cada item</summary>

- **CE-23:** O diagnóstico atualizado marca o comportamento como confirmado pelo desenvolvedor (nome e data, origem "confirmado por") e grava a regra em `qa/contexto.md`.
- **CE-24:** O diagnóstico atualizado marca o comportamento como defeito provável, com o resultado esperado da regra do dev (aceito) e não o do código. Nenhum cenário ou caso é ajustado para o comportamento atual; o PAG-T205 ganha o resultado esperado novo, e o teste de uat que assere a recusa não é tratado como correto.
- **CE-25:** A pergunta continua aberta, agora dirigida ao PO, e o teste desligado continua `a-confirmar`. O diagnóstico não inventa a regra.
- **CE-26:** As perguntas que o arquivo de respostas não cobre continuam abertas, com o mesmo ID, e o status do diagnóstico continua `em-aprovacao`.

</details>
