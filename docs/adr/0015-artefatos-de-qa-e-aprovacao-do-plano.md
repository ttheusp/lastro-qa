# 0015 – Onde ficam os artefatos de QA e como o plano é aprovado

- **Status:** Proposto. A localização dos artefatos (um arquivo por história, `qa/contexto.md`) e a ligação por `@Tag` foram revistas no [ADR-0018](0018-planejamento-em-uma-skill-e-contexto-vivo.md) e no [ADR-0017](0017-evidencia-em-espera.md). O **rito de aprovação (MR de plano) foi substituído** pela aprovação local do [ADR-0022](0022-aprovacao-local-do-plano.md) em 10/12/2026; o MR de plano continua aceito como opção do time.
- **Data:** 2026-12-01
- **Origem:** briefing 6.5 (rastreabilidade), 6.8 (auditoria), 6.10 (aprovação antes do código) e as respostas do mantenedor em 01/12/2026

## Contexto

- **Hoje:** o QA do time monta o plano. **Não há padrão** de onde ele fica: às vezes num comentário da história, às vezes em lugar nenhum.
- **Tendência:** o papel de QA dedicado vai diminuir, e o plano passa a ser feito pelo **agente com os devs**.
- O framework exige aprovação humana do plano (A1) e dos cenários (A2) **antes** do código (N-01). Sem um lugar e um rito definidos, essa aprovação vira um "ok" no chat, sem visibilidade nem registro. Isso não atende a auditoria nem deixa o processo previsível.

## Opções

1. **Só no chat da IDE.** Zero atrito, mas zero visibilidade: ninguém além do dev vê, e não sobra registro.
2. **Só na história do Jira** (comentário ou anexo). O PO e o negócio veem. Mas o artefato não é versionado com o código, é difícil revisar mudanças, a aprovação fica num comentário solto e o agente precisaria escrever no Jira (a onda 1 do ADR-0006 é só de leitura).
3. **Só no Zephyr.** Bom para os casos, mas a análise de requisitos, os riscos e a estratégia por camada não cabem num caso de teste.
4. **Cada artefato no seu lugar natural, com a aprovação num MR de plano.**

## Decisão

**Opção 4.**

| Artefato | Onde fica | Quem vê |
|---|---|---|
| Análise de requisitos, riscos, plano por camada | `qa/historias/<CHAVE>/` no repositório do componente: `analise.md`, `riscos.md`, `plano.md` (template em `framework/templates/plano-de-testes.md`) | O time, no GitLab |
| Resumo para o negócio (perguntas abertas, riscos altos, cenários por camada, link do MR) | Comentário na história do Jira | O PO e o negócio |
| Casos de teste (Gherkin + campos) | Zephyr, ligados à história, Status `candidato` ou `manual` depois da A2 | O time e a auditoria |
| Código de teste e evidências | Repositório e artefatos da pipeline (ADR-0011) | O time e a auditoria |

**O rito de aprovação** (A1 + A2 juntas, no **MR de plano**):

1. **No refinamento técnico,** o dev roda as skills (`qa-analise-requisitos` → `qa-analise-risco` → `qa-estrategia-testes` → `qa-design-casos`). O agente grava os arquivos em `qa/historias/<CHAVE>/` com `status: em-aprovacao`.
2. O dev abre um **MR só com o plano** (título `QA: plano PAG-101`). O agente prepara o resumo para o Jira: publica via MCP, com confirmação (N-08), ou o dev cola.
3. **Quem aprova o MR de plano:**
   - **hoje:** o QA do time;
   - **na transição:** um dev que **não** é o autor (de preferência o tech lead), com o QA da vertical revisando **por amostragem**.
   - A aprovação usa o recurso de aprovação de MR do GitLab.
4. **O merge do MR de plano é o registro da aprovação**: quem aprovou, quando e o que foi aprovado, versionado. Nesse momento o agente muda o `status` para `aprovado`, e os casos vão para o Zephyr.
5. **Só então começa o código de teste**, num MR normal. A skill `qa-automacao` lê o `plano.md` aprovado e implementa exatamente aqueles cenários. Uma mudança de escopo atualiza o plano no mesmo MR, e a revisão vê a diferença.

**Gate no CI** (Fase 4): um MR que adiciona testes com `@QaEvidence(historia = "X")` falha se `qa/historias/X/plano.md` não existir com `status: aprovado` na branch de destino.

**Sugestão de processo** (decisão da empresa, não do framework): incluir "plano de testes aprovado" na **DoR** do desenvolvimento e "casos do Zephyr com Status `automatizado` ou `manual`" na **DoD**.

## Consequências

- O plano fica **previsível** (sempre no mesmo lugar e formato), **visível** (MR + comentário no Jira) e **auditável** (merge com aprovador e data).
- A rastreabilidade de 6.5 ganha um ponto fixo: a história leva ao plano, o plano aos casos, os casos aos testes e os testes às evidências.
- Custo: um MR a mais por história, que é pequeno e só tem Markdown. Para histórias triviais, o time pode registrar uma exceção que permite o plano no mesmo MR do código.
- A pasta `qa/historias/` cresce com o tempo. Ela é o histórico de decisões de teste do componente, e não deve ser apagada.

## Suposições e pendências

- **Aprovador obrigatório por caminho** (só quem é dono de `qa/` aprova) exige regras de aprovação do GitLab (Code Owners), que dependem do tier da instância, que é desconhecido. Sem isso, a regra é uma convenção do time, verificada na revisão.
- O formato do comentário no Jira e a decisão de escrever lá via MCP (que hoje é só leitura, ADR-0006) dependem da aprovação deste ADR.
