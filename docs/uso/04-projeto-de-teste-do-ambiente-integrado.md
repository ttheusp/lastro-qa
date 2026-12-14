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

O framework **não cria o build**: o projeto de teste é um projeto Java comum do time. No repositório vazio `<componente>-api-test`:

1. **Instale o framework de IA** (regras, skills e packs):

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.4 --alvos copilot --packs java-spring,rest-api,kafka
```

Os packs são os do componente: eles trazem os padrões de API e de eventos que os testes usam.

2. **Crie o build** (Gradle ou Maven) com o que a tabela abaixo pede.

| O que | Para quê |
|---|---|
| Java 21, JUnit 5 (`spring-boot-starter-test` serve), AssertJ | Base dos testes |
| RestAssured, JsonUnit, validador de JSON Schema | API e contrato, comparando o JSON inteiro |
| Awaitility e o cliente Kafka | Esperar e ler eventos, sem espera fixa |
| Ambiente escolhido por parâmetro (`local`, `uat`), com os endereços vindos de variáveis em `uat` | **Nenhuma URL de ambiente nem segredo no repositório** |
| Quarentena fora da execução padrão | Teste instável não some em silêncio |

Os testes **nunca sobem a aplicação**: apontam para o componente já de pé. Um exemplo está na aplicação de referência, em [e2e-pagamentos/](../../reference-app/e2e-pagamentos) (ambiente por parâmetro e leitura de tópicos).

Como os testes não sobem a aplicação, aqui não há Testcontainers nem embedded: o modo de infra do [05](05-testes-locais.md#2-a-infra-dos-testes-integrados) é do componente. O que o agente faz sem suporte de infra também vale só lá ([02, item 6](02-componente-existente.md#6-infra-de-teste-o-que-o-agente-faz)).

**Opcional:** o **qa-kit** tem um esqueleto pronto para esse projeto (perfil `projeto-de-teste`; `perfis/README.md` do qa-kit).

3. Comite tudo num MR.

## 2. Rodar na máquina (ambiente local)

O ambiente `local` é o componente rodando na máquina do dev, com o `bootRun` do componente ou o docker compose do time. Ajuste a configuração do ambiente para as portas dele e rode:

```powershell
.\gradlew.bat test
```

**Contra o uat a partir da máquina:** só se a rede deixar a máquina alcançar o uat. Defina as variáveis na sessão e escolha o ambiente:

```powershell
$env:UAT_API_BASE_URL = "https://<endereco-do-componente-em-uat>"; $env:UAT_KAFKA_BOOTSTRAP_SERVERS = "<kafka-de-uat>:9092"; .\gradlew.bat test -Pambiente=uat
```

**Outro ambiente** (por exemplo, `dev`): acrescente a configuração dele com as mesmas chaves e escolha-o pelo parâmetro (`-Pambiente=dev`).

**Consul, Vault e bancos da empresa:** a configuração via Spring é o caminho (briefing, seção 7.1). A integração com a plataforma interna (`<plataforma-interna>`) é assunto do complemento interno ([00, lacunas](00-levar-para-a-empresa.md#o-que-ainda-não-existe-lacunas-conhecidas)). No piloto, registre em `.qa/local/regras.md` como o time obtém essas credenciais, e o agente segue.

## 3. Escrever os testes

1. **Abra os dois projetos no mesmo workspace do IntelliJ:** o componente e o `-api-test`. O plano aprovado da história fica no componente, em `qa/historias/<CHAVE>.md`.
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

**Resultado da execução:** o relatório do JUnit (`build/test-results/test/` e `build/reports/tests/`). No CI, guarde-o como artefato do job que roda a suíte.

## 4. CI: rodar depois do deploy em uat

O framework não traz template de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). O job é do time. O que ele precisa:

**No `<componente>-api-test`**, um job que rode a suíte contra o ambiente que já está de pé, sem Docker:

```yaml
api-test:
  image: eclipse-temurin:21-jdk                # ou a imagem de JDK 21 da empresa
  stage: test
  script:
    - ./gradlew test -Pambiente=uat --no-daemon
  rules:
    - if: $CI_PIPELINE_SOURCE == "pipeline" || $CI_PIPELINE_SOURCE == "trigger"
    - if: $CI_PIPELINE_SOURCE == "web" || $CI_PIPELINE_SOURCE == "schedule"
  artifacts:
    when: always
    reports:
      junit: [build/test-results/test/TEST-*.xml]
    paths: [build/reports/tests/]
```

E cadastre em *Settings > CI/CD > Variables* do projeto as variáveis do ambiente uat (`UAT_API_BASE_URL`, `UAT_KAFKA_BOOTSTRAP_SERVERS`...), **mascaradas** quando forem sensíveis.

Um push no `-api-test` não roda a suíte, de propósito: ela depende de um ambiente com a versão certa do componente.

**No componente**, depois do job de deploy em uat, dispare o pipeline do `-api-test` e espere o resultado:

```yaml
api-test-disparo:
  stage: deploy
  needs: [deploy-uat]                          # o nome do job de deploy do seu pipeline
  trigger:
    project: "<grupo>/conta-digital-api-test"
    strategy: depend
  rules:
    - if: $CI_COMMIT_BRANCH == $CI_DEFAULT_BRANCH
```

Com `strategy: depend`, se a suíte de uat falhar, o pipeline do componente mostra a falha.

A evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). O relatório do JUnit (`build/reports/tests/`) fica como artefato.

**Permissões:** quem dispara o pipeline do componente precisa poder rodar pipelines no `-api-test`. **Esses trechos são um ponto de partida e nunca rodaram num GitLab real.** Ajuste-os ao pipeline do time.

## 5. Projeto que já existe (por exemplo, em TestNG)

1. Instale como no [01](01-primeiro-uso.md). O projeto já tem build, e nada dele muda.
2. **Nada é migrado.** O agente escreve os testes novos no estilo e no framework de teste que o projeto já usa, aplicando as regras (massa própria, sem espera fixa, asserção completa, `@Tag` da história).
3. **CI:** se o projeto já tem o job que roda a suíte, ele continua. Se não tem, veja o item 4.

## Checklist

- [ ] `.\gradlew.bat test` verde no ambiente `local` logo depois de criar o build.
- [ ] Ambiente `local` com as portas do componente.
- [ ] Variáveis de uat cadastradas no projeto (mascaradas quando sensíveis).
- [ ] Job da suíte no `-api-test` e disparo ligado no componente.
- [ ] Primeiro deploy em uat disparou a suíte, e o relatório do JUnit saiu como artefato.
