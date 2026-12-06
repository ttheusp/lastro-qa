# Estrutura de diretórios

> Status: **atualizado para a versão 2.0.0.** A seção 1 mostra a árvore real. Os nomes de pastas de conteúdo estão em português. Os nomes de código e de componentes estão em inglês (regra 1 do briefing).

## 1. Este repositório

Árvore conferida em 05/12/2026 (versão 2.0.0). Só as pastas principais.

```text
lastro-qa/
├── CLAUDE.md                         # Orienta quem CONSTRÓI o framework (não é distribuído)
├── README.md                         # Visão geral e como contribuir
├── CHANGELOG.md                      # Mudanças por versão semver (ADR-0004)
├── .gitlab-ci.yml                    # CI do próprio framework: testes das ferramentas, dist/ atualizado, kit
│
├── docs/
│   ├── 00-briefing.md                # Fonte de contexto (não editar sem o mantenedor)
│   ├── 01-arquitetura.md … 04-experiencia-do-dev.md
│   ├── adr/                          # Decisões: NNNN-titulo.md + README.md (índice e template)
│   ├── uso/                          # Guias de uso para os times (comece pelo 00-guia-rapido.md)
│   ├── referencia/                   # Referência técnica: kit, skills, regras, ferramentas, CI, perfis e packs
│   ├── exemplos/                     # Exemplo de evidência da 1.0.0 (formato em espera, ADR-0017)
│   └── pesquisa/                     # Registros datados de pesquisa (formatos, MCP, stack, execução headless)
│
├── framework/                        # ★ FONTE ÚNICA DE VERDADE (editar aqui, nunca em dist/)
│   ├── VERSAO                        # Versão do framework (2.0.0)
│   ├── nucleo/                       # N1 – núcleo corporativo
│   │   ├── nucleo.md                 #   Fonte do bloco sempre presente (vira o bloco do AGENTS.md)
│   │   └── regras/                   #   Regras com escopo por caminho (codigo-de-teste-java.md, T-01 a T-27)
│   ├── conhecimento/                 # Base detalhada, copiada para references/ das skills
│   │   ├── principios/               #   Escolha de camada, técnicas de design, rastreabilidade, Zephyr, garantias
│   │   ├── checklists/               #   Riscos sistêmicos (RS), performance (PF), revisão da suíte (RV)
│   │   └── exemplos/                 #   Exemplos bons e ruins (01 a 07), num domínio fictício de frete
│   ├── skills/                       # Workflows, já no formato Agent Skills
│   │   ├── qa-planejar/              #   SKILL.md + assets/ (historia-template.md, contexto-template.md)
│   │   ├── qa-automacao/
│   │   ├── qa-revisao-suite/
│   │   ├── qa-refatoracao-testes/
│   │   └── qa-mapa-sistema/          #   SKILL.md + assets/ + references/
│   ├── packs/                        # N2 – opt-in por repositório
│   │   ├── java-spring/              #   pack.yaml + padroes.md
│   │   ├── rest-api/
│   │   ├── kafka/                    #   inclui divergencias-embedded.md (ADR-0010)
│   │   ├── postgresql/               #   idem
│   │   ├── mongodb/                  #   idem
│   │   ├── redis/                    #   idem
│   │   └── oracle/
│   ├── perfis/                       # Esqueletos do init: api/ e projeto-de-teste/, mais o catálogo qa.versions.toml
│   ├── build-logic/                  # Plugins Gradle qa.java-conventions e qa.spring-service (vai para .qa/build-logic)
│   ├── schemas/                      # JSON Schema do mapa do sistema
│   ├── kit/                          # Código de suporte distribuído como fonte (included build Gradle)
│   │   ├── kit-infra/                #   @IntegrationTest, @FunctionalTest, @UsesInfra, @RequiresDocker, InfraMode, FalhaDeRede, SPI
│   │   ├── kit-postgresql/           #   Provider PostgreSQL: container × zonky embedded, falha de rede (Toxiproxy)
│   │   ├── kit-kafka/                #   Provider Kafka + EventStreamTestSupport (implementação pública)
│   │   └── kit-kafka-tck/            #   TCK da porta de eventos
│   ├── ci/                           # Templates GitLab CI: qa-framework, qa-api-test e qa-e2e
│   ├── extras/                       # Opcionais: agentes/qa-revisor.md e hooks/QaGuard.java
│   └── em-espera/                    # Fora da distribuição (ADR-0017): qa-evidencias, qa-relatorio,
│                                     #   kit-evidence, kit-evidence-tck, evidencias.md, evidence.schema.json
│
├── adapters/                         # Mapeamento fonte → formato nativo (ADR-0001/0003)
│   ├── copilot/mapping.yaml
│   ├── claude/mapping.yaml
│   └── codex/mapping.yaml
│
├── tools/                            # Ferramentas Java (projeto Gradle próprio, tools/settings.gradle.kts)
│   ├── qa-build/QaBuild.java         #   Gera dist/ a partir de framework/ + adapters/
│   ├── qa-sync/QaSync.java           #   CLI de sync (single-file, JDK 21, sem dependências)
│   ├── system-map/                   #   Validador, renderizador Mermaid, extrator ComponentFacts, jornadas E2E
│   ├── contracts/                    #   Exemplos de JSON Schema e compatibilidade com a última tag (CC)
│   ├── test-lint/                    #   Lint estático do código de teste (QL)
│   ├── evidence/                     #   gate-plano (ativo); check e matrix em espera (ADR-0017)
│   └── qa-bench/                     #   Bateria de validação das skills (ADR-0016)
│
├── dist/                             # ⚠ GERADO pelo QaBuild e versionado. Não editar à mão.
│   ├── VERSAO
│   ├── comum/                        #   Bloco do AGENTS.md, kit, build-logic, perfis, catálogo, QaSync, QaGuard, modelos da N3
│   ├── copilot/                      #   .github/instructions, .github/skills, extras (agents, hooks)
│   ├── claude/                       #   .claude/rules, .claude/skills, bloco do CLAUDE.md, extras
│   └── codex/                        #   .agents/skills, resumo das regras no AGENTS.md, extras
│
├── reference-app/                    # ★ APLICAÇÃO DE REFERÊNCIA fictícia (domínio de pagamentos)
│   ├── settings.gradle.kts           #   Multi-projeto Gradle (Kotlin DSL); kit por includeBuild("../framework/kit")
│   ├── gradle/libs.versions.toml     #   Version catalog (ADR-0014)
│   ├── build-logic/                  #   Convention plugins em Java
│   ├── docker-compose.yml, docker/   #   Sobe tudo ("ambiente integrado" simulado)
│   ├── scripts/smoke_test.py         #   Smoke test do Compose
│   ├── .gitlab-ci.yml                #   Pipeline de exemplo com os quality gates
│   ├── AGENTS.md, CLAUDE.md, .github/, .claude/   # Saída do sync (alvos copilot + claude), como num time real
│   ├── .qa/                          #   Manifesto (kit=nao), lock, bin/, local/
│   ├── historias/                    #   Histórias no formato Jira (PAG-100 a PAG-105)
│   ├── qa/historias/                 #   Planos de PAG-101 e PAG-103, no formato da 1.0.0 (pasta por história)
│   ├── qa/revisoes/                  #   Revisões de suíte
│   ├── system-map/payments/          #   Mapa do domínio (domain.yaml + mapa-gerado.md)
│   ├── components/
│   │   ├── consent-service/
│   │   ├── payment-initiation-service/
│   │   ├── payment-status-processor/
│   │   └── settlement-simulator/
│   │       # cada componente: src/main, src/test, src/integrationTest, src/functionalTest, src/testFixtures,
│   │       # contracts/ e .qa/system-map/component.yaml
│   ├── e2e-pagamentos/               #   Projeto E2E do domínio (ADR-0012)
│   └── testes-ruins/                 #   Testes ruins de propósito (compilam e passam), para a revisão
│
└── benchmark/                        # Fora da aplicação de referência DE PROPÓSITO
    ├── cenarios/                     #   Cenários da bateria (planejamento-PAG-101, 102, 105)
    ├── gabarito/                     #   Bugs plantados, ambiguidades e respostas esperadas (YAML + Markdown)
    └── pistas-permitidas.yaml        #   Termos do gabarito que podem aparecer no framework
```

O que a proposta da Fase 1 previa e **não existe**: `framework/templates/` (os templates ficam em `assets/` de cada skill), `framework/mcp/`, `maintainer/` (a skill de mantenedor `qa-complementar-framework` não foi criada) e os módulos `kit-mongodb` e `kit-redis` (os packs `mongodb` e `redis` trazem só conhecimento).

**Por que `benchmark/gabarito/` fica fora de `reference-app/`:** se o catálogo de bugs plantados estiver no mesmo workspace, o agente pode lê-lo e "achar" os bugs sem analisar nada. Isso invalida o objetivo (c) da seção 10.

## 2. Repositório de um componente depois do sync

Exemplo com os alvos `copilot` e `claude` e os packs `java-spring`, `kafka`, `postgresql` e `rest-api`:

```text
meu-componente/
├── AGENTS.md                         # Bloco <!-- qa-framework:begin/end --> (N1) + conteúdo do time (N3)
├── CLAUDE.md                         # @AGENTS.md + bloco gerenciado curto (só se o alvo claude estiver ativo)
├── .github/
│   └── instructions/
│       └── qa-codigo-de-teste-java.instructions.md   # gerenciado (applyTo: testes)
├── .claude/
│   ├── rules/qa-codigo-de-teste-java.md              # gerenciado (paths: testes)
│   └── skills/qa-*/                                  # gerenciado: as 5 skills. Com copilot + claude, o sync
│                                                     # não gera .github/skills: o Copilot lê daqui (ADR-0003)
├── .mcp.json                         # opcional (ADR-0006), sem segredos
├── .qa/
│   ├── qa-framework.properties       # Manifesto: versão, fontes, alvos, packs (editado pelo time)
│   ├── qa-framework.lock             # Versão aplicada + sha256 de cada arquivo gerenciado
│   ├── bin/QaSync.java               # gerenciado (com o extra hooks, também bin/QaGuard.java)
│   ├── kit/                          # gerenciado (included build). Não editar
│   ├── local/                        # N3: nunca sobrescrito pelo sync
│   │   ├── regras.md                 #   Convenções do time
│   │   └── excecoes.md               #   Exceções aos inegociáveis (motivo, escopo, aprovador, validade)
│   └── system-map/
│       ├── component.yaml            # N3: fragmento declarado pelo time
│       ├── component.generated.yaml  # gerado pelo extrator. Não editar
│       └── dominio/                  # gerenciado: snapshot agregado do domínio (somente leitura)
├── qa/
│   ├── contexto.md                   # Time: contexto vivo do componente (criado e mantido pela qa-planejar)
│   └── historias/<CHAVE>.md          # Time: um plano por história (análise, riscos, cenários, casos)
├── contracts/                        # OpenAPI e JSON Schemas que o componente PRODUZ (ADR-0008)
├── settings.gradle.kts               # includeBuild(".qa/kit")
└── .gitlab-ci.yml                    # include: template do framework na mesma tag
```

Exemplo do manifesto (`.qa/qa-framework.properties`):

```properties
# Versão do framework aplicada (tag semver)
versao=2.0.0
# Fontes, em ordem de composição (ADR-0005). URLs fictícias.
fonte.publico=https://gitlab.example.com/qa/framework-qa.git
# fonte.interno=https://gitlab.example.com/qa/framework-qa-interno.git
# Agentes-alvo: copilot, claude, codex
alvos=copilot,claude
# Packs N2
packs=java-spring,kafka,postgresql,rest-api
# Kit como included build (sim/nao)
kit=sim
# Modo de compatibilidade para plugins do Copilot sem suporte a AGENTS.md (ADR-0003)
copilot.instrucoes=agents-md
# Extras opcionais: agentes, hooks (vazio = nenhum)
extras=agentes
# Perfil do repositório: api, projeto-de-teste ou vazio
perfil=
```

O formato completo do manifesto está na [referência das ferramentas](referencia/ferramentas.md#qasync).

## 3. Convenções

- **Arquivo gerenciado:** a primeira linha é um cabeçalho do tipo `gerenciado pelo qa-framework vX.Y.Z — não edite; altere em .qa/local/`. O sync sobrescreve o arquivo e o `check` falha se ele for alterado.
- **Bloco gerenciado:** em arquivos compartilhados com o time (`AGENTS.md`, `CLAUDE.md`), só o trecho entre `<!-- qa-framework:begin -->` e `<!-- qa-framework:end -->` pertence ao framework.
- **Prefixo `qa-`:** em tudo o que o framework instala (skills, regras, agents), para não colidir com o que o time já tem.
