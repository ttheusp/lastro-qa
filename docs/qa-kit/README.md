# qa-kit: o código de qualidade que não depende de IA

> **Situação.** Esta documentação descreve o código como ele está no lastro-qa **1.0.0-rc.1** (antiga 2.1.0; a API do kit é a mesma da `arquivo/v2.0.0`), antes da extração proposta no [ADR-0021](../adr/0021-kit-de-qualidade-separado.md). Os caminhos apontam para este repositório. Na etapa 3 do ADR, esta pasta vai para o repositório do qa-kit (nome provisório).
>
> **Para quem:** quem mantém, evolui e dá suporte ao kit. Quem só **usa** o kit encontra o "como usar" em [docs/referencia/kit.md](../referencia/kit.md).

## O que o kit resolve

Cada peça existe por causa de uma dor concreta do [briefing](../00-briefing.md). A tabela liga a dor à peça e diz o que a peça **esconde** do código de teste.

| Dor (briefing) | Peça | O que o teste deixa de saber |
|---|---|---|
| Muitos devs sem Docker; o CI tem Docker (7.2) | `InfraMode` + providers | Se a infra é um container ou um processo embedded |
| Duplicar teste para rodar com e sem Docker (7.2) | `@UsesInfra` | Como subir, onde fica, porta e credenciais da infra |
| Suíte lenta: cada classe sobe banco e broker (6.9, T-22) | Infra única por JVM + contexto Spring reaproveitado | Que outros testes usam a mesma infra |
| H2 e mocks de repositório dão falsa confiança (6.2) | Providers com o PostgreSQL de verdade (container ou binário real) | — |
| Timeout, retry e "a falha não some" nunca são testados (6.6) | `FalhaDeRede` (Toxiproxy) | Como injetar latência ou derrubar a conexão |
| `Thread.sleep` e testes de Kafka instáveis (5.5, 6.9) | `EventStreamTestSupport` | `KafkaConsumer`, *group id*, *offsets*, *polling* |
| Lib interna de Kafka diferente da pública (3, 7.3) | Porta de eventos + TCK | Qual cliente Kafka está por baixo |
| Evidência presa à lib de relatório (6.8, D3) | `EvidenceRecorder` + SPI + TCK (em espera) | Qual biblioteca grava e apresenta a evidência |
| Cobertura alta com teste fraco (5.3, 7.1) | `mutacaoAlterada` | Como rodar o PIT só no que mudou |
| Falta de padrão nos builds (5.4) | Convention plugins | Como montar source sets, tarefas e ordem das camadas |
| Proibições do 6.9 que uma ferramenta enxerga | `test-lint` | — (roda no CI, fora do teste) |
| Contrato quebrado sem ninguém perceber (6.2, ADR-0008) | `contracts` | — (roda no CI, fora do teste) |

## Mapa das peças

```mermaid
flowchart TB
    subgraph runtime["Em tempo de teste"]
        infra["kit-infra<br/>anotações, modo, SPI"]
        pg["kit-postgresql<br/>provider"]
        kafka["kit-kafka<br/>provider + porta de eventos"]
        tck["kit-kafka-tck<br/>contrato da porta"]
        ev["kit-evidence (em espera)<br/>porta + SPI + JUnit/TestNG"]
        evtck["kit-evidence-tck (em espera)"]
        pg --> infra
        kafka --> infra
        tck --> kafka
        evtck --> ev
    end
    subgraph build["Em tempo de build"]
        conv["qa.java-conventions"]
        spring["qa.spring-service"]
        mut["mutacaoAlterada (PIT)"]
        spring --> conv
        conv --> mut
    end
    subgraph ci["No CI (linha de comando)"]
        lint["test-lint"]
        contracts["contracts"]
    end
```

| Peça | Página | Código |
|---|---|---|
| `kit-infra`, `kit-postgresql`, `KafkaInfraProvider` | [01 – Infra de teste](01-infra.md) | [framework/kit/kit-infra](../../framework/kit/kit-infra), [kit-postgresql](../../framework/kit/kit-postgresql) |
| `EventStreamTestSupport`, `kit-kafka-tck` | [02 – Eventos](02-eventos.md) | [framework/kit/kit-kafka](../../framework/kit/kit-kafka), [kit-kafka-tck](../../framework/kit/kit-kafka-tck) |
| `kit-evidence` (em espera) | [03 – Evidência](03-evidencia.md) | [framework/em-espera/kit](../../framework/em-espera/kit) |
| Convention plugins, `mutacaoAlterada`, catálogo, perfis | [04 – Build e mutação](04-build-e-mutacao.md) | [framework/build-logic](../../framework/build-logic), [framework/perfis](../../framework/perfis) |
| `test-lint`, `contracts`, padrões da aplicação de referência | [05 – Lint, contratos e padrões candidatos](05-lint-contratos-e-padroes.md) | [tools/test-lint](../../tools/test-lint), [tools/contracts](../../tools/contracts) |
| Versionamento, roteiro, triagem de chamados | [06 – Evoluir e dar suporte](06-evoluir-e-dar-suporte.md) | — |

## As cinco ideias que atravessam o kit

Entender estas cinco ideias explica quase toda decisão do código. Quem evolui o kit deve preservá-las ou mudá-las num ADR.

### 1. O teste declara a necessidade, não o mecanismo

`@UsesInfra(POSTGRESQL)` diz *o que* o teste precisa. *Como* a infra sobe (container, binário embedded, proxy de falha) é decidido fora do teste, por configuração. Por isso o mesmo teste roda na máquina sem Docker e no CI, sem duplicação.

### 2. Porta, adaptador e TCK

Onde existe mais de uma implementação possível (cliente Kafka público × lib interna; gravador de evidência simples × biblioteca corporativa), o kit define uma **porta** (interface), uma **implementação pública** e um **TCK**: uma classe de teste abstrata que qualquer implementação estende. Passou no TCK, troca sem mudar nenhum teste. É o mecanismo que evita prender os times a um fornecedor.

```mermaid
flowchart LR
    teste["Código de teste"] --> porta["Porta<br/>(EventStreamTestSupport)"]
    porta -.->|implementada por| pub["Implementação pública<br/>(kafka-clients)"]
    porta -.->|implementada por| int["Adaptador da lib interna<br/>(overlay)"]
    tck["TCK<br/>(EventStreamTestSupportContract)"] -- "valida" --> pub
    tck -- "valida" --> int
```

### 3. Infra única por JVM, contexto Spring reaproveitado

Subir um PostgreSQL ou um Kafka custa segundos. O kit sobe **uma vez por processo de teste** e reaproveita. O customizador de contexto é um `record`, comparado pelos conjuntos de infra: classes com a mesma infra caem no **mesmo contexto Spring em cache**. Consequência que todo usuário precisa conhecer: os testes **compartilham** banco e broker, então IDs únicos e consultas filtradas pelo ID do teste são obrigatórios.

### 4. No CI, falhar alto; nunca trocar em silêncio

Na máquina do dev, sem Docker, o kit cai para embedded (`auto`). No CI (`CI=true`), **sempre** containers: sem Docker, falha na hora. O embedded nunca vira, sem ninguém ver, a prova oficial de um teste.

### 5. Publicar propriedades, não beans

O provider devolve só propriedades de conexão do Spring (`spring.datasource.url`, `spring.kafka.bootstrap-servers`…). Elas entram como a primeira fonte do `Environment`. O componente se configura como em produção, pelo `application.yml`, e o teste não depende de nenhum tipo de bean do kit.

## Glossário

| Termo | Significado aqui |
|---|---|
| **Modo** | `CONTAINERS` (Testcontainers) ou `EMBEDDED` (processo na própria JVM ou binário local). Resolvido uma vez por JVM |
| **Provider** | Classe que sobe uma infra num modo e devolve as propriedades de conexão (`InfraProvider`) |
| **Porta** | Interface que o teste usa no lugar de uma biblioteca concreta |
| **TCK** | *Technology Compatibility Kit*: testes abstratos que provam que uma implementação respeita a porta |
| **ContextCustomizer** | Ponto de extensão do Spring TestContext que altera o contexto antes de ele subir. Faz parte da chave de cache do contexto |
| **ServiceLoader** | Mecanismo do JDK que acha implementações registradas em `META-INF/services/<interface>` |
| **Toxiproxy** | Proxy TCP que injeta latência e corte de conexão; roda num container |
| **Divergência do embedded** | Comportamento em que o embedded difere da infra real ([packs/*/divergencias-embedded.md](../../framework/packs)) |

## Diagnóstico rápido

| Sintoma | Provável causa | Página |
|---|---|---|
| "Nenhum provider para KAFKA" | Falta o módulo do provider no classpath de teste | [01](01-infra.md#suporte) |
| "qa.infra.mode=containers, mas o Docker não está disponível" / "CI=true exige Testcontainers" | Docker ausente onde ele é obrigatório | [01](01-infra.md#suporte) |
| Teste passa na máquina e falha no CI | Divergência do embedded ou timeout apertado | [01](01-infra.md#suporte), [02](02-eventos.md#suporte) |
| Teste "some" do relatório | `@RequiresDocker` no modo embedded (pulado) | [01](01-infra.md#requiresdocker) |
| `awaitOne` recebe evento de outro teste | Predicado sem filtro pela chave do teste | [02](02-eventos.md#suporte) |
| Latência de um teste vaza para o seguinte | Falta `restaurar()` no `@AfterEach` | [01](01-infra.md#falhaderede) |
| `mutacaoAlterada` falha com erro de `git` | Base do diff fora do histórico (clone raso) | [04](04-build-e-mutacao.md#suporte) |
| Suíte ficou lenta de repente | Contextos Spring novos: `properties` diferentes, infra diferente ou falha de rede | [01](01-infra.md#contexto-em-cache) |
