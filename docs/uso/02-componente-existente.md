# 02. Componente que já existe

**Para quem:** um componente com código, testes e pipeline, em Gradle ou Maven, com JUnit ou TestNG.

**Princípio:** o framework entra sem quebrar nada. A instalação **não mexe no build**. O que já existe continua rodando, e o framework passa a valer para o código novo. As melhorias no código antigo chegam como sugestões da `qa-revisao-suite`.

## 1. O que muda e o que não muda

| Muda | Não muda |
|---|---|
| O Copilot passa a seguir o núcleo do framework e ganha as skills `qa-*` | O build, os testes existentes e o pipeline atual |
| Os planos e as análises vão para `qa/historias/<CHAVE>/` | TestNG continua TestNG. O agente revisa e estende sem migrar |
| O pipeline ganha os gates `qa:*` **quando o time incluir o template** (item 5) | Nada é obrigatório no build: o kit e as convenções são opcionais (item 3) |

**Componente em Maven:** os arquivos do agente (núcleo, regras, skills) funcionam igual. O kit e as convenções de build são **só Gradle** hoje: o kit vem como código-fonte (*included build*), e o Maven não tem equivalente. Instale com `--sem-kit` e registre a lacuna no piloto.

## 2. Instalar

Siga o [01. Primeiro uso](01-primeiro-uso.md). Para um componente **Gradle**, acrescente `--perfil api`:

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.1 --alvos copilot --packs java-spring,rest-api,kafka,postgresql --perfil api --componente <nome-do-componente> --pacote <pacote.base>
```

Como o repositório **já tem build**, o `init` não cria esqueleto nenhum e avisa:

> o repositório já tem build (...): o esqueleto do perfil api não foi criado e nada do build foi alterado.

O perfil serve para instalar também o `.qa/build-logic/` (convenções) e o `.qa/qa.versions.toml` (catálogo de versões), que o item 3 usa. Sem `--perfil`, vem só o kit.

## 3. Ligar o kit e as convenções (opcional, em níveis)

Escolha o nível por módulo. Dá para começar no 0 e subir depois.

| Nível | O que ganha | O que muda no build |
|---|---|---|
| **0. Só o agente** | Núcleo, regras, skills. O agente escreve os testes na estrutura que o time já tem | Nada |
| **1. Kit** | Infra com Testcontainers × embedded (`@IntegrationTest`, `@FunctionalTest`, `@UsesInfra`), `EventStreamTestSupport` (Kafka), falha de rede | `settings.gradle.kts` e as dependências de teste |
| **2. Convenções** | Source sets `integrationTest` e `functionalTest`, `testFixtures`, `check` rodando unitário → integrado → funcional, quarentena fora do `check` e `mutacaoAlterada` (PIT só no que mudou) | Mais o plugin `qa.java-conventions` |

**Módulo com TestNG:** pare no nível 1. O nível 2 põe as tarefas de teste na JUnit Platform, e os testes TestNG deixam de rodar sem o motor TestNG da plataforma. Isso não foi validado. No TestNG, o `EventStreamTestSupport` funciona (é uma classe comum, sem dependência do motor de teste). O `@RequiresDocker` é uma condição da JUnit 5 e não tem efeito no TestNG. O `@UsesInfra` depende do Spring TestContext: com o suporte do Spring ao TestNG, não foi validado ([referência do kit](../referencia/kit.md)).

**Módulo que já tem `integrationTest` ou `functionalTest`** (de outro plugin ou script): confira os nomes antes do nível 2. O plugin cria esses source sets e falha se já existirem com outra configuração.

### Nível 1: o kit

No `settings.gradle.kts`, acrescente:

```kotlin
includeBuild(".qa/kit")                       // qa-framework: kit de teste como fonte (gerenciado pelo QaSync)

dependencyResolutionManagement {
    versionCatalogs {
        create("qa") { from(files(".qa/qa.versions.toml")) }   // qa-framework: versões das libs de teste
    }
}
```

No `build.gradle.kts` do módulo, só o que for usar:

```kotlin
dependencies {
    testImplementation(qa.kit.infra)          // @IntegrationTest, @UsesInfra, qa.infra.mode
    testImplementation(qa.kit.postgresql)     // PostgreSQL: Testcontainers × embedded
    testImplementation(qa.kit.kafka)          // Kafka: EventStreamTestSupport
}
```

O `qa.kit.evidence` da `arquivo/v1.0.0` não existe mais no catálogo: a evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o build tinha essa linha, apague-a junto com o uso de `@QaEvidence` ([07, migração](07-manter-e-atualizar.md#vindo-de-antes-da-10)).

### Nível 2: as convenções

No `settings.gradle.kts`, além do nível 1:

```kotlin
pluginManagement {
    includeBuild(".qa/build-logic")          // qa-framework: convenções de teste (gerenciado pelo QaSync)
    repositories { mavenCentral() }          // ou o repositório Maven da empresa
}
```

No `build.gradle.kts` do módulo:

```kotlin
plugins {
    java
    id("qa.java-conventions")                 // integrationTest, functionalTest, testFixtures, mutacaoAlterada
}
```

**Não use `qa.spring-service` num componente existente.** Ele aplica o plugin do Spring Boot e os starters do perfil de componente novo, e entra em conflito com o build do time.

Esse caminho foi testado (02/12/2026) num componente Gradle existente com teste JUnit:

- o teste antigo continua rodando;
- a camada `integrationTest` passou a existir;
- o kit resolve;
- o `QaSync check` não acusa drift.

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
    ref: 'v1.0.0-rc.1'
    file: '/framework/ci/qa-framework.gitlab-ci.yml'

variables:
  QA_FRAMEWORK_REPO: 'https://<gitlab-da-empresa>/<grupo>/qa-framework.git'
  QA_FRAMEWORK_REF: 'v1.0.0-rc.1'
```

**Declare o `QA_FRAMEWORK_REF` sempre, igual ao `ref`.** O template traz um valor padrão, mas a variável deixa claro, no MR de atualização, que as ferramentas mudam junto com o template.

Para que o pipeline do componente consiga clonar o framework, o projeto do framework precisa liberar o token de CI do grupo ([00](00-levar-para-a-empresa.md#3-configurar-o-projeto-no-gitlab)).

| Job | Gate | Bloqueia? |
|---|---|---|
| `qa-framework:check` | Arquivos do framework sem drift e na versão do manifesto | Sim |
| `qa:lint-testes` | Proibições da seção 6.9 que uma ferramenta detecta (`Thread.sleep`, asserção que sempre passa, `@Disabled` sem motivo...) | Sim (ERRO) |
| `qa:mapa-sistema` | Mapa válido e sem drift em relação ao código | Sim (sem mapa: só aviso) |
| `qa:contratos` | Exemplos dos JSON Schemas dos eventos válidos | Sim |
| `qa:compat-contratos` | Contratos compatíveis com a última tag | Sim |
| `qa:testes` | `./gradlew check` com Testcontainers (Docker-in-Docker) | Sim |
| `qa:plano-aprovado` | Teste com `@Tag("<CHAVE>")` só com `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`) aprovado na branch de destino | Sim (só em MR) |
| `qa:mutacao` | PIT nas classes alteradas | Não (até calibrar no piloto) |

O job `qa:evidencias` da `arquivo/v1.0.0` saiu do template: a evidência está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o seu `.gitlab-ci.yml` sobrescrevia esse job, apague o trecho. O detalhe de cada job está na [referência de CI](../referencia/ci.md).

**No piloto, comece sem bloquear.** No seu `.gitlab-ci.yml`, a chave do job sobrescreve a do template:

```yaml
qa:lint-testes:      { allow_failure: true }
qa:plano-aprovado:   { allow_failure: true }
qa:compat-contratos: { allow_failure: true }
```

Tire o `allow_failure` de cada job quando o time estiver confortável com ele. O `qa-framework:check` pode bloquear desde o primeiro dia.

**Ajustes comuns:**

- **O componente já tem job de teste:** desligue o `qa:testes` com `qa:testes: { rules: [ { when: never } ] }`.
- **A aplicação não está na raiz:** `QA_APP_DIR: "caminho"`.
- **Os contratos ficam em outro lugar:** `QA_CONTRACT_SCHEMAS` e `QA_CONTRACT_DIRS`.
- **A imagem de JDK é da empresa:** `QA_JDK_IMAGE`.

A lista completa de variáveis está no cabeçalho de [framework/ci/qa-framework.gitlab-ci.yml](../../framework/ci/qa-framework.gitlab-ci.yml).

## 6. Testes que já existem

- **Nada é migrado.** O lint pode apontar problemas nos testes antigos. Com `allow_failure`, eles aparecem sem travar o MR.
- Para conhecer a saúde da suíte: `/qa-revisao-suite` numa pasta ou módulo. Ela devolve um relatório com severidade (bloqueante, importante, sugestão).
- **A maior parte dos testes está no uat** e o time quer descer, cobrir o que falta e confirmar comportamentos? Siga o [09. Tratar o passivo de testes](09-passivo-de-testes.md): inventário sem IA, diagnóstico por escopo com a `qa-componente-existente` e lotes.
- Para melhorar um teste antigo: `/qa-refatoracao-testes`, num MR separado. Ela refatora sem perder o que o teste verifica. Teste que codifica um comportamento duvidoso vira pergunta (`@Tag("a-confirmar")`), nunca "correção".
- Desvio consciente de um inegociável (por exemplo, uma espera fixa que ainda não dá para trocar): registre em `.qa/local/excecoes.md` e marque no código com `qa-excecao: EXC-n` ([07](07-manter-e-atualizar.md)).

## Checklist

- [ ] MR "Adota qa-framework 1.0.0-rc.1" aceito.
- [ ] Pergunta de sanidade no Copilot ok ([01](01-primeiro-uso.md#3-conferir-na-ide)).
- [ ] Nível do kit e das convenções escolhido por módulo.
- [ ] `component.yaml` aprovado.
- [ ] Template de CI incluído, primeiro com `allow_failure`.
