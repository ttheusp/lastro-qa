# Exemplos: testes de riscos sistêmicos (RS-01, RS-02, RS-04, RS-05, RS-08)

Esses são os testes que o QA experiente lembra e que os CAs quase nunca pedem.

## Sobrescrita e regressão de estado entre API e consumidor (RS-01, RS-08)

O cenário é o exemplo da seção 4 do briefing: o cliente cancela pela API e a liquidação chega depois pelo Kafka.

**Ruim (ausência):** o funcional testa o cancelamento e o integrado testa a liquidação, **cada um isolado**. Os dois passam, e o defeito (`CANCELLED` sobrescrito por `SETTLED`) chega em produção.

**Bom:**

```java
@TesteIntegrado
@Tag("PAG-104")
class CancelamentoVersusLiquidacaoTest {

    @Test
    void deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento() {
        // dado
        var pagamento = fixtures.pagamentoPendente();

        // quando
        api.cancel(pagamento.id());
        eventos.publicar("settlement.result.v1", pagamento.id(), liquidado(pagamento.id()), headers(novoEventId()));

        // então: o evento foi consumido e o estado não regrediu
        await().atMost(Duration.ofSeconds(10))
               .untilAsserted(() -> assertThat(consumerOffsets.processados("settlement.result.v1")).contains(pagamento.id()));
        assertThat(repository.findById(pagamento.id())).get()
               .extracting(Payment::getStatus).isEqualTo(CANCELLED);
        // o que acontece com a liquidação "órfã" é uma pergunta de negócio (P-3), registrada no plano
    }
}
```

`consumerOffsets.processados` é um utilitário de exemplo da fixture: ele confirma que o consumidor processou o evento antes de verificar o estado. Sem essa confirmação, o teste poderia passar só porque o evento ainda não tinha sido consumido.

## Concorrência real: *lost update* (RS-02)

**Bom:** duas escritas simultâneas, em transações reais.

```java
@Test
void naoDevePerderAtualizacaoQuandoCancelamentoELiquidacaoConcorrem() throws Exception {
    var pagamento = fixtures.pagamentoPendente();
    var largada = new CountDownLatch(1);
    var executor = Executors.newFixedThreadPool(2);

    Future<?> cancelar  = executor.submit(() -> { largada.await(); return statusService.cancel(pagamento.id()); });
    Future<?> liquidar  = executor.submit(() -> { largada.await(); return statusService.applySettlement(pagamento.id(), SETTLED); });
    largada.countDown();

    var resultados = coletar(cancelar, liquidar);   // um deve vencer; o outro deve falhar de forma controlada

    assertThat(resultados).filteredOn(Resultado::sucesso).hasSize(1);
    assertThat(resultados).filteredOn(r -> !r.sucesso())
        .allSatisfy(r -> assertThat(r.erro()).isInstanceOf(InvalidTransitionException.class));
    assertThat(repository.findById(pagamento.id()).orElseThrow().getStatus()).isIn(CANCELLED, SETTLED);
}
```

Um único caso pode passar por sorte. Para aumentar a chance de pegar a corrida, use `@RepeatedTest(20)`, mas registre o custo na suíte (RV-33).

## Evento duplicado (RS-04)

```java
@Test
void deveAplicarLiquidacaoUmaUnicaVezQuandoEventoDuplicado() {
    var pagamento = fixtures.pagamentoPendente();
    var eventId = novoEventId();

    eventos.publicar("settlement.result.v1", pagamento.id(), liquidado(pagamento.id()), headers(eventId));
    eventos.publicar("settlement.result.v1", pagamento.id(), liquidado(pagamento.id()), headers(eventId));   // reentrega

    var doPagamento = doPagamento(pagamento.id());
    eventos.esperarUm("payments.status-changed.v1", doPagamento, Duration.ofSeconds(10));
    // janela: 2x o p99 do consumidor local; a reentrega não pode gerar uma segunda publicação
    await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
           .untilAsserted(() -> assertThat(eventos.recebidos("payments.status-changed.v1", doPagamento)).hasSize(1));
}
```

Esperar **dois** eventos e conferir que só veio um não prova nada: a duplicata pode chegar depois da espera. A janela com `during` é que prova a ausência (T-16).

## Fora de ordem (RS-05)

```java
@Test
void naoDeveRegredirQuandoEventoAntigoChegaDepoisDoNovo() {
    var pagamento = fixtures.pagamentoPendente();

    eventos.publicar("settlement.result.v1", pagamento.id(), liquidado(pagamento.id(), seq(2)), headers(novoEventId()));
    eventos.publicar("settlement.result.v1", pagamento.id(), emProcessamento(pagamento.id(), seq(1)), headers(novoEventId()));

    await().untilAsserted(() -> assertThat(statusDe(pagamento)).isEqualTo(SETTLED));
    // e continua SETTLED depois do processamento do evento antigo
}
```

> Os campos `seq` e o estado intermediário "em processamento" são fictícios. Se a história não define como ordenar os eventos, **isso é uma lacuna**: pergunte qual campo dá a ordem (timestamp do arranjo? sequência?).
