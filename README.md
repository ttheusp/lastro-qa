# Lastro QA

Framework de **QA assistido por IA** para times de back-end Java/Spring.

**Lastro** é o que dá valor a uma afirmação. Aqui, nenhum teste vale sem evidência, e cada evidência tem rastro até a regra de negócio que ela prova.

O framework leva para o agente de código do time (GitHub Copilot, Claude Code ou Codex) o jeito de trabalhar de um QA experiente:

- analisar a história;
- avaliar o risco sistêmico;
- planejar os testes por camada;
- escrever os casos (Gherkin, prontos para o Zephyr);
- automatizar sem espera fixa e com massa própria;
- registrar evidências que contam a história de negócio;
- revisar a suíte;
- relatar.

Tudo com regras que uma ferramenta e o CI conseguem verificar, e com aprovação humana nos pontos que importam: o plano antes do código e a revisão da suíte.

> Nome técnico: `qa-framework`. É o nome que aparece nos arquivos instalados (`.qa/qa-framework.properties`), nos marcadores do `AGENTS.md` e nos jobs de CI.

## Por que existe

Agentes de IA escrevem testes rápido, mas sem critério: espera fixa, asserção parcial, massa compartilhada, teste na camada errada, evidência que só diz "passou". O Lastro QA dá ao agente:

- **um núcleo de regras inegociáveis** (por exemplo: plano aprovado antes do código, sem `Thread.sleep`, asserção do documento inteiro);
- **dez skills**, uma por etapa do ciclo de uma história;
- **um kit de teste** com evidência por modelo canônico, infra com Testcontainers ou embedded, e eventos Kafka;
- **gates de CI** que acusam o que o agente (ou a pessoa) esqueceu.

## Começar

Precisa de JDK 21 e Git. A CLI `QaSync` é um único arquivo Java, sem dependências.

```bash
git clone -c core.longpaths=true --depth 1 --branch v1.0.0 https://github.com/ttheusp/lastro-qa.git lastro-qa
cd meu-componente
java ../lastro-qa/tools/qa-sync/QaSync.java init --fonte https://github.com/ttheusp/lastro-qa.git --versao 1.0.0 \
     --alvos copilot --packs java-spring,rest-api,kafka,postgresql
```

Depois, no chat do Copilot em modo agente, pergunte "quais regras de QA você segue neste repositório?" e digite `/qa-` para ver as skills.

O passo a passo completo está nos **[guias de uso](docs/uso/README.md)**:

| Situação | Guia |
|---|---|
| Hospedar o framework no GitLab da sua empresa (necessário para os gates de CI) | [00](docs/uso/00-levar-para-a-empresa.md) |
| Primeiro uso num repositório | [01](docs/uso/01-primeiro-uso.md) |
| Componente que já existe (Gradle ou Maven, JUnit ou TestNG) | [02](docs/uso/02-componente-existente.md) |
| Componente novo, com esqueleto de build | [03](docs/uso/03-componente-novo.md) |
| Projeto de teste do ambiente integrado (`<componente>-api-test`) | [04](docs/uso/04-projeto-de-teste-do-ambiente-integrado.md) |
| Testes na máquina, com ou sem Docker | [05](docs/uso/05-testes-locais.md) |
| Uma história do começo ao fim | [06](docs/uso/06-ciclo-da-historia.md) |
| Atualizar, convenções do time e exceções | [07](docs/uso/07-manter-e-atualizar.md) |
| Problemas comuns | [08](docs/uso/08-problemas-comuns.md) |

## O que o time recebe

| Peça | O que é | Onde nasce |
|---|---|---|
| Núcleo | Bloco curto, sempre presente, no `AGENTS.md` (e no `CLAUDE.md` ou `copilot-instructions.md`, conforme o agente) | [framework/nucleo](framework/nucleo) |
| Regras por caminho | Regras de código de teste Java, aplicadas só aos arquivos de teste | [framework/nucleo/regras](framework/nucleo/regras) |
| 10 skills do ciclo | Uma por etapa (tabela abaixo) | [framework/skills](framework/skills) |
| Packs de tecnologia | `java-spring`, `rest-api`, `kafka`, `postgresql`, `oracle`, `mongodb`, `redis` | [framework/packs](framework/packs) |
| Kit de teste | Evidência (`EvidenceRecorder`), infra (Testcontainers × embedded, falha de rede), eventos Kafka (`EventStreamTestSupport`), com TCK | [framework/kit](framework/kit) |
| Perfis de build | `api` e `projeto-de-teste`: esqueleto Gradle com source sets por camada, `testFixtures`, kit e mutação incremental (PIT) | [framework/perfis](framework/perfis), [framework/build-logic](framework/build-logic) |
| Templates de CI | Gates do GitLab: lint de teste, plano aprovado, evidências, contratos, mapa do sistema, drift do framework | [framework/ci](framework/ci) |
| Extras opcionais | Agent revisor só de leitura (`qa-revisor`) e hook que bloqueia `Thread.sleep` em teste | [framework/extras](framework/extras) |

### Skills

| Skill | Etapa |
|---|---|
| `qa-analise-requisitos` | Lê a história, numera regras e critérios e aponta ambiguidades e lacunas |
| `qa-analise-risco` | Cruza a mudança com o mapa do sistema: quem mais lê ou escreve a mesma entidade, eventos, concorrência |
| `qa-estrategia-testes` | Plano de testes por camada, com técnicas explícitas e rastreabilidade às regras |
| `qa-design-casos` | Casos em Gherkin para o Zephyr Scale, a partir dos cenários aprovados |
| `qa-automacao` | Testes de cada camada a partir do plano aprovado |
| `qa-evidencias` | Evidência pelo modelo canônico: estados intermediários e dados de negócio |
| `qa-relatorio` | Relatório para negócio, técnico e auditoria, a partir da matriz gerada |
| `qa-revisao-suite` | Revisão da suíte como no code review, com severidade |
| `qa-refatoracao-testes` | Refatora testes existentes para o padrão, sem perder o que verificam |
| `qa-mapa-sistema` | Cria ou atualiza o fragmento do mapa do sistema do componente |

## Situação (versão 1.0.0)

| Agente | Formato gerado | Situação |
|---|---|---|
| GitHub Copilot (IntelliJ e VS Code) | `AGENTS.md`, `.github/instructions/`, skills, `.github/agents/`, hooks (preview) | Arquivos conferidos com a documentação oficial. Confirmado num IntelliJ que o plugin lê o `AGENTS.md` e as skills. **O ciclo completo ainda não foi medido no Copilot** |
| Claude Code | `CLAUDE.md` (importa o `AGENTS.md`), `.claude/rules/`, `.claude/skills/`, `.claude/agents/` | Skills validadas às cegas, com Opus e com Sonnet, contra o gabarito da aplicação de referência |
| Codex | `AGENTS.md` (com o resumo das regras por caminho), `.agents/skills/`, `.codex/agents/` | Arquivos gerados, sem validação |

**Ainda não testado em ambiente real:** os templates de CI (escritos para o GitLab e testados localmente) e o uso por um time em projetos de verdade. As limitações conhecidas estão no [CHANGELOG](CHANGELOG.md).

## Aplicação de referência

[reference-app/](reference-app) é um domínio **fictício** de pagamentos com consentimento: 4 componentes Spring Boot, contratos OpenAPI e de eventos, mapa do sistema, bugs plantados e catalogados e uma pasta de testes ruins de propósito. Ela serve de exemplo canônico e de banco de prova das skills: o gabarito fica em [benchmark/](benchmark), fora da pasta avaliada.

## Contribuir

```bash
java tools/qa-build/QaBuild.java              # depois de mudar framework/ ou adapters/: regenera o dist/ (versionado)
java tools/qa-build/QaBuild.java --verificar  # o que o CI roda
tools/gradlew -p tools test                   # testes das ferramentas
framework/kit/gradlew -p framework/kit check  # kit (com Docker usa Testcontainers; sem Docker, embedded)
```

- Edite a fonte em [framework/](framework) e [adapters/](adapters), nunca o `dist/`.
- Mudança em skill passa pela bateria de validação do [ADR-0016](docs/adr/0016-validacao-continua-do-framework.md): um executor separado, com um modelo simples, comparado com o gabarito só depois.
- Exemplo dentro de skill vem de outro domínio, nunca da aplicação de referência.
- Nada interno de nenhuma empresa entra aqui. Convenções e libs internas ficam no complemento interno de cada empresa ([ADR-0005](docs/adr/0005-complemento-interno-overlay.md)).

O porquê de cada decisão está no [briefing](docs/00-briefing.md), na [arquitetura](docs/01-arquitetura.md) e nos [ADRs](docs/adr/README.md). Quem usa um agente para trabalhar no framework começa pelo [CLAUDE.md](CLAUDE.md).

## Origem

O Lastro QA nasceu para o piloto de um time de back-end numa instituição financeira. Foi escrito em português do Brasil, e os requisitos originais estão no [briefing](docs/00-briefing.md). Nenhum dado, nome de sistema ou código interno de empresa está neste repositório.

## Licença

[MIT](LICENSE).
