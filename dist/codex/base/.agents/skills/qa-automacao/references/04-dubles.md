# Exemplos: dublês (T-08, T-09, T-10, T-25)

## Mock excessivo e mock do que está sendo testado (T-09)

**Ruim:** o teste mocka a própria regra que deveria testar. Ele prova só que o Mockito funciona.

```java
@Test
void cotar() {
    when(politicaDeFrete.avaliar(any(), any())).thenReturn(Decisao.aprovada());   // a regra é o que está sob teste!
    when(transportadoraClient.cotar(any())).thenReturn(cotacoes);
    when(repository.save(any())).thenReturn(entidade);
    when(mapper.toEntity(any())).thenReturn(entidade);
    when(mapper.toResponse(any())).thenReturn(resposta);

    var resultado = service.cotar(pedido);

    assertThat(resultado).isEqualTo(resposta);   // o mesmo objeto que o mock devolveu
}
```

**Bom:** a regra fica no unitário puro, sem mocks. O serviço é testado com mocks **só nas fronteiras** (client HTTP, repositório, publisher), verificando o efeito.

```java
// unitário da regra: sem mocks
@Test
void deveAprovarQuandoPesoDentroDoLimiteDaTransportadora() {
    var decisao = new PoliticaDeFrete(clock).avaliar(pedido("12.5"), transportadoraComLimite("30.0"));
    assertThat(decisao).isEqualTo(Decisao.aprovada());
}

// unitário do serviço: mocks só nas fronteiras, objetos reais para o resto
@Test
void deveGravarNoCacheQuandoTransportadoraResponde() {
    when(transportadoraClient.cotar(pedido)).thenReturn(cotacoes);

    service.cotar(pedido);

    assertThat(capturarSalvo(repository).getCotacoes()).usingRecursiveComparison().isEqualTo(cotacoes);
}
```

## Mapeamento testado com mock (T-08 / camada errada)

**Ruim:** o teste do repositório mocka o `EntityManager`. O mapeamento real (colunas, tipos, índice único) nunca é exercitado.

**Bom:** é um teste **integrado** com o banco real, pela infra compartilhada do projeto:

```java
@TesteIntegrado   // a anotação da camada do projeto: contexto + infra compartilhada (pack java-spring)
class CotacaoRepositoryIntegrationTest {

    @Autowired CotacaoRepository repository;

    @Test
    void devePersistirERecuperarCotacaoComValorEPrazo() {
        var cotacao = Cotacoes.rapida();

        repository.saveAndFlush(cotacao);

        assertThat(repository.findById(cotacao.getId())).get()
            .usingRecursiveComparison().ignoringFields("version")
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
            .isEqualTo(cotacao);
    }
}
```

## HTTP externo: classe de dependências por cenário (T-10)

**Ruim:** o teste monta o stub do WireMock na mão, e cada teste repete caminho, cabeçalhos e corpo.

```java
wireMock.stubFor(post(urlPathEqualTo("/v2/cotacoes"))
    .willReturn(okJson(Json.objeto().set("itens", ...).put("validade", ...).toString())));
```

**Bom:** uma classe de suporte com **um método por cenário de negócio** da dependência. O teste lê como a história, e o detalhe do WireMock fica num lugar só.

```java
/** Transportadora externa simulada no WireMock. Corpos conforme contracts/consumidos/transportadora/. */
public class Dependencias {

    public Instant transportadoraDevolve(Cliente cliente, List<Cotacao> cotacoes) { ... }
    public void transportadoraFalha(int status) { ... }
    public void transportadoraConexaoRecusada() { ... }
    public void transportadoraLenta(Duration atraso) { ... }   // simula a dependência; não é espera no teste
}
```

## A expectativa da requisição fica no stub (T-25)

**Ruim:** o stub responde a qualquer requisição no caminho. Depois, o teste busca a requisição no WireMock e compara o corpo campo a campo. São 15 linhas por dependência, em todo teste, e o stub de um teste pode responder a outro.

```java
wireMock.stubFor(post(urlPathEqualTo("/v2/cotacoes")).willReturn(okJson(corpo)));
...
var chamadas = wireMock.findAll(postRequestedFor(urlPathEqualTo("/v2/cotacoes")));
assertThat(chamadas).hasSize(1);
Respostas.assertIgual(Json.objeto()
        .put("cliente", cliente.id())
        .put("pagina", 1)
        .put("tamanhoPagina", 100)
        .putNull("chavePaginacao"), corpoDe(chamadas.getFirst()));
```

**Bom:** o stub **só casa com a requisição correta** e com a chave única do teste. Se o componente mandar a página, o tamanho ou o cliente errados, o stub não responde, o fluxo falha e o teste falha. O WireMock mostra o *near miss* no log.

```java
public Instant transportadoraDevolve(Cliente cliente, List<Cotacao> cotacoes) {
    var proximaAtualizacao = Instant.now().plus(1, HOURS).truncatedTo(SECONDS);
    wireMock.stubFor(post(urlPathEqualTo(CAMINHO_COTACOES))
        .withRequestBody(equalToJson("""
            { "cliente": "%s", "pagina": 1, "tamanhoPagina": 100, "chavePaginacao": null }
            """.formatted(cliente.id())))
        .willReturn(okJson(Contratos.transportadora().cotacoes(cotacoes, proximaAtualizacao))));
    return proximaAtualizacao;
}
```

No teste, a prova de que a chamada aconteceu, e com o quê, é o **efeito**: as cotações da transportadora estão no cache e na resposta (T-08).

## Quando verificar a interação é o certo (T-08)

A chamada **é** o efeito quando ele acontece em **outro sistema**, ou quando a regra é "não chama":

```java
// o fluxo devolve a reserva na transportadora: o efeito está lá, não aqui
dependencias.devolucaoAceita();
...
assertThat(dependencias.devolucoesDaReserva(cliente)).hasSize(1);

// acerto do cache: a regra é não consultar a transportadora
assertThat(dependencias.consultasATransportadora(cliente)).isEmpty();
```

`withFixedDelay` no stub não é uma espera fixa no teste: é a simulação do comportamento da dependência.
