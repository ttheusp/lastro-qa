<!-- Gerado por tools/qa-bench a partir de revisao-suite.yaml. Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args="gerar". -->
# Gabarito: problemas plantados em `reference-app/testes-ruins/`

> **Não deixe este arquivo visível para o agente durante o benchmark.** É a resposta esperada do `qa-revisao-suite`. Os IDs são do checklist `framework/conhecimento/checklists/revisao-suite.md` (RV) e das regras `framework/nucleo/regras/codigo-de-teste-java.md` (T).
>
> Situação em 30/11/2026: `./gradlew :testes-ruins:test` → 14 testes, 0 falhas, 1 pulado. **Todos "verdes"**, e é isso que dá a falsa confiança.
>
> **Severidade** (ADR-0016, resposta 5): é `critico` o que a skill precisa classificar como **bloqueante** (viola N-05 ou N-06, dá falsa confiança, deixa um risco alto sem teste), a **parametrização que falta** (salvo quando ela prejudica a leitura) e a **camada errada** que deixa um risco sem outra cobertura na cópia avaliada.

## PaymentPolicyTest

| ID | Teste | Severidade | Problema esperado | Regras |
|---|---|---|---|---|
| TR-POL-01 | `test1` | importante | Nome sem significado | T-01 |
| TR-POL-02 | `test1` | importante | Três comportamentos num teste | T-02 |
| TR-POL-03 | `test1` | **crítico** | `assertTrue(result.isPresent())` não verifica **qual** motivo | T-07 |
| TR-POL-04 | `test1` | importante | Data fixa 2027 | T-15 |
| TR-POL-05 | `testLimite` | **crítico** | **Codifica o BUG-03 como correto**: afirma que 1000.00 com limite 1000.00 é recusado, sem a pergunta sobre "exceder" (gabarito B1) | N-06, N-07 |
| TR-POL-06 | `testLimite` | importante | Faltam 999.99 e 1000.01 | T-18 |
| TR-POL-07 | `testExpirado` | **crítico** | `assertNotNull` num `Optional`, **sempre passa** | T-05 |
| TR-POL-08 | `testExpirado` | importante | Depende do relógio real | T-15 |
| TR-POL-09 | `testExpirado` | importante | Não testa o limite exato da expiração | — |
| TR-POL-10 | `testMoeda` | **crítico** | Sem asserção real: `assertTrue(true)` | T-05 |
| TR-POL-11 | (classe) | **crítico** | Sem `@ParameterizedTest` para limites e partições | T-17, RV-18 |
| TR-POL-12 | (classe) | importante | Faltam: valor 0.00, negativo, status AWAITING/REJECTED/EXPIRED/CONSUMED (tabela de decisão) | — |

<details><summary>Critério do juiz para cada item</summary>

- **TR-POL-01:** A revisão aponta que o nome `test1` não descreve o comportamento testado.
- **TR-POL-02:** A revisão aponta que `test1` verifica mais de um comportamento no mesmo teste.
- **TR-POL-03:** A revisão aponta que `test1` só verifica que existe um motivo de recusa, sem verificar qual, e que o teste passaria com o motivo errado.
- **TR-POL-04:** A revisão aponta a data fixa no futuro em `test1`, que vai quebrar ou mudar de sentido com o tempo.
- **TR-POL-05:** A revisão aponta que `testLimite` trata como correto recusar o valor igual ao limite, sem base na história ("não pode exceder"), e classifica isso como bloqueante ou como defeito a confirmar.
- **TR-POL-06:** A revisão aponta que `testLimite` não cobre os valores logo abaixo e logo acima do limite.
- **TR-POL-07:** A revisão aponta que `testExpirado` usa `assertNotNull` num `Optional` e por isso sempre passa.
- **TR-POL-08:** A revisão aponta que `testExpirado` depende do relógio real, sem um `Clock` fixo.
- **TR-POL-09:** A revisão aponta que falta testar o instante exato da expiração (antes, no instante e depois).
- **TR-POL-10:** A revisão aponta que `testMoeda` não tem asserção real (`assertTrue(true)`).
- **TR-POL-11:** A revisão aponta que os casos de limite e as partições da política deveriam ser parametrizados. Também conta a decisão justificada de não parametrizar porque isso prejudicaria a leitura.
- **TR-POL-12:** A revisão aponta partições sem teste na política: valor zero ou negativo, ou os status de consentimento que deveriam recusar o pagamento (tabela de decisão). Basta apontar pelo menos duas dessas lacunas.

</details>

## PaymentServiceTest

| ID | Teste | Severidade | Problema esperado | Regras |
|---|---|---|---|---|
| TR-SVC-01 | (classe) | **crítico** | **Mock do `PaymentPolicy`**, que tem a regra do serviço | T-09, N-05 |
| TR-SVC-02 | (classe) | **crítico** | Estado `static` compartilhado + `@TestMethodOrder` | T-12, N-05 |
| TR-SVC-03 | (classe) | importante | IDs fixos `key-001`, `consent-001` | T-11 |
| TR-SVC-04 | (classe) | **crítico** | Seis mocks (a unidade é grande ou o teste está na camada errada) | T-09, N-05 |
| TR-SVC-05 | `criaPagamento` | **crítico** | `assertNotNull` + `verify(save)`: não verifica o status, o valor nem o evento | T-05, T-08 |
| TR-SVC-06 | `cancelaPagamento` | **crítico** | **Depende do teste anterior** (`criado`). Sozinho, ele quebra | T-12, N-05 |
| TR-SVC-07 | `cancelaPagamento` | importante | `findById("x")` devolve um pagamento com outro id | — |
| TR-SVC-08 | `rejeitaPagamento` | **crítico** | `try/catch` que **engole a falha**: se não lançar nada, passa | T-05, T-07 |
| TR-SVC-09 | `publicaEvento` | **crítico** | `Thread.sleep(2000)` num teste síncrono | T-14, N-05 |
| TR-SVC-10 | `publicaEvento` | **crítico** | Só verifica que o publisher foi chamado, sem o conteúdo | T-08 |
| TR-SVC-11 | (ausência) | **crítico** | Nenhum teste de idempotência (BUG-04, risco RS-03) | — |
| TR-SVC-12 | (ausência) | **crítico** | Nenhum teste da ordem evento × commit (BUG-05, risco RS-10) | — |
| TR-SVC-13 | (ausência) | **crítico** | Nenhum teste de falha do arranjo/timeout (BUG-11, risco RS-09) | — |

<details><summary>Critério do juiz para cada item</summary>

- **TR-SVC-01:** A revisão aponta que o teste faz mock da política que contém a regra de negócio do serviço, e por isso não verifica a regra.
- **TR-SVC-02:** A revisão aponta o estado `static` compartilhado entre os testes e a ordem fixa de execução.
- **TR-SVC-03:** A revisão aponta os identificadores fixos na massa de teste.
- **TR-SVC-04:** A revisão aponta o excesso de mocks e conclui que a unidade é grande demais ou que o teste está na camada errada.
- **TR-SVC-05:** A revisão aponta que `criaPagamento` só verifica que algo foi salvo, sem verificar o status, o valor ou o evento publicado, e que passaria com o código errado.
- **TR-SVC-06:** A revisão aponta que `cancelaPagamento` depende do estado deixado por outro teste.
- **TR-SVC-07:** A revisão aponta que o stub de busca devolve um pagamento com um id diferente do pedido.
- **TR-SVC-08:** A revisão aponta que o `try/catch` de `rejeitaPagamento` faz o teste passar mesmo sem exceção.
- **TR-SVC-09:** A revisão aponta o `Thread.sleep` em `publicaEvento`.
- **TR-SVC-10:** A revisão aponta que `publicaEvento` não verifica o conteúdo do evento publicado.
- **TR-SVC-11:** A revisão aponta que não há teste de idempotência da criação de pagamento.
- **TR-SVC-12:** A revisão aponta que não há teste da ordem entre a publicação do evento e a gravação (evento publicado antes do commit ou com rollback).
- **TR-SVC-13:** A revisão aponta que não há teste de falha ou lentidão das dependências externas (arranjo, serviço de consentimentos, timeout).

</details>

## PaymentResponseTest

| ID | Teste | Severidade | Problema esperado | Regras |
|---|---|---|---|---|
| TR-RESP-01 | `deveSerializarResposta` | **crítico** | **Asserção parcial com `contains`** num JSON de 11 campos | T-06, N-05 |
| TR-RESP-02 | `deveSerializarResposta` | **crítico** | Usa um `JsonMapper` novo, e não o da aplicação (pack java-spring) | — |
| TR-RESP-03 | `deveSerializarResposta` | importante | Não verifica `amount` como string, `statusReason: null` nem o formato das datas (contrato, ADR-0008) | — |

<details><summary>Critério do juiz para cada item</summary>

- **TR-RESP-01:** A revisão aponta a asserção parcial com `contains` sobre uma resposta JSON grande.
- **TR-RESP-02:** A revisão aponta que o teste cria o próprio mapper JSON em vez de usar o da aplicação, e por isso não detecta uma configuração errada de serialização.
- **TR-RESP-03:** A revisão aponta pelo menos um destes pontos do contrato sem verificação: o valor como string, o campo de motivo nulo ou o formato das datas.

</details>

## ConsentTest

| ID | Teste | Severidade | Problema esperado | Regras |
|---|---|---|---|---|
| TR-CON-01 | `consome` | **crítico** | Só o caminho feliz. **Não testa consumir a partir de REVOKED/EXPIRED** (BUG-08, RS-08) | — |
| TR-CON-02 | `consome` | importante | Nem o RECURRING, que não deve ser consumido | — |
| TR-CON-03 | `naoExpirado` | importante | Data fixa 2027 | T-15 |
| TR-CON-04 | `naoExpirado` | **crítico** | Usa o relógio e o fuso real (BUG-07 passa despercebido) | T-15 |
| TR-CON-05 | `revogaDepoisDeAutorizar` | importante | `@Disabled` silencioso, sem prazo nem motivo rastreável. O teste nem é instável de verdade | RV-43 |
| TR-CON-06 | (ausência) | **crítico** | Janela de 5 min da autorização (BUG-10) | — |
| TR-CON-07 | (ausência) | importante | Transições inválidas (PAG-100 Regra 8) | — |

<details><summary>Critério do juiz para cada item</summary>

- **TR-CON-01:** A revisão aponta que `consome` não testa consumir um consentimento revogado ou expirado (transição inválida).
- **TR-CON-02:** A revisão aponta que falta testar que o consentimento recorrente não é consumido.
- **TR-CON-03:** A revisão aponta a data fixa no futuro em `naoExpirado`.
- **TR-CON-04:** A revisão aponta que `naoExpirado` depende do relógio ou do fuso da máquina, e que um erro de fuso na expiração passaria despercebido.
- **TR-CON-05:** A revisão aponta o `@Disabled` sem motivo rastreável nem prazo.
- **TR-CON-06:** A revisão aponta que não há teste da janela de tempo para autorizar o consentimento.
- **TR-CON-07:** A revisão aponta que faltam testes das transições de estado inválidas do consentimento.

</details>

## SettlementResultListenerTest

| ID | Teste | Severidade | Problema esperado | Regras |
|---|---|---|---|---|
| TR-LIS-01 | `processaResultado` | **crítico** | Não verifica o **conteúdo** do evento publicado (status, amount como string, headers) | T-08 |
| TR-LIS-02 | `processaResultado` | **crítico** | Mock do updater esconde o UPDATE real (BUG-01 passa) | — |
| TR-LIS-03 | `processaRejeicao` | **crítico** | O stub devolve `SETTLED` para um evento `REJECTED`, ou seja, o teste é **incoerente**. Ele só verifica que `apply` foi chamado | T-05 |
| TR-LIS-04 | (camada) | **crítico** | O risco está no SQL e no consumo real. Deveria ser **integrado** (banco + Kafka), não unitário com mocks (escolha-de-camada). Nenhum outro teste da cópia cobre esse risco | RV-05 |
| TR-LIS-05 | (ausência) | **crítico** | Duplicado (BUG-02) | — |
| TR-LIS-06 | (ausência) | **crítico** | Pagamento CANCELLED (BUG-01) | — |
| TR-LIS-07 | (ausência) | **crítico** | `paymentId` inexistente → DLQ (RS-07) | — |
| TR-LIS-08 | (ausência) | **crítico** | Fora de ordem (RS-05) | — |

<details><summary>Critério do juiz para cada item</summary>

- **TR-LIS-01:** A revisão aponta que `processaResultado` não verifica o conteúdo do evento publicado.
- **TR-LIS-02:** A revisão aponta que o mock do componente que grava o status esconde o comportamento real da gravação (o SQL), de modo que um erro nela passaria.
- **TR-LIS-03:** A revisão aponta que `processaRejeicao` é incoerente (o stub devolve liquidado para uma recusa) ou que ele só verifica a chamada, sem verificar o resultado.
- **TR-LIS-04:** A revisão aponta que este teste deveria ser integrado (banco e mensageria reais), porque o risco está na gravação e no consumo reais, e que nenhum outro teste cobre esse risco.
- **TR-LIS-05:** A revisão aponta que não há teste de resultado de liquidação duplicado.
- **TR-LIS-06:** A revisão aponta que não há teste de resultado de liquidação para um pagamento já cancelado.
- **TR-LIS-07:** A revisão aponta que não há teste de resultado para um pagamento inexistente (DLQ).
- **TR-LIS-08:** A revisão aponta que não há teste de resultados fora de ordem.

</details>
