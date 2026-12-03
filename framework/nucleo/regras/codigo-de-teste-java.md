---
id: codigo-de-teste-java
camada: nucleo
descricao: Regras para escrever, revisar e refatorar código de teste Java (JUnit 5 ou TestNG) em qualquer camada.
escopo:
  caminhos:
    - "**/src/test/**/*.java"
    - "**/src/integrationTest/**/*.java"
    - "**/src/functionalTest/**/*.java"
    - "**/*-api-test/**/*.java"
    - "**/*-bff-test/**/*.java"
    - "**/e2e-tests/**/*.java"
alvos: [copilot, claude, codex]
---
# Código de teste Java

Aplique estas regras a todo código de teste. Cada regra tem um ID para ser citada no code review (ex.: "viola T-03"). Os exemplos completos, bons e ruins, ficam nas referências da skill `qa-automacao` (`references/0*-*.md`).

## Framework de teste: JUnit 5 ou TestNG

- **Projeto novo:** JUnit 5 (Jupiter), o padrão corporativo para projetos novos.
- **Projeto existente em TestNG:** **continue em TestNG.** Não migre para JUnit ao revisar, corrigir ou estender uma automação, a menos que o usuário peça. Todas as regras abaixo valem para os dois. A tabela mostra o equivalente:

| Conceito | JUnit 5 | TestNG |
|---|---|---|
| Descrição legível (T-01) | `@DisplayName("…")` | `@Test(description = "…")` |
| Agrupar cenários (T-04) | `@Nested` | Classes separadas ou `groups` |
| Preparação por teste | `@BeforeEach` | `@BeforeMethod` |
| Parametrização (T-17) | `@ParameterizedTest` + `@MethodSource`/`@CsvSource` | `@DataProvider` + `@Test(dataProvider = …)` |
| Classificação ou filtro | `@Tag("…")` | `groups = {"…"}` |
| Desligar teste | `@Disabled("motivo + prazo")` | `@Test(enabled = false)` + comentário com motivo e prazo |
| Ordem e dependência (**proibidas**, T-12) | `@TestMethodOrder` | `dependsOnMethods`, `priority` |
| Spring | `@SpringBootTest` / `@IntegrationTest` | `AbstractTestNGSpringContextTests` |

## Estrutura e legibilidade

- **T-01 O teste diz o comportamento, no nome e na descrição.**
  - O nome do método segue o padrão `deve<Resultado>Quando<Condição>`, em português.
  - A **descrição** é obrigatória nos testes funcionais, de contrato, de integração e E2E, e recomendada nos demais. Use `@DisplayName` (JUnit) ou `description` (TestNG), com uma frase de negócio. Ela aparece nos relatórios e nas evidências.
  - Ruim: `test1()`, `testCreatePayment()`.
  - Bom: `deveRejeitarPagamentoQuandoConsentimentoExpirado()` + `@DisplayName("Pagamento é recusado quando o consentimento já expirou")`.
- **T-02 AAA / Dado-Quando-Então visível.** Três blocos separados por linha em branco. Use os comentários `// dado`, `// quando`, `// então` quando o teste tiver mais de ~10 linhas. **Uma ação** no bloco "quando".
- **T-03 Massa de dados por builders e factories.**
  - Monte a massa com builders (`umPagamento().comValor("150.00").build()`).
  - **Builder grande ou repetido vira factory method reutilizável**, que devolve um objeto num estado de negócio conhecido. Exemplos: `Pagamentos.pendenteDeLiquidacao()` e `Consentimentos.unicoAutorizado()`.
  - **Variações partem da factory com `toBuilder()`** e mudam só o que importa para o cenário: `Pagamentos.pendenteDeLiquidacao().toBuilder().valor("1000.00").build()`.
  - O `@BeforeEach`/`@BeforeMethod` só prepara o que **todos** os testes da classe usam. Esconda os detalhes irrelevantes e deixe explícitos os relevantes.
- **T-04 Organização por camada.**
  - Cada camada fica separada:

    | Camada | Onde fica |
    |---|---|
    | Unitário | `src/test` |
    | Integrado | `src/integrationTest` |
    | Funcional e contrato | `src/functionalTest` |
    | Ambiente integrado | Projeto separado (`<componente>-api-test` ou `-bff-test`, ver `packs/java-spring`) |

  - Uma classe de teste por classe ou funcionalidade testada.
  - Agrupe por cenário ou estado (`@Nested`, ou classes no TestNG).
  - O pacote espelha o do código de produção.

## Asserções

- **T-05 Toda execução verifica algo que pode falhar.** São proibidos:
  - teste sem asserção;
  - `assertTrue(true)`;
  - `assertNotNull` como única verificação do resultado principal;
  - `try/catch` que engole a falha.
- **T-06 Resposta grande é comparada inteira, e nenhum campo fica sem verificação.**
  - Compare o documento ou objeto **inteiro**: `assertThatJson(body).isEqualTo(esperado)` (JsonUnit) ou `usingRecursiveComparison()` (AssertJ).
  - **Campo dinâmico não é ignorado: é verificado de outro jeito.** Todo campo que sai da comparação exata ganha uma asserção própria, sobre o valor ou o formato:

    | Campo dinâmico | Como verificar |
    |---|---|
    | Data e hora gerada | `isCloseTo(agora, within(5, SECONDS))`, ou `isAfterOrEqualTo(inicioDoTeste)` + `isBeforeOrEqualTo(Instant.now())` |
    | ID gerado | Formato (UUID ou regex) **e** igual ao ID devolvido na criação |
    | Código gerado (ex.: endToEndId) | Regex do formato |
    | Valor calculado | O valor esperado, calculado no teste a partir da entrada |

  - Com JsonUnit, use um placeholder com matcher nomeado (`"${json-unit.matches:dataRecente}"` + `.withMatcher("dataRecente", …)`) ou extraia o campo e verifique com AssertJ. `${json-unit.ignore}` sem verificação própria é um achado de revisão.
- **T-07 Exceções e erros.** Verifique o tipo **e** o conteúdo relevante: `assertThatThrownBy(...).isInstanceOf(...).hasMessageContaining(...)`. Numa API, verifique o status **e** o corpo de erro inteiro, no formato de erro do time (ver `packs/rest-api`).
- **T-08 Efeito, não implementação.** Verifique o estado resultante: banco, evento publicado, resposta. `verify(mock)` só serve para interações que **são** o comportamento (ex.: "não chama o arranjo quando o consentimento é inválido").

## Dublês

- **T-09 Mock só na fronteira.** No unitário, mocke os colaboradores externos à unidade (repositório, client HTTP, publisher). **Nunca** mocke a classe sob teste nem objetos de valor. Mais de ~3 mocks numa classe de teste indica que a unidade está grande demais ou que o teste está na camada errada.
- **T-10 HTTP externo é WireMock.** Nos testes integrado e funcional, as dependências HTTP são stubs do WireMock. Os corpos dos stubs **validam contra o contrato do produtor** (ADR-0008).

## Dados e isolamento

- **T-11 IDs e chaves únicos por execução.** Use `UUID.randomUUID()` ou um gerador da fixture. Nunca use IDs fixos que colidem entre execuções paralelas ou repetidas (banco compartilhado, tópico Kafka, uat).
- **T-12 Sem ordem nem dependência.** Nada de `@TestMethodOrder`, `dependsOnMethods` ou `priority` para criar dependência. Nada de estado `static` mutável, nem de teste que usa dado criado por outro. Cada teste funciona sozinho e em qualquer ordem.
- **T-13 Limpeza.** O teste limpa o que criou, ou usa dados que não interferem nos outros (IDs únicos + consultas filtradas pelo ID).

## Tempo e assincronia

- **T-14 Sem espera fixa.** `Thread.sleep`, `TimeUnit.sleep` e loops com sleep são proibidos. Use Awaitility:

  ```java
  await().atMost(Duration.ofSeconds(10))
         .untilAsserted(() -> assertThat(repositorio.buscarStatus(id)).isEqualTo(SETTLED));
  ```

- **T-15 Relógio controlado.** Uma regra que depende de data ou hora usa `Clock` injetado (`Clock.fixed(...)`) no unitário. Nos testes integrados, use datas relativas ao "agora" do teste, nunca datas fixas que expiram.
- **T-16 "Não aconteceu" tem janela.** Para provar que algo **não** ocorreu (evento não republicado), use `EventStreamTestSupport.assertNone(..., janela)` com uma janela justificada no código. Nunca use um sleep seguido de verificação.

## Parametrização

- **T-17 Variações com o mesmo resultado esperado são parametrizadas** (`@ParameterizedTest` ou `@DataProvider`). Isso espelha o agrupamento do Zephyr (um caso com steps). Cada linha de parâmetro tem um nome legível: `name = "{index}: valor {0} → {1}"` no JUnit, ou `description` no TestNG.
- **T-18 Valor limite explícito.** Os parâmetros de limite incluem o limite, o limite − 1 e o limite + 1 (ou a menor unidade do domínio, ex.: `0.01`).

## Rastreabilidade e evidência

- **T-19 Ligação com a história.** Os testes funcional, de contrato, de integração e E2E têm `@QaEvidence(historia=…, criterios=…, riscos=…, tecnica=…)` e a chave do caso no Zephyr quando ele existir. No unitário isso é opcional.
- **T-20 Estados intermediários.** Nos testes funcionais e E2E, registre na evidência o estado do banco e o evento publicado nos passos relevantes (`evidence.step(...).state(...)`).

## Eficácia e performance da suíte

- **T-21 Mutação.** Num MR, os mutantes sobreviventes no código alterado são analisados. Mate o mutante com uma asserção, ou justifique por que ele é equivalente.
- **T-22 Suíte rápida.**
  - O unitário não sobe Spring.
  - O integrado reutiliza o contexto. Não varie `@MockBean` nem propriedades entre classes sem necessidade, porque isso invalida o cache.
  - A infra é reutilizada por JVM.
  - Um teste local acima de ~5 s é sinalizado na revisão.
