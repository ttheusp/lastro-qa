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

**O objetivo é confiança com pouco código.** Um teste que cobre tudo, mas que ninguém consegue ler, não passa na revisão. Se o teste está ficando longo, o problema quase sempre é suporte que falta (factory, esperado reutilizável, classe de dependências) ou uma biblioteca que não foi usada (T-23).

## Framework de teste: JUnit 5 ou TestNG

- **Projeto novo:** JUnit 5 (Jupiter).
- **Projeto existente em TestNG:** **continue em TestNG.** Não migre sem pedido. As regras valem para os dois:

| Conceito | JUnit 5 | TestNG |
|---|---|---|
| Descrição legível (T-01) | `@DisplayName("…")` | `@Test(description = "…")` |
| Agrupar cenários (T-04) | `@Nested` | Classes separadas ou `groups` |
| Preparação por teste | `@BeforeEach` | `@BeforeMethod` |
| Parametrização (T-17) | `@ParameterizedTest` + `@MethodSource`/`@CsvSource` | `@DataProvider` |
| Classificação ou filtro (T-19) | `@Tag("…")` | `groups = {"…"}` |
| Desligar teste (nunca um que expõe defeito sem aprovação, T-28) | `@Disabled("motivo + prazo")` | `@Test(enabled = false)` + comentário com motivo e prazo |
| Ordem e dependência (**proibidas**, T-12) | `@TestMethodOrder` | `dependsOnMethods`, `priority` |

## Estrutura e legibilidade

- **T-01 O teste diz o comportamento, no nome e na descrição.** Nome `deve<Resultado>Quando<Condição>`, em português. **Descrição de negócio** (`@DisplayName` ou `description`) obrigatória nos testes funcionais, de contrato, de integração e E2E.
  - Ruim: `test1()`, `testCreatePayment()`.
  - Bom: `deveRejeitarPagamentoQuandoConsentimentoExpirado()` + `@DisplayName("CA-2: pagamento é recusado quando o consentimento já expirou")`.
- **T-02 AAA / Dado-Quando-Então visível.** Três blocos separados por linha em branco, com `// dado`, `// quando`, `// então` quando o teste passar de ~10 linhas. **Uma ação** no "quando".
- **T-03 Massa de dados por builders e factories.** Builder grande ou repetido vira factory que devolve um objeto num estado de negócio conhecido (`Pagamentos.pendenteDeLiquidacao()`). Variações partem da factory com `toBuilder()` e mudam só o que importa para o cenário. O `@BeforeEach` só prepara o que **todos** os testes da classe usam.
- **T-04 Organização por camada.** Unitário em `src/test`, integrado em `src/integrationTest`, funcional e contrato em `src/functionalTest`, ambiente integrado em projeto separado (`packs/java-spring`). Uma classe de teste por funcionalidade. O pacote espelha o da produção.
- **T-26 Javadoc e comentários proporcionais à complexidade.**
  - **Método de teste:** nunca tem Javadoc. O nome e a descrição (T-01) já documentam.
  - **Classe de teste:** no máximo uma linha. Aprovação provisória, lacunas e perguntas ficam no plano da história, não no código.
  - **Classe de suporte simples** (nomes que dizem o que fazem, pouca lógica): no máximo **uma linha** de Javadoc na classe, dizendo para que ela serve. Nada nos métodos autoexplicativos. Se um método precisa de Javadoc para ser entendido, tente primeiro um nome melhor (`transmissoraEmPaginaUnica(...)` em vez de `transmissora(...)` + Javadoc).
  - **Classe ou método complexo** (algoritmo, concorrência, estado, decisões que não são óbvias): Javadoc completo, explicando **o porquê**, não o óbvio.
  - **Comentário no corpo:** só para o porquê que o código não mostra (um defeito conhecido, uma janela de tempo justificada, uma exceção registrada).

## Asserções

- **T-05 Toda execução verifica algo que pode falhar.** São proibidos: teste sem asserção, `assertTrue(true)`, `assertNotNull` como única verificação do resultado principal, `try/catch` que engole a falha.
- **T-06 Resposta grande é comparada inteira, e nenhum campo fica sem verificação.**
  - Compare o documento ou o objeto **inteiro** numa asserção só: `assertThatJson(corpo).isEqualTo(esperado)` (JsonUnit) ou `usingRecursiveComparison()` (AssertJ).
  - **Campo dinâmico é verificado dentro da própria comparação**, com um placeholder de matcher nomeado: `"${json-unit.matches:agora}"`. O matcher é registrado **uma vez**, num ponto comum da camada, e confere o formato do contrato **e** o valor (ex.: instante UTC entre o início do teste e agora). O ponto comum é a classe base; sem classe base (ex.: integrado só com uma anotação de configuração comum), uma classe de suporte com o `assertThatJson` já configurado ou uma constante de configuração. No AssertJ, o equivalente é uma `RecursiveComparisonConfiguration` compartilhada com `withEqualsForFields`.

    | Campo dinâmico | Matcher |
    |---|---|
    | Data e hora gerada | Formato do contrato + entre o início do teste (capturado na base) e agora |
    | ID gerado | Formato (UUID ou regex). Se o ID volta em outra resposta, compare com ele |
    | Código gerado | Regex do formato |
    | Valor calculado | Não é dinâmico: calcule o esperado a partir da entrada |

  - **Valor ainda indefinido** (depende de uma pergunta aberta, N-07): verifique o que o contrato já garante com um matcher nomeado (formato, não vazio) e marque no esperado `// a confirmar (P-n)`. Nunca ignore o campo.
  - **Proibido:** tirar o campo do documento para comparar o resto ("extrai, remove, compara"), `${json-unit.ignore}` ou `${json-unit.any-string}` sem verificação, e capturar o instante de envio e recebimento num cliente HTTP próprio só para medir a janela.
- **T-24 O esperado é reutilizável e derivado dos dados do teste.**
  - O documento esperado **não é montado campo a campo dentro do teste** (`objeto().put(...).put(...)`). Ele vem de uma **fábrica de esperados** por formato de resposta, com um método por variação de negócio: `Esperados.listaDeContas(contas, origem, proximaAtualizacao)`. A fábrica usa um *text block* com placeholders e recebe a massa e os dados dos stubs, para que o esperado acompanhe a entrada.
  - Documento fixo e grande (contrato, exemplo do OpenAPI): arquivo em `src/<camada>/resources/esperados/`.
  - O teste fica com **uma cadeia** de asserção da resposta: status, schema (quando o contrato pede, ADR-0008) e corpo inteiro, ex.: `.then().statusCode(201).body(matchesJsonSchemaInClasspath(...))` seguido de `assertThatJson(corpo).isEqualTo(Esperados.x(...))`.
- **T-27 Granularidade da asserção acompanha a camada.**
  - **Unitário:** um comportamento por teste. Granularidade fina é o ponto forte dessa camada.
  - **Integrado, funcional, contrato e E2E:** **um teste por fluxo**, que verifica **todos** os efeitos do fluxo de uma vez: status, corpo inteiro (inclusive metadados, formatos e campos de origem), banco, evento publicado e chamadas a outros sistemas.
  - **Contrato no produtor:** não repita o fluxo funcional, com a mesma entrada, só para validar o schema. Valide o schema no teste do fluxo; o teste de contrato à parte cobre as variações do contrato que nenhum fluxo produz (opcionais preenchidos e ausentes, cada valor de enum, nulos, versão anterior).
  - **Não quebre um fluxo funcional em um teste por campo ou por requisito.** Ex.: "datas do `meta` em UTC" e "`source` indica a origem" são verificados **no mesmo teste** do fluxo que busca os dados, porque estão na mesma resposta. Um teste separado só se justifica quando o requisito precisa de **outra entrada, outro estado ou outro fluxo** (ex.: a origem `CACHE` exige um cache já populado).
- **T-07 Exceções e erros.** Verifique o tipo **e** o conteúdo: `assertThatThrownBy(...).isInstanceOf(...).hasMessageContaining(...)`. Numa API, status **e** corpo de erro inteiro (T-06), no formato do time (`packs/rest-api`).
- **T-08 Efeito, não implementação.**
  - **Efeito observável aqui** (resposta, banco, evento publicado): a asserção é sobre o efeito. Se o dado devolvido por um stub foi gravado, isso **já prova** a chamada: não repita com `verify`.
  - **Efeito em outro sistema** (devolver um recurso, notificar um parceiro): a chamada **é** o efeito. Aí, verificar a interação é o certo: o corpo esperado fica no stub (T-25) e o teste confere quantas vezes ele foi chamado, numa linha com o mesmo matcher (`verify(exactly(1), postRequestedFor(...).withRequestBody(equalToJson(esperado)))`).
  - `verify` também serve para "**não** chamou" e "chamou N vezes" quando isso é a regra (ex.: no acerto do cache, não consulta a origem).

- **T-28 Teste que expõe um defeito fica no `check`.** Quando o teste falha porque o código contraria a regra ou o contrato aprovados, ele continua rodando e falhando. Não o tire do `check` (tag que o build exclui, `@Disabled`, `@Test(enabled = false)`, `assumeTrue`, outro source set ou filtro) **sem uma exceção aprovada por um humano e registrada em `.qa/local/excecoes.md`** (ID `EXC-n`, motivo, aprovador, validade). Você pode propor a linha, mas só a grava depois de um "sim" explícito na conversa. O defeito vai para o resumo com a evidência: teste, esperado, obtido e arquivo:linha provável. A convenção do projeto de excluir testes do `check` vale para o que o time já marcou; **não autoriza o agente a excluir os testes que ele escreveu ou alterou**.

## Dublês

- **T-09 Mock só na fronteira.** No unitário, mocke os colaboradores externos à unidade (repositório, client HTTP, publisher). **Nunca** a classe sob teste nem objetos de valor. Mais de ~3 mocks indica unidade grande demais ou camada errada.
- **T-10 HTTP externo é WireMock, numa classe de dependências por cenário.**
  - Os stubs ficam numa classe de suporte com **métodos que dizem o cenário de negócio**: `dependencias.transmissoraDevolve(escopo, contas)`, `dependencias.fichaFalha(503)`, `dependencias.fichaConexaoRecusada()`. O teste não monta stub.
  - Os corpos dos stubs **validam contra o contrato do produtor** (ADR-0008).
- **T-25 A expectativa da requisição fica no stub.**
  - O stub **só responde à requisição correta**: `withRequestBody(equalToJson(esperado))` e os cabeçalhos e parâmetros que a regra exige. Se o componente mandar a requisição errada, o stub não casa, o fluxo falha e o teste falha. O WireMock mostra o *near miss* no log.
  - O stub casa também pela **chave única do teste** (o ID do consentimento, do cliente etc.). Assim, um teste nunca recebe a resposta preparada para outro, mesmo em paralelo (T-12).
  - Não confira o corpo da requisição depois, com `findAll` + comparação campo a campo: isso duplica o stub. Quando a chamada é o efeito (T-08), a conferência é a linha de `verify` com o mesmo matcher.
  - O stub genérico que responde a qualquer corpo só é aceito quando a chamada não é o objeto do teste; o stub do fluxo sob teste sempre casa pelo corpo e pela chave.

## Bibliotecas e código de suporte

- **T-23 Não reinvente o que uma biblioteca consolidada já faz.**

  | Necessidade | Use | Não crie |
  |---|---|---|
  | Chamar a API sob teste | **RestAssured** (`RequestSpecification` com porta e cabeçalhos na classe base) | Cliente HTTP próprio, record de resposta, wrapper de `HttpClient`/`RestClient`, utilitário para ler campo do JSON (use `extract().path(...)`) |
  | Comparar JSON | **JsonUnit** (`assertThatJson`, placeholders, matchers nomeados) | Utilitário de JSON, comparador próprio, `JSONAssert` com extração manual |
  | Comparar objetos | **AssertJ** `usingRecursiveComparison()` | `equals` manual campo a campo |
  | Esperar algo assíncrono | **Awaitility** | Loop com espera |
  | Simular HTTP | **WireMock** | Servidor fake próprio |

  - **A biblioteca não está no projeto?** Adicione-a pelo catálogo de versões (`.qa/qa.versions.toml`, ou o catálogo do próprio projeto) no mesmo MR, e diga isso no resumo. Não contorne a falta com código próprio.
  - **O projeto já tem uma ferramenta própria** para a mesma necessidade (lib interna de cliente, de asserção, de relatório): **use a do projeto** e siga o padrão dela.
  - Uma **fachada de domínio** sobre o RestAssured é bem-vinda (`api.criarPagamento(pedido)`), desde que use a especificação da base e devolva o `Response`/`ValidatableResponse` do RestAssured, não um tipo próprio. Um estilo só por camada.
  - Código de suporte só para o que é do **domínio**: factories de massa (T-03), fábrica de esperados (T-24), classe de dependências (T-10) e a classe base com a configuração.

## Dados e isolamento

- **T-11 IDs e chaves únicos por execução.** `UUID.randomUUID()` ou um gerador da fixture. Nunca IDs fixos que colidem entre execuções paralelas ou repetidas.
- **T-12 Sem ordem nem dependência.** Nada de `@TestMethodOrder`, `dependsOnMethods`, `priority`, estado `static` mutável ou teste que usa dado criado por outro.
- **T-13 Limpeza.** O teste limpa o que criou, ou usa dados que não interferem nos outros (IDs únicos + consultas e stubs filtrados pelo ID).

## Tempo e assincronia

- **T-14 Sem espera fixa.** `Thread.sleep`, `TimeUnit.sleep` e loops com sleep são proibidos. Use Awaitility:

  ```java
  await().atMost(Duration.ofSeconds(10))
         .untilAsserted(() -> assertThat(repositorio.buscarStatus(id)).isEqualTo(SETTLED));
  ```

- **T-15 Relógio controlado.** Regra que depende de data usa `Clock` injetado no unitário. Nos integrados, datas relativas ao "agora" do teste.
- **T-16 "Não aconteceu" tem janela.** Para provar que algo **não** ocorreu, espere uma **janela explícita**, justificada em comentário no código, e verifique que nada chegou nela (com Awaitility: `during(janela)`; com o leitor de eventos do projeto, o método equivalente). Antes, confirme que o processamento aconteceu (o evento foi consumido), senão o teste passa só porque ainda não deu tempo.

## Parametrização

- **T-17 Variações com o mesmo resultado esperado são parametrizadas** (`@ParameterizedTest` ou `@DataProvider`), espelhando o agrupamento do Zephyr (um caso com steps). Cada linha tem um nome legível: `name = "{index}: valor {0} → {1}"`.
- **T-18 Valor limite explícito.** Os parâmetros incluem o limite, o limite − 1 e o limite + 1 (ou a menor unidade do domínio, ex.: `0.01`).

## Rastreabilidade e evidência

- **T-19 Ligação com a história, sem código extra.** Os testes funcional, de contrato, de integração e E2E têm `@Tag("<CHAVE-DA-HISTÓRIA>")` e começam o `@DisplayName` pelos IDs que cobrem (`"CA-3, CA-9: …"`). Sem CA, use a REGRA ou o RISCO que o teste cobre (`"RISCO-2: …"`). Quando o caso do Zephyr existir, ganham também `@Tag("<CHAVE-DO-CASO>")`. A descrição completa de regras, riscos e técnica fica no plano da história, não em anotações ou comentários.
- **T-20 Evidência: só com a ferramenta do projeto.** A coleta de evidência pelo framework está **em espera** (ADR-0017).
  - Se o projeto **já usa** uma ferramenta de evidência ou de relatório (lib interna, extensão, listener), identifique-a e siga o padrão que os testes existentes já usam. A coleta de evidência que versões anteriores do próprio qa-framework distribuíam **não conta**: ela saiu (veja o CHANGELOG).
  - Se não usa, **não escreva código de evidência**: nada de gravador, de registro de passos ou de estados no teste. O relatório do JUnit e a descrição (T-01) bastam até a nova biblioteca existir.

## Eficácia e performance da suíte

- **T-21 Mutação.** Num MR, os mutantes sobreviventes no código alterado são analisados: mate o mutante com uma asserção ou justifique a equivalência.
- **T-22 Suíte rápida.** O unitário não sobe Spring. O integrado reutiliza o contexto (não varie `@MockBean` nem propriedades sem necessidade). A infra (containers ou embedded) sobe uma vez por JVM, declarada num lugar comum (campos estáticos ou o suporte do projeto), nunca por classe. Teste local acima de ~5 s é sinalizado.
