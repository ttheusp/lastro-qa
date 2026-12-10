# Exemplos: assincronia e tempo (T-14, T-15, T-16)

## Espera fixa (T-14)

**Ruim:** lento quando o sistema é rápido e flaky quando ele é lento.

```java
eventos.publicar("settlement.result.v1", paymentId, liquidado(paymentId));
Thread.sleep(5000);
assertThat(repository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(SETTLED);
```

**Bom:** espera **até** a condição, com um limite explícito.

```java
eventos.publicar("settlement.result.v1", paymentId, liquidado(paymentId), headers(eventId));

await().atMost(Duration.ofSeconds(10))
       .untilAsserted(() -> assertThat(repository.findById(paymentId))
           .get().extracting(Payment::getStatus).isEqualTo(SETTLED));
```

## Provar que algo não aconteceu (T-16)

**Ruim:**

```java
Thread.sleep(3000);
assertThat(consumer.received()).isEmpty();
```

**Bom:** confirma antes que o processamento aconteceu e usa uma janela explícita e justificada.

```java
await().atMost(Duration.ofSeconds(10))
       .untilAsserted(() -> assertThat(consumerOffsets.processados("settlement.result.v1")).contains(paymentId));   // o evento foi consumido

// janela: 2x o tempo de processamento p99 do consumidor no ambiente local (~1 s)
await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
       .untilAsserted(() -> assertThat(eventos.recebidos("payments.status-changed.v1", doPagamento(paymentId))).isEmpty());
```

`eventos`, `doPagamento` e `consumerOffsets` estão explicados no README dos exemplos.

## Relógio (T-15)

**Ruim:** a data fixa passa hoje e quebra quando 2027 chegar, e o teste depende do relógio da máquina.

```java
var consent = umConsentimento().comExpiracao(LocalDateTime.of(2027, 1, 1, 0, 0)).build();
assertThat(policy.isUsable(consent)).isTrue();
```

**Bom (unitário):** usa um `Clock` injetado e testa o limite exato.

```java
private final Clock clock = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);
private final ConsentPolicy policy = new ConsentPolicy(clock);

@Test
void deveConsiderarExpiradoQuandoAgoraIgualAExpiracao() {
    var consent = umConsentimento().comExpiracao(Instant.parse("2026-06-15T12:00:00Z")).build();
    assertThat(policy.isUsable(consent)).isFalse();   // regra: expira NO instante (suposição; ver história)
}
```

**Bom (integrado ou funcional):** usa datas relativas ao "agora" do teste.

```java
var consent = fixtures.consentimentoAutorizado(c -> c.comExpiracao(Instant.now().plus(Duration.ofHours(1))));
```
