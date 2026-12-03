# Exemplos: legibilidade e parametrização (T-01, T-02, T-17, T-18)

## Nome e estrutura (T-01, T-02)

**Ruim:** o nome não diz nada, e arranjo, ação e verificação estão misturados.

```java
@Test
void test3() {
    var c = umConsentimento().comLimite("1000.00").build();
    assertThat(policy.evaluate(pedido("1000.01"), c).approved()).isFalse();
    var c2 = umConsentimento().expirado().build();
    assertThat(policy.evaluate(pedido("10.00"), c2).approved()).isFalse();
}
```

**Bom:** um comportamento por teste, um nome que diz o comportamento e os blocos visíveis.

```java
@Test
@DisplayName("Pagamento acima do limite do consentimento é recusado")
void deveRejeitarPagamentoQuandoValorAcimaDoLimiteDoConsentimento() {
    // dado
    var consentimento = umConsentimento().autorizado().comLimite("1000.00").build();

    // quando
    var decisao = policy.evaluate(pedido("1000.01"), consentimento);

    // então
    assertThat(decisao).isEqualTo(rejeitado(AMOUNT_ABOVE_CONSENT_LIMIT));
}
```

## Agrupamento com `@Nested`

```java
class PaymentPolicyTest {

    @Nested class QuandoConsentimentoAutorizado {
        @Test void deveAprovarQuandoValorDentroDoLimite() { ... }
        @Test void deveRejeitarQuandoValorAcimaDoLimite() { ... }
    }

    @Nested class QuandoConsentimentoNaoUtilizavel {
        @ParameterizedTest(name = "{index}: consentimento {0} → {1}")
        @CsvSource({ "EXPIRED, CONSENT_EXPIRED", "REVOKED, CONSENT_REVOKED", "AWAITING_AUTHORISATION, CONSENT_NOT_AUTHORISED" })
        void deveRejeitar(ConsentStatus status, RejectionReason motivo) { ... }
    }
}
```

## Valor limite parametrizado (T-17, T-18)

**Ruim:** só o caso do meio. O limite nunca é testado.

```java
@Test void aprovaValor() { assertThat(policy.evaluate(pedido("500.00"), consent).approved()).isTrue(); }
```

**Bom:** o limite, o limite − ε e o limite + ε, com ε = `0.01`. Cada linha tem um nome legível. As linhas com **o mesmo resultado** ficam no mesmo teste, o que corresponde a um caso com steps no Zephyr (`zephyr-gherkin.md`).

```java
@ParameterizedTest(name = "{index}: valor {0} com limite 1000.00 → aprovado")
@ValueSource(strings = { "0.01", "999.99", "1000.00" })
void deveAprovarQuandoValorAteOLimite(String valor) {
    assertThat(policy.evaluate(pedido(valor), consentimentoAutorizado("1000.00"))).isEqualTo(Decision.approved());
}

@ParameterizedTest(name = "{index}: valor {0} → rejeitado por {1}")
@CsvSource({ "1000.01, AMOUNT_ABOVE_CONSENT_LIMIT", "0.00, AMOUNT_NOT_POSITIVE", "-0.01, AMOUNT_NOT_POSITIVE" })
void deveRejeitarQuandoValorForaDaFaixa(String valor, RejectionReason motivo) {
    assertThat(policy.evaluate(pedido(valor), consentimentoAutorizado("1000.00"))).isEqualTo(rejeitado(motivo));
}
```

**O mesmo em TestNG** (projeto existente: não migre, T-01/T-17):

```java
@DataProvider(name = "valoresAteOLimite")
Object[][] valoresAteOLimite() {
    return new Object[][] { {"0.01"}, {"999.99"}, {"1000.00"} };
}

@Test(dataProvider = "valoresAteOLimite",
      description = "Pagamento com valor até o limite do consentimento é aprovado")
public void deveAprovarQuandoValorAteOLimite(String valor) {
    assertThat(policy.evaluate(pedido(valor), consentimentoAutorizado("1000.00"))).isEqualTo(Decision.approved());
}
```

Os dois motivos de rejeição são diferentes, então no Zephyr eles viram dois casos, mesmo estando no mesmo método parametrizado. A automação pode agrupar mais do que o Zephyr. **O contrário não vale.**
