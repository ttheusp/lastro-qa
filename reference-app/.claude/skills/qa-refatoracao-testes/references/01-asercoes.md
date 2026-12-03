# Exemplos: asserções (T-05, T-06, T-07)

## Asserção parcial em resposta grande (T-06)

**Ruim:** a resposta de `GET /payments/{id}` tem 11 campos, e o teste olha só 1. Se o mapeamento de `amount`, `currency` ou `consentId` quebrar, o teste continua verde.

```java
@Test
void testGetPayment() {
    given().get("/payments/{id}", paymentId)
           .then().statusCode(200)
           .body("status", equalTo("PENDING_SETTLEMENT"));
}
```

**Também ruim:** compara o documento inteiro, mas **ignora** os campos dinâmicos sem verificá-los. Uma data nula, no passado ou sem fuso passaria.

```java
assertThatJson(body).whenIgnoringPaths("paymentId", "endToEndId", "createdAt", "updatedAt").isEqualTo(esperado);
```

**Bom:** compara o documento **inteiro**, e **cada campo dinâmico tem a sua própria verificação**. Nenhum campo fica sem validação.

```java
@Test
@DisplayName("Consulta de pagamento devolve todos os dados do pagamento criado")
void deveRetornarPagamentoCompletoQuandoConsultadoPorId() {
    // dado
    Instant inicioDoTeste = Instant.now();
    var pagamento = fixtures.criar(Pagamentos.pendenteDeLiquidacao().toBuilder().valor("150.00").consentimento(consentId).build());

    // quando
    String body = given().get("/payments/{id}", pagamento.id())
                         .then().statusCode(200)
                         .extract().asString();

    // então: documento inteiro; os campos dinâmicos são verificados por matcher nomeado
    assertThatJson(body)
        .withMatcher("instanteDoTeste", instanteEntre(inicioDoTeste, Instant.now()))
        .isEqualTo("""
            {
              "paymentId": "%s",
              "consentId": "%s",
              "status": "PENDING_SETTLEMENT",
              "amount": "150.00",
              "currency": "BRL",
              "creditor": { "name": "Loja Exemplo", "account": "0001-12345-6" },
              "endToEndId": "${json-unit.regex}^E\\\\d{8}\\\\d{12}[0-9A-Z]{11}$",
              "statusReason": null,
              "settledAt": null,
              "createdAt": "${json-unit.matches:instanteDoTeste}",
              "updatedAt": "${json-unit.matches:instanteDoTeste}"
            }
            """.formatted(pagamento.id(), consentId));
}

/** Matcher Hamcrest: data-hora ISO-8601 em UTC dentro da janela do teste. */
static Matcher<Object> instanteEntre(Instant inicio, Instant fim) {
    return new TypeSafeMatcher<>() {
        @Override protected boolean matchesSafely(Object valor) {
            var instante = Instant.parse(valor.toString());
            return !instante.isBefore(inicio) && !instante.isAfter(fim);
        }
        @Override public void describeTo(Description d) { d.appendText("instante entre " + inicio + " e " + fim); }
    };
}
```

Por que é melhor:

- `paymentId` é o mesmo ID devolvido na criação, e não "qualquer string".
- `endToEndId` tem o **formato** verificado.
- `createdAt` e `updatedAt` estão **dentro da janela do teste**: não são nulos, não estão no passado, não vêm de outro registro e estão em UTC.
- `statusReason: null` e `settledAt: null` verificam explicitamente **null × ausente**.

**Alternativa sem matcher:** extraia o campo dinâmico e verifique com AssertJ:

```java
var criadoEm = Instant.parse(JsonPath.from(body).getString("createdAt"));
assertThat(criadoEm).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS))
                    .isAfterOrEqualTo(inicioDoTeste);
```

## Objeto grande (T-06)

**Ruim:**

```java
assertThat(salvo.getStatus()).isEqualTo(PENDING_SETTLEMENT);
assertThat(salvo.getAmount()).isEqualByComparingTo("150.00");
```

**Bom:** comparação recursiva, com os campos dinâmicos verificados à parte (não só ignorados).

```java
assertThat(salvo)
    .usingRecursiveComparison()
    .ignoringFields("id", "createdAt", "updatedAt")
    .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
    .isEqualTo(esperado);
assertThat(salvo.getId()).isEqualTo(idDevolvidoNaCriacao);
assertThat(salvo.getCreatedAt()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
assertThat(salvo.getUpdatedAt()).isEqualTo(salvo.getCreatedAt());
```

## Teste sem asserção ou que sempre passa (T-05)

**Ruim:** os três exemplos passam mesmo com o código quebrado.

```java
@Test
void criaPagamento() {
    service.create(request);                 // nenhuma verificação
}

@Test
void criaPagamento2() {
    var result = service.create(request);
    assertNotNull(result);                   // um objeto vazio passaria
}

@Test
void rejeitaPagamento() {
    try {
        service.create(requestInvalido);
    } catch (Exception e) {
        // esperado
    }                                        // se não lançar nada, passa do mesmo jeito
}
```

**Bom:**

```java
@Test
@DisplayName("Pagamento é recusado quando o consentimento já expirou")
void deveRejeitarPagamentoQuandoConsentimentoExpirado() {
    var request = umPedidoDePagamento().comConsentimento(Consentimentos.expirado()).build();

    assertThatThrownBy(() -> service.create(request))
        .isInstanceOf(PaymentRejectedException.class)
        .extracting("reason")
        .isEqualTo(RejectionReason.CONSENT_EXPIRED);

    verifyNoInteractions(settlementClient);  // efeito que é o comportamento: não liquida (T-08)
}
```

## Erro de API (T-07)

**Bom:** verifica o status **e** o corpo de erro inteiro, no formato do time. O exemplo abaixo usa o formato mais comum na empresa: `timestamp`, `code`, `message`, `error` (frase do status HTTP) e `details` (`reference` = caminho do campo, `message`). Veja o pack `rest-api`.

```java
Instant inicioDoTeste = Instant.now();
String body = given().body(pedidoAcimaDoLimite).post("/payments")
                     .then().statusCode(422).extract().asString();

assertThatJson(body)
    .withMatcher("instanteDoTeste", instanteEntre(inicioDoTeste, Instant.now()))
    .isEqualTo("""
        {
          "timestamp": "${json-unit.matches:instanteDoTeste}",
          "code": "AMOUNT_ABOVE_CONSENT_LIMIT",
          "error": "Unprocessable Content",
          "message": "Pagamento recusado: AMOUNT_ABOVE_CONSENT_LIMIT",
          "details": [ { "reference": "amount", "message": "Valor acima do limite do consentimento" } ]
        }
        """);
```
