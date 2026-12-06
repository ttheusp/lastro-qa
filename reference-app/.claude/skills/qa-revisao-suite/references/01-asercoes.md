# Exemplos: asserções (T-05, T-06, T-07, T-24, T-27)

Os exemplos usam um domínio fictício de **cotação de frete**: a API `GET /cotacoes` busca as cotações numa transportadora externa (HTTP), grava no cache (banco) e devolve:

```json
{
  "data": [ { "transportadora": "RAPIDO", "prazoDias": 3, "valor": "42.90" } ],
  "meta": { "totalRecords": 1, "origem": "TRANSPORTADORA",
            "consultadoEm": "2026-12-05T13:00:00Z", "atualizadoEm": "2026-12-05T13:00:00Z",
            "proximaAtualizacao": "2026-12-05T14:00:00Z" }
}
```

## Asserção parcial em resposta grande (T-06)

**Ruim:** o teste olha só um campo. Se o mapeamento de `valor` ou de `meta` quebrar, ele continua verde.

```java
given().get("/cotacoes").then().statusCode(200).body("data[0].transportadora", equalTo("RAPIDO"));
```

**Também ruim:** compara o documento inteiro, mas **ignora** os campos dinâmicos sem verificá-los. Uma data nula ou sem fuso passaria.

```java
assertThatJson(corpo).whenIgnoringPaths("meta.consultadoEm", "meta.atualizadoEm").isEqualTo(esperado);
```

## Cobertura completa, mas verbosa (T-06, T-23, T-24)

**Ruim:** nenhum campo fica sem verificação, mas o teste tem mais de 50 linhas e precisou de um cliente HTTP próprio, de um record de resposta e de utilitários de JSON.

```java
// então
assertThat(resposta.status()).isEqualTo(200);
var corpo = resposta.corpo();
var consultadoEm = Respostas.extrairData(corpo, "meta.consultadoEm");   // tira o campo do documento...
var atualizadoEm = Respostas.extrairData(corpo, "meta.atualizadoEm");
assertThat(consultadoEm).isBetween(resposta.enviadaEm().minusSeconds(1), resposta.recebidaEm().plusSeconds(1));
assertThat(atualizadoEm).isBetween(resposta.enviadaEm().minusSeconds(1), resposta.recebidaEm().plusSeconds(1));
Respostas.assertIgual(Json.objeto()                                     // ...e monta o esperado campo a campo
        .set("data", Json.MAPPER.valueToTree(cotacoes))
        .set("meta", Json.objeto()
                .put("totalRecords", cotacoes.size())
                .put("origem", "TRANSPORTADORA")
                .put("proximaAtualizacao", proximaAtualizacao.toString())), corpo);
```

Os problemas:

- "extrai, remove, compara o resto" espalha uma asserção em várias (T-06);
- `enviadaEm`/`recebidaEm` só existem porque o cliente HTTP é próprio (T-23);
- o esperado montado inline com `put(...)` se repete em todo teste que devolve o mesmo formato (T-24).

**Bom:** a mesma cobertura, numa asserção. O **esperado vem de uma fábrica reutilizável**, derivado da massa, e os campos dinâmicos usam um **matcher nomeado registrado na classe base**.

```java
// então
assertThatJson(corpo).isEqualTo(Esperados.cotacoes(cotacoes, TRANSPORTADORA, proximaAtualizacao));
```

```java
/** Documentos esperados das respostas da API de cotações. */
final class Esperados {

    static String cotacoes(List<Cotacao> cotacoes, Origem origem, Instant proximaAtualizacao) {
        return """
            {
              "data": %s,
              "meta": { "totalRecords": %d, "origem": "%s",
                        "consultadoEm": "${json-unit.matches:agora}",
                        "atualizadoEm": "${json-unit.matches:agora}",
                        "proximaAtualizacao": "%s" }
            }
            """.formatted(json(cotacoes), cotacoes.size(), origem, proximaAtualizacao);
    }
}
```

```java
/** Base dos testes funcionais: API na porta aleatória e matchers dos campos dinâmicos. */
abstract class FuncionalBase {

    @LocalServerPort int porta;
    Instant inicioDoTeste;

    @BeforeEach
    void prepararBase() {
        inicioDoTeste = Instant.now();
        RestAssured.port = porta;
    }

    /** "agora": instante UTC no formato do contrato, entre o início do teste e o momento da asserção. */
    protected JsonAssert.ConfigurableJsonAssert assertThatJson(Object corpo) {
        return JsonAssertions.assertThatJson(corpo).withMatcher("agora", Matchers.instanteUtcEntre(inicioDoTeste));
    }
}
```

Por que é melhor:

- o documento inteiro é comparado, inclusive os metadados, sem campo fora da comparação;
- as datas são verificadas no formato **e** no valor, sem cliente HTTP próprio;
- o esperado acompanha a massa: mudar as cotações do teste muda o esperado;
- o formato da resposta fica num lugar só. Uma mudança de contrato é corrigida na fábrica, não em 20 testes.

## Um teste por fluxo nas camadas altas (T-27)

**Ruim:** o fluxo "buscar na transportadora" virou três testes funcionais, um por requisito da mesma resposta. Cada um repete o mesmo "dado" e o mesmo "quando", e cada um vira um caso no Zephyr.

```java
@Test void deveRetornarDatasDoMetaEmUtc() { ... }                 // mesmo fluxo
@Test void deveIndicarOrigemTransportadora() { ... }               // mesmo fluxo
@Test void deveRetornarCotacoesDaTransportadora() { ... }          // mesmo fluxo
```

**Bom:** um teste do fluxo verifica tudo o que esse fluxo produz. As datas em UTC e a origem estão no esperado (`Esperados.cotacoes(...)`), e o efeito no cache vem na mesma asserção final.

```java
@Test
@Tag("FRT-12")
@DisplayName("CA-1, CA-4, CA-5: sem cache, busca na transportadora, grava no cache e devolve as cotações")
void deveBuscarNaTransportadoraGravarNoCacheEDevolverQuandoNaoHaCache() {
    // dado
    var cotacoes = List.of(Cotacoes.rapida(), Cotacoes.economica());
    var proximaAtualizacao = dependencias.transportadoraDevolve(cliente, cotacoes);

    // quando
    var corpo = given().spec(api.do(cliente)).get("/cotacoes").then().statusCode(200).extract().asString();

    // então
    assertThatJson(corpo).isEqualTo(Esperados.cotacoes(cotacoes, TRANSPORTADORA, proximaAtualizacao));
    assertThat(cache.cotacoesDo(cliente)).usingRecursiveComparison().isEqualTo(cotacoes);
}
```

A origem `CACHE` é **outro** teste, porque exige outro estado (o cache já populado) e produz outro efeito (não chama a transportadora). No unitário, ao contrário, a regra "converte para UTC" pode ter o seu próprio teste.

## Objeto grande (T-06)

**Ruim:**

```java
assertThat(salvo.getStatus()).isEqualTo(ATIVA);
assertThat(salvo.getValor()).isEqualByComparingTo("42.90");
```

**Bom:** comparação recursiva do objeto inteiro. Os campos dinâmicos são verificados dentro da comparação, não ignorados.

```java
assertThat(salvo)
    .usingRecursiveComparison()
    .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
    .withEqualsForFields((atual, esperado) -> Matchers.recente(inicioDoTeste).matches(atual), "criadoEm", "atualizadoEm")
    .withEqualsForFields((atual, esperado) -> atual.equals(idDevolvidoNaCriacao), "id")
    .isEqualTo(esperado);
```

## Teste sem asserção ou que sempre passa (T-05)

**Ruim:** os três exemplos passam mesmo com o código quebrado.

```java
@Test
void criaCotacao() {
    service.cotar(pedido);                   // nenhuma verificação
}

@Test
void criaCotacao2() {
    var resultado = service.cotar(pedido);
    assertNotNull(resultado);                // um objeto vazio passaria
}

@Test
void rejeitaCotacao() {
    try {
        service.cotar(pedidoInvalido);
    } catch (Exception e) {
        // esperado
    }                                        // se não lançar nada, passa do mesmo jeito
}
```

**Bom:**

```java
@Test
@DisplayName("Cotação é recusada quando o CEP de destino não é atendido")
void deveRecusarCotacaoQuandoCepNaoAtendido() {
    var pedido = Pedidos.padrao().toBuilder().cepDestino(CEP_NAO_ATENDIDO).build();

    assertThatThrownBy(() -> service.cotar(pedido))
        .isInstanceOf(CotacaoRecusadaException.class)
        .extracting("motivo")
        .isEqualTo(Motivo.CEP_NAO_ATENDIDO);

    verifyNoInteractions(transportadoraClient);  // a regra é "não consulta": a interação é o comportamento (T-08)
}
```

## Erro de API (T-07)

**Bom:** status **e** corpo de erro inteiro, no formato do time (`packs/rest-api`), com o mesmo matcher `agora` da classe base.

```java
var corpo = given().spec(api.do(cliente)).body(pedidoSemCep).post("/cotacoes")
                   .then().statusCode(400).extract().asString();

assertThatJson(corpo).isEqualTo(Esperados.erro(400, "INVALID_FIELD", "cepDestino", "campo obrigatório"));
```
