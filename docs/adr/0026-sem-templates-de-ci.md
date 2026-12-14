# 0026 – O lastro-qa não distribui templates de CI

- **Status:** Aceito em 14/12/2026 (decisão do mantenedor)
- **Data:** 2026-12-14
- **Origem:** briefing 6.10 ("Quality gates no CI ligados ao framework") e seção 10 ("Pipeline GitLab CI de exemplo, com os quality gates do framework"). Esta decisão **muda esses dois requisitos** (regra 9 do briefing). Revoga a parte de CI do [ADR-0004](0004-distribuicao-e-sincronizacao-gitlab.md) e os jobs citados nos ADRs [0002](0002-camadas-e-precedencia.md), [0007](0007-mapa-do-sistema.md), [0012](0012-localizacao-do-e2e.md) e [0022](0022-aprovacao-local-do-plano.md), que receberam uma nota.

## Contexto

- **O que havia (até a 1.0.0-rc.3):** três templates de GitLab CI em `framework/ci/`, que os times incluíam pela tag do framework:
  - `qa-framework.gitlab-ci.yml`, no componente, com três gates (`qa-framework:check`: drift dos arquivos do framework; `qa:mapa-sistema`: validação e drift do mapa, MAPA-008; `qa:plano-aprovado`: teste de história só com o plano aprovado, N-01) e o job oculto `.qa-api-test-disparo`;
  - `qa-api-test.gitlab-ci.yml`, no projeto `<componente>-api-test`, que rodava a suíte de uat depois do deploy;
  - `qa-e2e.gitlab-ci.yml`, no projeto E2E do domínio, com o cálculo das jornadas pelo mapa e o disparo.
- **Os templates nunca rodaram num GitLab real.** Eles também exigiam que o framework estivesse no GitLab da empresa, porque os jobs clonavam as ferramentas com o `CI_JOB_TOKEN`.
- **O pedido do mantenedor (14/12/2026):** usar o lastro-qa num componente com o framework só numa pasta local, sem levá-lo ao GitLab da empresa, e remover do lastro-qa todo o CI distribuído.
- **As verificações não dependem do CI.** As ferramentas por trás dos gates (`QaSync check`, `system-map`, `gate-plano`) rodam na máquina, como já documentava o [guia 05](../uso/05-testes-locais.md).

## Opções

1. **Remover só os três gates.** Os disparos do `-api-test` e do E2E ficam.
   - Prós: os times continuam com o encadeamento pronto entre o deploy e as suítes de uat e E2E.
   - Contras: o framework ainda distribui CI e ainda precisa estar no GitLab da empresa para quem usa os disparos.
2. **Remover todo o CI distribuído** (escolhida pelo mantenedor).
   - Prós: o lastro-qa fica só com o que é do agente: núcleo, regras, skills, conhecimento, packs e ferramentas de linha de comando. Funciona com o framework numa pasta local, sem `CI_JOB_TOKEN` nem `include:`. Some uma parte que nunca foi exercitada num GitLab real.
   - Contras: nada barra no MR um teste sem plano aprovado, um mapa desatualizado ou um arquivo do framework editado à mão. Cada time monta o próprio disparo do `-api-test` e do E2E.
3. **Remover também as ferramentas por trás dos gates.**
   - Prós: menos código para manter.
   - Contras: o dev perde a conferência local do plano e do mapa, e o `QaSync check` deixa de existir para quem quer detectar drift.

## Decisão

**Opção 2.** Sai a pasta `framework/ci/` inteira. As ferramentas ficam e continuam sendo a forma de fazer as mesmas verificações:

| Verificação que o gate fazia | Como fazer agora |
|---|---|
| Drift dos arquivos do framework (`qa-framework:check`) | `java .qa/bin/QaSync.java check` na raiz do repositório |
| Mapa válido e sem drift (`qa:mapa-sistema`, MAPA-008) | `system-map validate`, com o `component.generated.yaml` gerado pelo `system-map extract` ([ferramentas](../referencia/ferramentas.md#system-map)) |
| Teste de história só com o plano aprovado (`qa:plano-aprovado`, N-01) | `gate-plano` na máquina, antes do push ([05](../uso/05-testes-locais.md)), e a revisão do MR, onde o plano vai junto com o código |
| Jornadas E2E em que o componente aparece (`.qa-e2e-calcular`) | `system-map jornadas --componente <id>` |

Um time que quiser essas verificações no pipeline escreve os próprios jobs chamando as mesmas ferramentas. Isso é decisão do time, não do framework.

## Consequências

- **A N-01 passa a depender da skill e da revisão humana.** A regra do núcleo não muda: o agente só escreve teste de história com o plano aprovado. Mas nada automático barra no MR quem não usou o agente. O `gate-plano` local é opcional.
- **O drift do mapa (MAPA-008) e o dos arquivos do framework só aparecem para quem roda as ferramentas.** O `QaSync update` continua recusando sobrescrever arquivo editado à mão.
- **O disparo do `-api-test` e do E2E depois do deploy em uat é do time.** O guia [04](../uso/04-projeto-de-teste-do-ambiente-integrado.md) descreve o que o job precisa rodar (`./gradlew test -Pambiente=uat`), sem template.
- **O GitLab da empresa deixa de ser necessário para usar o framework.** O `--fonte` do `QaSync` aceita uma pasta local. Ele continua sendo o caminho para distribuir o framework a vários times ([00](../uso/00-levar-para-a-empresa.md)), porque o `update` de cada um busca a fonte gravada no manifesto.
- **Reference-app:** o `.gitlab-ci.yml` dela fica só com o `app:testes`. O CI do próprio repositório (`.gitlab-ci.yml` da raiz: ferramentas e `dist/`) não muda.
- **Quebra para quem incluía os templates:** o `include:` passa a falhar ao apontar para uma tag nova. Quem está numa tag antiga continua funcionando até atualizar. Ao atualizar, tire o `include:` e as variáveis `QA_FRAMEWORK_*` ([07](../uso/07-manter-e-atualizar.md)).
- **Os templates de CI do qa-kit** (lint, contratos, testes com containers, mutação) não mudam: são de outro projeto ([ADR-0021](0021-kit-de-qualidade-separado.md)).

## Suposições e pendências

- O briefing (6.10 e seção 10) recebe uma nota que aponta para este ADR. O texto original fica como registro.
- Se o piloto mostrar que os times precisam de um gate comum, um exemplo de job pode voltar como **documentação** (um trecho no guia), não como template versionado.
