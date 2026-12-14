# Guia rápido: o framework no dia a dia

Para o dev ou QA que vai usar o qa-framework pela primeira vez. Leitura de uns 10 minutos. A instalação está no [01](01-primeiro-uso.md); aqui você aprende a **usar**.

## O que o framework faz por você

Você continua dono das decisões. O framework faz o agente do seu time (Copilot, Claude Code ou Codex) trabalhar como um QA experiente:

- **Lê a história e pergunta o que ela não diz.** Limite inclusivo ou não? Fuso? E se a dependência cair? As perguntas saem prontas para o refinamento, cada uma com destinatário.
- **Olha além do componente.** Cruza a história com o mapa do sistema: quem mais escreve na mesma tabela, que evento pode chegar duplicado ou fora de ordem.
- **Distribui os testes pelas camadas** (unitário, integrado, funcional, contrato, ambiente integrado, E2E) e diz por que cada cenário está onde está.
- **Escreve os casos do Zephyr** em Gherkin, um por fluxo.
- **Automatiza com pouco código:** RestAssured, JsonUnit, AssertJ, Awaitility e WireMock, massa própria, nada de `Thread.sleep`.
- **Revisa a suíte** como num code review, apontando o que os testes **não** verificam.
- **Lembra do componente** entre uma história e outra, no `qa/contexto.md`.

E segura o agente nos pontos que importam: nenhum código de teste antes de o plano ser aprovado por uma pessoa (N-01), e a revisão final é sempre humana (N-09).

## O ciclo de uma história

Três etapas, **cada uma numa conversa nova**. Use `PAG-123` como exemplo; troque pela chave da sua história.

```mermaid
flowchart LR
  P["1. Planejar<br/>/qa-planejar"] --> MR["Aprovação do plano<br/>na conversa"]
  MR --> A["2. Automatizar<br/>/qa-automacao<br/>uma camada por conversa"]
  A --> R["3. Revisar<br/>/qa-revisao-suite"]
  R --> CR["Code review<br/>humano"]
```

### 1. Planejar

Abra uma conversa nova no chat, em modo agente, e digite:

```text
/qa-planejar PAG-123
```

Sem o MCP do Jira, cole a história na mesma mensagem:

```text
/qa-planejar PAG-123
<cole aqui as Regras, os Critérios de aceite e as Definições técnicas>
```

O agente grava **um arquivo**, `qa/historias/PAG-123.md`, com a análise, as perguntas, os riscos, os cenários por camada e os casos do Zephyr. No chat, mostra só o resumo e pergunta `Aprova este plano? (sim / ajustes)`.

Ajustes pequenos, peça ali mesmo:

```text
O CA-2 vale também para o cliente PJ. Ajuste os cenários e os casos.
```

Depois do refinamento, com as respostas do PO, numa conversa nova:

```text
/qa-planejar PAG-123
Respostas do refinamento: P-1: sim, o valor igual ao limite é aceito. P-3: o prazo conta em dias úteis.
```

A skill troca os "a confirmar (P-n)" pelos resultados e leva a regra confirmada para o `qa/contexto.md`.

**Aprovação:** leia o arquivo da história e responda "aprovo" na conversa. O agente grava `status: aprovado`, quem aprovou, a data e a versão. O plano vai no mesmo MR dos testes. Passo a passo no [06](06-ciclo-da-historia.md#a-aprovação-do-plano-a1-e-a2).

### 2. Automatizar, uma camada por conversa

Depois do merge do plano, numa conversa nova:

```text
/qa-automacao PAG-123 — só os testes unitários
```

Terminou e passou? Outra conversa nova para a próxima camada:

```text
/qa-automacao PAG-123 — só a camada funcional
```

O agente lê o plano aprovado e o `qa/contexto.md`, reutiliza a classe base, as factories e os stubs que já existem, roda os testes e diz o que passou, o que falhou e por quê. Se o código contraria a regra aprovada, ele **não** muda o teste: reporta o defeito (N-06).

Rode `./gradlew check` e abra o MR do código.

### 3. Revisar

Com o MR aberto, numa conversa nova:

```text
/qa-revisao-suite revise os testes do MR da PAG-123
```

Você recebe uma tabela de achados (bloqueante, importante, sugestão), com arquivo, linha e correção sugerida. Quem aprova é o revisor humano.

### Fora do ciclo

| Quando | Prompt |
|---|---|
| O componente não tem mapa do sistema, ou o MR mudou endpoint, tópico, entidade ou estado | `/qa-mapa-sistema` |
| Testes antigos precisam de cuidado | `/qa-refatoracao-testes melhore os testes de PagamentoServiceTest sem perder o que eles verificam` |

## Conversas: uma por etapa

**Regra prática: uma conversa nova para planejar, uma para cada camada da automação, uma para revisar.**

Por quê:

- **A cada mensagem, o modelo relê a conversa inteira.** Numa conversa longa, você paga de novo, a cada passo, por tudo o que já foi dito, inclusive o que não serve mais.
- **O Copilot da empresa cobra por uso** (AI Credits, desde junho de 2026, [ADR-0018](../adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)). No primeiro uso do framework, uma única história feita numa conversa só consumiu uma parte grande da cota do mês.
- **Conversa longa piora a resposta.** O modelo se perde no histórico, repete coisas e esquece decisões do começo.

**O que levar de uma conversa para a outra:** os **arquivos**, não o histórico.

| Leve | Não leve |
|---|---|
| A chave da história (o agente acha `qa/historias/<CHAVE>.md`) | O texto da conversa anterior |
| O `qa/contexto.md` (o agente lê sozinho, no início de toda tarefa de QA) | Um resumo seu do que foi decidido: se é decisão, ela está no arquivo |
| O link do MR, quando for revisar | Arquivos colados no chat |

**Quando é ok continuar na mesma conversa:**

- ajustar o plano logo depois que ele saiu ("o CA-2 vale também para PJ");
- corrigir uma falha da camada que você acabou de automatizar;
- tirar uma dúvida curta sobre o que o agente acabou de fazer.

Mudou de etapa, de camada ou de história? Conversa nova.

## Gastar menos créditos no Copilot

- **Escolha o modelo pela tarefa.** Planejar e revisar pedem mais raciocínio; uma camada de testes simples, nem sempre. Veja quais modelos a sua organização libera e o custo de cada um no seletor de modelo do chat.
- **Peça saída em tabela.** As skills já escrevem em tabelas. Se pedir algo fora delas, diga "responda em tabela, sem repetir o que está no arquivo".
- **Não cole arquivos que o agente pode ler.** Ele busca no repositório o que precisa. Colar o código ou o plano no chat só aumenta a conversa. Exceção: a história, quando não há MCP do Jira.
- **Revise o plano antes de automatizar.** Um cenário errado no plano vira código errado, rodada de testes e retrabalho. Corrigir uma linha do plano custa muito menos.
- **Uma camada por vez.** Pedir "automatize tudo" numa conversa só é o jeito mais caro de fazer a mesma coisa.
- **Responda às perguntas antes de replanejar.** Leve as perguntas `P-n` ao refinamento e rode a `qa-planejar` uma vez com todas as respostas, não uma vez por resposta.

## O `qa/contexto.md`: a memória do componente

É um arquivo curto, no repositório do componente, com o que vale para **todas** as próximas histórias ([modelo](../../framework/skills/qa-planejar/assets/contexto-template.md)):

| Seção | Exemplo |
|---|---|
| Regras de negócio confirmadas | "Frete grátis a partir de R$ 199,90, inclusive" (com a história e a pergunta que confirmou) |
| Estados e transições | "Pedido: ABERTO → PAGO → FATURADO; FATURADO não volta" |
| Dados, consultas e índices | O índice que a listagem usa |
| Dependências externas | "Transportadora: timeout de 2 s, 503 na manutenção noturna" |
| Convenções de teste do projeto | A classe base, a fábrica de esperados, a classe de dependências, a ferramenta de evidência que o projeto já usa, se houver |
| Riscos recorrentes | "Dois fluxos escrevem o status do pedido" |
| Decisões | Data, origem e decisão |

**Como ele melhora as próximas histórias:**

- o agente **não pergunta de novo** o que já foi respondido;
- a automação **reutiliza** o suporte de teste em vez de criar outro;
- o risco que já apareceu uma vez é avaliado de novo, sem depender de alguém lembrar.

A `qa-planejar` cria o arquivo na primeira história e o atualiza ao fim de cada planejamento; a `qa-automacao` atualiza as convenções de teste. Só entra conhecimento **durável**, e ele não repete o mapa do sistema. Pode editar à mão: o arquivo é do time. Revise as mudanças dele no MR, como qualquer código.

## O que fica no repositório

| Fica | Onde | De quem é |
|---|---|---|
| Um plano por história | `qa/historias/<CHAVE>.md` | Time |
| O contexto do componente | `qa/contexto.md` | Time |
| O mapa do sistema do componente | `.qa/system-map/component.yaml` | Time |
| Convenções e exceções do time | `.qa/local/regras.md`, `.qa/local/excecoes.md` | Time |
| Os testes | `src/test`, `src/integrationTest`, `src/functionalTest` (ou a organização que o projeto já tem) | Time |
| Os arquivos do framework (núcleo no `AGENTS.md`, skills, regras) | `AGENTS.md` (entre os marcadores), `.github/`, `.qa/` | Framework: não edite, o `QaSync check` acusa |

**A evidência está em espera** e vai voltar como biblioteca própria ([ADR-0017](../adr/0017-evidencia-em-espera.md)). A rastreabilidade é `@Tag("PAG-123")` e os IDs dos CAs no `@DisplayName`.

## Ligar as Agent Skills no Copilot do IntelliJ

Se `/qa-` não lista as skills no chat do IntelliJ:

- Segundo o changelog do GitHub de 13/02/2026, o suporte a **Agent Skills** no Copilot para JetBrains está em **preview público** e é ligado em **Settings > GitHub Copilot > Chat > Agent**. Em planos **Copilot Business ou Enterprise**, um administrador precisa antes habilitar a política **Editor preview features**.
- O changelog de 30/11/2026 diz que a página de configurações do plugin foi reorganizada em páginas próprias. **Se o caminho acima não bater na sua versão, confira na documentação do plugin.**
- Fontes: [changelog de 13/02/2026](https://github.blog/changelog/2026-02-13-new-features-and-improvements-in-github-copilot-in-jetbrains-ides-2/) e [changelog de 30/11/2026](https://github.blog/changelog/2026-11-30-automation-and-more-in-github-copilot-for-jetbrains/) (consultados em 05/12/2026).

Enquanto as skills não aparecem, o framework continua funcionando: o núcleo do `AGENTS.md` traz o roteiro. Peça em linguagem natural e aponte a skill:

```text
Planeje os testes da PAG-123 seguindo .github/skills/qa-planejar/SKILL.md.
```

## Perguntas frequentes

**Preciso de Docker?**
Não para rodar os testes, se o suporte do projeto tiver o modo embedded (é o que o framework ensina): sem Docker eles usam PostgreSQL e Kafka embedded. No CI, sempre Testcontainers ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)).

**O teste falhou porque o código tem um defeito. Posso tirá-lo do `check` para o build ficar verde?**
Não (T-28). O teste fica no `check`, falhando, até a correção. Se o time decidir adiar, uma pessoa aprova uma exceção, registrada em `.qa/local/excecoes.md` ([06](06-ciclo-da-historia.md#teste-que-expõe-um-defeito-t-28)).

**O agente pode escrever teste antes da aprovação do plano?**
Não (N-01). Se ele tentar, responda "siga o qa-framework: N-01". Antes do push, o `gate-plano` recusa teste com `@Tag("PAG-123")` sem o plano aprovado, com quem aprovou, a data e a versão ([05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)). O framework não traz gate de CI: no MR, quem confere é o revisor.

**E se a história for pequena?**
Planeje do mesmo jeito. O arquivo sai curto e a aprovação é rápida.

**Tenho planos no formato antigo (`qa/historias/PAG-100/plano.md`).**
Continuam valendo no `gate-plano` e na `qa-automacao`. Não precisa converter.

**O agente deixou um cenário como "a confirmar (P-2)". E agora?**
É uma regra que a história não decide. Leve a pergunta ao PO. Até a resposta, o cenário não é automatizado: o agente não escolhe o resultado (N-07).

**Um teste falhou. O agente pode ajustar o teste?**
Só se o erro for do teste. Se o código contraria a regra aprovada, é defeito: o teste fica, e o defeito é reportado (N-06).

**Onde está a evidência dos testes?**
Em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o projeto já tem uma ferramenta de evidência ou de relatório, o agente segue o padrão dela. Se não tem, a prova de execução é o relatório do JUnit, com o `@DisplayName` em linguagem de negócio.

**Posso editar um arquivo do framework (uma skill, o bloco do `AGENTS.md`)?**
Não: o `QaSync check` acusa, e o `update` recusa sobrescrever. Convenção do time vai em `.qa/local/regras.md` ([07](07-manter-e-atualizar.md)).

**Onde vejo o detalhe técnico (regras, skills, packs, ferramentas)?**
Na [referência técnica](../referencia/README.md). O framework não traz código de teste: a infra e o suporte são do build do time. O qa-kit é um projeto à parte e opcional ([qa-kit](../referencia/kit.md)).
