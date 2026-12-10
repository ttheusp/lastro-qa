# 05 – Lint, contratos e padrões candidatos

[← qa-kit](README.md)

Três peças que hoje rodam fora do teste (`test-lint`, `contracts`) ou existem só na aplicação de referência (WireMock por anotação, asserção de contrato). Referência de uso das CLIs: [ferramentas.md](../referencia/ferramentas.md).

## `test-lint`

Código: [TestLint.java](../../tools/test-lint/src/main/java/qa/framework/tools/testlint/TestLint.java), [TestLintCli.java](../../tools/test-lint/src/main/java/qa/framework/tools/testlint/TestLintCli.java).

### O problema

Algumas proibições do código de teste (briefing 6.9) não precisam de julgamento: `Thread.sleep`, `assertTrue(true)`, `catch` vazio, `@Disabled` sem motivo. Deixá-las para a revisão humana ou para o agente gasta atenção onde uma ferramenta resolve. O lint tira esse trabalho da revisão: **o que a ferramenta enxerga, a ferramenta barra**.

### Como funciona

```mermaid
flowchart LR
    A["caminhos"] --> B["todos os .java sob /src/,<br/>fora de src/main/, build/ e .qa/"]
    B --> C["JavaParser (Java 21)<br/>árvore sintática"]
    C --> D["regras QL-01 a QL-08<br/>por método de teste e por catch"]
    D --> E{"comentário qa-excecao: EXC-n<br/>na linha ou na anterior?"}
    E -- "ID existe no arquivo de exceções" --> F["achado suprimido"]
    E -- "ID inexistente" --> G["ERRO"]
    E -- não --> H["achado"]
    H --> I["saída 1 se houver ERRO<br/>(ou AVISO com --avisos-falham)"]
```

- **Árvore sintática, não texto:** `sleep` num comentário ou numa *string* não conta.
- **Método de teste** = anotado com `@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` ou `@TestTemplate` (pelo nome simples da anotação, o que pega JUnit e TestNG).
- **QL-05 (sem asserção)** decide pelo nome dos métodos chamados: `assert*`, `verify*`, `fail`, `then`, `expect*`, `untilAsserted`, `isEqualTo*`, `matches`, `should*`, `awaitOne`, `awaitAll`, `assertNone`. É heurística, por isso é AVISO.
- **QL-03:** motivo com ticket (`ABC-123`) ou data (`AAAA-MM-DD`) é aceito; sem nenhum dos dois, AVISO; sem motivo, ERRO.

| Regra | Severidade | O que pega |
|---|---|---|
| QL-00 | AVISO | Arquivo que o parser não leu |
| QL-01 | ERRO | `Thread.sleep`, `TimeUnit.X.sleep` |
| QL-02 | ERRO | Asserção que sempre passa |
| QL-03 | ERRO / AVISO | Teste desligado sem motivo / sem ticket nem data |
| QL-04 | ERRO | `catch` vazio, só com comentário ou só com log |
| QL-05 | AVISO | Teste sem asserção aparente |
| QL-06 | AVISO | Ordem de execução definida |
| QL-07 | AVISO | Cliente HTTP do JDK no teste |
| QL-08 | AVISO | Javadoc em método de teste, ou de mais de uma linha na classe |

### Acoplamentos a desfazer na extração

- O arquivo de exceções segue o formato do lastro-qa (`.qa/local/excecoes.md`, tabela com `EXC-n` na primeira coluna). No qa-kit, ele precisa de caminho e formato configuráveis.
- As mensagens citam regras do lastro-qa (T-14, T-23, T-26, RV-43).
- QL-07 e QL-08 refletem preferências do lastro-qa (RestAssured, Javadoc proporcional). No qa-kit, toda regra pode ser ligada, desligada e ter a severidade ajustada.

### Adicionar uma regra

1. Um método estático de detecção (ex.: `isFixedWait(MethodCallExpr)`), testável isoladamente.
2. A chamada no percurso de `check(Path)`, com `QL-nn`, severidade e uma mensagem que diga **o que fazer**.
3. Um caso em `TestLintTest` com o exemplo ruim **e** o exemplo que não deve disparar (falso positivo).
4. A linha na tabela do Javadoc da classe e nesta página.

## `contracts`

Código: [ContractCompat.java](../../tools/contracts/src/main/java/qa/framework/tools/contracts/ContractCompat.java), [ContractCheckCli.java](../../tools/contracts/src/main/java/qa/framework/tools/contracts/ContractCheckCli.java), [ContractCompatCli.java](../../tools/contracts/src/main/java/qa/framework/tools/contracts/ContractCompatCli.java). Decisão: [ADR-0008](../adr/0008-testes-de-contrato.md).

### O problema

O contrato (OpenAPI 3.1 para REST, JSON Schema 2020-12 para eventos) é a fonte da verdade entre times. Dois riscos: o **exemplo do contrato** não bater com o próprio schema (o consumidor copia um exemplo inválido), e uma mudança **quebrar consumidores** sem ninguém notar no MR.

### Como funciona

| Comando | Algoritmo |
|---|---|
| `examples` | Para cada schema, valida cada item de `examples` contra o próprio schema com o `networknt json-schema-validator`, dialeto 2020-12 e **asserção de `format` ligada** (`date-time` inválido falha) |
| `payloads` | O mesmo, para cada linha de um `.jsonl` (ex.: mensagens capturadas de um tópico) |
| `compat` | Para cada contrato, lê a versão do `--ref` com `git show` (`ultima-tag` = `git describe --tags --abbrev=0`) e compara com a atual |
| `compat-arquivos` | Compara dois arquivos |

O comparador (`ContractCompat.compare`):

1. **OpenAPI:** percorre caminhos e operações. Operação removida = CC-05. Para cada operação, compara parâmetros, corpo da requisição e respostas por status e tipo de conteúdo.
2. **JSON Schema** (e os schemas dentro do OpenAPI): resolve `$ref` locais (`#/...`) e compara recursivamente:
   - tipos, `enum`/`const`, limites (`min*`, `max*`), `pattern`, `format`;
   - `required`, `properties`, `additionalProperties`/`unevaluatedProperties` e `items`.

   Cada par de `$ref` já comparado é guardado, para não entrar em ciclo.
3. **Mesma régua nos dois sentidos:** as regras valem igual para requisição, resposta e evento (Javadoc da classe). Remover, estreitar, tornar obrigatório e mudar um `enum` é ERRO em qualquer lugar. É uma escolha conservadora: trata todo contrato como lido e escrito por alguém.
4. **MAJOR assumida:** se o `info.version` do OpenAPI subiu de MAJOR, os ERROs viram AVISO, citando a MAJOR.

### Limitações

- `oneOf`/`anyOf`/`allOf`: com o mesmo número de ramos, são comparados **pela posição** (reordenar os ramos gera achados falsos). Com número diferente, só o AVISO CC-08, para revisão manual.
- `$ref` externo (outro arquivo) não é resolvido: fica como está, sem comparação.
- `ultima-tag` é a tag mais próxima no histórico, não a última criada. Com tags de outra natureza no mesmo repositório, a referência pode ser inesperada.

## Padrões candidatos (hoje só na aplicação de referência)

### WireMock por anotação: `@DependenciasHttpSimuladas`

Código: [testsupport/dependencias](../../reference-app/components/payment-initiation-service/src/testFixtures/java/com/example/payments/initiation/testsupport/dependencias).

**O que resolve:** as dependências HTTP viram stubs do WireMock, os clientes da aplicação apontam para eles, e o contexto Spring continua sendo reaproveitado entre as classes (T-22). Sem isso, cada classe declara o próprio `WireMockServer` com `@DynamicPropertySource`, e o cache de contexto se perde.

**Como funciona:** é o mesmo mecanismo do `@UsesInfra`:

1. `@ContextCustomizerFactories(DependenciasHttpSimuladasContextCustomizerFactory.class)` na anotação (Spring 6.1+), sem `spring.factories`.
2. O customizador é um `record` **sem estado**: todas as classes anotadas têm o mesmo customizador, logo o mesmo contexto.
3. `ServicosSimulados` guarda os `WireMockServer` em campos estáticos, criados na primeira vez, com porta dinâmica e *shutdown hook*. **HTTP/2 em texto puro desligado** (`http2PlainDisabled(true)`): o `HttpClient` do JDK tenta o *upgrade* h2c, e o Jetty do WireMock recusa em POST com corpo.
4. As propriedades `clients.<nome>.base-url` entram no topo do `Environment`.

**Generalização proposta (`qa-kit-http-stubs`):**

```java
@UsesHttpStubs({
    @HttpStub(name = "consent", property = "clients.consent.base-url"),
    @HttpStub(name = "settlement", property = "clients.settlement.base-url")
})
class PagamentoFunctionalTest {
    // HttpStubs.server("consent") devolve o WireMockServer
}
```

O customizador é um `record` com o conjunto de pares nome→propriedade (o cache continua igual para a mesma declaração), e um registro estático guarda um servidor por nome. A classe de dependências do time (T-10, um método por cenário de negócio) continua sendo do time.

### Asserção de contrato em teste: `ContratoOpenApi`

Código: [testsupport/contratos](../../reference-app/components/payment-initiation-service/src/testFixtures/java/com/example/payments/initiation/testsupport/contratos).

**O que resolve:** o teste do produtor valida o **payload real** (resposta da API, evento publicado, corpo de stub) contra o schema do contrato, com `format` ligado (ADR-0008). O teste não precisa duplicar o contrato em asserções.

**Como funciona:**

1. Lê o OpenAPI (YAML) uma vez.
2. Para um JSON Pointer (`/components/schemas/Payment`, ou `/paths/~1settlements/post/requestBody/...`), monta um schema que é **o documento inteiro** com `$schema` 2020-12 e `$ref: "#<ponteiro>"`. Assim os `$ref` internos do OpenAPI continuam resolvendo.
3. Guarda o schema compilado por ponteiro (`ConcurrentHashMap`).
4. `violacoes(ponteiro, json)` devolve a lista; `exigeValido(...)` lança `AssertionError` com o arquivo, o ponteiro e as violações.

**Generalização proposta (`qa-kit-contracts`):** a mesma classe, com uma asserção AssertJ (`assertThat(json).satisfiesContract(contrato, "/components/schemas/Payment")`), suporte a JSON Schema solto (eventos) e mensagens com o caminho da violação. A CLI `contracts` vai para o mesmo módulo, e as duas usam o mesmo validador e a mesma configuração.
