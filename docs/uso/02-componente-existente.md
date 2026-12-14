# 02. Componente que já existe

**Para quem:** um componente com código, testes e pipeline, em Gradle ou Maven, com JUnit ou TestNG.

**Princípio:** o framework entra sem quebrar nada. A instalação **não mexe no build**. O que já existe continua rodando, e o framework passa a valer para o código novo. As melhorias no código antigo chegam como sugestões da `qa-revisao-suite`.

## 1. O que muda e o que não muda

| Muda | Não muda |
|---|---|
| O Copilot passa a seguir o núcleo do framework e ganha as skills `qa-*` | O build, os testes existentes e o pipeline atual |
| Os planos e as análises vão para `qa/historias/<CHAVE>/` | TestNG continua TestNG. O agente revisa e estende sem migrar |
| O pipeline ganha os gates `qa:*` **quando o time incluir o template** (item 5) | Nada é obrigatório no build: o qa-kit e as convenções dele são opcionais (item 3) |

**Componente em Maven:** os arquivos do agente (núcleo, regras, skills) funcionam igual. Os plugins de build do qa-kit (convenções de camada, mutação no que mudou) são **só Gradle**. Os módulos de infra do qa-kit são artefatos Maven comuns (`qa.kit:qa-kit-*`) e entram por `<dependency>` (exemplo no `README.md` do qa-kit), mas a combinação com TestNG não foi validada. Registre a lacuna no piloto. Num projeto de uat Maven, o `QaSync init` não precisa de nada além do que está neste guia: ele não mexe no build.

## 2. Instalar

Siga o [01. Primeiro uso](01-primeiro-uso.md). O `init` instala só o framework de IA e **não mexe no build**:

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.2 --alvos copilot --packs java-spring,rest-api,kafka,postgresql
```

Se o componente adotar o qa-kit (item 3), acrescente o pack `qa-kit` em `--packs` (precisa do `java-spring`): ele ensina o agente a escrever com a API do qa-kit. **Só depois** de o build declarar a dependência: com o pack e sem a dependência no build, o agente pergunta antes de acrescentá-la.

Até a 1.0.0-rc.1 havia `--perfil`, que instalava `.qa/build-logic/` e o catálogo. Essas opções saíram: o código de build é do qa-kit e entra como dependência (abaixo). Quem vem da rc.1: [migração](07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).

## 3. Ligar o qa-kit e as convenções (opcional, em níveis)

Escolha o nível por módulo. Dá para começar no 0 e subir depois.

| Nível | O que ganha | O que muda no build |
|---|---|---|
| **0. Só o agente** | Núcleo, regras, skills. O agente escreve os testes na estrutura que o time já tem | Nada |
| **1. qa-kit** | Infra com Testcontainers × embedded (`@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`), `EventStreamTestSupport` (Kafka), falha de rede | O repositório de dependências e as dependências de teste |
| **2. Convenções** | Source sets `integrationTest` e `functionalTest`, `testFixtures`, `check` rodando unitário → integrado → funcional, quarentena fora do `check` e `mutacaoAlterada` (PIT só no que mudou) | Mais o plugin `qa.java-conventions` do qa-kit |

**Módulo com TestNG:** pare no nível 1. O nível 2 põe as tarefas de teste na JUnit Platform, e os testes TestNG deixam de rodar sem o motor TestNG da plataforma. Isso não foi validado. No TestNG, o `EventStreamTestSupport` funciona (é uma classe comum, sem dependência do motor de teste). O `@RequiresDocker` é uma condição da JUnit 5 e não tem efeito no TestNG. O `@UsesInfra` depende do Spring TestContext: com o suporte do Spring ao TestNG, não foi validado ([qa-kit](../referencia/kit.md)).

**Módulo que já tem `integrationTest` ou `functionalTest`** (de outro plugin ou script): confira os nomes antes do nível 2. O plugin cria esses source sets e falha se já existirem com outra configuração.

### Pré-requisito: o qa-kit publicado

O qa-kit é um projeto à parte. Enquanto não há repositório de artefatos corporativo, quem o usa publica os artefatos no `mavenLocal` da máquina, no repositório do qa-kit: `./gradlew publishToMavenLocal`. Com um repositório corporativo, informe o endereço no lugar do `mavenLocal` (`qaMavenUrl`, como nos perfis do qa-kit).

### Nível 1: as dependências do qa-kit

No `settings.gradle.kts`, acrescente o repositório (só o grupo `qa.kit` sai do `mavenLocal`):

```kotlin
dependencyResolutionManagement {
    repositories {
        mavenLocal { content { includeGroup("qa.kit") } }   // qa-kit 1.0.0-rc.N: só no mavenLocal
        mavenCentral()                                       // ou o repositório Maven da empresa
    }
}
```

No `build.gradle.kts` do módulo, só o que for usar (sem o plugin de convenções, os source sets são os do time: use a configuração que ele já tem, por exemplo `testImplementation` ou `integrationTestImplementation`):

```kotlin
dependencies {
    testImplementation("qa.kit:qa-kit-infra:1.0.0-rc.1")          // @IntegrationTest, @UsesInfra, qa.infra.mode
    testImplementation("qa.kit:qa-kit-postgresql:1.0.0-rc.1")     // PostgreSQL: Testcontainers × embedded
    testImplementation("qa.kit:qa-kit-kafka:1.0.0-rc.1")          // Kafka: EventStreamTestSupport
}
```

Se o time prefere centralizar a versão, copie `perfis/qa.versions.toml` do qa-kit para `gradle/qa.versions.toml` e declare-o como o catálogo `qa` (`versionCatalogs { create("qa") { from(files("gradle/qa.versions.toml")) } }`); o build passa a usar `qa.kit.infra` etc. Esse arquivo é do time depois de copiado.

A evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)).

### Nível 2: as convenções

No `settings.gradle.kts`, além do nível 1, o plugin também sai do `mavenLocal`:

```kotlin
pluginManagement {
    repositories {
        mavenLocal { content { includeGroupByRegex("qa\\..*") } }   // o plugin qa.java-conventions é do qa-kit (o marcador fica no grupo qa.java-conventions)
        mavenCentral()                                       // ou o repositório Maven da empresa
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    versionCatalogs {
        create("qa") { from(files("gradle/qa.versions.toml")) }   // o plugin lê as libs do PIT deste catálogo (copiado do qa-kit)
    }
}
```

No `build.gradle.kts` do módulo:

```kotlin
plugins {
    java
    id("qa.java-conventions") version "1.0.0-rc.1"   // integrationTest, functionalTest, testFixtures, mutacaoAlterada
}
```

**Não use `qa.spring-service` num componente existente.** Ele aplica o plugin do Spring Boot e os starters do perfil de componente novo, e entra em conflito com o build do time.

O caminho do plugin publicado foi conferido pelo qa-kit só num projeto novo gerado do perfil `api` (resolveu `qa.spring-service` do `mavenLocal`, 1 teste verde); **não foi exercitado num componente existente**. Os testes de 02/12/2026 desta seção foram feitos com o kit como *included build*, que não existe mais.

## 4. Mapa do sistema

O mapa diz quem mais lê e escreve as entidades e os tópicos do componente. É a base da análise de risco, que é o maior diferencial do QA (briefing, seção 4).

1. No chat: `/qa-mapa-sistema`. A skill lê o código e a configuração e propõe `.qa/system-map/component.yaml`, com o que ela não conseguiu confirmar marcado como lacuna.
2. Revise as lacunas com quem conhece o componente. Principalmente: **quem mais escreve na mesma entidade** e o controle de concorrência.
3. Comite num MR. Depois disso, o job `qa:mapa-sistema` acusa quando o código muda e o mapa não (regra MAPA-008).

O mapa real do domínio inteiro ainda não existe. No piloto, cada componente tem o seu fragmento, e a análise de risco cruza o que estiver disponível. Quando houver fragmentos de vários componentes, eles formam o mapa do domínio.

## 5. Ligar os gates de CI

No `.gitlab-ci.yml` do componente:

```yaml
include:
  - project: '<grupo>/qa-framework'
    ref: 'v1.0.0-rc.2'
    file: '/framework/ci/qa-framework.gitlab-ci.yml'

variables:
  QA_FRAMEWORK_REPO: 'https://<gitlab-da-empresa>/<grupo>/qa-framework.git'
  QA_FRAMEWORK_REF: 'v1.0.0-rc.2'
```

**Declare o `QA_FRAMEWORK_REF` sempre, igual ao `ref`.** O template traz um valor padrão, mas a variável deixa claro, no MR de atualização, que as ferramentas mudam junto com o template.

Para que o pipeline do componente consiga clonar o framework, o projeto do framework precisa liberar o token de CI do grupo ([00](00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)).

| Job | Gate | Bloqueia? |
|---|---|---|
| `qa-framework:check` | Arquivos do framework sem drift e na versão do manifesto | Sim |
| `qa:mapa-sistema` | Mapa válido e sem drift em relação ao código | Sim (sem mapa: só aviso) |
| `qa:plano-aprovado` | Teste com `@Tag("<CHAVE>")` só com `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`) aprovado na branch de destino | Sim (só em MR) |

**Lint, contratos, testes com containers e mutação** (`qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes`, `qa:mutacao`) **não estão mais neste template**: são do template de CI do qa-kit (`ci/qualidade.gitlab-ci.yml`), que se inclui ao lado, para quem adota o qa-kit. Quem vem da rc.1 e não incluir o template do qa-kit perde esses gates sem erro nenhum ([migração](07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2)).

O template não tem job de evidência: ela está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). O detalhe de cada job está na [referência de CI](../referencia/ci.md).

**No piloto, comece sem bloquear.** No seu `.gitlab-ci.yml`, a chave do job sobrescreve a do template:

```yaml
qa:plano-aprovado:   { allow_failure: true }
qa:mapa-sistema:     { allow_failure: true }
```

Tire o `allow_failure` de cada job quando o time estiver confortável com ele. O `qa-framework:check` pode bloquear desde o primeiro dia.

**Ajustes comuns:**

- **A aplicação não está na raiz:** `QA_APP_DIR: "caminho"`.
- **Os gates do qa-kit** (lint, contratos, testes, mutação) têm as próprias variáveis (`QA_TEST_SOURCES`, `QA_CONTRACT_SCHEMAS`, `QA_CONTRACT_DIRS`, `QA_TESTES: "false"` para o componente que já tem job de teste...), no cabeçalho do template do qa-kit.
- **A imagem de JDK é da empresa:** `QA_JDK_IMAGE`.

A lista completa de variáveis está no cabeçalho de [framework/ci/qa-framework.gitlab-ci.yml](../../framework/ci/qa-framework.gitlab-ci.yml).

## 6. Testes que já existem

- **Nada é migrado.** Se o time inclui o lint do qa-kit, ele pode apontar problemas nos testes antigos; com `allow_failure`, aparecem sem travar o MR.
- Para conhecer a saúde da suíte: `/qa-revisao-suite` numa pasta ou módulo. Ela devolve um relatório com severidade (bloqueante, importante, sugestão).
- **A maior parte dos testes está no uat** e o time quer descer, cobrir o que falta e confirmar comportamentos? Siga o [09. Tratar o passivo de testes](09-passivo-de-testes.md): inventário sem IA, diagnóstico por escopo com a `qa-componente-existente` e lotes.
- Para melhorar um teste antigo: `/qa-refatoracao-testes`, num MR separado. Ela refatora sem perder o que o teste verifica. Teste que codifica um comportamento duvidoso vira pergunta (`@Tag("a-confirmar")`), nunca "correção".
- Desvio consciente de um inegociável (por exemplo, uma espera fixa que ainda não dá para trocar): registre em `.qa/local/excecoes.md` e marque no código com `qa-excecao: EXC-n` ([07](07-manter-e-atualizar.md)).
- **Teste que expõe defeito fica no `check`, falhando** (T-28), mesmo que o projeto já tenha o costume de tirá-lo com uma tag. Para tirar, só com exceção aprovada por uma pessoa, na conversa, e registrada em `.qa/local/excecoes.md`. O agente propõe a linha e não a grava sozinho ([06](06-ciclo-da-historia.md#teste-que-expõe-um-defeito-t-28)). O costume do time vale para o que ele já marcou, não para o que o agente escreve.

## 7. Infra de teste: o que o agente faz

- **O projeto já tem suporte de teste** (classe base, inicializador, anotação): o agente o segue, como registrado em `qa/contexto.md`.
- **Não tem:** o agente cria um suporte pequeno, só com a infra que o componente usa, e registra no resumo. Os mesmos testes rodam com Testcontainers (com Docker) ou embedded (sem Docker, nunca H2), e o CI sempre usa containers ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)).
- **Exceção ([ADR-0010](../adr/0010-testcontainers-e-embedded.md)):** se o suporte do projeto já existe e não tem embedded, o agente **não o reescreve** por causa de uma história. Sem Docker, esses testes ficam para o CI, e o resumo registra a lacuna. Trocar o suporte é decisão do time, num MR próprio.

## Checklist

- [ ] MR "Adota qa-framework 1.0.0-rc.2" aceito.
- [ ] Pergunta de sanidade no Copilot ok ([01](01-primeiro-uso.md#3-conferir-na-ide)).
- [ ] Se o time adotou o qa-kit (opcional): nível do qa-kit e das convenções escolhido por módulo.
- [ ] `component.yaml` aprovado.
- [ ] Template de CI incluído, primeiro com `allow_failure`.
