# 0010 – Testcontainers × embedded sem duplicar testes

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 7.2 e D7. Base: [pesquisa](../pesquisa/2026-11-30-mcp-e-stack.md)

## Contexto

- Muitos devs não têm Docker nem admin. Os runners de CI têm Docker.
- **Os mesmos testes** precisam rodar com Testcontainers ou com embedded, trocando só por configuração. No CI, sempre Testcontainers. As divergências do embedded precisam estar documentadas.
- Infra da empresa: PostgreSQL, MongoDB, Oracle, Redis e Kafka.
- Opções de embedded encontradas em 30/11/2026:
  - **PostgreSQL:** zonky embedded-postgres, com binários reais, Windows incluído. Pode exigir o VC++ 2013 Redistributable, que pede admin para instalar.
  - **MongoDB:** flapdoodle `spring4x`, que **baixa o `mongod`** na primeira execução e depende da rede ou do proxy.
  - **Kafka:** `@EmbeddedKafka` KRaft, no próprio JVM.
  - **Redis:** codemonstur embedded-redis, só Redis 5.0.14 no Windows, uma versão antiga.
  - **Oracle:** **sem opção embedded fiel.**

## Opções

1. **Dois conjuntos de testes** (um por modo): duplicação, que o briefing proíbe.
2. **Profiles do Spring por modo, escolhidos à mão:** cada dev precisa saber qual ativar, e é fácil o CI rodar no modo errado.
3. **Propriedade única `qa.infra.mode` com detecção automática e um meta-annotation do kit que registra a infra.**
4. **H2 ou fakes em memória:** dialeto e comportamento diferentes, o que dá falsa confiança. Descartado.

## Decisão

**Opção 3.**

- **`qa.infra.mode`:**

  | Valor | Comportamento |
  |---|---|
  | `auto` (padrão local) | Docker disponível → `containers`, senão `embedded` |
  | `containers` | Sempre Testcontainers |
  | `embedded` | Sempre embedded |

  - Fontes, em ordem: propriedade de sistema (o Gradle repassa `-Pqa.infra.mode=…`) e variável `QA_INFRA_MODE`.
  - **Se `CI=true`** (o GitLab define essa variável): o modo é forçado para `containers` e **falha logo** se não houver Docker. Nunca há fallback silencioso.
- **Mecanismo:**
  - `@IntegrationTest` (kit) compõe `@SpringBootTest` e uma `ContextCustomizerFactory` registrada pelo kit;
  - `@UsesInfra({POSTGRESQL, KAFKA})` declara o que o teste precisa;
  - cada infra tem um `ContainerProvider` e um `EmbeddedProvider` que **publicam só as propriedades de conexão do Spring** (`spring.datasource.*`, `spring.kafka.bootstrap-servers`, `spring.data.mongodb.uri`, `spring.data.redis.*`);
  - o teste nunca referencia o provider;
  - a infra é única por JVM (reutilizada entre classes), e o modo entra na chave de cache do contexto do Spring;
  - no modo `containers`, os containers são beans do Spring com `@ServiceConnection`, como a doc do Boot recomenda para contextos em cache;
  - o modo ativo é **registrado no log e nos metadados da evidência** ([ADR-0011](0011-modelo-de-evidencia.md)).
- **Por infra:**

  | Infra | Containers | Embedded | Observação |
  |---|---|---|---|
  | PostgreSQL | `postgres:<versão>` | zonky (mesma versão major via BOM) | Extensões e configuração podem divergir |
  | MongoDB | `mongo:<versão>` | flapdoodle | Precisa de espelho ou proxy para o download. Replica set e transações precisam de configuração explícita |
  | Kafka | `apache/kafka(-native)` | `@EmbeddedKafka` KRaft | Um broker só |
  | Redis | `redis:<versão>` | embedded-redis | Versão antiga no Windows. Comandos novos podem faltar |
  | Oracle | `gvenzl/oracle-free` ou similar | **Não há** | Testes marcados com `@RequiresDocker` são **pulados com aviso visível** no modo embedded e sempre rodam no CI |

- **Divergências documentadas** em `framework/packs/<infra>/divergencias-embedded.md`, com o que pode passar no embedded e falhar no real. Exemplos: injeção de falha de rede (Toxiproxy) só existe em `containers`; múltiplas partições com failover de líder não existe no embedded.
- **Distribuição:** o kit é código-fonte num *included build* `.qa/kit` (módulos `kit-postgresql`, `kit-kafka`…), porque não há artefatos ([ADR-0004](0004-distribuicao-e-sincronizacao-gitlab.md)). As dependências públicas (Testcontainers, zonky…) vêm do repositório Maven que os projetos já usam.

## Consequências

- Um único código de teste. O dev sem Docker roda quase tudo localmente, e o CI garante a fidelidade.
- O "passou no meu embedded, falhou no CI" vai acontecer de vez em quando. Por isso as divergências são documentadas e o modo aparece na evidência.
- Os testes que dependem de Oracle não rodam sem Docker. Isso é explícito, não silencioso.

> **Nota de 11/12/2026 (etapa 3 do [ADR-0021](0021-kit-de-qualidade-separado.md), lastro-qa 1.0.0-rc.2):** o código da infra de teste (`kit-infra`, `kit-postgresql`, o modo `auto`/`containers`/`embedded`) **mora no qa-kit**, consumido como `qa.kit:qa-kit-*`. A decisão de containers × embedded segue valendo. Ver [ADR-0021](0021-kit-de-qualidade-separado.md) e [docs/referencia/kit.md](../referencia/kit.md).
>
> **Nota de 13/12/2026 (pedido do mantenedor):** o requisito da seção 7.2 vale para o lastro-qa **sem** o qa-kit. O pack `java-spring` ensina o agente a criar um suporte pequeno com os dois modos, e a aplicação de referência o implementa (`reference-app/apoio-de-teste`, `-Pinfra=auto|containers|embedded`, `CI=true` força containers). Chegou a valer, em 12/12, "sem Docker o build falha": estava errado e saiu antes de qualquer distribuição. Uma exceção: se o projeto já tem um suporte de teste sem o modo embedded, o agente não o reescreve por causa de uma história; sem Docker, esses testes ficam para o CI e o resumo diz isso.

## Suposições e pendências

- [ ] O proxy corporativo permite baixar os binários do flapdoodle e do zonky (artefatos Maven)? Se não, será preciso um espelho interno, que é tarefa do overlay e da plataforma.
- [ ] O VC++ 2013 Redistributable está presente nas máquinas Windows dos devs?
- [ ] As versões de PostgreSQL, MongoDB, Redis e Oracle em produção, para alinhar as imagens.

## Atualização (01/12/2026, Fase 4, noite): falha de rede no kit

- Há uma porta `FalhaDeRede` no `kit-infra`, com `latencia`, `indisponivel` e `restaurar`, pedida com `@UsesInfra(falhaDeRede = ...)`.
- O `kit-postgresql` a implementa com Toxiproxy (Testcontainers 2.0.5, imagem `ghcr.io/shopify/toxiproxy:2.12.0`).
- No embedded, o contexto falha com a orientação de usar `@RequiresDocker`, que pula o teste com motivo visível.
- Teste do kit: latência e banco inacessível com recuperação em containers, pulados no embedded.
- **Kafka** ainda não tem: precisa de um listener anunciado pelo proxy. Entra quando um cenário aprovado pedir (ex.: CEN-35 da PAG-101, P-13).
- **HTTP** lento segue no WireMock.

