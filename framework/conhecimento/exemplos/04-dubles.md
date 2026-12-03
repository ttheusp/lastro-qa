# Exemplos: dublês (T-08, T-09, T-10)

## Mock excessivo e mock do que está sendo testado (T-09)

**Ruim:** o teste mocka a própria política que deveria testar. Ele prova só que o Mockito funciona.

```java
@Test
void createPayment() {
    when(paymentPolicy.evaluate(any(), any())).thenReturn(Decision.approved());   // a regra é o que está sob teste!
    when(consentClient.get(any())).thenReturn(consent);
    when(repository.save(any())).thenReturn(payment);
    when(mapper.toEntity(any())).thenReturn(payment);
    when(mapper.toResponse(any())).thenReturn(response);
    when(idGenerator.next()).thenReturn("id");

    var result = service.create(request);

    assertThat(result).isEqualTo(response);   // o mesmo objeto que o mock devolveu
}
```

**Bom:** a regra fica no unitário puro, sem mocks. O serviço é testado com mocks **só nas fronteiras** (client HTTP, repositório, publisher), e com a verificação do efeito.

```java
// unitário da regra: sem mocks
@Test
void deveAprovarQuandoConsentimentoAutorizadoEValorDentroDoLimite() {
    var decisao = new PaymentPolicy(clock).evaluate(pedido("500.00"), consentimentoAutorizado("1000.00"));
    assertThat(decisao).isEqualTo(Decision.approved());
}

// unitário do serviço: mocks só nas fronteiras, objetos reais para o resto
@Test
void deveSalvarPendenteESolicitarLiquidacaoQuandoAprovado() {
    when(consentClient.get(consentId)).thenReturn(consentimentoAutorizado("1000.00"));

    service.create(pedido("500.00"));

    var salvo = capturarSalvo(repository);
    assertThat(salvo.getStatus()).isEqualTo(PENDING_SETTLEMENT);
    verify(settlementClient).requestSettlement(argThat(r -> r.paymentId().equals(salvo.getId())));
}
```

## Mapeamento testado com mock (T-08 / camada errada)

**Ruim:** o teste do repositório mocka o `EntityManager`. O mapeamento real (colunas, tipos, índice único) nunca é exercitado.

**Bom:** é um teste **integrado** com o banco real (Testcontainers ou embedded), sem duplicar código:

```java
@IntegrationTest
@UsesInfra(POSTGRESQL)
class PaymentRepositoryIntegrationTest {

    @Autowired PaymentRepository repository;

    @Test
    void devePersistirERecuperarPagamentoComValorEStatus() {
        var pagamento = umPagamento().comValor("150.00").build();

        repository.saveAndFlush(pagamento);

        assertThat(repository.findById(pagamento.getId())).get()
            .usingRecursiveComparison().ignoringFields("version", "createdAt", "updatedAt")
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
            .isEqualTo(pagamento);
    }
}
```

## HTTP externo (T-10)

**Ruim:** mockar o `RestClient` ou o `ConsentClient` dentro de um teste **funcional**. Isso deixa de testar a serialização, os timeouts e os códigos HTTP.

**Bom:** WireMock, com o corpo **validado contra o contrato do produtor** (ADR-0008).

```java
consentService.stubFor(get(urlPathEqualTo("/consents/" + consentId))
    .willReturn(okJson(contrato.exemplo("consents-api", "getConsent", "200-autorizado"))));   // exemplo validado contra o OpenAPI do consent-service

consentService.stubFor(get(urlPathEqualTo("/consents/" + consentLento))
    .willReturn(okJson(...).withFixedDelay(3000)));   // simula a dependência lenta (RS-09)
```

`withFixedDelay` no stub não é uma espera fixa no teste: é a simulação do comportamento da dependência.
