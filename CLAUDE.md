# CLAUDE.md

Este é o repositório do **framework corporativo de QA assistido por IA** (back-end Java/Spring) e da sua **aplicação de referência fictícia**.

> Este arquivo orienta quem **constrói** o framework. Ele não é o arquivo que o framework distribui para os times.

## Fonte de contexto

Leia [docs/00-briefing.md](docs/00-briefing.md) **por inteiro** antes de começar qualquer tarefa. As decisões aprovadas ficam em [docs/adr/](docs/adr/). Em caso de conflito, valem o briefing e os ADRs aceitos, não este resumo.

## Regras de trabalho (resumo da seção 2 do briefing)

1. Escreva respostas e artefatos em **português do Brasil**. Código e identificadores podem ficar em inglês.
2. Trabalhe **em fases** (seção 12). Ao fim de cada fase, **pare e espere a aprovação** do mantenedor.
3. Entregue **arquivos prontos para uso**, não explicações genéricas.
4. Em trade-offs: apresente as opções, **recomende uma** e justifique.
5. Registre decisões relevantes como **ADR** em `docs/adr/NNNN-titulo.md` (contexto, opções, decisão, consequências).
6. Declare suposições e lacunas. **Não invente** regras de negócio nem fatos sobre a empresa. Na dúvida, pergunte.
7. Antes de decidir sobre formatos de customização de agentes (instruções, skills, agents, prompt files, MCP), **consulte a documentação oficial atual**. Esses formatos mudam rápido.
8. **Nada de dados, nomes de sistemas ou código internos reais.** A aplicação de referência é fictícia.
9. As decisões da seção 6 do briefing são **requisitos**. Se discordar de alguma, sinalize antes de mudar.


Mapa da Fase 1: [arquitetura](docs/01-arquitetura.md) · [estrutura de diretórios](docs/02-estrutura-de-diretorios.md) · [mapa do sistema](docs/03-mapa-do-sistema.md) · [ADRs](docs/adr/README.md) · [pesquisa](docs/pesquisa/)
