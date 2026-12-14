# CI

**O lastro-qa não distribui templates de CI** ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). Até a 1.0.0-rc.3 havia três, em `framework/ci/`: o do componente (`qa-framework:check`, `qa:mapa-sistema`, `qa:plano-aprovado`), o do projeto `<componente>-api-test` e o do projeto E2E. Eles saíram, e as ferramentas que os jobs chamavam ficaram.

## As mesmas verificações, na máquina

| Verificação | Comando | Referência |
|---|---|---|
| Arquivos do framework sem drift e na versão do manifesto | `java .qa/bin/QaSync.java check`, na raiz do repositório | [QaSync](ferramentas.md#qasync) |
| Mapa do sistema válido (MAPA-001 a MAPA-011) e sem drift em relação ao código (MAPA-008) | `system-map extract` para gerar o `component.generated.yaml` e, depois, `system-map validate` | [system-map](ferramentas.md#system-map) |
| Teste de história só com o plano aprovado (N-01) | `evidence gate-plano` | [gate-plano](ferramentas.md#toolsevidence-gate-plano) e [05, item 4](../uso/05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional) |
| Jornadas E2E em que o componente aparece | `system-map jornadas --componente <id>` | [system-map](ferramentas.md#system-map) |

As ferramentas de `tools/` rodam pelo Gradle do repositório do framework, com caminhos absolutos ([ferramentas](ferramentas.md)).

## Se o time quiser no pipeline

É decisão do time, e o framework não traz o job pronto. As mesmas ferramentas servem: o job precisa de JDK 21 e de uma cópia do framework na mesma versão do manifesto (`.qa/qa-framework.properties`). Pontos que os templates antigos tratavam e que o time precisa resolver:

- **`gate-plano` no MR:** passe só os `.java` adicionados ou alterados (`git diff --diff-filter=AM` contra a base do MR), com histórico suficiente no clone (`GIT_DEPTH`).
- **`QaSync check` no CI:** ele busca a fonte gravada no manifesto. Com uma URL git, o runner precisa de acesso a ela.
- **Suíte do `-api-test` depois do deploy em uat:** veja o [guia 04, item 4](../uso/04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat).

Os jobs de qualidade do código de teste (lint, contratos, testes com containers, mutação) são do template de CI do **qa-kit**, projeto à parte e opcional ([qa-kit](kit.md)).

## CI do próprio framework (`.gitlab-ci.yml` da raiz)

| Job | O que faz |
|---|---|
| `qa-framework:ferramentas` | `tools/gradlew -p tools test`: testes de todas as ferramentas (incluindo QaSync e QaBuild) |
| `qa-framework:dist` | `java tools/qa-build/QaBuild.java --verificar`: o `dist/` está em dia com `framework/` e `adapters/` |
| `app:testes` | Vem de `reference-app/.gitlab-ci.yml`: o `check` da aplicação de referência, com Docker-in-Docker e `CI=true` |

**Fonte:** `.gitlab-ci.yml` e `reference-app/.gitlab-ci.yml`.
