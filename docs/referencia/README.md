# Referência

Tudo o que o framework oferece, peça por peça: como funciona, os riscos e o arquivo-fonte. Para **usar** o framework, comece pelo [guia rápido](../uso/00-guia-rapido.md) e pelos [guias de uso](../uso/README.md). Esta referência é para quem precisa saber o que acontece por dentro: o mantenedor, o QA que revisa o framework e o dev que quer entender um gate que falhou.

Versão descrita: **1.0.0-rc.3**. Em caso de dúvida, vale o código-fonte citado em cada página.

| Página | O que cobre |
|---|---|
| [Skills](skills.md) | As cinco skills: entrada, saída, o que leem, aprovações, tamanho e riscos |
| [Regras e verificações](regras-e-verificacoes.md) | Índice dos IDs N, T, RV, RS, PF, QL, CC e MAPA, com a fonte de cada família |
| [qa-kit](kit.md) | Ponteiro: o código de qualidade (infra de teste, eventos, plugins, lint, contratos, perfis) saiu para o qa-kit na 1.0.0-rc.2; onde está a documentação dele e como o lastro-qa o conhece |
| [Ferramentas](ferramentas.md) | QaSync, QaBuild, QaInventario, gate-plano, system-map, QaGuard e qa-bench (o lint e os contratos são do qa-kit) |
| [Templates de CI](ci.md) | Cada job dos três templates, quando roda, o que bloqueia e as variáveis; o CI do próprio framework |
| [Packs](perfis-e-packs.md) | Os sete packs, o pack opcional `qa-kit`, a tabela de nomes provisórios e para onde foram os perfis, o build-logic e o catálogo (qa-kit) |

## Mapa rápido: de onde vem cada coisa

| No repositório do time | Vem de | Página |
|---|---|---|
| Bloco do `AGENTS.md` (e `CLAUDE.md`) | `framework/nucleo/nucleo.md` | [Regras](regras-e-verificacoes.md) |
| `.claude/rules/`, `.github/instructions/` | `framework/nucleo/regras/` | [Regras](regras-e-verificacoes.md) |
| `.claude/skills/`, `.github/skills/`, `.agents/skills/` | `framework/skills/`, `framework/conhecimento/`, `framework/packs/` | [Skills](skills.md), [Packs](perfis-e-packs.md#packs) |
| `.claude/agents/`, `.github/agents/`, `.codex/agents/` | `framework/extras/agentes/` | [Skills](skills.md#qa-revisao-suite) |
| `.qa/bin/QaSync.java` | `tools/qa-sync/QaSync.java` | [Ferramentas](ferramentas.md#qasync) |
| `.qa/bin/QaGuard.java` e a configuração do hook | `framework/extras/hooks/` | [Ferramentas](ferramentas.md#qaguard) |
| `qa.kit:qa-kit-*` (dependência do build), plugins, catálogo e perfis | **qa-kit** (projeto à parte; o QaSync não os instala desde a 1.0.0-rc.2) | [qa-kit](kit.md) |
| `.qa/local/` | Modelos de `dist/comum/local/`; depois, do time | [07](../uso/07-manter-e-atualizar.md) |
| `qa/historias/<CHAVE>.md`, `qa/contexto.md` | Gravados pela `qa-planejar` | [Skills](skills.md#qa-planejar) |
| `.qa/system-map/component.yaml` | Gravado pela `qa-mapa-sistema` | [docs/03](../03-mapa-do-sistema.md) |
| `include` no `.gitlab-ci.yml` | `framework/ci/` | [CI](ci.md) |

**Para manter e evoluir o código de qualidade** (infra de teste, plugins, lint, contratos): a documentação de quem mantém ficou no repositório do qa-kit (`docs/`), conforme o [ADR-0021](../adr/0021-kit-de-qualidade-separado.md). Aqui só o ponteiro: [qa-kit](kit.md).

Tudo o que vai para o time passa pelo `dist/`, gerado pelo [QaBuild](ferramentas.md#qabuild). As decisões estão nos [ADRs](../adr/README.md).

## Em espera

A evidência por teste (módulo `kit-evidence`, `@QaEvidence`, `EvidenceRecorder`), as skills `qa-evidencias` e `qa-relatorio`, o job `qa:evidencias` e as regras EV estão guardados em [framework/em-espera/](../../framework/em-espera/README.md), fora do `dist/` ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Esta referência não os descreve.
