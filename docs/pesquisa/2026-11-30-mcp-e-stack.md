# Pesquisa: servidores MCP e stack de testes (30/11/2026)

> É a base dos ADRs [0006](../adr/0006-servidores-mcp.md), [0008](../adr/0008-testes-de-contrato.md), [0009](../adr/0009-kafka-em-testes.md), [0010](../adr/0010-testcontainers-e-embedded.md) e [0014](../adr/0014-baseline-de-stack.md). As versões abaixo são as publicadas em 30/11/2026. As versões exatas serão fixadas no version catalog da Fase 3.

## 1. Servidores MCP

| Servidor | Oficial? | Status | Hospedagem | Autenticação | O que interessa ao framework | Observações |
|---|---|---|---|---|---|---|
| **Atlassian Rovo MCP Server** (`https://mcp.atlassian.com/v2/mcp`) | Sim (Atlassian) | GA (badge do repositório oficial) | Remoto, **só Atlassian Cloud** | OAuth 2.1 (padrão). API token é opcional e precisa ser liberado pelo admin | `getJiraIssue`, `searchJiraIssuesUsingJql`, `getConfluenceContent`, `searchConfluence`. Também tem escrita (`createJiraIssue`, `createConfluenceContent`) | Respeita as permissões do usuário. O admin controla os domínios de clientes que podem conectar via OAuth e libera o acesso por grupo. Gera log de auditoria. As ferramentas "enriquecidas" consomem créditos Rovo. VS Code/Copilot e Copilot CLI aparecem na lista de clientes. **JetBrains não é citado**, mas qualquer cliente HTTP MCP funciona |
| **GitLab MCP server** (`https://<instância>/api/v4/mcp`) | Sim (GitLab) | GA desde a 19.5 (experimento na 18.3, beta na 18.6) | GitLab.com, Self-Managed, Dedicated | OAuth (escopo `mcp`) ou **PAT fine-grained**. PAT legado e tokens de projeto ou grupo recebem 403 | Pipelines, jobs (log), `get_artifact_file`, MRs, work items, `get_repository_file`, commits | Disponível desde o tier **Free** (desde a 19.2). O núcleo não exige GitLab Duo. Um admin precisa ligar "Allow access to the MCP server" na instância |
| **SmartBear MCP (Zephyr)** (`https://zephyr.mcp.smartbear.com/mcp` ou npm `@smartbear/mcp`) | Sim (SmartBear) | "Em desenvolvimento ativo", sem selo de GA | Remoto ou local (Node 20+) | Remoto: OAuth no navegador. Local: `ZEPHYR_API_TOKEN` | Casos de teste (criar, ler, atualizar), scripts **BDD/Gherkin**, steps (APPEND/OVERWRITE), ciclos, execuções, pastas | Usa a API do **Zephyr Scale Cloud**. Só funciona nos planos **Standard e Advanced** (o Essential não é suportado). **Não tem ferramenta de anexos** |

## 2. Ferramentas de contrato

| Ferramenta | Situação em 30/11/2026 | Pontos para a decisão |
|---|---|---|
| **Pact JVM** | 4.7.7 (nov). Java 17+, testado até a 27. Spec V4 com plugins. Módulos JUnit 5 | Tem message pacts (V3+). Kafka não é citado explicitamente. **Na verificação do provider, valores "inesperados" no JSON de resposta são ignorados**: só é checado o que o consumidor declarou. Sem broker, os pacts podem ser compartilhados por commit no repositório do provider ou por artefato de CI, mas a matriz de compatibilidade (can-i-deploy) e os resultados de verificação se perdem |
| **Spring Cloud Contract** | 5.0.3 / 4.3.4. **Em 06/07/2026 o Spring transferiu o projeto para o Stubborn.sh** e parou de mantê-lo. Ele sai dos próximos release trains, e o repositório foi arquivado em 07/07/2026 | O suporte a mensageria cita Camel, Spring Integration, Spring Cloud Stream e JMS. Kafka direto não é citado. Contratos e stubs podem ficar num repositório git (`git://…`, `stubsMode=REMOTE`) |
| **networknt json-schema-validator** | 3.0.9 (Jackson 3, Java 17+) e 2.0.4 (Jackson 2) | Drafts 4, 6, 7, 2019-09 e **2020-12**. Dialetos **OpenAPI 3.0 e 3.1**. **Desde o 2019-09, `format` só é asserção com `formatAssertionsEnabled`**. A validação de `date-time` ficou mais estrita. Breaking changes podem vir em versões minor |

## 3. Stack Java

| Item | Versão/situação | Impacto |
|---|---|---|
| Spring Boot | **4.2.0** é a atual. Também há 4.1.3, 4.0.10 e 3.5.16. Exige Java 17+ (compatível até a 27), Gradle 8.14+ ou 9.x | **Jackson 3 é o padrão** (pacotes `tools.jackson.*`, bean `JsonMapper`). O Jackson 2 está deprecated. Os testes de serialização e de contrato precisam ser escritos para o Jackson 3. Os slices de teste agora vêm em artefatos modulares (ex.: `spring-boot-webmvc-test`) |
| Spring Boot + Testcontainers | `@ServiceConnection` e `spring-boot-testcontainers` continuam disponíveis | A doc recomenda containers gerenciados como beans do Spring, para não parar o container antes do contexto em cache |
| Testcontainers Java | **2.0.5** | A 2.0 removeu o JUnit 4. Os artefatos passaram a ter o prefixo `testcontainers-` (ex.: `testcontainers-kafka`) e os pacotes ficaram em `org.testcontainers.<módulo>` |
| Testcontainers Kafka | `org.testcontainers.kafka.KafkaContainer` (imagens `apache/kafka` ou `apache/kafka-native`) e `ConfluentKafkaContainer` (`cp-kafka` 7.4+) | `org.testcontainers.containers.KafkaContainer` está deprecated |
| Spring Kafka 4.2 (embedded) | `@EmbeddedKafka` **só com KRaft** (sem ZooKeeper desde a 4.0) | `spring.embedded.kafka.brokers.property` já aponta para `spring.kafka.bootstrap-servers` |
| zonky embedded-postgres | 2.2.2. PostgreSQL 14 por padrão, outras versões via BOM. Darwin, Windows, Linux, Alpine | Os binários vêm como artefatos Maven por plataforma. **No Windows pode exigir o Visual C++ 2013 Redistributable**, que pede admin para instalar |
| flapdoodle embed mongo spring | `de.flapdoodle.embed.mongo.spring4x` 4.24.0 | **Baixa o binário do `mongod` na primeira execução**. Precisa de rota ou espelho através do proxy corporativo |
| embedded-redis (codemonstur) | 1.5.0 | No Windows, só com o Redis 5.0.14 (antigo). Linux e macOS exigem OpenSSL 3 |
| Oracle | Não há opção embedded fiel | Só via container |
| gradle-pitest-plugin | 1.19.0 (`info.solidsoft.pitest`), com `junit5PluginVersion` | **A compatibilidade com o Gradle 9 não está documentada.** Validar na Fase 3 |
| PIT análise incremental | Experimental (`historyInputLocation`/`historyOutputLocation`) | **Só reaproveita resultados de código não alterado. Não restringe a mutação ao código alterado.** Para isso é preciso calcular os `targetClasses` a partir do `git diff` |
| JsonUnit | 6.4.0 (`json-unit-assertj`) | `whenIgnoringPaths(...)`, placeholders `${json-unit.ignore}`, `${json-unit.any-number}`, `${json-unit.regex}` etc. |
| Gradle | **9.9.3** (27/11/2026) | O Kotlin DSL é o padrão do `gradle init` desde a 8.2 |

## Fontes

- Atlassian: [getting started](https://support.atlassian.com/atlassian-rovo-mcp-server/docs/getting-started-with-the-atlassian-remote-mcp-server/), [supported tools](https://support.atlassian.com/atlassian-rovo-mcp-server/docs/supported-tools/), [segurança](https://support.atlassian.com/security-and-access-policies/docs/understand-atlassian-rovo-mcp-server/), [repositório](https://github.com/atlassian/atlassian-mcp-server)
- GitLab: [MCP server](https://docs.gitlab.com/user/gitlab_duo/model_context_protocol/mcp_server/), [tools](https://docs.gitlab.com/user/gitlab_duo/model_context_protocol/mcp_server_tools/)
- SmartBear: [SmartBear MCP](https://developer.smartbear.com/smartbear-mcp), [Zephyr integration](https://developer.smartbear.com/smartbear-mcp/docs/zephyr-integration), [blog (17/08/2026)](https://smartbear.com/blog/smartbear-mcp-server-zephyr/)
- Contrato: [pact-jvm](https://github.com/pact-foundation/pact-jvm), [sharing pacts](https://docs.pact.io/getting_started/sharing_pacts), [matching](https://docs.pact.io/getting_started/matching), [Spring Cloud Contract → Stubborn.sh (06/07/2026)](https://spring.io/blog/2026/07/06/spring-cloud-contract-transition-to-stubbornsh/), [SCC git storage](https://docs.spring.io/spring-cloud-contract/reference/howto/how-to-use-git-as-storage.html), [json-schema-validator](https://github.com/networknt/json-schema-validator)
- Stack: [Spring Boot](https://spring.io/projects/spring-boot), [Boot + Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html), [Boot JSON](https://docs.spring.io/spring-boot/reference/features/json.html), [Testcontainers releases](https://github.com/testcontainers/testcontainers-java/releases), [Testcontainers Kafka](https://java.testcontainers.org/modules/kafka/), [Spring Kafka testing](https://docs.spring.io/spring-kafka/reference/testing.html), [zonky](https://github.com/zonkyio/embedded-postgres), [flapdoodle spring](https://github.com/flapdoodle-oss/de.flapdoodle.embed.mongo.spring), [embedded-redis](https://github.com/codemonstur/embedded-redis), [gradle-pitest-plugin](https://github.com/szpak/gradle-pitest-plugin), [PIT incremental](https://pitest.org/quickstart/incremental_analysis/), [JsonUnit](https://github.com/lukas-krecan/JsonUnit), [Gradle releases](https://gradle.org/releases/)
