# 0002 – Camadas de conhecimento e precedência

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 8.3 e 6.10

## Contexto

- O briefing pede camadas com precedência clara (corporativo → tecnologia/domínio → repositório) e customização local sem quebrar o padrão corporativo.
- Os agentes **não aplicam precedência sozinhos**. O Copilot combina os arquivos aplicáveis sem uma ordem geral. O Codex concatena da raiz para o cwd. O Claude Code trata a memória como contexto, não como configuração imposta ([pesquisa](../pesquisa/2026-11-30-formatos-de-agentes.md)). Por isso a precedência precisa estar **escrita nas instruções** e ser **verificada no CI**.

## Opções

1. **"O mais específico sempre vence."** É simples, mas um repositório poderia desligar as garantias de confiança (6.10), por exemplo permitindo gerar código sem aprovar o plano.
2. **"O corporativo sempre vence."** É rígido demais: impede convenções legítimas do time, como nomes de pacote ou o padrão do builder de massa.
3. **O mais específico vence, exceto os inegociáveis do núcleo, que só podem ser desviados com uma exceção registrada.**

## Decisão

**Opção 3**, com três camadas:

| Camada | Exemplos | Mecanismo |
|---|---|---|
| **N1 – Núcleo** | Seção 6 do briefing. **Inegociáveis** marcados como `[INEGOCIÁVEL]` | Arquivos e blocos gerenciados pelo sync |
| **N2 – Packs** | `java-spring`, `kafka`, `postgresql`, `rest-api`, packs internos do overlay ([ADR-0005](0005-complemento-interno-overlay.md)) | Opt-in em `packs=` no manifesto. Gerenciados pelo sync |
| **N3 – Repositório** | Convenções do time, exceções, fragmento do mapa | Fora dos blocos gerenciados e em `.qa/local/`. Nunca sobrescrito |

Regras que vão escritas no núcleo:

1. **Inegociável não se relaxa.** Para desviar, é preciso uma entrada em `.qa/local/excecoes.md` com regra, motivo, escopo, aprovador e validade. O agente cita a exceção sempre que a usa. Sem exceção, o agente recusa o desvio e explica o motivo.
2. Fora dos inegociáveis, **N3 > N2 > N1**.
3. **Conflito entre packs:** o agente não escolhe. Ele mostra o conflito e pergunta.
4. **Um pedido do usuário na conversa** pode mudar N2 e N3. Se ele contrariar um inegociável, o agente avisa e pede que a exceção seja registrada.

**Critério para um item ser inegociável:** se ele for violado, a confiança da seção 6.10 se perde. A lista final sai na Fase 2. Os candidatos são:

- aprovação humana do plano e dos cenários antes de gerar código;
- as proibições de 6.9;
- a rastreabilidade de 6.5 (toda Regra e todo CA cobertos ou justificados);
- E2E para cenário crítico (6.1);
- aplicar o checklist 6.6.

## Consequências

- Os times podem adaptar o framework sem fork.
- `.qa/local/excecoes.md` vira um registro auditável dos desvios, útil para auditoria e para medir a adoção.
- O CI (`qa-framework:check`) falha se um arquivo ou bloco gerenciado for editado. Ele também avisa sobre exceções vencidas.
  - **Nota de 14/12/2026 ([ADR-0026](0026-sem-templates-de-ci.md)):** o framework não traz mais o job `qa-framework:check`. O mesmo `QaSync check` roda na máquina, e o `update` continua recusando sobrescrever arquivo editado à mão.
- A garantia é textual mais CI, não técnica. Um agente pode ignorar uma instrução. A mitigação são os pontos de aprovação humana e a revisão da suíte.

## Suposições e pendências

- Quem aprova as exceções (QA do time? tech lead?) é uma decisão de processo do mantenedor. Fica para a Fase 6.
