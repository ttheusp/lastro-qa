# Aplicação de referência: pagamentos com consentimento (fictícia)

Esta aplicação existe para três coisas (briefing, seção 10):

- ser o exemplo canônico dos padrões do framework;
- validar os workflows antes de levá-los aos times;
- servir de benchmark dos agentes.

> **Tudo aqui é fictício.** Os nomes, as regras e as integrações não representam nenhum sistema real.
>
> **Estado (Fase 3):** código **sem testes**. Os testes nascem dos workflows do framework na Fase 4 e são revisados pelo mantenedor.

## Componentes

| Componente | Porta | Responsabilidade | Infra |
|---|---|---|---|
| `consent-service` | 8081 | Consentimentos: criar, autorizar, rejeitar, revogar, expirar e consumir | PostgreSQL `consents`, consome `payments.status-changed.v1` |
| `payment-initiation-service` | 8082 | Pagamentos: criar (com `Idempotency-Key`), cancelar e consultar | PostgreSQL `payments`, HTTP para consent-service e settlement-simulator, produz `payments.status-changed.v1` |
| `payment-status-processor` | 8083 | Aplica o resultado da liquidação no pagamento | **Escreve no `payments` do initiation**, consome `settlement.result.v1`, produz `payments.status-changed.v1` |
| `settlement-simulator` | 8084 | Arranjo de liquidação simulado: aceita por HTTP e responde por Kafka | Produz `settlement.result.v1` |

Para entender o todo, veja o mapa do sistema: [system-map/payments/mapa-gerado.md](system-map/payments/mapa-gerado.md), gerado a partir dos YAML em `system-map/` e `components/*/.qa/system-map/`.

## Como rodar

Pré-requisitos: JDK 21 e Docker.

```bash
./gradlew build                      # compila tudo (Gradle 9.9.3 via wrapper)
./gradlew bootJar
docker compose up -d --build         # PostgreSQL 17.12, Kafka 4.4.0 (KRaft) e os 4 componentes
python -I scripts/smoke_test.py      # jornada JOR-001 + rejeição pelo arranjo
docker compose down -v               # derruba e apaga os dados
```

## Testes

```bash
./gradlew check                              # unitário → integrado → funcional
./gradlew check -PincluirBugsPlantados --continue   # inclui o teste de cada bug plantado (falham de propósito)
```

Os testes integrados e funcionais usam só bibliotecas públicas (Spring Boot, Testcontainers, cliente Kafka). O suporte é da própria aplicação, em [apoio-de-teste/](apoio-de-teste/src/main/java/com/example/payments/apoio):

| Classe | Para quê |
|---|---|
| `InfraDeTeste` | Os containers (PostgreSQL e Kafka) em campos estáticos: sobem uma vez por JVM |
| `@TesteIntegrado`, `@TesteFuncional` | A anotação de cada camada: `@SpringBootTest` com os containers |
| `EventosKafka` | Publica e lê tópicos: espera um evento, ou prova que nenhum saiu numa janela |

Sem Docker, essas classes **falham** ("Docker indisponível"): o build não fica verde sem ter testado. Para rodar só o resto de propósito, use `./gradlew check -PsemDocker`, que pula os integrados e funcionais e avisa no fim do build.

Regras do arranjo simulado, em `components/settlement-simulator/src/main/resources/application.yml`:

- valor terminado em `,99` → rejeitado (`INSUFFICIENT_FUNDS`);
- valor terminado em `,98` → rejeitado (`ACCOUNT_BLOCKED`);
- qualquer outro → liquidado depois de `SIMULATOR_RESULT_DELAY` (padrão 2s);
- `SIMULATOR_DUPLICATE_RESULTS=true` publica cada resultado duas vezes (reentrega).

## Estrutura

```text
reference-app/
├── apoio-de-teste/       # suporte dos testes: containers, anotações de camada e leitura de tópicos
├── build-logic/          # convention plugins (Java): qa.java-conventions, qa.spring-service
├── gradle/libs.versions.toml
├── components/<nome>/
│   ├── src/main/...      # código (sem testes nesta fase)
│   ├── contracts/        # OpenAPI 3.1 e JSON Schemas dos eventos que o componente PRODUZ
│   └── .qa/system-map/component.yaml
├── historias/            # histórias no formato Jira (Regras / CA em Gherkin / Definições técnicas)
├── system-map/           # mapa do domínio + diagramas gerados
├── testes-ruins/         # testes com problemas de propósito (para os workflows de revisão)
├── e2e-pagamentos/       # E2E do domínio (ADR-0012): jornadas do mapa, fora do check (ver o README dele)
├── payment-initiation-service-api-test/  # testes do payment-initiation-service em uat (Maven + TestNG), fora do check
├── docker/               # Dockerfile genérico e init do PostgreSQL
├── scripts/smoke_test.py
└── docker-compose.yml
```

O E2E do domínio está em `e2e-pagamentos/` ([README](e2e-pagamentos/README.md)). O `payment-initiation-service-api-test/` é um projeto de integração entre sistemas no formato mais comum nos times (Maven + TestNG, testes escritos antes do framework). Ele não roda aqui: depende de um ambiente uat, que a aplicação de referência não tem. Serve de entrada para o diagnóstico de componente existente (ADR-0020).

## Ferramentas do framework usadas aqui

```bash
# a partir da raiz do repositório, pasta tools/
./gradlew :system-map:run --args="render --out reference-app/system-map/payments/mapa-gerado.md reference-app/system-map reference-app/components"
./gradlew :evidence:run --args="check reference-app/components"            # evidências (regras EV) depois dos testes
./gradlew :evidence:run --args="matrix --plano reference-app/qa/historias/PAG-103/plano.md --out reference-app/qa/historias/PAG-103/matriz.md reference-app/components"
```

O lint dos testes (proibições 6.9) e a verificação automática de contratos não fazem parte do lastro-qa: o qa-kit (projeto à parte, opcional) os tem.

## Mutação só nas classes alteradas (PIT)

```bash
./gradlew :components:payment-initiation-service:mutacaoAlterada -Pqa.mutacao.base=origin/main   # classes alteradas no MR
./gradlew :components:payment-initiation-service:mutacaoAlterada -Pqa.mutacao.classes=com.example.payments.initiation.domain.Payment
./gradlew :components:payment-initiation-service:mutacaoAlterada -Pqa.mutacao.limite=60          # falha abaixo de 60%
```

Roda o PIT pela linha de comando contra os testes unitários do módulo (task do `build-logic`). O relatório fica em `build/reports/pitest/`. Usa o PIT pela linha de comando porque a única versão do `gradle-pitest-plugin` no Maven Central não aplica no Gradle 9.

## Pipeline (GitLab CI)

[.gitlab-ci.yml](.gitlab-ci.yml) inclui o template [framework/ci/qa-framework.gitlab-ci.yml](../framework/ci/qa-framework.gitlab-ci.yml) (`qa-framework:check`, mapa do sistema e plano aprovado no MR) e define o job `app:testes`, que roda o `check` com Docker-in-Docker. A tarefa `mutacaoAlterada` vem do `build-logic` da aplicação. Não testado num GitLab real.
