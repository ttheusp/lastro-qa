# Estrutura de diretórios

> Status: **proposta da Fase 1.** As pastas serão criadas conforme cada fase precisar delas. Os nomes de pastas de conteúdo estão em português. Os nomes de código e de componentes estão em inglês (regra 1 do briefing).

## 1. Este repositório

```text
framework-qa/
├── CLAUDE.md                         # Orienta quem CONSTRÓI o framework (não é distribuído)
├── README.md                         # Visão geral e como contribuir (Fase 5)
├── CHANGELOG.md                      # Mudanças por versão semver (ADR-0004)
├── .gitlab-ci.yml                    # CI do próprio framework: valida skills, schemas, dist/ atualizado
│
├── docs/
│   ├── 00-briefing.md                # Fonte de contexto (não editar sem o mantenedor)
│   ├── 01-arquitetura.md
│   ├── 02-estrutura-de-diretorios.md
│   ├── 03-mapa-do-sistema.md
│   ├── adr/                          # Decisões: NNNN-titulo.md + README.md (índice e template)
│   └── pesquisa/                     # Registros datados de pesquisa (formatos, MCP, stack)
│
├── framework/                        # ★ FONTE ÚNICA DE VERDADE (editar aqui, nunca em dist/)
│   ├── nucleo/                       # N1 – núcleo corporativo
│   │   ├── nucleo.md                 #   Fonte do bloco sempre presente (vira o bloco do AGENTS.md)
│   │   └── regras/                   #   Regras com escopo por caminho (ex.: codigo-de-teste-java.md)
│   ├── conhecimento/                 # Base detalhada (Fase 2), copiada para references/ das skills
│   │   ├── principios/               #   Camadas, shift-left, técnicas de design, rastreabilidade
│   │   ├── checklists/               #   Riscos sistêmicos (6.6), performance (6.7), revisão (6.9)
│   │   └── exemplos/                 #   Exemplos bons e ruins, tirados da aplicação de referência
│   ├── skills/                       # Workflows (Fase 4), já no formato Agent Skills
│   │   ├── qa-analise-requisitos/    #   SKILL.md + references/ + assets/ (templates)
│   │   ├── qa-analise-risco/
│   │   ├── qa-estrategia-testes/
│   │   ├── qa-design-casos/
│   │   ├── qa-automacao/
│   │   ├── qa-evidencias/
│   │   ├── qa-relatorio/
│   │   ├── qa-revisao-suite/
│   │   ├── qa-refatoracao-testes/
│   │   └── qa-mapa-sistema/
│   ├── packs/                        # N2 – opt-in por repositório
│   │   ├── java-spring/              #   pack.yaml + regras/ + conhecimento/
│   │   ├── kafka/
│   │   ├── rest-api/
│   │   ├── postgresql/               #   inclui divergencias-embedded.md (ADR-0010)
│   │   ├── mongodb/
│   │   ├── redis/
│   │   └── oracle/
│   ├── templates/                    # Plano de testes, caso Zephyr/Gherkin, relatório, checklist, evidência
│   ├── schemas/                      # JSON Schemas: mapa do sistema, evidência, manifesto, frontmatter
│   ├── kit/                          # Código de suporte distribuído como fonte (included build Gradle)
│   │   ├── settings.gradle.kts
│   │   ├── kit-core/                 #   @IntegrationTest, qa.infra.mode, portas, TCK
│   │   ├── kit-postgresql/           #   provider container + embedded
│   │   ├── kit-mongodb/
│   │   ├── kit-kafka/                #   EventStreamTestSupport (impl. pública) + provider
│   │   ├── kit-redis/
│   │   └── kit-evidence/             #   EvidenceRecorder simples (JSON + HTML) + extensão JUnit
│   ├── ci/                           # Templates GitLab CI para `include:` (check, gates, PIT incremental)
│   └── mcp/                          # Snippets de configuração MCP por agente
│
├── adapters/                         # Mapeamento fonte → formato nativo (ADR-0001/0003)
│   ├── copilot/mapping.yaml
│   ├── claude/mapping.yaml
│   └── codex/mapping.yaml
│
├── tools/                            # Ferramentas Java (projeto Gradle próprio)
│   ├── qa-build/                     #   Renderiza dist/ a partir de framework/ + adapters/
│   ├── qa-sync/QaSync.java           #   CLI de sync (single-file, JDK 21, sem dependências)
│   ├── system-map/                   #   Validador + gerador Mermaid (feito na Fase 3); extrator: pendente
│   └── contracts/                    #   Verificador de contrato de eventos (feito na Fase 3)
│
├── dist/                             # ⚠ GERADO pelo qa-build e versionado. Não editar à mão.
│   ├── copilot/                      #   Árvore pronta para copiar (AGENTS.md, .github/…)
│   ├── claude/                       #   CLAUDE.md, .claude/…
│   └── codex/                        #   AGENTS.md, .agents/…
│
├── maintainer/                       # Só para mantenedores, não distribuído aos times
│   └── skills/
│       └── qa-complementar-framework/  # Workflow para produzir o overlay interno (ADR-0005)
│
├── reference-app/                    # ★ APLICAÇÃO DE REFERÊNCIA fictícia (Fase 3)
│   ├── settings.gradle.kts           #   Multi-projeto Gradle (Kotlin DSL)
│   ├── gradle/libs.versions.toml     #   Version catalog (ADR-0014)
│   ├── build-logic/                  #   Convention plugins em Java (desvio DV-01 do plano noturno)
│   ├── docker-compose.yml            #   Sobe tudo ("ambiente integrado" simulado)
│   ├── docker/                       #   Dockerfile genérico + init do PostgreSQL
│   ├── scripts/smoke_test.py         #   Smoke test do Compose (jornada JOR-001)
│   ├── .gitlab-ci.yml                #   Pipeline de exemplo com os quality gates
│   ├── AGENTS.md, .github/, .claude/ #   Saída do sync (alvos copilot + claude), como num time real
│   ├── .qa/                          #   Manifesto, lock, kit, mapa (ver seção 2)
│   ├── historias/                    #   Histórias no formato Jira (Regras / CA Gherkin / Def. técnicas)
│   ├── system-map/                   #   Mapa do domínio "pagamentos" (domain.yaml + Mermaid gerado)
│   ├── components/
│   │   ├── consent-service/          #   Consentimentos (máquina de estados, expiração)
│   │   ├── payment-initiation-service/   # API síncrona de pagamentos (escreve Payment)
│   │   ├── payment-status-processor/ #   Consumidor Kafka (também escreve Payment: risco proposital)
│   │   └── settlement-simulator/     #   "Arranjo/liquidação" fictício via HTTP
│   │       # cada componente: src/main, src/test (unit), src/integrationTest (integrado), src/functionalTest (funcional/contrato),
│   │       # contracts/ (OpenAPI + JSON Schema de eventos), .qa/system-map/component.yaml
│   ├── integration-tests/            #   Um projeto por componente (ambiente integrado/uat), nome do CoE
│   │   ├── consent-service-api-test/
│   │   ├── payment-initiation-service-api-test/
│   │   └── payment-status-processor-api-test/   # consumidor Kafka: tratado como API (CoE)
│   ├── e2e-tests/                    #   Projeto E2E do domínio (ADR-0012)
│   └── testes-ruins/                 #   Testes ruins (módulo Gradle, compilam e passam), para os workflows de revisão
│
└── benchmark/                        # Fora da aplicação de referência DE PROPÓSITO
    ├── cenarios/                     #   Tarefas padronizadas para comparar agentes (com e sem framework)
    └── gabarito/                     #   Bugs plantados e respostas esperadas. Não pode ficar visível
                                      #   aos agentes durante o benchmark (o benchmark roda numa cópia
                                      #   de reference-app/ sem esta pasta)
```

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
│   └── skills/qa-*/                                  # gerenciado. Com copilot + claude, o Copilot
│                                                     # também lê daqui (ADR-0003)
├── .mcp.json                         # opcional (ADR-0006), sem segredos
├── .qa/
│   ├── qa-framework.properties       # Manifesto: versão, fontes, alvos, packs (editado pelo time)
│   ├── qa-framework.lock             # Versão aplicada + sha256 de cada arquivo gerenciado
│   ├── bin/QaSync.java               # gerenciado
│   ├── kit/                          # gerenciado (included build). Não editar
│   ├── local/                        # N3: nunca sobrescrito pelo sync
│   │   ├── regras.md                 #   Convenções do time
│   │   └── excecoes.md               #   Exceções aos inegociáveis (motivo, escopo, aprovador, validade)
│   └── system-map/
│       ├── component.yaml            # N3: fragmento declarado pelo time
│       ├── component.generated.yaml  # gerado pelo extrator. Não editar
│       └── dominio/                  # gerenciado: snapshot agregado do domínio (somente leitura)
├── contracts/                        # OpenAPI e JSON Schemas que o componente PRODUZ (ADR-0008)
├── settings.gradle.kts               # includeBuild(".qa/kit")
└── .gitlab-ci.yml                    # include: template do framework na mesma tag
```

Exemplo do manifesto (`.qa/qa-framework.properties`):

```properties
# Versão do framework aplicada (tag semver)
versao=1.0.0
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
```

## 3. Convenções

- **Arquivo gerenciado:** a primeira linha é um cabeçalho do tipo `gerenciado pelo qa-framework vX.Y.Z — não edite; altere em .qa/local/`. O sync sobrescreve o arquivo e o `check` falha se ele for alterado.
- **Bloco gerenciado:** em arquivos compartilhados com o time (`AGENTS.md`, `CLAUDE.md`), só o trecho entre `<!-- qa-framework:begin -->` e `<!-- qa-framework:end -->` pertence ao framework.
- **Prefixo `qa-`:** em tudo o que o framework instala (skills, regras, agents), para não colidir com o que o time já tem.
