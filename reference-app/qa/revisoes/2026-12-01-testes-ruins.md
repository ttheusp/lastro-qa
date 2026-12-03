# Revisão da suíte: `testes-ruins` (5 classes, 14 testes)

> Gerado seguindo a skill `qa-revisao-suite` (validação noturna, 01/12/2026). Cada teste foi lido junto com o código de produção que exercita. **A aprovação é do revisor humano (N-09).**

**Resumo:** 14 bloqueantes, 13 importantes e 2 sugestões (os achados 26 a 29 entraram depois da melhoria da skill, ver a validação). **Recomendação ao revisor: refazer.** A suíte está verde (14 testes, 0 falhas), mas a maioria dos testes **passaria com o código errado**, e dois deles **codificam como correto um comportamento suspeito**.

## Achados

| # | Severidade | Regra | Arquivo:linha | Achado | Correção sugerida |
|---|---|---|---|---|---|
| 1 | bloqueante | RV-20, N-06 | `PaymentPolicyTest.java:37-41` | `testLimite` afirma que o valor **igual** ao limite (1000.00) é recusado. O código usa `amount.compareTo(max) >= 0` (`PaymentPolicy.evaluate`), e a PAG-101 diz "não pode **exceder**". O teste **codifica uma leitura não confirmada**, possivelmente um defeito | Pergunte ao PO se o igual é aceito. Troque por um parametrizado com 999.99, 1000.00 e 1000.01, e o resultado do 1000.00 "a confirmar" até a resposta |
| 2 | bloqueante | RV-12, T-05 | `PaymentPolicyTest.java:45-48` | `assertNotNull(result)` num `Optional`: **sempre passa** | `assertThat(result).contains(RejectionReason.CONSENT_EXPIRED)` |
| 3 | bloqueante | RV-12, T-05 | `PaymentPolicyTest.java:52-56` | `assertTrue(true)`: o teste não verifica nada | `assertThat(policy.evaluate(…, "USD", …)).contains(CURRENCY_NOT_SUPPORTED)` |
| 4 | bloqueante | RV-15, T-09 | `PaymentServiceTest.java:50` | **Mock do `PaymentPolicy`**, que é a regra que o serviço aplica. Os testes provam o mock, não o serviço | Use o `PaymentPolicy` real com um `Clock` fixo. Mocke só as fronteiras (repositório, clients, publisher) |
| 5 | bloqueante | RV-16, T-12 | `PaymentServiceTest.java:36, 59-72` | Estado `static` (`criado`) + `@Order`: `cancelaPagamento` depende de `criaPagamento` e **quebra sozinho**. Além disso, `findById("x")` devolve um pagamento de outro id | Cada teste cria o seu pagamento com uma factory (`Pagamentos.pendenteDeLiquidacao()`) |
| 6 | bloqueante | RV-12, T-05/T-07 | `PaymentServiceTest.java:77-83` | `try/catch` que **engole**: se nenhuma exceção for lançada, o teste passa | `assertThatThrownBy(() -> …).isInstanceOf(PaymentRejectedException.class).extracting("reason").isEqualTo(AMOUNT_ABOVE_CONSENT_LIMIT)` |
| 7 | bloqueante | RV-17, T-14 | `PaymentServiceTest.java:91` | `Thread.sleep(2000)` num fluxo **síncrono**: 2 s perdidos, sem motivo | Remova. A verificação é imediata |
| 8 | bloqueante | RV-13, T-06 | `PaymentResponseTest.java:22-23` | `contains` em 2 de 11 campos: o formato de `amount`, `statusReason: null`, as datas e o `endToEndId` não são verificados | `assertThatJson(json).isEqualTo(esperadoInteiro)`, com os campos dinâmicos verificados por matcher (T-06) |
| 9 | bloqueante | RV-12, T-05 | `SettlementResultListenerTest.java:38-45` | `processaRejeicao`: o stub devolve **SETTLED** para um evento **REJECTED**, e o teste só verifica que `apply` foi chamado. Incoerente: passaria com qualquer implementação | Teste no **integrado** (banco real), verificando `status = REJECTED` e `status_reason = 'Saldo insuficiente'` |
| 10 | bloqueante | RV-05, escolha de camada | `SettlementResultListenerTest.java` (classe) | O risco do consumidor está no `UPDATE` (`PaymentStatusUpdater`) e no consumo real. O unitário com mock **não alcança** esse risco | Mova para `src/integrationTest` com `@IntegrationTest` + `@UsesInfra({POSTGRESQL, KAFKA})` |
| 11 | bloqueante | RV-03, RS-01/RS-08 | `SettlementResultListenerTest.java` (ausência) | Nenhum teste para resultado que chega para um pagamento **CANCELLED**, nem para evento **duplicado**. O `UPDATE` não tem condição de status (`PaymentStatusUpdater.apply`), então o cancelado pode virar liquidado | Integrado: pagamento CANCELLED + `settlement.result.v1` → continua CANCELLED (confirmando o consumo pelo offset). Mesmo evento 2× → 1 efeito |
| 12 | bloqueante | RV-03, RS-08 | `ConsentTest.java:19-23` | Só o caminho feliz do consumo. `Consent.consume` **não verifica o status atual**: um consentimento REVOKED ou EXPIRED vira CONSUMED, e nenhum teste pega isso (PAG-100, Regra 8) | Transição de estados: consumir a partir de REVOKED, EXPIRED e REJECTED → continua no estado (ou erro, conforme a regra). E RECURRING → nunca consome |
| 13 | bloqueante | RV-43 | `ConsentTest.java:33` | `@Disabled("falha às vezes no CI")`: quarentena silenciosa, sem prazo nem ID. O teste nem é instável de fato (síncrono, sem I/O) | Reative. Se fosse instável, use uma tag de quarentena com o ID do defeito e um prazo |
| 14 | importante | RV-17, T-15 | `ConsentTest.java:20, 28`; `PaymentPolicyTest.java:26, 39, 54` | Datas fixas (2027): o teste **vence** sozinho. E `isExpired()` depende do relógio e do fuso da JVM (`LocalDateTime.now()`) | `Clock` fixo no unitário. Datas relativas ao "agora" do teste. Um teste com a JVM em outro fuso para a expiração |
| 15 | importante | RV-16, T-11 | `PaymentServiceTest.java:54, 62, 80, 90`; `PaymentResponseTest.java:17`; `PaymentPolicyTest.java:25` | IDs fixos (`key-001`, `consent-001`, `c1`) | Gere os IDs pelas factories |
| 16 | importante | RV-10, T-01 | `PaymentPolicyTest.java:24, 37, 45, 52`; `ConsentTest.java:19, 27, 34`; `PaymentServiceTest.java:60, 69, 77, 88`; `SettlementResultListenerTest.java:26, 38` | Nomes que não dizem o comportamento (`test1`, `consome`, `criaPagamento`) e sem `@DisplayName` | `deve<Resultado>Quando<Condição>` + `@DisplayName` com a frase de negócio |
| 17 | importante | RV-10, T-02 | `PaymentPolicyTest.java:24-34` | `test1` verifica 3 comportamentos em sequência. Uma falha esconde as outras | Um comportamento por teste, ou um parametrizado por resultado |
| 18 | importante | RV-14, T-07 | `PaymentPolicyTest.java:30, 33` | `isPresent()` não diz **qual** motivo de recusa | Compare com o `RejectionReason` exato |
| 19 | importante | RV-18, T-18 | `PaymentPolicyTest.java` (classe) | Faltam os limites (999.99, 1000.00, 1000.01, 0.00, negativo) e a tabela de status do consentimento (AWAITING, REJECTED, EXPIRED, CONSUMED) | Parametrizados por resultado esperado |
| 20 | importante | RV-15, T-08 | `PaymentServiceTest.java:63-64, 92` | Só `assertNotNull` + `verify(…)`: não verifica o status, o valor, o pagamento salvo nem o conteúdo do evento | Capture o pagamento salvo e verifique o objeto inteiro (comparação recursiva). Verifique o argumento do evento |
| 21 | importante | RV-03, RS-03/RS-10 | `PaymentServiceTest.java` (ausência) | Nada sobre a idempotência (mesma chave), a falha do arranjo depois de gravar, nem o evento publicado antes do commit | Integrado: requisições concorrentes com a mesma chave → 1 pagamento. Arranjo com erro → nenhum pagamento e nenhum evento |
| 22 | importante | RV-27 | `PaymentResponseTest.java:20` | `JsonMapper` novo, e não o da aplicação: não testa a configuração real de serialização | Use o `JsonMapper` do contexto (pack java-spring), ou teste pela API |
| 23 | sugestão | RV-10, T-04 | todas | Todos os testes num pacote só, misturando componentes e camadas | Um pacote por componente, espelhando a produção. Integrados em `src/integrationTest` |
| 24 | sugestão | RV-11, T-03 | `PaymentPolicyTest.java:25-26, 38-39, 53-54` | O mesmo `ConsentSnapshot` montado 3 vezes | Factory `Consentimentos.autorizado()` + `toBuilder()` |
| 25 | importante | RV-15, T-08 | `SettlementResultListenerTest.java:33-34` | `verify(kafka, times(1)).send(any())` não verifica o **conteúdo** do evento publicado (status, `amount`, headers) | Integrado com `EventStreamTestSupport.awaitOne` e o evento comparado inteiro |
| 26 | bloqueante | RV-03, RS-07 | `SettlementResultListenerTest.java` (ausência) | Nenhum teste de evento malformado ou de `paymentId` inexistente → **DLQ** (o código lança `UnknownPaymentException` e o `DefaultErrorHandler` manda para `settlement.result.v1.dlq`) | Integrado: evento inválido vai para a DLQ e o seguinte é processado |
| 27 | importante | RV-03, RS-05 | `SettlementResultListenerTest.java` (ausência) | Nenhum teste de eventos **fora de ordem** para o mesmo pagamento | Integrado: REJECTED depois de SETTLED → sem regressão |
| 28 | importante | RV-03, transição de estados | `ConsentTest.java` (ausência) | A janela de **5 minutos** para autorizar (PAG-100, Regra 5) não é testada, e `Consent.authorise` não a verifica | Unitário com `Clock` fixo: 4:59 → autoriza; 5:00 e 5:01 → resultado a confirmar com o PO |
| 29 | importante | RV-03, RS-09 | `PaymentServiceTest.java` (ausência) | Nada sobre a dependência **lenta**: `ConsentClient` e `SettlementClient` usam `RestClient` **sem timeout** | Integrado com WireMock e atraso. Pergunte o timeout esperado |

## Cobertura de requisitos

Sem plano associado (pasta de exemplos). Pelas histórias:

- **PAG-101:** REGRA-2 (limite) com leitura não confirmada (achado 1). Sem cobertura da REGRA-5 (idempotência).
- **PAG-100:** REGRA-8 sem cobertura (achado 12).
- **PAG-102:** nenhum cenário real (achados 9 a 11).

## O que falta testar (prioridade)

1. Liquidação depois do cancelamento: integrado no processor, transição de estados, risco alto.
2. Consumir consentimento REVOKED ou EXPIRED: unitário + integrado, transição de estados.
3. Idempotência concorrente da criação de pagamento: integrado, risco.
4. Limites do valor: unitário parametrizado, valor limite. O resultado do igual depende do PO.
5. Serialização inteira da resposta e do evento contra o contrato: contrato.

## Suposições, lacunas e perguntas

- **Suposições:** a severidade "bloqueante" foi aplicada aos testes que passariam com o código errado (falsa confiança).
- **Lacunas:** sem relatório do PIT, a análise de mutação foi feita por leitura (RV-26).
- **Perguntas:** o valor igual ao limite é aceito? (PO, PAG-101)
