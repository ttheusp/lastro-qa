# Exemplos: contrato no produtor (ADR-0008, RV-27)

## Evento Kafka

**Ruim:** verifica 2 campos do evento publicado. Um `amount` serializado como número (`150.0`) em vez de string (`"150.00"`), ou um `createdAt` sem fuso, passam despercebidos e quebram os consumidores.

```java
var evento = events.awaitOne("payments.created.v1", e -> e.key().equals(id), Duration.ofSeconds(5));
assertThat(evento.payload()).contains("\"status\":\"PENDING_SETTLEMENT\"");
```

**Bom:** o payload real (serializado pelo `JsonMapper` da aplicação) é validado contra o **schema estrito** **e** comparado **inteiro** com o exemplo.

```java
@IntegrationTest
@UsesInfra({POSTGRESQL, KAFKA})
@QaEvidence(historia = "PAG-101", criterios = {"CA-1"}, tecnica = "contrato")
class PaymentCreatedEventContractTest {

    static final JsonSchema SCHEMA = Contracts.eventSchema("payments.created.v1");   // contracts/events/payments.created.v1.schema.json

    @Test
    void deveSerializarEventoDePagamentoCriadoConformeContrato() {
        Instant inicioDoTeste = Instant.now();
        var id = api.create(umPedidoDePagamento().comValor("150.00").build()).id();

        var evento = events.awaitOne("payments.created.v1", e -> e.key().equals(id), Duration.ofSeconds(10));

        assertThat(SCHEMA.validate(evento.payload())).isEmpty();       // estrutura, tipos, formatos, null × ausente, enums
        assertThat(evento.headers()).containsKeys("eventId", "eventType", "eventVersion");
        assertThatJson(evento.payload())
            .withMatcher("instanteDoTeste", instanteEntre(inicioDoTeste, Instant.now()))
            .isEqualTo(Contracts.example("payments.created.v1", "pendente")
                    .withPaymentId(id)
                    .with("eventId", evento.headers().get("eventId"))          // o header e o corpo têm o mesmo eventId
                    .with("occurredAt", "${json-unit.matches:instanteDoTeste}"));
    }
}
```

## Schema estrito (trecho)

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "additionalProperties": false,
  "required": ["eventId", "occurredAt", "payment"],
  "properties": {
    "eventId":    { "type": "string", "format": "uuid" },
    "occurredAt": { "type": "string", "format": "date-time", "pattern": "Z$" },
    "payment": {
      "type": "object",
      "additionalProperties": false,
      "required": ["paymentId", "consentId", "status", "amount", "currency", "statusReason"],
      "properties": {
        "paymentId":    { "type": "string", "format": "uuid" },
        "consentId":    { "type": "string" },
        "status":       { "enum": ["PENDING_SETTLEMENT", "SETTLED", "REJECTED", "CANCELLED"] },
        "amount":       { "type": "string", "pattern": "^\\d{1,16}\\.\\d{2}$" },
        "currency":     { "const": "BRL" },
        "statusReason": { "type": ["string", "null"] }
      }
    }
  }
}
```

Lembretes:

- `format` só é **asserção** com `formatAssertionsEnabled` ligado no validador (networknt). Sem isso, `"2026-13-45"` passa.
- `statusReason` está em `required` e aceita `null`: o campo precisa **estar presente**, mesmo que nulo. Se o contrato disser "ausente quando não houver motivo", tire-o de `required` e não aceite `null`.
- A representação de `amount` como string com 2 casas é uma **convenção proposta** (ver `packs/rest-api`), marcada como suposição a revisar.
