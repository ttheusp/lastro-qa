# ADRs: registro de decisões

Cada decisão relevante tem um arquivo `NNNN-titulo.md` (regra 5 do briefing).

**Status possíveis:** `Proposto` (aguardando o mantenedor), `Aceito`, `Rejeitado`, `Substituído por NNNN`, `Adiado`.

## Índice

| ADR | Decisão | Origem no briefing | Status |
|---|---|---|---|
| [0001](0001-fonte-unica-e-adaptadores.md) | Fonte única neutra + adaptadores que geram `dist/` por agente | 8.1, 8.2 | Proposto |
| [0002](0002-camadas-e-precedencia.md) | Três camadas (núcleo, packs, repositório), com precedência e inegociáveis | 8.3 | Proposto |
| [0003](0003-mapeamento-para-formatos-dos-agentes.md) | `AGENTS.md` como núcleo, skills como workflows, sem prompt files | 8.2, 8.4 | Proposto |
| [0004](0004-distribuicao-e-sincronizacao-gitlab.md) | CLI de sync em Java + tags semver + check no CI | 8.5, 8.6, D4 | Proposto |
| [0005](0005-complemento-interno-overlay.md) | Overlay interno + portas + TCK, produzido com o Copilot dentro da rede | 7.3, 2.8 | Proposto |
| [0006](0006-servidores-mcp.md) | MCPs oficiais: Atlassian Rovo, GitLab, SmartBear (Zephyr) | 8.7, D5 | Proposto |
| [0007](0007-mapa-do-sistema.md) | Mapa em YAML com schema, fragmento por componente + agregado por domínio | 9, D6 | Proposto |
| [0008](0008-testes-de-contrato.md) | Contrato por OpenAPI 3.1 e JSON Schema 2020-12, validado de forma estrita no produtor | 7.3, D1 | Proposto |
| [0009](0009-kafka-em-testes.md) | Kafka: Testcontainers + EmbeddedKafka atrás da porta `EventStreamTestSupport` | 7.3 | Proposto |
| [0010](0010-testcontainers-e-embedded.md) | `qa.infra.mode` com detecção de Docker, sem duplicar testes | 7.2, D7 | Proposto |
| [0011](0011-modelo-de-evidencia.md) | Modelo de evidência independente de biblioteca | 6.8, D3 | Em espera ([0017](0017-evidencia-em-espera.md)) |
| [0012](0012-localizacao-do-e2e.md) | Projeto E2E por domínio, disparado pelas jornadas do mapa | 6.2, D2 | Proposto |
| [0013](0013-envio-de-evidencias-ao-zephyr.md) | Envio automático ao Zephyr adiado, com pontos de extensão | D8 | Adiado |
| [0014](0014-baseline-de-stack.md) | Java 21, Gradle 9 com Kotlin DSL, Spring Boot 4.2 e versões das libs | 7.1 | Proposto |
| [0015](0015-artefatos-de-qa-e-aprovacao-do-plano.md) | Artefatos de QA em `qa/historias/` e aprovação do plano num MR de plano | 6.5, 6.8, 6.10 | Proposto; localização revista no [0018](0018-planejamento-em-uma-skill-e-contexto-vivo.md); rito substituído pelo [0022](0022-aprovacao-local-do-plano.md) |
| [0016](0016-validacao-continua-do-framework.md) | Validação contínua: bateria cega e repetida no modelo simples, gabarito em YAML, juiz independente e gate de regressão | 6.10, 10, 12 | Aceito |
| [0017](0017-evidencia-em-espera.md) | Evidência e relatório em espera; rastreabilidade por `@Tag` e `@DisplayName` | 6.8, D3 | Aceito |
| [0018](0018-planejamento-em-uma-skill-e-contexto-vivo.md) | Planejamento numa skill (`qa-planejar`), um arquivo por história e contexto vivo `qa/contexto.md` | 6.10, 8.4 | Aceito |
| [0019](0019-codigo-de-teste-enxuto.md) | Código de teste enxuto: bibliotecas consolidadas, esperado reutilizável, expectativa no stub, granularidade por camada | 6.9, 7.1 | Aceito |
| [0020](0020-redistribuicao-de-testes-entre-camadas.md) | Componente existente: `qa-inventario` (sem IA) + skill `qa-componente-existente` para diagnóstico, lacunas, perguntas e redistribuição dos testes de uat, com modelo por etapa e regra do Zephyr | 4, 5, 6.1, 6.4, 6.6, 14 | Aceito |
| [0021](0021-kit-de-qualidade-separado.md) | Código de qualidade sem IA (kit, build, lint, contratos) num projeto separado, o qa-kit; o lastro-qa fica independente dele, com um pack opcional que o conhece | 7.1, 7.2, 8.1, D3, D4, D7 | Aceito |
| [0022](0022-aprovacao-local-do-plano.md) | Plano aprovado pelo desenvolvedor na conversa, registrado no arquivo e levado no MR do código; substitui o MR de plano do 0015 | 6.10 | Aceito |
| [0024](0024-versionamento-antes-da-1-0.md) | Versões em RC (`1.0.0-rc.N`) no lastro-qa e no qa-kit até a 1.0.0 oficial; tags `v1.0.0` e `v2.0.0` arquivadas; `QaSync` com pré-release; nomes provisórios num lugar só | 8.6, D4 | Aceito |
| [0026](0026-sem-templates-de-ci.md) | O lastro-qa não distribui templates de CI: saem `framework/ci/` (gates do componente, disparo do `-api-test` e E2E); as mesmas verificações rodam na máquina com as ferramentas, e o pipeline é do time | 6.10, 10 | Aceito |

## Template

```markdown
# NNNN – Título

- **Status:** Proposto
- **Data:** AAAA-MM-DD
- **Origem:** seção do briefing / decisão em aberto

## Contexto
O problema, as restrições e os fatos que importam (com fonte).

## Opções
1. **Opção A:** prós / contras.
2. **Opção B:** prós / contras.

## Decisão
A opção escolhida e o porquê.

## Consequências
O que fica mais fácil, o que fica mais difícil e o que precisa ser feito.

## Suposições e pendências
O que não foi verificado e quando será.
```
