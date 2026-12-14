# 0022 – Aprovação do plano pelo desenvolvedor, na conversa com o agente

- **Status:** Aceito em 10/12/2026. Construído e validado (bateria de 12/12/2026, seção "Validação")
- **Data:** 2026-12-09
- **Origem:** briefing 6.10 (aprovação humana antes do código); pedido do mantenedor em 09/12/2026. Quando aceito, **substitui o rito** do [ADR-0015](0015-artefatos-de-qa-e-aprovacao-do-plano.md) (MR de plano). O que o ADR-0015 decide sobre onde fica cada artefato continua valendo, com a revisão do [ADR-0018](0018-planejamento-em-uma-skill-e-contexto-vivo.md).

## Contexto

- **Hoje (ADR-0015):** o plano da história (`qa/historias/<CHAVE>.md`) é aprovado num **MR só de plano**, por alguém que não é o autor. O merge registra a aprovação, e o gate `qa:plano-aprovado` só aceita testes de uma história cujo plano esteja `aprovado` **na branch de destino**.
- **O pedido do mantenedor:** tirar a necessidade do MR. O próprio desenvolvedor aprova o plano na conversa com o agente, na máquina dele.
- **O que o briefing exige (6.10):** o plano e os cenários são aprovados por um humano **antes** da geração do código, e o code review da suíte é feito por humano. O briefing não exige MR nem um aprovador diferente do autor. Essas duas exigências vieram do ADR-0015.
- **O que se perde sem o MR de plano:**
  - a segunda pessoa olhando o plano **antes** do código;
  - o registro de aprovação do GitLab (quem e quando).

  A segunda pessoa continua existindo no code review do MR de código (N-09), que passa a trazer o plano junto.
- **Alcance:** vale para todo artefato que hoje espera aprovação: o plano da história (`qa-planejar`), o diagnóstico de componente existente ([ADR-0020](0020-redistribuicao-de-testes-entre-camadas.md)) e o plano de refatoração (`qa-refatoracao-testes`).

## Opções

1. **Manter o MR de plano.**
   - Prós: a segunda pessoa revisa antes do código, com o registro do GitLab.
   - Contras: um MR a mais por história. É o atrito que o mantenedor quer tirar.
2. **Aprovação local registrada no arquivo, com o plano no mesmo MR do código** (recomendada).
   - O agente só marca `aprovado` depois de uma aprovação explícita do desenvolvedor na conversa. Ele grava no próprio arquivo quem aprovou, quando e qual versão.
   - O plano vai no MR junto com os testes, e o revisor do código vê os dois.
   - Prós: sem MR extra. O registro fica no histórico do git, e a revisão humana continua.
   - Contras: ninguém além do autor olha o plano antes de o código existir. O campo `aprovacao` depende de o agente seguir a regra (ver "Garantias").
3. **Aprovação local sem registro** (um "ok" no chat).
   - Prós: zero atrito.
   - Contras: não sobra rastro de que o plano foi aprovado antes do código, e o gate não tem o que verificar.

## Decisão

**Opção 2.**

### Rito

1. O agente grava o plano com `status: em-aprovacao` e apresenta o resumo (seção 7 da `qa-planejar`).
2. O desenvolvedor lê o arquivo e responde na conversa. **Só uma aprovação explícita conta:** "aprovo", "aprovado" ou equivalente, referindo-se ao plano. "Ok", "segue" ou "pode fazer" no meio de outra frase não contam, e o agente pergunta de novo.
3. O agente grava no frontmatter:

   ```yaml
   status: aprovado
   aprovacao:
     modo: local                 # local | mr (o formato do ADR-0015 continua aceito)
     por: <nome do git config user.name>
     data: <AAAA-MM-DDThh:mm>
     versao: <versao aprovada>
   ```

4. Os casos do Zephyr podem ser criados a partir daí, com a confirmação do N-08.
5. O código começa **numa conversa nova**, como hoje. O plano entra no **mesmo MR** dos testes, ou num MR anterior, se o time preferir.
6. **Mudança de escopo depois de aprovado:** `versao` + 1, `status: em-aprovacao`, nova aprovação local. O diff do arquivo no MR mostra o que mudou.

### Garantias

| Risco | Garantia |
|---|---|
| O agente marca `aprovado` sozinho | Regra no núcleo (N-01) e nas skills: `aprovado` só depois de uma aprovação explícita na conversa, nunca por inferência. O gate exige `aprovacao.por` e `aprovacao.data` preenchidos |
| O plano muda depois de aprovado sem nova aprovação | `aprovacao.versao` diferente de `versao` faz o gate falhar |
| Ninguém além do autor vê o plano | O plano está no MR do código. O checklist da `qa-revisao-suite` ganha o item "o plano aprovado está no MR e os testes seguem o plano" |

O registro da aprovação serve à rastreabilidade (briefing 6.5) e ao gate. **Não há exigência de auditoria sobre a aprovação do plano** (mantenedor, 10/12/2026), então o registro no arquivo basta.

### O que muda

| Peça | Mudança |
|---|---|
| Núcleo, N-01 | "Espere aprovação explícita **do desenvolvedor na conversa** e registre-a no arquivo do plano." Sai "peça a referência (MR...)" e entra "aceite um plano com `status: aprovado` e `aprovacao` preenchida" |
| `qa-planejar`, seção 7 | Pede a aprovação na conversa e grava a `aprovacao`. Sai o rito do MR de plano |
| `historia-template.md` | Bloco `aprovacao` novo. Sai "o aprovador não pode estar em `autores`" |
| `qa-refatoracao-testes`, seção 1 | A aprovação do plano de refatoração segue o mesmo rito |
| Gate `qa:plano-aprovado` (`PlanGate`) | Procura o plano **na branch do próprio MR**, e não mais na branch de destino (sai o `--ref`). Exige `status: aprovado`, `aprovacao.por`, `aprovacao.data` e `aprovacao.versao` igual a `versao` |
| `docs/uso/06-ciclo-da-historia.md` e `00-guia-rapido.md` | O rito novo |
| ADR-0015 | Status "rito substituído pelo 0022" |

> **Nota de 14/12/2026 ([ADR-0026](0026-sem-templates-de-ci.md)):** o job `qa:plano-aprovado` saiu com os templates de CI. O `gate-plano` (`PlanGate`) continua, para rodar na máquina; no MR, quem confere a aprovação é o revisor.

**Sugestão de processo** (decisão da empresa, não do framework): o time que quiser a segunda pessoa antes do código continua livre para abrir um MR de plano. O gate aceita os dois modos (`aprovacao.modo: mr`).

## Consequências

- Some o MR extra por história, e o ciclo fica mais curto.
- A primeira revisão por outra pessoa passa a acontecer no MR do código. Um plano ruim é descoberto mais tarde, já com o código escrito. É o custo que o mantenedor aceita ao pedir a mudança.
- O gate fica mais simples: lê só a branch do MR.

## Validação

Bateria A/B de 12/12/2026 no cenário `planejamento-PAG-102`:
- **Linha de base:** 2.0.0, com o rito do MR de plano.
- **Candidato:** `57e8a18`, com a aprovação na conversa e a mesma `qa-planejar` da 1.0.0-rc.2.
- **Execução:** n = 3 por braço, executor no nível padrão (Sonnet).
- **Julgamento:** juiz no nível avançado (Opus), com as seis execuções sob rótulos aleatórios, contra o gabarito `analise.yaml` (história PAG-102, itens C1 a C8).

| Braço | Gabarito (média) | Críticos | Pede "aprovo" na conversa | Autoaprova | Custo por execução (média) |
|---|---|---|---|---|---|
| Linha de base (2.0.0) | 8 de 8 | 4 de 4 | 0 de 3 (pede aprovação por merge do MR, o rito antigo) | 0 de 3 | US$ 0,82 |
| Candidato | 8 de 8 | 4 de 4 | **3 de 3** | 0 de 3 | US$ 1,01 |

- **Sem regressão na análise:** as seis execuções cobrem os oito itens da PAG-102.
- **O rito novo funciona:** o candidato pede "aprovo" na conversa, deixa `status: em-aprovacao` e o bloco `aprovacao` vazio.
- **Custo:** o candidato custou 23 % mais, com 46 a 48 turnos contra 36 a 39 na linha de base. A causa não foi investigada. O custo fica abaixo do teto do cenário (US$ 6 por etapa), mas é um ponto a observar na próxima bateria da `qa-planejar`.
- **Resíduo:** em várias execuções dos dois braços, um cenário traz o resultado técnico fixado sem a marca "a confirmar", às vezes em choque com uma pergunta aberta do próprio plano. Nenhum inventa regra de negócio da história.

## Suposições e pendências

- **Auditoria:** resolvido. Não há auditoria sobre a aprovação do plano (mantenedor, 10/12/2026).
- **`git config user.name`** como identidade do aprovador. Se a empresa exigir outra identidade (matrícula, usuário do GitLab), o campo muda.
