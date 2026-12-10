# Referência

Tudo o que o framework oferece, peça por peça: como funciona, os riscos e o arquivo-fonte. Para **usar** o framework, comece pelo [guia rápido](../uso/00-guia-rapido.md) e pelos [guias de uso](../uso/README.md). Esta referência é para quem precisa saber o que acontece por dentro: o mantenedor, o QA que revisa o framework e o dev que quer entender um gate que falhou.

Versão descrita: **1.0.0-rc.1**. Em caso de dúvida, vale o código-fonte citado em cada página.

| Página | O que cobre |
|---|---|
| [Skills](skills.md) | As cinco skills: entrada, saída, o que leem, aprovações, tamanho e riscos |
| [Regras e verificações](regras-e-verificacoes.md) | Índice dos IDs N, T, RV, RS, PF, QL, CC e MAPA, com a fonte de cada família |
| [Kit](kit.md) | `kit-infra`, `kit-postgresql`, `kit-kafka` e `kit-kafka-tck`: anotações, modos de infra, providers e `EventStreamTestSupport` |
| [Ferramentas](ferramentas.md) | QaSync, QaBuild, test-lint, gate-plano, contracts, system-map, QaGuard e qa-bench |
| [Templates de CI](ci.md) | Cada job dos três templates, quando roda, o que bloqueia e as variáveis; o CI do próprio framework |
| [Perfis, build-logic, catálogo e packs](perfis-e-packs.md) | Esqueletos `api` e `projeto-de-teste`, convention plugins, `mutacaoAlterada`, catálogo de versões e os sete packs |

## Mapa rápido: de onde vem cada coisa

| No repositório do time | Vem de | Página |
|---|---|---|
| Bloco do `AGENTS.md` (e `CLAUDE.md`) | `framework/nucleo/nucleo.md` | [Regras](regras-e-verificacoes.md) |
| `.claude/rules/`, `.github/instructions/` | `framework/nucleo/regras/` | [Regras](regras-e-verificacoes.md) |
| `.claude/skills/`, `.github/skills/`, `.agents/skills/` | `framework/skills/`, `framework/conhecimento/`, `framework/packs/` | [Skills](skills.md), [Packs](perfis-e-packs.md#packs) |
| `.claude/agents/`, `.github/agents/`, `.codex/agents/` | `framework/extras/agentes/` | [Skills](skills.md#qa-revisao-suite) |
| `.qa/bin/QaSync.java` | `tools/qa-sync/QaSync.java` | [Ferramentas](ferramentas.md#qasync) |
| `.qa/bin/QaGuard.java` e a configuração do hook | `framework/extras/hooks/` | [Ferramentas](ferramentas.md#qaguard) |
| `.qa/kit/` | `framework/kit/` | [Kit](kit.md) |
| `.qa/build-logic/`, `.qa/qa.versions.toml` | `framework/build-logic/`, `framework/perfis/qa.versions.toml` | [Perfis](perfis-e-packs.md) |
| `.qa/local/` | Modelos de `dist/comum/local/`; depois, do time | [07](../uso/07-manter-e-atualizar.md) |
| `qa/historias/<CHAVE>.md`, `qa/contexto.md` | Gravados pela `qa-planejar` | [Skills](skills.md#qa-planejar) |
| `.qa/system-map/component.yaml` | Gravado pela `qa-mapa-sistema` | [docs/03](../03-mapa-do-sistema.md) |
| `include` no `.gitlab-ci.yml` | `framework/ci/` | [CI](ci.md) |

**Para manter e evoluir o código** (kit, build-logic, lint, contratos): o que cada peça resolve, como funciona por dentro, dívidas e suporte estão em [docs/qa-kit/](../qa-kit/README.md). O [ADR-0021](../adr/0021-kit-de-qualidade-separado.md) propõe levar esse código para um projeto separado.

Tudo o que vai para o time passa pelo `dist/`, gerado pelo [QaBuild](ferramentas.md#qabuild). As decisões estão nos [ADRs](../adr/README.md).

## Em espera

A evidência por teste (`kit-evidence`, `@QaEvidence`, `EvidenceRecorder`), as skills `qa-evidencias` e `qa-relatorio`, o job `qa:evidencias` e as regras EV estão guardados em [framework/em-espera/](../../framework/em-espera/README.md), fora do `dist/` ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Esta referência não os descreve.
