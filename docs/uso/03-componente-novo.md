# 03. Componente que vai nascer

É o melhor caso: o framework entra **antes da primeira linha de código**, e a qualidade nasce junto. A diferença para um componente existente é que ainda não há código para analisar. Tudo parte das histórias e das definições técnicas do épico.

## 1. Criar o repositório: build do time + framework

O framework **não cria o build**: o esqueleto é o do time (o modelo de projeto Spring da empresa, ou o [Spring Initializr](https://start.spring.io/)).

1. Crie o repositório no GitLab, no grupo do time, clone e gere o projeto Spring Boot nele.
2. **Instale o framework de IA** (só as regras, skills e packs):

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.4 --alvos copilot --packs java-spring,rest-api,kafka,postgresql
```

3. Confira que o build passa:

```powershell
.\gradlew.bat check
```

Se a rede da empresa bloquear o download, veja [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

4. Comite tudo num MR, como no [01](01-primeiro-uso.md#commit-e-mr).

## 2. O que preparar no build para os testes

O agente usa o que o projeto já tem, e o pack `java-spring` diz o padrão quando o projeto ainda não tem suporte de teste. Vale deixar pronto:

| O que | Como |
|---|---|
| Camadas | `test` (unitário), `integrationTest` (componente + infra) e `functionalTest` (caixa-preta pela API e pelos eventos), com o `check` rodando as três em ordem |
| Dependências de teste | `spring-boot-starter-test`, `spring-boot-testcontainers`, os módulos do Testcontainers (`testcontainers-junit-jupiter`, `-postgresql`, `-kafka`) e, se houver API, RestAssured, JsonUnit, validador de JSON Schema e WireMock |
| Suporte | Os containers em campos estáticos e uma anotação por camada (`@ImportTestcontainers`), como descreve o pack `java-spring` |

Na primeira história que precisar de infra, o agente cria esse suporte, se você não o deixou pronto, com os dois modos: Testcontainers com Docker, embedded sem Docker (nunca H2), e containers sempre no CI. Como forçar cada modo e o que o embedded não reproduz: [05](05-testes-locais.md#2-a-infra-dos-testes-integrados). Num componente novo a exceção do [ADR-0010](../adr/0010-testcontainers-e-embedded.md) não se aplica: ela vale para suporte que já existe sem embedded.

A aplicação de referência, no repositório do framework, é um exemplo completo: [apoio-de-teste/](../../reference-app/apoio-de-teste/src/main/java/com/example/payments/apoio) (suporte) e [build-logic/](../../reference-app/build-logic) (camadas e mutação).

**Opcional:** o **qa-kit**, um projeto à parte, tem um esqueleto pronto (perfil `api`) e um suporte de teste próprio. Quem o adota segue o `perfis/README.md` do qa-kit e acrescenta o pack `qa-kit` em `--packs`.

## 3. A ordem de trabalho num componente novo

| # | Passo | Por quê |
|---|---|---|
| 1 | **Mapa primeiro:** `/qa-mapa-sistema`, com as definições técnicas do épico: que APIs expõe, que tópicos publica e consome, de que entidades é dono, quem mais escreve nelas | O `component.yaml` existe **antes do código**. O validador já aponta riscos, como outro componente escrevendo a mesma entidade, enquanto mudar o desenho ainda é barato |
| 2 | **Contrato primeiro:** o OpenAPI em `contracts/` e os JSON Schemas dos eventos em `contracts/events/`, com o rigor do pack `rest-api` (decimais, datas, `null` × ausente, enums) | Consumidores e produtor trabalham em paralelo. O framework não verifica os contratos automaticamente: revise-os com o rigor do pack |
| 3 | **Projeto do ambiente integrado:** criar o `<componente>-api-test` ([04](04-projeto-de-teste-do-ambiente-integrado.md)) | Fica pronto para receber os cenários de uat quando o primeiro deploy acontecer |
| 4 | **Ciclo normal por história** ([guia rápido](00-guia-rapido.md), [06](06-ciclo-da-historia.md)) | O plano da primeira história já distribui os testes pelas camadas, e os testes nascem junto com o código. A primeira `qa-planejar` cria o `qa/contexto.md` do componente |

## 4. CI

O framework não traz template de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). O plano aprovado, o mapa do sistema e o drift do framework se conferem na máquina ([05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)). **Os testes rodam num job do próprio time** (`./gradlew check` num runner com Docker e `CI=true`); o `app:testes` de [reference-app/.gitlab-ci.yml](../../reference-app/.gitlab-ci.yml) é um exemplo.

## Checklist

- [ ] `.\gradlew.bat check` verde logo depois do `init`.
- [ ] `component.yaml` escrito a partir das definições técnicas.
- [ ] Contratos (OpenAPI e eventos) no repositório.
- [ ] `<componente>-api-test` criado.
- [ ] Job de testes do time no pipeline.
