# 03. Componente que vai nascer

É o melhor caso: o framework entra **antes da primeira linha de código**, e a qualidade nasce junto. A diferença para um componente existente é que ainda não há código para analisar. Tudo parte das histórias e das definições técnicas do épico.

## 1. Criar o repositório: framework + perfil `api` do qa-kit

O esqueleto de build **não vem mais do `QaSync`** (até a 1.0.0-rc.1 vinha, pela opção `--perfil`). Ele é o perfil `api` do **qa-kit**, que o time copia. São dois passos, e a ordem importa pouco.

1. Crie o repositório vazio no GitLab, no grupo do time, e clone.
2. **Instale o framework de IA** (só as regras, skills e packs; não cria build):

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.2 --alvos copilot --packs java-spring,rest-api,kafka,postgresql,qa-kit
```

O pack `qa-kit` entra porque o esqueleto abaixo já usa o qa-kit: ele ensina o agente a escrever com a API dele.

3. **Publique o qa-kit na sua máquina**, enquanto não há repositório de artefatos corporativo (no repositório do qa-kit):

```powershell
.\gradlew.bat publishToMavenLocal
```

4. **Copie o esqueleto** do perfil `api` do qa-kit para a raiz do repositório novo e troque os marcadores (passo a passo completo em `perfis/README.md` do qa-kit):

| O que | Como |
|---|---|
| Pasta do perfil | Copie o conteúdo de `perfis/api/` do qa-kit para a raiz do repositório |
| Catálogo de versões | Copie `perfis/qa.versions.toml` do qa-kit para `gradle/qa.versions.toml` |
| `{{componente}}` | Nome do componente em kebab-case minúsculo (vira o `rootProject.name`, e o `spring.application.name`) |
| `{{pacote}}` | Pacote Java base (vira o `group` e o `package`) |
| `__pacote__` | Nome das **pastas** em `src/**/java/`: o pacote com `/` no lugar de `.` |
| Wrapper do Gradle | O perfil **não** traz o wrapper: copie `gradlew`, `gradlew.bat` e `gradle/wrapper/` da raiz do qa-kit (ou rode `gradle wrapper` com um Gradle instalado) |

5. Confira que o build passa:

```powershell
.\gradlew.bat check
```

O primeiro build baixa o Gradle e as dependências. Se a rede da empresa bloquear, veja [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

6. Comite tudo num MR, como no [01](01-primeiro-uso.md#commit-e-mr).

## 2. O que o esqueleto traz

| Arquivo | O que tem | De quem é |
|---|---|---|
| `settings.gradle.kts` | O `mavenLocal` (ou o repositório da empresa, por `qaMavenUrl`) para o plugin e as dependências, e o catálogo `qa` (`gradle/qa.versions.toml`) | **Time** (copiado uma vez) |
| `build.gradle.kts` | Plugin `qa.spring-service` (do qa-kit, com a versão dele) e as dependências de teste de cada camada, com comentários do que ligar (PostgreSQL, Kafka) | **Time** |
| `src/main/java/<pacote>/Aplicacao.java`, `src/main/resources/application.yml` | A aplicação Spring Boot vazia | **Time** |
| `gradle/qa.versions.toml` | As versões das libs de teste: Spring Boot, RestAssured, JsonUnit, WireMock, PIT, qa-kit. Copiado do qa-kit | **Time** (depois de copiado) |
| `.gitignore` | Build e IDE | **Time** |

Nada disso é gerenciado nem atualizado pelo `QaSync`: o plugin `qa.spring-service` e as bibliotecas chegam como **dependências versionadas** (`id("qa.spring-service") version "1.0.0-rc.1"` e `qa.kit:qa-kit-*`), e atualizar é subir a versão no catálogo e no `build.gradle.kts` (os dois sobem juntos, diz o `perfis/README.md` do qa-kit).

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

**Personalize no seu `build.gradle.kts`.** Exemplos: dependências do componente, ligar `qa.kit.postgresql` e `qa.kit.kafka`.

**O esqueleto é do time desde que é copiado**; não há sincronização de volta. Repositório que já tem build não usa o perfil ([02](02-componente-existente.md)).

## 3. A ordem de trabalho num componente novo

| # | Passo | Por quê |
|---|---|---|
| 1 | **Mapa primeiro:** `/qa-mapa-sistema`, com as definições técnicas do épico: que APIs expõe, que tópicos publica e consome, de que entidades é dono, quem mais escreve nelas | O `component.yaml` existe **antes do código**. O validador já aponta riscos, como outro componente escrevendo a mesma entidade, enquanto mudar o desenho ainda é barato |
| 2 | **Contrato primeiro:** o OpenAPI em `contracts/` e os JSON Schemas dos eventos em `contracts/events/`, com o rigor do pack `rest-api` (decimais, datas, `null` × ausente, enums) | Consumidores e produtor trabalham em paralelo. O `qa:contratos` valida os exemplos, e o `qa:compat-contratos` protege as versões seguintes (os dois jobs são do template de CI do qa-kit) |
| 3 | **Projeto do ambiente integrado:** criar o `<componente>-api-test` ([04](04-projeto-de-teste-do-ambiente-integrado.md)) | Fica pronto para receber os cenários de uat quando o primeiro deploy acontecer |
| 4 | **Ciclo normal por história** ([guia rápido](00-guia-rapido.md), [06](06-ciclo-da-historia.md)) | O plano da primeira história já distribui os testes pelas camadas, e os testes nascem junto com o código. A primeira `qa-planejar` cria o `qa/contexto.md` do componente |

## 4. CI

Inclua o template do framework como no [02, item 5](02-componente-existente.md#5-ligar-os-gates-de-ci) **e o template de CI do qa-kit** (`ci/qualidade.gitlab-ci.yml` do repositório do qa-kit), que traz o lint, os contratos, os testes com containers e a mutação. Num componente novo, **pode bloquear desde o primeiro dia**, porque não há código legado para acusar. A exceção é o `qa:mutacao`, que só avisa até a calibração do piloto.

## Checklist

- [ ] `.\gradlew.bat check` verde logo depois do `init`.
- [ ] `component.yaml` escrito a partir das definições técnicas.
- [ ] Contratos (OpenAPI e eventos) no repositório.
- [ ] `<componente>-api-test` criado.
- [ ] Template de CI incluído.
