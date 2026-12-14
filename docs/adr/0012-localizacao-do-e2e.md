# 0012 – Onde ficam os testes E2E

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 3 (pirâmide), 6.1, 6.2 e D2

## Contexto

- O E2E é a jornada de negócio passando por vários componentes reais em uat. É **obrigatório para cenário crítico** (6.1).
- Hoje, a integração entre sistemas tem um projeto por componente, disparado depois do deploy em uat. Onde fica o E2E está em aberto.
- A dor 5 são os testes integrados instáveis (flaky). A dor 2 é o custo do ambiente integrado.

## Opções

1. **Projeto eleito de um componente do fluxo** (ex.: o projeto de integração do componente de entrada da jornada). Reaproveita a estrutura, mas a jornada pertence a vários times. O projeto fica acoplado a um componente e só roda quando esse componente faz deploy, não quando os outros fazem.
2. **Projeto E2E próprio por domínio** (ex.: `e2e-pagamentos`), com as jornadas do domínio.
3. **Um projeto E2E único da empresa:** gargalo de governança e de tempo de execução.
4. **Dentro de cada projeto de integração por componente:** duplica as jornadas entre projetos.

## Decisão

**Opção 2: um projeto E2E por domínio.**

- As jornadas vêm do **mapa do sistema** (`Domain.spec.journeys`, [ADR-0007](0007-mapa-do-sistema.md)). Cada jornada crítica tem um `e2eTag`, e o validador falha se faltar (MAPA-010).
- Cada teste é marcado com `@Tag("jornada-<id>")`.
- **Disparo:** depois do deploy em uat de **qualquer** componente da jornada (trigger multi-projeto do GitLab), rodando **só as jornadas em que aquele componente aparece** (seleção por tag a partir do mapa).
- **Dono:** o `owner` do `Domain` no mapa. Os times dos componentes contribuem por MR.
- **Antiflaky** (detalhado na Fase 2):
  - massa própria por execução;
  - esperas só por Awaitility, com timeout explícito;
  - cada passo registra a evidência do estado intermediário, o que ajuda a diagnosticar;
  - quarentena explícita (tag `quarentena`) com um prazo, nunca `@Disabled` silencioso.
- **Escopo enxuto:** só jornadas críticas e caminhos felizes ou de risco alto. As variações vão para camadas mais baixas (6.1 shift-left), o que ataca a dor 2.

## Consequências

- A jornada tem um lugar natural, independente de qual componente mudou.
- Um único lugar dá ao negócio e à auditoria a visão das jornadas críticas cobertas.
- É preciso dar permissão de trigger multi-projeto e ter um token para disparar o pipeline E2E a partir dos componentes.
- A governança entre times precisa ser combinada (quem conserta um E2E quebrado). Isso fica para a Fase 6.

## Suposições e pendências

- No piloto assume-se **um domínio**, portanto um projeto. Se um domínio for grande demais, a divisão por subdomínio fica para depois.
- A política de quarentena (prazo, quem decide) é uma decisão de processo do mantenedor.

## Atualização (01/12/2026, Fase 4, noite): projeto E2E de referência

O projeto de referência fica em `reference-app/e2e-pagamentos/`. Num time, ele seria um repositório próprio do domínio (suposição SO-10).

- **Execução:** a tarefa `e2eTest` fica fora do `check`.
  - O ambiente é escolhido com `-Pe2e.ambiente=local|uat`. As URLs de uat vêm de variáveis do pipeline.
  - As jornadas são filtradas com `-Pjornadas=<tags>`. As tags `quarentena` e `expoe-bug-plantado` ficam fora por padrão.
- **Seleção pelo mapa:** `tools/system-map jornadas --componente X` lista as `e2eTag` das jornadas em que o componente aparece.
- **CI:** `framework/ci/qa-e2e.gitlab-ci.yml` traz o job `qa:e2e` do projeto E2E e os jobs ocultos para o componente calcular as jornadas e disparar depois do deploy em uat. **Não foi testado num GitLab real.**
  - **Nota de 14/12/2026 ([ADR-0026](0026-sem-templates-de-ci.md)):** o template `qa-e2e` saiu. O cálculo das jornadas continua no `system-map jornadas`, e o job do projeto E2E e o disparo a partir do componente são do time.
- **Jornadas automatizadas** com a `qa-automacao`, por executor Sonnet:
  - JOR-001 (CEN-38 e CEN-39 da PAG-101) **passa** no ambiente local (docker compose);
  - JOR-002 (CEN-16 da PAG-103) **expõe o BUG-01** (cancelado vira liquidado);
  - o CEN-16 é pulado com motivo onde o atraso do arranjo não é controlável (uat).
- **A política de quarentena** (prazo, quem decide) continua com o mantenedor.
- **Decisão do mantenedor (02/12/2026):** no piloto, o E2E do domínio é um **repositório próprio** (resolve a SO-10). O `reference-app/e2e-pagamentos/` continua como a referência que esse repositório copia. A política de quarentena continua em aberto.

