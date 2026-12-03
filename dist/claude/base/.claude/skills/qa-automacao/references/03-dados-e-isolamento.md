# Exemplos: dados e isolamento (T-03, T-11, T-12, T-13)

## Dados fixos que colidem (T-11)

**Ruim:** na segunda execução (ou em paralelo, ou em uat), o ID já existe. O teste falha ou, pior, lê o dado de outro teste.

```java
var payment = new Payment("pay-001", "consent-001", new BigDecimal("150.00"));
repository.save(payment);
```

**Bom:**

```java
var payment = umPagamento().comConsentimento(consentId).build();   // o builder gera um UUID por padrão
repository.save(payment);
```

## Setup poluído (T-03)

**Ruim:** 30 linhas de setters, e não dá para ver o que importa para o teste.

```java
@BeforeEach
void setup() {
    consent = new Consent();
    consent.setId("c1");
    consent.setStatus(ConsentStatus.AUTHORISED);
    consent.setCustomerId("cust-1");
    consent.setMaxAmount(new BigDecimal("1000.00"));
    consent.setExpiresAt(Instant.now().plusSeconds(3600));
    consent.setCreatedAt(Instant.now());
    // ... mais 20 linhas
}
```

**Bom:** o builder usa defaults válidos, e o teste mostra só o que é relevante.

```java
@Test
void deveRejeitarQuandoValorAcimaDoLimite() {
    var consent = umConsentimento().autorizado().comLimite("1000.00").build();
    var pedido  = umPedidoDePagamento().comValor("1000.01").para(consent).build();

    assertThat(policy.evaluate(pedido, consent)).isEqualTo(rejeitado(AMOUNT_ABOVE_CONSENT_LIMIT));
}
```

O builder fica num pacote `...testsupport.builders`, compartilhado pelas camadas. Exemplo de estrutura:

```java
public final class ConsentBuilder {
    private String id = UUID.randomUUID().toString();
    private ConsentStatus status = ConsentStatus.AUTHORISED;
    private BigDecimal maxAmount = new BigDecimal("1000.00");
    private Instant expiresAt = Instant.now().plus(Duration.ofDays(1));

    public static ConsentBuilder umConsentimento() { return new ConsentBuilder(); }
    public ConsentBuilder autorizado() { this.status = ConsentStatus.AUTHORISED; return this; }
    public ConsentBuilder expirado()   { this.status = ConsentStatus.EXPIRED; return this; }
    public ConsentBuilder comLimite(String valor) { this.maxAmount = new BigDecimal(valor); return this; }
    public ConsentBuilder comExpiracao(Instant instante) { this.expiresAt = instante; return this; }
    public Consent build() { return new Consent(id, status, maxAmount, expiresAt); }
}
```

## Builder grande → factory methods + `toBuilder()` (T-03)

Quando o builder tem muitos campos ou o mesmo estado aparece em vários testes, encapsule os **estados de negócio** em factory methods reutilizáveis. Cada cenário parte do estado pronto e personaliza **só** o que importa, com `toBuilder()`.

**Ruim:** cada teste remonta o pagamento inteiro, e uma mudança no modelo quebra dezenas de testes.

```java
var pagamento = umPagamento().comId(UUID.randomUUID().toString()).comConsentimento(consentId)
        .comValor("150.00").comMoeda("BRL").comCredor("Loja Exemplo", "0001-12345-6")
        .comStatus(PENDING_SETTLEMENT).comEndToEndId(EndToEndIds.novo()).build();
```

**Bom:**

```java
// testFixtures: ...testsupport.factories
public final class Pagamentos {

    private Pagamentos() { }

    /** Pagamento recém-criado, aguardando o arranjo. */
    public static PagamentoTeste pendenteDeLiquidacao() {
        return PagamentoTeste.builder()
                .id(UUID.randomUUID().toString())
                .consentimento(UUID.randomUUID().toString())
                .valor("150.00").moeda("BRL")
                .credor("Loja Exemplo", "0001-12345-6")
                .status(PENDING_SETTLEMENT)
                .build();
    }

    /** Parte do pendente e aplica a liquidação. */
    public static PagamentoTeste liquidado() {
        return pendenteDeLiquidacao().toBuilder().status(SETTLED).liquidadoEm(Instant.now()).build();
    }
}

// no teste: parte do estado conhecido e personaliza só o relevante
var noLimite = Pagamentos.pendenteDeLiquidacao().toBuilder().valor("1000.00").build();
var deOutroConsentimento = Pagamentos.liquidado().toBuilder().consentimento(outroConsentimento).build();
```

- `PagamentoTeste` é um objeto de massa (record ou classe) com `builder()` e `toBuilder()`. Com Lombok: `@Builder(toBuilder = true)`. Sem Lombok, o `toBuilder()` copia os campos para um builder novo.
- O nome da factory diz o **estado de negócio** (`pendenteDeLiquidacao`, `unicoAutorizado`), não a técnica.
- Os IDs são gerados a cada chamada (T-11). Nunca fique com uma instância `static` compartilhada.

## Dependência entre testes (T-12)

**Ruim:**

```java
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PaymentFlowTest {
    static String paymentId;

    @Test @Order(1) void cria()    { paymentId = api.create(pedido).id(); }
    @Test @Order(2) void cancela() { api.cancel(paymentId); }   // falha sozinho; falha se o 1 falhar
}
```

**Bom:** cada teste cria o que precisa.

```java
@Test
void devePermitirCancelarPagamentoPendente() {
    var pagamento = fixtures.pagamentoPendente();

    var resposta = api.cancel(pagamento.id());

    assertThat(resposta.status()).isEqualTo(CANCELLED);
}
```

## Consultas que pegam dado de outro teste (T-13)

**Ruim:** `assertThat(repository.count()).isEqualTo(1)`. Qualquer outro teste no mesmo banco quebra essa verificação.

**Bom:** filtrar pelo ID que o próprio teste criou: `assertThat(repository.findByConsentId(consentId)).hasSize(1)`.
