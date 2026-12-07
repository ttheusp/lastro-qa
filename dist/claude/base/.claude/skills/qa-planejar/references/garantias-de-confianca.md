---
id: garantias-de-confianca
camada: nucleo
descricao: Pontos de aprovação humana, protocolo de suposições e lacunas, e o que o agente não pode fazer sozinho.
---
# Garantias de confiança

Um dev sem formação em QA, com o framework, deve chegar ao resultado de um QA experiente. Isso só é verdade se houver **checagem humana nos pontos certos** e se o agente for **honesto sobre o que não sabe**.

## Pontos de aprovação humana

| Ponto | O que é aprovado | O que o agente apresenta | O agente não faz antes da aprovação |
|---|---|---|---|
| **A1 – Plano** | Estratégia: cenários por camada, riscos e prioridades | Matriz de rastreabilidade + cenários com camada, técnica e justificativa + suposições, lacunas e perguntas | Escrever código de teste |
| **A2 – Cenários** | Casos em Gherkin e o agrupamento no Zephyr | Lista de casos com steps e o que fica só no unitário | Cadastrar no Zephyr, escrever código |
| **A3 – Code review da suíte** | Código de teste | Relatório de revisão (checklist com IDs, mutantes sobreviventes, flakiness) | Declarar a suíte aprovada |
| **A4 – Escrita externa** | Cada escrita em Jira, Zephyr ou GitLab | O conteúdo exato que vai ser gravado | Gravar |

**Como pedir:** termine a resposta com "Aprova este plano? (sim / ajustes)". Não continue enquanto não houver uma resposta explícita. "Ok" para outra coisa não conta.

## Protocolo de suposições, lacunas e perguntas

- **Suposição:** quando der para seguir com uma hipótese razoável. Declare a hipótese e o impacto se ela estiver errada. Exemplo: "Assumi que o limite é inclusivo. Se não for, CEN-02 muda."
- **Lacuna:** quando falta informação para concluir. Diga o que falta e onde provavelmente está (história, contrato, mapa, outro time).
- **Pergunta:** algo que **alguém** precisa responder. Diga para quem: PO, dev, QA, time dono de outro componente.
- **Nunca** transforme uma suposição em regra de negócio no teste sem registrá-la (N-07). Um teste que codifica uma suposição traz um comentário com a referência à pergunta.

## O que costuma ser esquecido (traga sempre para a discussão)

- Concorrência e *lost update*.
- Idempotência de API e de consumidor.
- Ordem, duplicidade e reprocessamento de eventos Kafka.
- Índices para as consultas novas.
- Transições inválidas e regressão de estado.
- Comportamento quando a dependência está lenta ou fora.
- Dados históricos já existentes em produção (migração e compatibilidade).

## Checklists aplicáveis por humano e por agente

Os checklists em `conhecimento/checklists/` são escritos para que **um humano consiga aplicá-los sem o agente** e para que o agente cite cada item pelo ID. A revisão do agente é um **insumo** do code review humano, não um substituto dele.
