# 03. Componente que vai nascer

É o melhor caso: o framework entra **antes da primeira linha de código**, e a qualidade nasce junto. A diferença para um componente existente é que ainda não há código para analisar. Tudo parte das histórias e das definições técnicas do épico.

## 1. Criar o repositório com o perfil `api`

1. Crie o repositório vazio no GitLab, no grupo do time, e clone.
2. Na raiz dele:

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.1 --alvos copilot --packs java-spring,rest-api,kafka,postgresql --perfil api --componente conta-digital --pacote br.com.exemplo.conta
```

| Opção | Regra |
|---|---|
| `--componente` | Nome do componente em kebab-case minúsculo (vira o `rootProject.name`) |
| `--pacote` | Pacote Java base (vira o `group` e a pasta de `src/main/java`) |

3. Confira que o build passa:

```powershell
.\gradlew.bat check
```

O primeiro build baixa o Gradle e as dependências. Se a rede da empresa bloquear, veja [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

4. Comite tudo num MR, como no [01](01-primeiro-uso.md#commit-e-mr).

## 2. O que o esqueleto traz

| Arquivo | O que tem | De quem é |
|---|---|---|
| `settings.gradle.kts` | Liga `.qa/build-logic`, `.qa/kit` e o catálogo `qa` (`.qa/qa.versions.toml`). O repositório Maven é trocável por `qaMavenUrl` | **Time** (criado uma vez) |
| `build.gradle.kts` | Plugin `qa.spring-service` e as dependências de teste de cada camada, com comentários do que ligar (PostgreSQL, Kafka) | **Time** |
| `src/main/java/<pacote>/Aplicacao.java`, `src/main/resources/application.yml` | A aplicação Spring Boot vazia | **Time** |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | O wrapper do Gradle | **Time** |
| `.gitignore` | Build, IDE e a pasta `qa-evidences/` (resto da `arquivo/v1.0.0`; a evidência está em espera, [ADR-0017](../adr/0017-evidencia-em-espera.md)) | **Time** |
| `.qa/build-logic/` | Os plugins `qa.java-conventions` e `qa.spring-service` | **Framework** (o `update` atualiza) |
| `.qa/qa.versions.toml` | As versões das libs de teste: Spring Boot, RestAssured, JsonUnit, WireMock, PIT, kit | **Framework** |
| `.qa/kit/` | O kit de teste | **Framework** |

**O que o `qa.spring-service` faz:**

- Java 21 e Spring Boot com o BOM;
- os starters web, actuator, validation e jackson;
- os source sets:
  - `test` (unitário);
  - `integrationTest` (componente + infra);
  - `functionalTest` (caixa-preta pela API e pelos eventos, contrato do produtor);
  - `testFixtures` (builders e factories compartilhados);
- o `check` rodando as três camadas em ordem;
- a quarentena fora do `check`;
- a tarefa `mutacaoAlterada`.

**Personalize no seu `build.gradle.kts`**, nunca em `.qa/build-logic`. Exemplos: dependências do componente, ligar `qa.kit.postgresql` e `qa.kit.kafka`.

**Esqueleto criado só no `init`:** depois disso, ele é do time, e o `update` não mexe nele. Se o repositório já tiver build, o `init` não cria nada ([02](02-componente-existente.md)).

## 3. A ordem de trabalho num componente novo

| # | Passo | Por quê |
|---|---|---|
| 1 | **Mapa primeiro:** `/qa-mapa-sistema`, com as definições técnicas do épico: que APIs expõe, que tópicos publica e consome, de que entidades é dono, quem mais escreve nelas | O `component.yaml` existe **antes do código**. O validador já aponta riscos, como outro componente escrevendo a mesma entidade, enquanto mudar o desenho ainda é barato |
| 2 | **Contrato primeiro:** o OpenAPI em `contracts/` e os JSON Schemas dos eventos em `contracts/events/`, com o rigor do pack `rest-api` (decimais, datas, `null` × ausente, enums) | Consumidores e produtor trabalham em paralelo. O `qa:contratos` valida os exemplos, e o `qa:compat-contratos` protege as versões seguintes |
| 3 | **Projeto do ambiente integrado:** criar o `<componente>-api-test` ([04](04-projeto-de-teste-do-ambiente-integrado.md)) | Fica pronto para receber os cenários de uat quando o primeiro deploy acontecer |
| 4 | **Ciclo normal por história** ([guia rápido](00-guia-rapido.md), [06](06-ciclo-da-historia.md)) | O plano da primeira história já distribui os testes pelas camadas, e os testes nascem junto com o código. A primeira `qa-planejar` cria o `qa/contexto.md` do componente |

## 4. CI

Inclua o template como no [02, item 5](02-componente-existente.md#5-ligar-os-gates-de-ci). Num componente novo, **pode bloquear desde o primeiro dia**, porque não há código legado para acusar. A exceção é o `qa:mutacao`, que só avisa até a calibração do piloto.

## Checklist

- [ ] `.\gradlew.bat check` verde logo depois do `init`.
- [ ] `component.yaml` escrito a partir das definições técnicas.
- [ ] Contratos (OpenAPI e eventos) no repositório.
- [ ] `<componente>-api-test` criado.
- [ ] Template de CI incluído.
