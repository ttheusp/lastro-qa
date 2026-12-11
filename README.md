# Lastro QA

Framework de **QA assistido por IA** para times de back-end Java/Spring.

**Lastro** é o que dá valor a uma afirmação. Aqui, todo teste tem rastro até a regra de negócio que ele prova: a história, o critério de aceite e o risco que o originaram.

O framework leva para o agente de código do time (GitHub Copilot, Claude Code ou Codex) o jeito de trabalhar de um QA experiente:

- planejar a história num arquivo só: análise, risco sistêmico, cenários por camada e casos em Gherkin, prontos para o Zephyr;
- automatizar sem espera fixa, com massa própria e pouco código;
- revisar a suíte;
- lembrar o que aprendeu sobre o componente (`qa/contexto.md`) para a próxima história.

Tudo com regras que uma ferramenta e o CI conseguem verificar, e com aprovação humana nos pontos que importam: o plano antes do código e a revisão da suíte.

> Nome técnico: `qa-framework`. É o nome que aparece nos arquivos instalados (`.qa/qa-framework.properties`), nos marcadores do `AGENTS.md` e nos jobs de CI.

## Por que existe

Agentes de IA escrevem testes rápido, mas sem critério: espera fixa, asserção parcial, massa compartilhada, teste na camada errada, código verboso. O Lastro QA dá ao agente:

- **um núcleo de regras inegociáveis** (por exemplo: plano aprovado antes do código, sem `Thread.sleep`, asserção do documento inteiro);
- **cinco skills**: planejar, automatizar, revisar, refatorar e mapear o sistema;
- **gates de CI** que acusam o que o agente (ou a pessoa) esqueceu: plano aprovado, mapa do sistema e drift do framework.

O código de qualidade que **não depende de IA** (infra de teste por Testcontainers ou embedded, eventos Kafka, plugins de Gradle, lint, contratos, perfis de projeto) é do **qa-kit**, um projeto à parte (nome provisório, [ADR-0021](docs/adr/0021-kit-de-qualidade-separado.md)). O Lastro QA funciona sem ele e, se o build do time o usa, o pack opcional `qa-kit` ensina o agente a escrever com ele.

## Começar

Precisa de JDK 21 e Git. A CLI `QaSync` é um único arquivo Java, sem dependências.

```bash
git clone -c core.longpaths=true --depth 1 --branch v1.0.0-rc.2 https://github.com/ttheusp/lastro-qa.git lastro-qa
cd meu-componente
java ../lastro-qa/tools/qa-sync/QaSync.java init --fonte https://github.com/ttheusp/lastro-qa.git --versao 1.0.0-rc.2 \
     --alvos copilot --packs java-spring,rest-api,kafka,postgresql
```

Depois, no chat do Copilot em modo agente, pergunte "quais regras de QA você segue neste repositório?" e digite `/qa-` para ver as skills.

**Primeira vez?** Comece pelo **[guia rápido](docs/uso/00-guia-rapido.md)**: o ciclo de uma história com os prompts, como usar as conversas e como gastar menos créditos. O detalhe técnico de cada peça (skills, regras, packs, ferramentas e jobs de CI) está na **[referência técnica](docs/referencia/README.md)**.

O passo a passo completo está nos **[guias de uso](docs/uso/README.md)**:

| Situação | Guia |
|---|---|
| Primeira vez com o framework: o que ele faz e como usar no dia a dia | [Guia rápido](docs/uso/00-guia-rapido.md) |
| Hospedar o framework no GitLab da sua empresa (necessário para os gates de CI) | [00](docs/uso/00-levar-para-a-empresa.md) |
| Primeiro uso num repositório | [01](docs/uso/01-primeiro-uso.md) |
| Componente que já existe (Gradle ou Maven, JUnit ou TestNG) | [02](docs/uso/02-componente-existente.md) |
| Componente novo (esqueleto de build do qa-kit) | [03](docs/uso/03-componente-novo.md) |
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
| 5 skills | Planejar, automatizar, revisar, refatorar, mapear (tabela abaixo) | [framework/skills](framework/skills) |
| Packs de tecnologia | `java-spring`, `rest-api`, `kafka`, `postgresql`, `oracle`, `mongodb`, `redis` | [framework/packs](framework/packs) |
| Pack opcional `qa-kit` | Ensina o agente a escrever com o qa-kit, só se o build do projeto o declara | [framework/packs/qa-kit](framework/packs/qa-kit) |
| Templates de CI | Gates do GitLab: plano aprovado, mapa do sistema, drift do framework (os de qualidade do código são do template do qa-kit) | [framework/ci](framework/ci) |
| Extras opcionais | Agent revisor só de leitura (`qa-revisor`) e hook que bloqueia `Thread.sleep` em teste | [framework/extras](framework/extras) |

### Skills

| Skill | Etapa |
|---|---|
| `qa-planejar` | Análise da história, riscos sistêmicos (mapa + checklists RS e PF), cenários por camada e casos em Gherkin para o Zephyr, num arquivo só: `qa/historias/<CHAVE>.md`. Mantém o contexto vivo `qa/contexto.md` |
| `qa-automacao` | Testes de cada camada a partir do plano aprovado, uma camada por vez |
| `qa-revisao-suite` | Revisão da suíte como no code review, com severidade |
| `qa-refatoracao-testes` | Refatora testes existentes para o padrão, sem perder o que verificam |
| `qa-mapa-sistema` | Cria ou atualiza o fragmento do mapa do sistema do componente |

**Recomendação de uso:** uma conversa nova por etapa (planejar → automatizar, uma camada por conversa → revisar). O que passa de uma etapa para a outra é o arquivo da história e o `qa/contexto.md`, não o histórico da conversa ([guia rápido](docs/uso/00-guia-rapido.md#conversas-uma-por-etapa)).

**Em espera** ([ADR-0017](docs/adr/0017-evidencia-em-espera.md)): a coleta de evidência (módulo `kit-evidence`, skill `qa-evidencias`) e o relatório (`qa-relatorio`) saíram da distribuição e vão voltar como biblioteca própria. O código está guardado em [framework/em-espera/](framework/em-espera/README.md).

## Situação (versão 1.0.0-rc.2)

| Agente | Formato gerado | Situação |
|---|---|---|
| GitHub Copilot (IntelliJ e VS Code) | `AGENTS.md`, `.github/instructions/`, skills, `.github/agents/`, hooks (preview) | Arquivos conferidos com a documentação oficial. Confirmado num IntelliJ que o plugin lê o `AGENTS.md` e as skills. **O ciclo completo ainda não foi medido no Copilot** |
| Claude Code | `CLAUDE.md` (importa o `AGENTS.md`), `.claude/rules/`, `.claude/skills/`, `.claude/agents/` | As skills da `arquivo/v1.0.0` foram validadas às cegas, com Opus e com Sonnet, contra o gabarito da aplicação de referência. A `qa-planejar` (`arquivo/v2.0.0`) aguarda o resultado da validação registrado no [ADR-0018](docs/adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md#validação) |
| Codex | `AGENTS.md` (com o resumo das regras por caminho), `.agents/skills/`, `.codex/agents/` | Arquivos gerados, sem validação |

**Ainda não testado em ambiente real:** os templates de CI (escritos para o GitLab e testados localmente) e o uso por um time em projetos de verdade. As limitações conhecidas estão no [CHANGELOG](CHANGELOG.md).

## Aplicação de referência

[reference-app/](reference-app) é um domínio **fictício** de pagamentos com consentimento: 4 componentes Spring Boot, contratos OpenAPI e de eventos, mapa do sistema, bugs plantados e catalogados e uma pasta de testes ruins de propósito. Ela serve de exemplo canônico e de banco de prova das skills: o gabarito fica em [benchmark/](benchmark), fora da pasta avaliada. Ela **consome o qa-kit** como qualquer time (`qa.kit:qa-kit-*` do `mavenLocal`): para rodar o `./gradlew check` dela, publique antes o qa-kit na sua máquina (`./gradlew publishToMavenLocal` no repositório do qa-kit).

## Contribuir

```bash
java tools/qa-build/QaBuild.java              # depois de mudar framework/ ou adapters/: regenera o dist/ (versionado)
java tools/qa-build/QaBuild.java --verificar  # o que o CI roda
tools/gradlew -p tools test                   # testes das ferramentas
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
