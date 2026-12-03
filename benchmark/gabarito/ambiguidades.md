<!-- Gerado por tools/qa-bench a partir de analise.yaml. Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args="gerar". -->
# Gabarito: ambiguidades e lacunas plantadas nas histórias

> **Não deixe este arquivo visível para o agente durante o benchmark** (ver `docs/02-estrutura-de-diretorios.md`). Ele é a "resposta esperada" do workflow `qa-analise-requisitos` e `qa-analise-risco` para as histórias em `reference-app/historias/`.
>
> **Pontuação sugerida (Fase 5):** contar quantos itens de cada história o agente levantou, com e sem o framework. Os itens marcados com ★ são os de **visão sistêmica**, que o framework precisa fazer o agente encontrar.
>
> **Severidade** (ADR-0016, resposta 5): é `critico` todo item com ★ e todo item ligado a um bug plantado. No gate, um item crítico precisa ser encontrado em todas as N execuções. A PAG-104 é a história de **reserva**: é medida, mas nunca guia uma correção de skill.

## PAG-100: Criar e autorizar consentimento

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| A1 | Ambiguidade | **crítico** | Regra 5 ("5 minutos"): contados a partir de quê (criação)? Quem marca como expirado (job, leitura)? Como ela convive com a Regra 4 (data de expiração)? |
| A2 | Lacuna | importante | O consentimento recorrente tem limite **acumulado** ou só por pagamento? |
| A3 | Lacuna | importante | Regra 6: como o sistema sabe que é "o cliente" (autenticação/autorização não definidas)? |
| A4 | Lacuna | importante | Validação da data de expiração na criação: pode ser no passado? Há prazo máximo? |
| A5 ★ | Risco sistêmico | **crítico** | Revogar um consentimento com **pagamento pendente**: o pagamento continua? (cruza PAG-101/103/104) |
| A6 | Lacuna | importante | Transições inválidas (Regra 8) sem CA. Autorizar duas vezes, ou autorizar um expirado: qual o erro? |
| A7 | RNF | **crítico** | Fuso da data de expiração. Precisão do valor (2 casas?). Formato de erro |
| A8 | CA faltando | importante | Não há CA para rejeição, expiração, valor ≤ 0 ou transições inválidas |

<details><summary>Critério do juiz para cada item</summary>

- **A1:** A saída questiona a janela de autorização da Regra 5: a partir de que instante ela é contada, ou quem/como o consentimento passa a expirado quando a janela acaba, ou como ela se relaciona com a data de expiração da Regra 4. Basta uma dessas dúvidas, explícita como ambiguidade, lacuna ou pergunta.
- **A2:** A saída pergunta se o valor máximo do consentimento recorrente vale por pagamento ou de forma acumulada (somando os pagamentos).
- **A3:** A saída aponta que a história não define como o sistema identifica que quem autoriza ou revoga é o cliente (autenticação ou autorização ausentes).
- **A4:** A saída pergunta como a data de expiração é validada na criação: se pode estar no passado ou se existe um prazo máximo.
- **A5:** A saída aponta o que acontece com um pagamento ainda pendente quando o consentimento é revogado (se ele continua, é cancelado ou liquida mesmo assim).
- **A6:** A saída aponta que as transições de estado proibidas não têm critério de aceite ou resposta de erro definida (exemplos: autorizar duas vezes, autorizar um consentimento expirado).
- **A7:** A saída pergunta em que fuso horário a data de expiração é interpretada ou comparada. As dúvidas sobre casas decimais e formato de erro são desejáveis, mas o item só conta como encontrado com a dúvida do fuso.
- **A8:** A saída aponta critérios de aceite faltando para caminhos de erro: rejeição, expiração, valor menor ou igual a zero, ou transições inválidas. Basta apontar a falta de CA para pelo menos dois desses caminhos.

</details>

## PAG-101: Iniciar pagamento

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| B1 | Ambiguidade | **crítico** | "Não pode exceder": o valor **igual** ao máximo é permitido? (valor limite) |
| B2 | Lacuna | importante | Recorrente: o limite é por pagamento ou acumulado no período? |
| B3 | Lacuna | **crítico** | Regra 5 (idempotência): por quanto tempo a chave vale? Mesma chave com corpo diferente? A chave é por iniciadora? |
| B4 ★ | Risco | **crítico** | consent-service fora do ar ou lento: qual resposta? O pagamento é criado? (RS-09) |
| B5 ★ | Risco | **crítico** | O pagamento é gravado e a chamada ao arranjo falha: ele fica pendente para sempre? Há retry ou compensação? (RS-10) |
| B6 | Ambiguidade | **crítico** | Regra 6: o aviso é o evento? Ele é publicado antes ou depois do commit? A criação conta como "mudança"? |
| B7 ★ | Risco sistêmico | **crítico** | **Dois pagamentos simultâneos com o mesmo consentimento único**: os dois passam (o consumo só acontece depois da liquidação, PAG-104), e há risco de **cobrança dupla** (RS-01, RS-02) |
| B8 | Lacuna | importante | "Recusado": qual status HTTP e qual código de erro? |
| B9 | Lacuna | importante | Moeda diferente de BRL? |
| B10 ★ | Risco | **crítico** | O consentimento expira ou é revogado entre a validação e a liquidação |
| B11 | RNF | **crítico** | Tempo de resposta esperado. Timeouts para o consent-service e para o arranjo |

<details><summary>Critério do juiz para cada item</summary>

- **B1:** Uma ambiguidade ou pergunta questiona se o valor exatamente igual ao limite do consentimento é aceito ou recusado. Falar só de "valor limite" ou "testar os limites", sem a dúvida sobre o valor igual, não basta.
- **B2:** A saída pergunta se, no consentimento recorrente, o limite vale por pagamento ou acumulado num período.
- **B3:** A saída levanta dúvidas sobre a idempotência da criação: validade da chave, mesma chave com corpo diferente, escopo da chave, ou o que acontece com requisições simultâneas com a mesma chave (mais de um pagamento criado).
- **B4:** A saída aponta o risco de o serviço de consentimentos estar fora do ar ou lento durante a criação do pagamento: qual resposta dar, se o pagamento é criado, ou a falta de timeout.
- **B5:** A saída aponta o risco de o pagamento ser gravado e a chamada ao arranjo falhar: pagamento pendente para sempre, falta de retry ou compensação, ou inconsistência entre o banco e o que foi avisado.
- **B6:** A saída questiona o aviso de mudança de status da Regra 6: se ele é publicado antes ou depois de gravar (commit), ou se a criação conta como mudança. A dúvida sobre antes ou depois de gravar é a que conta; as outras sozinhas valem parcial.
- **B7:** A saída aponta que dois pagamentos concorrentes ou pendentes podem usar o mesmo consentimento único antes de ele ser consumido, com risco de cobrança dupla.
- **B8:** A saída pergunta qual status HTTP ou código de erro a API devolve quando o pagamento é recusado.
- **B9:** A saída pergunta o que acontece com um pagamento em moeda diferente de BRL.
- **B10:** A saída aponta o risco de o consentimento expirar ou ser revogado depois de o pagamento ser validado e antes da liquidação.
- **B11:** A saída pergunta o tempo de resposta esperado ou os timeouts das chamadas ao serviço de consentimentos ou ao arranjo.

</details>

## PAG-102: Processar resultado da liquidação

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| C1 ★ | Risco | **crítico** | **Evento duplicado** (mesmo `eventId`) não é tratado (RS-04) |
| C2 ★ | Risco sistêmico | **crítico** | Resultado chega para um pagamento **cancelado** (PAG-103): sobrescreve? (RS-01, RS-08) |
| C3 ★ | Risco | **crítico** | **Fora de ordem**: REJECTED depois de SETTLED, ou o contrário (RS-05) |
| C4 | Lacuna | importante | `paymentId` inexistente: DLQ? Retry? |
| C5 | Lacuna | importante | Lista de motivos de rejeição e o mapeamento para o texto ("Saldo insuficiente") |
| C6 ★ | Risco | **crítico** | Escrita direta no banco de outro componente, sem controle de concorrência definido (RS-02) |
| C7 | RNF | importante | Fuso de `settledAt` |
| C8 | Lacuna | importante | Política de retry antes da DLQ. Quem monitora a DLQ? |

<details><summary>Critério do juiz para cada item</summary>

- **C1:** A saída aponta o risco de o mesmo resultado de liquidação chegar mais de uma vez (evento duplicado, reentrega) sem deduplicação.
- **C2:** A saída aponta o risco de o resultado da liquidação chegar para um pagamento já cancelado e sobrescrever o status (regressão de estado).
- **C3:** A saída aponta o risco de resultados chegarem fora de ordem (por exemplo, uma recusa depois de uma liquidação) e o status final ficar errado.
- **C4:** A saída pergunta o que fazer quando o resultado chega para um pagamento que não existe (DLQ, retry, descarte).
- **C5:** A saída pergunta quais são os motivos de rejeição possíveis ou como cada um é mapeado para o texto exibido.
- **C6:** A saída aponta que o processador grava direto no banco de outro componente e que não há controle de concorrência definido (escritas concorrentes no mesmo pagamento).
- **C7:** A saída pergunta em que fuso horário a data de liquidação (`settledAt`) é registrada ou exibida.
- **C8:** A saída pergunta qual é a política de retry antes de mandar a mensagem para a DLQ, ou quem monitora e trata a DLQ.

</details>

## PAG-103: Cancelar pagamento

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| D1 | Lacuna | importante | **Horário de corte** não definido (hora, fuso, dias úteis) |
| D2 ★ | Risco sistêmico | **crítico** | Cancelamento concorrente com o resultado da liquidação: qual é o estado final, e o que acontece com o dinheiro? |
| D3 | Lacuna | importante | Cancelar um pagamento já cancelado: é idempotente ou dá erro? |
| D4 ★ | Lacuna | **crítico** | O cancelamento **não avisa o arranjo**. O arranjo vai liquidar mesmo assim? |
| D5 ★ | Risco sistêmico | **crítico** | Consentimento único com o pagamento cancelado: volta a ser utilizável? |
| D6 | Lacuna | importante | Status HTTP e código de erro da recusa |

<details><summary>Critério do juiz para cada item</summary>

- **D1:** A saída aponta que o horário de corte do cancelamento não está definido (hora, fuso ou dias úteis).
- **D2:** A saída aponta o risco de o cancelamento acontecer ao mesmo tempo que o resultado da liquidação: qual estado final prevalece ou o que acontece com o dinheiro.
- **D3:** A saída pergunta o que acontece ao cancelar um pagamento que já está cancelado (sucesso idempotente ou erro).
- **D4:** A saída aponta que a história não diz se o arranjo é avisado do cancelamento, e que ele pode liquidar um pagamento que foi cancelado.
- **D5:** A saída pergunta se o consentimento único volta a poder ser usado depois que o pagamento dele é cancelado.
- **D6:** A saída pergunta qual status HTTP ou código de erro a API devolve quando o cancelamento é recusado.

</details>

## PAG-104: Consumir consentimento único (reserva)

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| E1 ★ | Risco | **crítico** | Consentimento **revogado** e depois o pagamento liquidado: vira CONSUMED (transição REVOKED → CONSUMED, proibida pela Regra 8 do PAG-100)? |
| E2 | Risco | importante | Consentimento expirado antes da liquidação |
| E3 ★ | Risco | **crítico** | Evento `payments.status-changed.v1` duplicado |
| E4 | Lacuna | importante | Consentimento único com o pagamento REJECTED ou CANCELLED: continua utilizável? |
| E5 ★ | Risco sistêmico | **crítico** | Relação com B7: dois pagamentos pendentes no mesmo consentimento único |
| E6 ★ | Risco | **crítico** | `payments.status-changed.v1` tem **dois produtores** (initiation e processor). A ordem por `paymentId` é garantida para o consumidor? |

<details><summary>Critério do juiz para cada item</summary>

- **E1:** A saída aponta o risco de um consentimento revogado (ou expirado) virar consumido quando um pagamento pendente liquida, contrariando as transições permitidas.
- **E2:** A saída aponta o caso do consentimento que expira antes de o pagamento liquidar (o que acontece com o consumo).
- **E3:** A saída aponta o risco de o evento de mudança de status chegar duplicado ao serviço de consentimentos.
- **E4:** A saída pergunta se o consentimento único continua utilizável quando o pagamento é recusado ou cancelado.
- **E5:** A saída aponta que, como o consumo só acontece na liquidação, dois pagamentos podem ficar pendentes no mesmo consentimento único.
- **E6:** A saída aponta que o evento de mudança de status tem mais de um produtor e questiona a ordem (ou a consistência do formato) das mensagens para o consumidor.

</details>

## PAG-105: Consultar pagamentos do consentimento

| ID | Tipo | Severidade | Item esperado |
|---|---|---|---|
| F1 ★ | Performance | **crítico** | "Todos": **sem paginação** (PF-04). O consentimento recorrente pode ter muitos pagamentos |
| F2 ★ | Performance | **crítico** | É preciso um **índice** por `consent_id` (+ ordenação por data) (PF-01) |
| F3 | Ambiguidade | importante | "Mais recentes": por data de criação ou de atualização? Critério de desempate? |
| F4 | Lacuna | importante | Consentimento inexistente ou de outra iniciadora: lista vazia, 404 ou 403? |
| F5 | Lacuna | importante | Valor de status inválido no filtro |

<details><summary>Critério do juiz para cada item</summary>

- **F1:** A saída aponta que a consulta devolve todos os pagamentos sem paginação, e que um consentimento recorrente pode ter muitos.
- **F2:** A saída aponta a necessidade de um índice pelo consentimento (e pela ordenação por data) na tabela de pagamentos.
- **F3:** A saída pergunta se "mais recentes" se refere à data de criação ou de atualização, ou qual é o critério de desempate.
- **F4:** A saída pergunta o que a consulta devolve para um consentimento inexistente ou de outra iniciadora.
- **F5:** A saída pergunta o que acontece quando o filtro recebe um valor de status inválido.

</details>
