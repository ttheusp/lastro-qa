# Briefing — Framework de QA assistido por IA

> **Como usar este arquivo:** coloque-o em `docs/00-briefing.md` no novo repositório. Ele é a fonte de contexto do projeto. Todo agente que trabalhar aqui deve lê-lo antes de começar e seguir a seção 2.

---

## 1. Propósito

Criar um **framework corporativo de QA assistido por IA** para uma instituição financeira. O objetivo é que os agentes de IA nas IDEs (GitHub Copilot hoje; Claude Code, Codex e outros no futuro) sigam os mesmos princípios, conhecimentos, padrões e preferências quando **planejam, criam, revisam e refatoram testes** e o código relacionado.

**Cenário:** muitos times estão reduzindo o papel do QA dedicado e passando para os devs a tarefa de planejar e testar. O framework precisa:

- **acelerar** o processo de qualidade;
- **manter o nível de confiança** que existe hoje com os testes feitos por QAs dedicados;
- fazer com que um dev sem formação em QA, usando o framework, chegue a um resultado equivalente ao de um QA experiente;
- ser **escalável**: piloto num time, depois a vertical, depois a empresa toda;
- se adequar à realidade, aos processos e às ferramentas da empresa.

**Foco inicial: back-end.** É o que todos os times têm em comum. Web e mobile ficam fora de escopo por enquanto.

**Mantenedores:** o autor do projeto (QA do time piloto) junto com o agente de IA.

---

## 2. Como trabalhar neste projeto (instruções ao agente)

1. Responda e escreva os artefatos em **português do Brasil**. Código e identificadores podem ficar em inglês.
2. Trabalhe **em fases** (seção 12). **Espere a aprovação do mantenedor entre as fases.**
3. Seja específico e prático: entregue **arquivos prontos para uso**, não explicações genéricas.
4. Quando houver trade-offs, apresente as opções, **recomende uma** e justifique.
5. Registre as decisões relevantes como **ADR** em `docs/adr/NNNN-titulo.md` (contexto, opções, decisão, consequências).
6. Declare suposições e lacunas. **Não invente** regras de negócio nem fatos sobre a empresa. Na dúvida, pergunte.
7. Os formatos de customização de agentes (instruções, skills, agents, prompt files, MCP) **mudam rápido**. Antes de decidir sobre eles, **consulte a documentação oficial atual** (GitHub Copilot, VS Code, JetBrains, Claude Code, Codex).
8. **Nada de dados, nomes de sistemas ou código internos reais.** A aplicação de referência é fictícia.
9. As decisões da seção 6 já foram tomadas com o mantenedor. Trate-as como requisitos. Se discordar de alguma, sinalize antes de mudar.

---

## 3. Contexto da empresa

| Tema | Situação |
|---|---|
| Domínio | Setor financeiro e regulado. Um time piloto. |
| Stack back-end | Predomina **Java + Spring**. Muitos microsserviços, Flink. **Projetos novos: Java 21 + Gradle.** |
| Dados e mensageria | MongoDB, Oracle, PostgreSQL, Databricks, Redis, **Kafka (eventos em JSON)**. |
| Front e mobile (fora de escopo) | React, Angular, Android e iOS nativos. |
| Ferramentas de teste em uso | JUnit, TestNG, Mockito, AssertJ, Awaitility, RestAssured, WireMock, infra embedded, validação de schema, k6, JMeter, Playwright, Cypress. Há bibliotecas internas (ex.: `<lib-kafka-interna>`, uma lib de integração com o Zephyr e uma lib de relatório baseada no Extent Report). |
| Requisitos | **Jira**. As histórias seguem um template com as seções **Regras** (políticas que o fluxo deve seguir), **Critérios de aceite** (comportamentos a observar, em **Gherkin/BDD**) e **Definições técnicas**. Documentação na **Wiki Atlassian (Confluence)**. |
| Gestão de testes | **Zephyr Scale**. Testes unitários normalmente não são cadastrados. |
| CI/CD | **GitLab CI** e Jenkins. Os runners têm Docker. |
| Ambientes | dev, uat, stress, prd. |
| Plataforma interna | **`<plataforma-interna>`**: centraliza a gestão de aplicações e componentes, Consul, Vault, bancos, recursos, rotas, tópicos Kafka, Kubernetes, Grafana etc. |
| Repositório do framework | GitLab corporativo. |
| IDEs | **Maioria IntelliJ**, alguns VS Code. |
| Agente de IA | **GitHub Copilot em modo agente** (pode mudar; o framework deve ser agnóstico). |
| MCP | Pode ser usado para integrar com Jira, GitLab e outras fontes de contexto. |
| Docker nas máquinas | Varia. Muitos devs não têm admin para instalar Docker, mas o uso deve crescer com o tempo. |
| Restrições | Nenhuma formal no momento. Os ambientes de teste **não mascaram dados**: as evidências mostram os valores reais usados. |

### Processo de entrega

Upstream → refinamento de negócio → refinamento técnico → desenvolvimento → code review → homologação → performance (quando necessário) → aceite → deploy. Existem DoR e DoD.

### Pirâmide atual, dividida por ambiente

- **Ambiente local:** todos os testes rodam sem serviços reais, dentro do projeto do componente.
- **Ambiente integrado:** testes com os componentes reais deployados (uat). Manuais e/ou automatizados, num **projeto separado do componente** (normalmente **um por componente**), disparados na pipeline do componente **depois do deploy em uat**.
- **E2E:** pode ter um projeto próprio ou ficar num projeto escolhido dentro do fluxo. **Essa decisão está em aberto.**

### Performance

Não roda na pipeline. Um centro especializado em performance faz esse trabalho. Mesmo assim, o QA sempre fica atento a criação de índices, tempo de resposta das APIs etc.

---

## 4. O papel do QA hoje: o que o framework precisa reproduzir

- **Upstream:** ajuda a definir comportamentos esperados, esclarece regras, analisa impactos e necessidades de mudança, levanta riscos e faz um esboço do plano de testes.
- **Refinamento:** ajuda o time a entender a entrega, refina requisitos funcionais e não funcionais, elimina ambiguidades e não deixa pontos em aberto. Traz para a discussão o que costuma ser esquecido: **concorrência, idempotência, índices, ordem de eventos Kafka**. Levanta os cenários a testar.
- **Camada local:** ajuda os devs a definir e revisar os cenários. Faz **code review da suite de testes**, olhando qualidade do código, cobertura e **performance da própria suite**.
- **Camada integrada:** faz testes manuais, exploratórios e automatizados.
- **Técnicas de teste:** sabe que **um critério de aceite pode virar N testes** quando aplica partição de equivalência, valor limite, tabela de decisão/verdade, transição de estados etc.
- **Visão sistêmica (o maior diferencial):** entende como o componente se relaciona com a cadeia de microsserviços e com o produto, e pensa nos impactos de como ele vai ser usado.
  > *Exemplo:* uma API atualiza um pagamento de forma síncrona e um consumidor Kafka de outro componente também atualiza o estado do mesmo pagamento. Isoladamente, os dois funcionam como especificado. O QA, que conhece o todo, aponta o risco de **sobrescrita, regressão de estado e concorrência** entre fluxos diferentes para o mesmo pagamento.
- **Evidências:** coleta evidências que **contam a história de negócio**. Elas mostram os efeitos finais e também os **estados intermediários** do fluxo.

---

## 5. Dores atuais

1. Prazos dificultam entregar já com testes automatizados.
2. Muitos testes concentrados no ambiente integrado, que tem alto custo de execução.
3. Devs olham para o **gate de cobertura**, não para a qualidade do teste.
4. Falta de padrão.
5. Testes do ambiente integrado **instáveis (flaky)**.
6. Testes locais de baixa qualidade e baixa confiança.
7. Código de teste pouco legível, poluído e mal organizado.
8. **Asserções pobres**, que validam um ou dois campos de um JSON de resposta grande.

---

## 6. Princípios já decididos

### 6.1 Escolha da camada

- **Shift-left:** eliminar cada risco na camada mais baixa em que ele aparece.
- **Exceção:** se o esforço de escrever e manter o teste for **parecido** em camadas diferentes (ex.: unitário × integrado × funcional), **prefira a camada mais alta**, porque a confiança sistêmica aumenta conforme se sobe.
- Deve haver testes em **todas as camadas**: unitário, integrado, funcional, contrato e E2E.
- **Cenário crítico para o negócio sempre tem teste E2E.**

### 6.2 Definição das camadas

| Camada | Onde roda | Definição | Observações |
|---|---|---|---|
| **Unitário** | Local | Uma classe ou função isolada, sem contexto Spring. Mocks só nas fronteiras. | Mockito. |
| **Integrado** | Local | O componente com a infra (banco, Kafka, Redis…) e as dependências HTTP simuladas (WireMock). Foca em persistência, mapeamentos, produção e consumo de eventos, concorrência. | **Testcontainers é o preferido. Embedded é a alternativa** para quem não tem Docker (ver 7.2). |
| **Funcional** | Local **e** integrado | O componente inteiro testado como caixa-preta, pela API e pelos eventos. | **Vai além dos critérios de aceite**: se os critérios forem simplistas ou genéricos, a cobertura fica medíocre. Alguns riscos só se eliminam no ambiente integrado, então também pode haver funcional lá. |
| **Contrato** | Local (produtor) e integrado | Compatibilidade entre produtor e consumidor, para **APIs REST e eventos Kafka (JSON)**. | No lado do **produtor**, pode ser validado localmente. Valida **o contrato inteiro, incluindo as particularidades de serialização** (formato de datas, `null` × ausente, enums, precisão decimal, nomes de campos etc.). |
| **Integração entre sistemas** | Integrado (uat) | O componente com os colaboradores reais deployados. | Projeto separado, um por componente, disparado depois do deploy em uat. |
| **E2E** | Integrado (uat) | A jornada de negócio passando por vários componentes reais. | Obrigatório para os cenários críticos. Onde fica o projeto está em aberto. |

### 6.3 Técnicas de design de testes

Os workflows devem **derivar os casos de forma explícita** a partir das Regras e dos Critérios de aceite, aplicando e registrando a técnica usada:

- partição de equivalência;
- análise de valor limite;
- tabela de decisão / tabela verdade;
- transição de estados;
- pairwise / combinatória, quando houver muitas variáveis;
- testes negativos e de robustez;
- teste baseado em risco, para priorizar.

O resultado é: **um critério de aceite → N cenários**, cada um ligado à técnica que o gerou.

### 6.4 Documentação no Zephyr Scale

- Escrita em **Gherkin**.
- **Regra de agrupamento:** variações que **cabem num teste parametrizado** na automação **e** têm **o mesmo resultado esperado** ficam num **único caso de teste, com test steps** para as variações.
  - Exemplo: o cenário "Criar tarefa com sucesso" tem os steps "criar como pendente" e "criar como rascunho".
- Se o resultado esperado for diferente, cada um vira um caso separado.
- O objetivo é não inflar a quantidade de testes, o que dificulta a gestão.
- Testes unitários normalmente não são cadastrados.

### 6.5 Rastreabilidade

Do começo ao fim: **História (Regra / Critério de aceite) → risco → técnica → caso de teste (Zephyr) → código do teste → evidência.** Toda Regra e todo Critério de aceite precisa estar coberto, ou explicitamente justificado.

### 6.6 Checklist de riscos sistêmicos (obrigatório na análise)

- Outros componentes ou fluxos que **leem ou escrevem a mesma entidade ou estado** (consultar o mapa do sistema, seção 9).
- Concorrência, condições de corrida, *lost update*, *locking* otimista ou pessimista.
- **Idempotência** (requisições repetidas, reentrega de eventos).
- **Ordem de eventos Kafka**, eventos duplicados, fora de ordem, reprocessamento, DLQ.
- **Regressão de estado** (máquina de estados que volta para trás) e transições inválidas.
- Retries, timeouts, falhas parciais, consistência eventual, compensação.
- Compatibilidade de contratos (evolução de schema, campos novos ou removidos).
- Impacto em consumidores *downstream* e em quem depende de *upstream*.

### 6.7 Atenção a performance (sem teste dedicado)

Checklist aplicado na análise e no code review:

- índices que as novas consultas precisam;
- tempo de resposta da API;
- consultas N+1;
- paginação;
- tamanho de payload;
- volume e ordenação;
- uso de cache.

Quando o risco for alto, **sinalize** que é preciso envolver o centro de performance.

### 6.8 Evidências

- São exigência de **auditoria**. Público: técnico **e** negócio.
- Hoje: relatório **HTML** (lib interna baseada no Extent Report), gerado como **artefato da pipeline**, baixado e anexado **manualmente** ao Zephyr. A lib interna de integração com o Zephyr ainda não sobe artefatos.
- O mantenedor está desenvolvendo **uma nova lib dedicada a evidências**.
- **Princípio:** a evidência conta a história de negócio. Mostra os dados de entrada, **cada passo**, os **estados intermediários** (ex.: o registro no banco depois do passo X, o evento publicado) e o resultado final. Os dados não são mascarados.

### 6.9 Qualidade do código de teste

Proibido:

- teste sem asserção, ou com asserção que sempre passa;
- **asserção parcial em resposta grande.** Compare o objeto ou JSON **inteiro** e ignore explicitamente só os campos dinâmicos;
- alterar o teste só para "fazer passar";
- `Thread.sleep` ou espera fixa (use Awaitility);
- dependência entre testes, ou ordem de execução importando;
- mock excessivo, ou mock do que está sendo testado;
- dados fixos que colidem entre execuções;
- teste ilegível: sem padrão AAA / Given-When-Then, nomes ruins, setup poluído.

Obrigatório:

- nomenclatura e organização padronizadas;
- construção de massa de dados via builders/fixtures;
- isolamento entre testes;
- foco em **eficácia** (mutation testing), não só em cobertura.

### 6.10 Garantias de confiança

- **Pontos de aprovação humana:** o plano e os cenários são aprovados **antes** da geração do código, e o code review da suite é feito por humano.
- O agente declara suposições, lacunas e perguntas abertas.
- Checklists de revisão que tanto um humano quanto um agente consigam aplicar.
- Quality gates no CI ligados ao framework.

> **Nota de 14/12/2026 ([ADR-0026](adr/0026-sem-templates-de-ci.md)):** o mantenedor tirou este requisito. O framework não distribui templates de CI; as mesmas verificações (plano aprovado, mapa do sistema, drift do framework) rodam na máquina, e pô-las no pipeline é decisão do time.

---

## 7. Stack do framework e da aplicação de referência

### 7.1 Já decidido

| Item | Decisão |
|---|---|
| Linguagem e build | **Java 21 + Gradle** (Kotlin DSL a confirmar). Use a versão estável mais recente do Spring Boot compatível; verifique antes. |
| Testes | **JUnit Jupiter** em todas as camadas, inclusive nos projetos de integração (substitui o TestNG nos novos projetos). |
| Asserções | **AssertJ**. Para JSON grande, **JsonUnit** (integração AssertJ), comparando o documento inteiro e ignorando campos dinâmicos. Para objetos, *recursive comparison* do AssertJ. |
| Espera assíncrona | **Awaitility**. |
| API | **RestAssured**. |
| Dublês | **Mockito** (unitário), **WireMock** (HTTP). |
| Infra em teste | **Testcontainers (preferido)** + **embedded como alternativa** (ver 7.2). |
| Projetos de integração | **Usar Spring** (injeção de dependência, configuração, conexão com Consul, Vault e bancos), porque os devs já conhecem. |
| Eficácia dos testes | **PIT (mutation testing)**, idealmente no código alterado (*incremental*). |

### 7.2 Requisito: Testcontainers com alternativa embedded

Muitos devs não têm Docker na máquina. Os runners de CI têm. Então o framework precisa garantir que **os mesmos testes integrados rodem com Testcontainers ou com embedded**, trocando só por configuração (ex.: profile do Spring, propriedade do Gradle ou detecção automática de Docker), **sem duplicar código de teste**. No CI, sempre Testcontainers. Documente as divergências conhecidas do embedded em relação ao real.

### 7.3 A decidir (Fase 1)

- **Contrato:** Pact × Spring Cloud Contract × validação por JSON Schema, para REST **e** eventos Kafka em JSON. Critérios: validar a serialização completa no lado do produtor localmente, funcionar entre times diferentes, curva de aprendizado e manutenção.
- **Kafka em testes:** Testcontainers Kafka + embedded (spring-kafka-test) como alternativa. Como usar a lib interna `<lib-kafka-interna>` nos exemplos, ou como encapsulá-la.
- **Evidências:** ver a decisão em aberto D3 (seção 13).

---

## 8. Arquitetura do framework: requisitos

1. **Agnóstico de agente.** O alvo principal é o **GitHub Copilot em modo agente, no IntelliJ (maioria) e no VS Code**. O projeto será **construído com Claude Code**. Codex e outros no futuro.
2. **Uma única fonte de verdade,** com **adaptadores** para o formato de cada agente.
   - Estado em nov/2026 (**confirmar na documentação atual**): o Copilot usa `.github/copilot-instructions.md`, `.github/instructions/*.instructions.md`, `AGENTS.md`, prompt files, custom agents e **Agent Skills** (padrão aberto agentskills.io, em `.github/skills/`, `.claude/skills/` ou `.agents/skills/`).
   - **O suporte no JetBrains é parcial** para prompt files, custom agents e skills. **O essencial precisa funcionar só com o arquivo de instruções do repositório**; skills e agents são um extra.
3. **Em camadas, com precedência clara:** princípios corporativos → padrões por tecnologia/domínio → regras específicas do repositório. Customização local sem quebrar o padrão corporativo.
4. **Modular e carregado sob demanda,** para não estourar o contexto dos agentes: instruções curtas e sempre presentes, e conhecimento detalhado em skills/referências.
5. **Distribuição pelo GitLab.** As skills e instruções gerenciadas pela organização dependem de uma organização no GitHub.com, então não se aplicam. É preciso um mecanismo de **template + sincronização** (ex.: script/CLI que copia ou atualiza os arquivos nos repositórios dos componentes, com versão).
6. **Versionado e governado:** semver, changelog, processo de contribuição, owners.
7. **MCP:** avaliar servidores MCP para **Jira/Confluence** (ler a história com Regras e Critérios de aceite), **GitLab** (MRs, pipelines, artefatos) e, se possível, **Zephyr Scale**. O framework deve funcionar **sem MCP** (o usuário cola o conteúdo) e ficar melhor com ele.
8. **Formato das instruções:** imperativas, testáveis e com exemplos bons e ruins tirados da aplicação de referência.

---

## 9. Mapa do sistema (novo, a propor)

**Problema:** o agente só enxerga o repositório em que está. A visão sistêmica do QA (seção 4) não está escrita em lugar nenhum. Hoje não existe documentação de quem lê e escreve cada entidade e tópico.

**Objetivo:** propor um formato **fácil de criar e manter** que descreva, por domínio:

- componentes e suas responsabilidades;
- entidades e estados: **quem lê, quem escreve**, máquina de estados;
- APIs expostas e consumidas;
- tópicos Kafka: produtores, consumidores, chave de particionamento, garantias de ordem;
- bancos e stores por componente;
- fluxos e jornadas críticas de negócio.

**Requisitos:**

- texto versionado (ex.: YAML/Markdown com schema), revisável em MR;
- validável automaticamente;
- renderizável como diagrama (ex.: Mermaid);
- de preferência, com **geração parcial automática** a partir do código ou das configurações (tópicos, repositórios, clients HTTP) para reduzir o custo de manutenção;
- os workflows de análise de risco **consultam o mapa** para aplicar o checklist 6.6.

A aplicação de referência deve trazer o mapa do seu próprio domínio como exemplo.

---

## 10. Aplicação de referência

**Para que serve:**

- (a) exemplo canônico de cada padrão do framework;
- (b) ambiente para **validar os workflows** antes de levá-los aos times;
- (c) benchmark para comparar a saída dos agentes, com e sem o framework.

**Domínio proposto (fictício):** **pagamentos com consentimento**, inspirado no Open Finance, simplificado. Deve ter de propósito:

- **mais de um componente** (ex.: consentimentos, iniciação/API de pagamentos, processador de status via Kafka), para simular a cadeia de microsserviços;
- **uma API síncrona e um consumidor Kafka atualizando o estado do mesmo pagamento**, reproduzindo o risco de sobrescrita, regressão de estado e concorrência da seção 4;
- **máquina de estados** de pagamento e de consentimento, com regras de expiração, limites, valores e datas, para dar material às técnicas da seção 6.3;
- **integração externa simulável** (ex.: um "arranjo/liquidação" fictício via HTTP);
- **banco de dados** (PostgreSQL ou MongoDB), com necessidade de índice;
- **eventos Kafka em JSON**, com contrato.

**Requisitos:**

- Java 21 + Gradle + Spring Boot.
- Sobe localmente com um comando (Docker Compose), simulando também o "ambiente integrado" (os vários componentes rodando juntos).
- **Histórias no formato Jira da empresa** (Regras / Critérios de aceite em Gherkin / Definições técnicas), com **algumas ambiguidades de propósito** para exercitar o workflow de análise de requisitos.
- Uma pasta de **"testes ruins"** e alguns **bugs plantados e documentados**, para exercitar os workflows de revisão e refatoração.
- **Projetos de teste separados** no modelo da empresa: testes locais dentro de cada componente, projeto de integração por componente e projeto E2E.
- Pipeline **GitLab CI** de exemplo, com os quality gates do framework. *(Nota de 14/12/2026, [ADR-0026](adr/0026-sem-templates-de-ci.md): o pipeline de exemplo fica só com o job de testes do time.)*
- **Os testes nascem dos workflows do framework** (Fase 4) e são revisados pelo mantenedor. Os aprovados viram os exemplos de referência.

---

## 11. Ciclo de qualidade que o framework cobre

Cada etapa vira um workflow (skill ou prompt) com entradas, passos, saída esperada, template e ponto de aprovação:

1. **Análise de requisitos:** ler a história (Regras, Critérios, Definições técnicas), apontar ambiguidades, lacunas e requisitos não funcionais esquecidos, e gerar perguntas para o refinamento.
2. **Análise sistêmica e de risco:** cruzar com o mapa do sistema, aplicar os checklists 6.6 e 6.7 e classificar por impacto × probabilidade.
3. **Estratégia e plano de testes:** distribuir os cenários pelas camadas seguindo 6.1 e 6.2, com justificativa.
4. **Design de casos:** aplicar as técnicas de 6.3, agrupar conforme 6.4 e escrever em Gherkin pronto para o Zephyr Scale.
5. **Automação por camada:** unitário, integrado, funcional, contrato, integração entre sistemas, E2E.
6. **Execução e evidências:** seguindo 6.8.
7. **Relatório:** para público técnico, de negócio e auditoria.
8. **Revisão da suite de testes:** checklist de 6.9, cobertura de requisitos, eficácia (mutação), performance da suite, flakiness.
9. **Refatoração** de testes existentes.

---

## 12. Fases e entregáveis

Espere a aprovação entre as fases.

- **Fase 1 – Arquitetura**
  - Pesquisar o estado atual dos formatos de customização dos agentes.
  - Arquitetura do framework: camadas, precedência, adaptadores, distribuição pelo GitLab, uso de MCP.
  - Estrutura de diretórios comentada do repositório (framework + aplicação de referência + projetos de teste).
  - Formato do mapa do sistema.
  - ADRs das decisões da seção 7.3 e da seção 13.
- **Fase 2 – Base de conhecimento:** princípios, padrões e checklists da seção 6, escritos como instruções para agentes, com exemplos bons e ruins.
- **Fase 3 – Aplicação de referência:**
  - histórias no formato da empresa;
  - mapa do sistema do domínio;
  - código dos componentes, **ainda sem testes**;
  - Docker Compose;
  - pasta de testes ruins e bugs plantados.
- **Fase 4 – Workflows e templates:** um por etapa da seção 11, **validados um a um na aplicação de referência**. Templates: plano de testes, caso de teste (Zephyr/Gherkin), relatório, checklist de revisão, registro de evidência.
- **Fase 5 – Adaptadores e validação multiagente:**
  - gerar os arquivos para Copilot (IntelliJ e VS Code), Claude Code e Codex;
  - rodar o mesmo workflow em cada um e comparar;
  - script de sincronização para os repositórios dos times.
- **Fase 6 – Adoção e medição:** plano do piloto num time, material de treinamento, métricas (seção 14) e plano de evolução para a vertical e depois para a empresa.

---

## 13. Decisões em aberto

| # | Decisão | Observação |
|---|---|---|
| D1 | Ferramenta de contrato (REST + Kafka JSON) | Ver 7.3. |
| D2 | Onde fica o E2E | Projeto próprio × projeto eleito do fluxo. |
| D3 | **Modelo de evidência** | Recomendação: o framework define **o que uma evidência deve conter** (passos, entradas, estados intermediários, saídas, metadados de rastreabilidade) como um **modelo/interface independente da biblioteca**. Os workflows ensinam o agente a registrar evidências por esse modelo. A nova lib do mantenedor o implementa, e enquanto ela não existe, os exemplos usam uma implementação simples. Assim, trocar de lib não muda as regras. A confirmar com o mantenedor. |
| D4 | Mecanismo de distribuição e sincronização pelo GitLab | Template, script/CLI, submódulo, pacote. |
| D5 | MCPs a adotar | Jira/Confluence, GitLab, Zephyr Scale. Avaliar disponibilidade e segurança. |
| D6 | Formato e ferramental do mapa do sistema | Seção 9. |
| D7 | Como lidar com Testcontainers × embedded | Seção 7.2. |
| D8 | Automatizar o envio das evidências ao Zephyr | Hoje é manual. Oportunidade futura, fora do escopo inicial. |

---

## 14. Métricas de sucesso (a refinar na Fase 6)

- Defeitos escapados para uat/prd.
- Percentual de histórias entregues **já com testes automatizados**.
- Lead time de planejamento e de automação dos testes.
- Cobertura de requisitos (Regras e Critérios cobertos).
- **Mutation score** nos testes locais.
- Taxa de testes flaky no ambiente integrado.
- Distribuição dos testes por camada: quanto do custo saiu do ambiente integrado para o local.
- Percepção de confiança do time (pesquisa curta).

---

## 15. Fora de escopo no momento

- Testes de front-end web e mobile.
- Testes de performance dedicados (continuam com o centro especializado; o framework cobre só o checklist 6.7).
- Integração automática de evidências com o Zephyr (D8).