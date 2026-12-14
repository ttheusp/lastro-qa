# 06. O ciclo de uma história

Do refinamento à revisão da suíte, com as skills `qa-*` no chat do Copilot. O planejamento grava **um arquivo por história**, `qa/historias/<CHAVE>.md`, no repositório do componente. A automação e a revisão leem esse arquivo. O conhecimento que vale para as próximas histórias fica em `qa/contexto.md`.

**Uma conversa nova por etapa** (seção 7 do núcleo, [ADR-0018](../adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md)). O que passa de uma etapa para a outra é o arquivo, não o histórico da conversa. O porquê e as dicas para gastar menos créditos estão no [guia rápido](00-guia-rapido.md#conversas-uma-por-etapa).

## Visão geral

| # | Quando | Conversa | Comando | Grava | Quem decide |
|---|---|---|---|---|---|
| 1 | Refinamento | Nova | `/qa-planejar PROJ-123` | `qa/historias/PROJ-123.md` (`status: em-aprovacao`) e `qa/contexto.md` | O time responde às perguntas; **A1 e A2**: o desenvolvedor aprova o plano na conversa |
| — | | | **"Aprovo"** na conversa | `status: aprovado` e o bloco `aprovacao` | |
| 2 | Desenvolvimento | Nova, **uma por camada** | `/qa-automacao PROJ-123` | Código de teste; Status `automatizado` nos casos; `qa/contexto.md` | — |
| 3 | MR de código | Nova | `/qa-revisao-suite` | Relatório de revisão (no chat) | **A3**: code review humano |

Fora do ciclo de cada história: `/qa-mapa-sistema` ([02, item 4](02-componente-existente.md#4-mapa-do-sistema)) e `/qa-refatoracao-testes` ([02, item 5](02-componente-existente.md#5-testes-que-já-existem)).

**Sem `/` no chat?** Peça em linguagem natural, por exemplo "planeje os testes da PROJ-123 com o qa-framework". O núcleo manda o agente ler o `SKILL.md` da skill na pasta de skills do repositório e seguir o mesmo passo.

A evidência e o relatório estão em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md), [framework/em-espera/](../../framework/em-espera/README.md)). Planos no formato `qa/historias/<CHAVE>/plano.md` continuam valendo no `gate-plano` e na `qa-automacao`.

## 1. Planejar

Numa conversa nova:

```text
/qa-planejar PROJ-123
```

Com o MCP do Jira, o agente lê a história. Sem ele, cole a história (Regras, Critérios de aceite e Definições técnicas) na mesma mensagem.

A skill faz quatro etapas em sequência, na mesma conversa, e grava tudo em `qa/historias/PROJ-123.md` (modelo em [framework/skills/qa-planejar/assets/historia-template.md](../../framework/skills/qa-planejar/assets/historia-template.md)):

| Seção do arquivo | O que tem |
|---|---|
| 1. Itens da história | `REGRA-n`, `CA-n`, `DT-n`, com o texto original resumido, e o **escopo**: o que a história muda e o que não será testado aqui, com o motivo |
| 2. Ambiguidades, lacunas e perguntas | `AMB-n` (com as leituras possíveis), `LAC-n`, `RNF-n` e as perguntas `P-n`, cada uma com origem, destinatário (PO, dev, QA, outro time), por que importa e uma sugestão de resposta |
| 3. Riscos | O que a história toca e quem mais lê ou escreve (pelo **mapa do sistema**); uma linha por item do checklist **RS-01 a RS-16** e **PF-01 a PF-09**, sempre com fonte (garantia como idempotência, lock ou timeout só conta com prova no código ou no mapa; sem prova, é "não sei"); `RISCO-n` com impacto × probabilidade e tratamento |
| 4. Cenários por camada | `CEN-n`, com a coluna **Verifica** (tudo o que o fluxo confere), a técnica, a camada e o porquê da camada; a matriz de rastreabilidade |
| 5. Casos do Zephyr | Um caso por fluxo, em Gherkin, com os campos Crítico, Regressivo, Status, Stack, Tipo de teste e Funcionalidade |
| 6. Suposições, lacunas e perguntas | O bloco de fechamento |

No chat, o agente mostra **só o resumo**: os números, as 5 perguntas mais críticas, os riscos altos e as suposições. O detalhe está no arquivo.

- **Leve as perguntas ao refinamento.** Com as respostas, rode `/qa-planejar PROJ-123` de novo, numa conversa nova, colando as respostas. A skill atualiza o arquivo: troca cada "a confirmar (P-n)" pelo resultado e leva a regra confirmada para o `qa/contexto.md`. Se o plano já estava aprovado, a `versao` sobe e o `status` volta para `em-aprovacao`.
- **Sem mapa do sistema**, a análise de risco sai mais pobre e avisa. Num componente sem mapa, rode antes o `/qa-mapa-sistema`.
- **Cenários de uat** ("integração entre sistemas" e "funcional (uat)") vão para o `<componente>-api-test` ([04](04-projeto-de-teste-do-ambiente-integrado.md)).
- **Granularidade:** nas camadas integrada, funcional, de contrato, de integração entre sistemas e E2E, há **um cenário por fluxo**, com todas as verificações na coluna Verifica. Concorrência, duplicidade, ordem de eventos e falha de dependência são outro fluxo, e cada um tem o seu cenário. A camada de unidade continua granular (T-27). Toda camada pertinente ao componente tem cenário, ou a ausência é justificada.
- **Casos do Zephyr:** um caso por fluxo, só dos cenários funcionais, de contrato, de integração entre sistemas e E2E. Que os integrados não sejam cadastrados e o valor do campo Stack são **suposições a confirmar** com o time e o CoE (a skill marca isso no arquivo).

**O agente para e pede aprovação** (N-01). Revise o arquivo e peça ajustes na mesma conversa.

## A aprovação do plano (A1 e A2)

O plano é aprovado **antes do código de teste**, **na conversa com o agente** ([ADR-0022](../adr/0022-aprovacao-local-do-plano.md)):

1. Leia `qa/historias/PROJ-123.md` inteiro, não só o resumo do chat.
2. Responda **"aprovo"** (ou "aprovado"). "Ok" ou "pode seguir" no meio de outra frase não contam, e o agente pergunta de novo.
3. O agente grava no arquivo `status: aprovado` e o bloco `aprovacao`: `modo: local`, quem aprovou (`git config user.name`), a data e a versão aprovada.
4. **Zephyr:** cadastre os casos da seção 5. Com o MCP do Zephyr, o agente mostra o que vai criar e espera o "sim" (N-08). Sem ele, cadastre à mão. Anote as chaves no arquivo da história.
5. O plano vai **no mesmo MR dos testes**. O revisor vê o plano e o código juntos, e o checklist da `qa-revisao-suite` confere se os testes seguem o plano.

**A conferência:** o framework não traz gate de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). Antes do push, o `gate-plano` recusa teste marcado com `@Tag("PROJ-123")` se o plano não estiver `aprovado` com quem aprovou, a data e a mesma versão do arquivo ([05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)). No MR, quem confere é o revisor.

**Mudou o escopo depois?** Peça ao agente para atualizar o plano: a `versao` sobe, o `status` volta para `em-aprovacao` e você aprova de novo. O diff do arquivo no MR mostra o que mudou.

**Quer uma segunda pessoa antes do código?** É decisão do time, não do framework: abra um MR só com o plano (`QA: plano PROJ-123`), registre `modo: mr` e rode o `gate-plano` com `--ref origin/<branch de destino>`, para ele ler o plano na branch de destino.

**Sugestão de processo** (decisão da empresa, não do framework): "plano de testes aprovado" na DoR e "casos do Zephyr como `automatizado` ou `manual`" na DoD.

## 2. Automatizar

Numa conversa nova, **uma camada por vez**. Se a história for grande, uma camada por conversa:

```text
/qa-automacao PROJ-123 — só a camada funcional
```

- O agente lê `qa/historias/PROJ-123.md`. Se o `status` não for `aprovado`, **ele para** e pede que você aprove o plano antes (na conversa do planejamento).
- Lê o `qa/contexto.md` (seção "Convenções de teste do projeto") e reutiliza o suporte que já existe: classe base, factories, fábrica de esperados, classe de dependências.
- Implementa **exatamente** os cenários aprovados, cada um na camada decidida, com:
  - `@Tag("PROJ-123")` e os IDs dos CAs no começo do `@DisplayName` (T-19). Nada mais de rastreabilidade no código;
  - RestAssured, JsonUnit, AssertJ, Awaitility e WireMock, em vez de código próprio (T-23). A lib que falta entra pelo catálogo, no mesmo MR;
  - massa própria, sem espera fixa e com o documento inteiro numa asserção, contra um esperado reutilizável (T-06, T-24);
  - **nenhum código de evidência**, a não ser o da ferramenta que o projeto já usa (T-20).
- Cenários "a confirmar (P-n)" não são automatizados: ficam listados como pendentes.
- Roda a camada. Falha por defeito do código **não** muda o teste (N-06): vira defeito reportado, e o teste **fica no `check`, falhando** ([T-28](#teste-que-expõe-um-defeito-t-28)).
- Sem suporte de teste no projeto, cria um pequeno, com Testcontainers e embedded, como o pack `java-spring` descreve, e diz isso no resumo ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)). Se o projeto já tem um suporte sem embedded, não o reescreve: a lacuna vai para o resumo.
- Atualiza o arquivo da história (Status `automatizado` e `Classe#metodo` nos casos) e o `qa/contexto.md` com o suporte que criou.
- Cenários do `-api-test`: abra os dois projetos no mesmo workspace e peça só esses cenários lá.

Rode os testes e as verificações na máquina ([05](05-testes-locais.md)) e abra o MR.

### Teste que expõe um defeito (T-28)

Quando o código contraria a regra ou o contrato aprovados, o teste falha, e **o `check` fica vermelho de propósito**. O agente não tira o teste do `check` (tag que o build exclui, `@Disabled`, `assumeTrue`, outro source set): sem a falha à vista, o defeito some do pipeline. A `qa-revisao-suite` aponta o teste retirado sem exceção (RV-28).

O defeito vai para o resumo, com o teste, o esperado, o obtido e o arquivo:linha provável. Se o time decidir adiar a correção:

1. O agente **propõe** a linha de exceção (ID `EXC-n`, motivo, aprovador, validade) e não a grava sozinho.
2. Uma pessoa (o tech lead, por exemplo) responde **"sim"** na conversa.
3. O agente grava a linha em `.qa/local/excecoes.md` ([07, item 4](07-manter-e-atualizar.md#4-exceções-aos-inegociáveis-qalocalexcecoesmd)) e só então tira o teste do `check`, citando o ID.

A convenção do projeto de excluir testes do `check` vale para o que o time já marcou. Ela não autoriza o agente a excluir os testes que ele mesmo escreveu. Regra e checklist: [regras e verificações](../referencia/regras-e-verificacoes.md).

## 3. Revisar a suíte

Numa conversa nova, com o MR aberto:

```text
/qa-revisao-suite revise os testes do MR da PROJ-123
```

A skill lê cada teste junto com o código de produção, aplica o checklist de revisão (RV-01 a RV-44) e procura **o que os testes não verificam**, inclusive regra da história que o código não implementa. Devolve um relatório com severidade (bloqueante, importante, sugestão), arquivo e linha.

O **code review é a A3**: o revisor humano decide (N-09). O agent `qa-revisor` (extra `agentes`) faz a mesma revisão sem alterar nada.

## Atalhos e cuidados

- **História pequena** (uma regra, sem integração): a `qa-planejar` continua obrigatória, mas o arquivo sai curto. A aprovação continua obrigatória.
- **O agente pulou uma etapa ou escreveu teste sem plano aprovado:** diga "siga o qa-framework: N-01" e registre o caso no piloto ([07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto)).
- **Relatório para negócio e auditoria:** em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Até a biblioteca nova existir, a prova de execução é o relatório do JUnit do `qa:testes`, com os `@DisplayName` em linguagem de negócio.
