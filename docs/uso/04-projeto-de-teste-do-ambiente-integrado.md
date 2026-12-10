# 04. Projeto de teste do ambiente integrado (`<componente>-api-test`)

O projeto separado testa o componente **deployado**, com os colaboradores reais: integração entre sistemas e funcional em uat (briefing, seção 6.2). Ele roda depois do deploy do componente em uat, disparado pelo pipeline do componente. Também roda **na máquina do dev**, contra o componente rodando localmente.

- **Nome:** `<componente>-api-test`, ou `-bff-test` para BFF. Consumidores Kafka e batch também usam `-api-test`.
- **Quantidade:** um por componente, no mesmo grupo do GitLab.

**O que entra aqui, e o que não entra:**

- **Entra** o que **só o ambiente integrado** revela:
  - o contrato real entre componentes;
  - a configuração do ambiente;
  - o fluxo atravessando colaboradores reais.
- **Não entra** o que dá para testar na camada local, dentro do componente: regras, validações, persistência, eventos com Testcontainers. O plano de cada história decide a camada (shift-left, briefing, seção 6.1), e a skill marca esses cenários como "integração entre sistemas" ou "funcional (uat)".

## 1. Projeto novo

No repositório vazio `<componente>-api-test`:

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.1 --alvos copilot --packs java-spring,rest-api,kafka --perfil projeto-de-teste --componente conta-digital --pacote br.com.exemplo.conta.apitest
```

Use em `--componente` o nome do **componente testado**: o projeto vira `conta-digital-api-test`. Os packs são os do componente: eles trazem os padrões de API e de eventos que os testes usam.

### O que o esqueleto traz

| Arquivo | O que tem |
|---|---|
| `build.gradle.kts` | Java 21 com as dependências de teste:<ul><li>Spring (`spring-boot-starter-test`: configuração por ambiente, JUnit 5, AssertJ);</li><li>RestAssured;</li><li>JsonUnit (compara o JSON inteiro);</li><li>validador de JSON Schema;</li><li>Awaitility;</li><li>`kit-kafka` (`EventStreamTestSupport`).</li></ul>Ele escolhe o ambiente por `-Pambiente` (padrão `local`) e deixa a quarentena fora |
| `settings.gradle.kts` | O kit (`.qa/kit`), o catálogo de versões (`.qa/qa.versions.toml`) e o repositório Maven trocável por `qaMavenUrl` |
| `src/test/resources/application.yml` | A configuração comum |
| `src/test/resources/application-local.yml` | O componente na máquina do dev: `http://localhost:8080` e Kafka em `localhost:9092`. Ajuste para as portas do seu componente |
| `src/test/resources/application-uat.yml` | O ambiente integrado. Os endereços vêm de variáveis (`${UAT_API_BASE_URL}`, `${UAT_KAFKA_BOOTSTRAP_SERVERS}`): **nenhuma URL de ambiente nem segredo no repositório** |
| `suporte/Ambiente.java` | Os endereços tipados (`@ConfigurationProperties("ambiente")`). Acrescente o que o componente precisar |
| `suporte/ConfiguracaoDosTestes.java` | O contexto Spring dos testes, só configuração e clientes. Traz o `RequestSpecification api` com a URL base |
| `suporte/TesteDoAmbiente.java` | A anotação de cada classe de teste: sobe o contexto dos testes, **nunca a aplicação** |
| `AmbienteConfiguradoTest.java` | Confere que o ambiente escolhido tem o endereço da API. Sem a variável de uat, ele falha e mostra o nome dela |

Rode logo depois do `init`:

```powershell
.\gradlew.bat test
```

O `AmbienteConfiguradoTest` passa com o ambiente `local`. Comite tudo num MR.

## 2. Rodar na máquina (ambiente local)

O ambiente `local` é o componente rodando na máquina do dev, com o `bootRun` do componente ou o docker compose do time. Ajuste `application-local.yml` para as portas dele e rode:

```powershell
.\gradlew.bat test
```

**Contra o uat a partir da máquina:** só se a rede deixar a máquina alcançar o uat. Defina as variáveis na sessão e escolha o ambiente:

```powershell
$env:UAT_API_BASE_URL = "https://<endereco-do-componente-em-uat>"; $env:UAT_KAFKA_BOOTSTRAP_SERVERS = "<kafka-de-uat>:9092"; .\gradlew.bat test -Pambiente=uat
```

**Outro ambiente** (por exemplo, `dev`): crie `src/test/resources/application-dev.yml` com as mesmas chaves e rode com `-Pambiente=dev`.

**Consul, Vault e bancos da empresa:** a configuração via Spring é o caminho (briefing, seção 7.1). A integração com a plataforma interna (`<plataforma-interna>`) é assunto do complemento interno ([00, lacunas](00-levar-para-a-empresa.md#o-que-ainda-não-existe-lacunas-conhecidas)). No piloto, registre em `.qa/local/regras.md` como o time obtém essas credenciais, e o agente segue.

## 3. Escrever os testes

1. **Abra os dois projetos no mesmo workspace do IntelliJ:** o componente e o `-api-test`. O plano aprovado da história fica no componente, em `qa/historias/<CHAVE>.md` (no formato da `arquivo/v1.0.0`, `qa/historias/<CHAVE>/plano.md`).
2. **Numa conversa nova:** `/qa-automacao PROJ-123`, pedindo só os cenários de "integração entre sistemas" e "funcional (uat)" do plano, no `<componente>-api-test`.
3. O agente escreve os testes com o padrão do framework.

Exemplo do padrão, num domínio fictício. É ilustrativo: não foi compilado nesta versão.

```java
@TesteDoAmbiente
@Tag("PROJ-123")
class BloqueioDeContaTest extends BaseDoAmbiente {   // a classe base registra o matcher "agora" (T-06)

    @Autowired
    RequestSpecification api;

    @Test
    @DisplayName("CA-1: conta bloqueada pelo titular fica com status BLOQUEADA")
    void deveBloquearContaQuandoTitularPedeBloqueio() {
        // dado: massa própria, um titular novo a cada execução (T-11)
        var titular = "titular-" + UUID.randomUUID();
        String id = given(api).body(Contas.pedidoDeAbertura(titular)).post("/contas")
                .then().statusCode(201).extract().path("id");

        // quando
        given(api).post("/contas/{id}/bloqueio", id).then().statusCode(202);

        // então: espera o estado final, nunca um tempo fixo (T-14), e compara o documento inteiro (T-06, T-24)
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThatJson(given(api).get("/contas/{id}", id).asString())
                        .isEqualTo(Esperados.contaBloqueada(id, titular)));
    }
}
```

O que o exemplo mostra:

- **Rastreabilidade sem código extra** (T-19): `@Tag` com a chave da história e o ID do CA no começo do `@DisplayName`. Regras, riscos e técnica ficam no plano.
- **Massa própria:** o teste cria o que usa, com identificador único, e não depende de dado fixo do ambiente. A factory (`Contas`) e a fábrica de esperados (`Esperados`) são suporte do projeto (T-03, T-24).
- **Awaitility** em vez de espera fixa.
- **Documento inteiro numa asserção** (JsonUnit). O `id` entra no esperado, porque o teste o conhece. A data de atualização usa `${json-unit.matches:agora}` dentro do esperado, com o matcher registrado na classe base. O padrão completo está em [framework/conhecimento/exemplos/01-asercoes.md](../../framework/conhecimento/exemplos/01-asercoes.md).
- **Nenhum código de evidência** (T-20). A evidência pelo framework está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o projeto já usa uma ferramenta de evidência ou de relatório, o agente segue o padrão dela.

**Resultado da execução:** o relatório do JUnit (`build/test-results/test/` e `build/reports/tests/`). No CI, sai como artefato do `qa:api-test`.

## 4. CI: rodar depois do deploy em uat

**No `<componente>-api-test`**, inclua o template do projeto de teste:

```yaml
include:
  - project: '<grupo>/qa-framework'
    ref: 'v1.0.0-rc.1'
    file: '/framework/ci/qa-api-test.gitlab-ci.yml'

variables:
  QA_FRAMEWORK_REPO: 'https://<gitlab-da-empresa>/<grupo>/qa-framework.git'
  QA_FRAMEWORK_REF: 'v1.0.0-rc.1'
```

E cadastre em *Settings > CI/CD > Variables* do projeto as variáveis do `application-uat.yml` (`UAT_API_BASE_URL`, `UAT_KAFKA_BOOTSTRAP_SERVERS`...), **mascaradas** quando forem sensíveis.

| Job | O que faz | Quando roda |
|---|---|---|
| `qa-framework:check` | Arquivos do framework sem drift | Sempre |
| `qa:lint-testes` | Proibições da seção 6.9 | Sempre |
| `qa:api-test` | `./gradlew test -Pambiente=uat` (o ambiente vem de `QA_AMBIENTE`) | Disparo do componente, *Run pipeline* manual ou agendamento |

O job `qa:evidencias` da `arquivo/v1.0.0` saiu deste template: a evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). O `qa:api-test` guarda os relatórios do JUnit (`build/reports/tests/`) como artefato. Se o seu `.gitlab-ci.yml` sobrescrevia o `qa:evidencias`, apague o trecho.

**No componente**, depois do job de deploy em uat, dispare a suíte com o job oculto que já vem no template principal:

```yaml
qa:api-test-disparo:
  extends: .qa-api-test-disparo
  needs: [deploy-uat]                          # o nome do job de deploy do seu pipeline
  variables:
    QA_API_TEST_PROJETO: "<grupo>/conta-digital-api-test"
  rules:
    - if: $CI_COMMIT_BRANCH == $CI_DEFAULT_BRANCH
```

O disparo espera o resultado (`strategy: depend`): se a suíte de uat falhar, o pipeline do componente mostra a falha.

**Permissões:** quem dispara o pipeline do componente precisa poder rodar pipelines no `-api-test`. O projeto do framework precisa liberar o token de CI do grupo ([00](00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)). **Esse disparo nunca rodou num GitLab real:** é um dos testes do piloto.

## 5. Projeto que já existe (por exemplo, em TestNG)

1. Instale como no [01](01-primeiro-uso.md). Se o projeto for Gradle e você quiser o kit, use `--perfil projeto-de-teste`: como já há build, o esqueleto não é criado e nada do build muda.
2. **Nada é migrado.** O agente escreve os testes novos no estilo e no framework de teste que o projeto já usa, aplicando as regras (massa própria, sem espera fixa, asserção completa, `@Tag` da história).
3. **Kit opcional** (só Gradle): no `settings.gradle.kts`, `includeBuild(".qa/kit")` e o catálogo `qa`, como no [02, nível 1](02-componente-existente.md#nível-1-o-kit). Depois, se houver eventos, `testImplementation(qa.kit.kafka)`. O `EventStreamTestSupport` funciona no TestNG.
4. **CI:** inclua o `qa-api-test.gitlab-ci.yml`. Se o projeto já tem o job que roda a suíte, desligue o `qa:api-test` (`rules: [ { when: never } ]`).

## Checklist

- [ ] `.\gradlew.bat test` verde no ambiente `local` logo depois do `init`.
- [ ] `application-local.yml` com as portas do componente.
- [ ] Variáveis de uat cadastradas no projeto (mascaradas quando sensíveis).
- [ ] Template `qa-api-test` incluído e disparo ligado no componente.
- [ ] Primeiro deploy em uat disparou a suíte, e o relatório do JUnit saiu como artefato.
