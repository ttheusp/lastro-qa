# 0018 – Planejamento numa skill, um arquivo por história e contexto vivo

- **Status:** Aceito em 05/12/2026. O mantenedor aprovou as mudanças e pediu a validação independente (resultado na seção "Validação").
- **Data:** 2026-12-05
- **Origem:** briefing 8.4 (carregar sob demanda, não estourar o contexto) e 6.10; feedback do primeiro uso. Revê o [ADR-0015](0015-artefatos-de-qa-e-aprovacao-do-plano.md) na localização dos artefatos. O rito de aprovação (MR de plano) não muda.

## Contexto

**Custo.** A empresa usa o Copilot com cobrança por token (AI Credits, desde junho de 2026). No primeiro uso, a análise, os riscos, o plano e os casos de **uma** história, feitos numa única conversa com o Sonnet, consumiram uma parte grande da cota mensal. As causas no framework:

- **quatro skills em sequência** (`qa-analise-requisitos` → `qa-analise-risco` → `qa-estrategia-testes` → `qa-design-casos`), cada uma relendo os documentos das anteriores;
- referências repetidas entre as skills (`riscos-sistemicos.md` em 5 delas, `rastreabilidade.md` em 6), lidas de novo a cada etapa;
- quatro documentos longos de saída, com a matriz e os riscos repetidos;
- um núcleo de 11 KB em toda requisição;
- a conversa única: a cada passo, o modelo relê todo o histórico acumulado.

**Arquivos demais.** Cada história gerava `qa/historias/<CHAVE>/` com 4 a 7 arquivos. Nenhum guardava o conhecimento que vale para as próximas histórias.

**Granularidade.** Os casos funcionais saíram granulares demais: um caso para "datas do metadado em UTC", outro para "origem no metadado", embora os dois sejam verificados no mesmo fluxo.

**Requisito do mantenedor:** não perder a cobertura. O planejamento do primeiro uso foi considerado muito bom (riscos, índices, cenários).

## Opções

1. **Manter as 4 skills** e só pedir saídas mais curtas. Mantém a releitura e as referências repetidas.
2. **Juntar em 2** (análise + risco; estratégia + casos). Corta metade da releitura, mas mantém dois documentos e uma passagem de contexto.
3. **Juntar em 1** (`qa-planejar`), com um único arquivo, as mesmas checklists e uma tabela de quando ler cada referência.

## Decisão

**Opção 3**, com estas regras:

- **`qa-planejar`** faz as quatro etapas em sequência, na mesma conversa, e grava **`qa/historias/<CHAVE>.md`**: itens, ambiguidades e perguntas, riscos (checklist RS e PF completo, com fonte), cenários por camada, rastreabilidade e casos do Zephyr. As checklists e os critérios das quatro skills antigas foram mantidos: sinais de ambiguidade, RS-01 a RS-16, PF-01 a PF-09, regras × implementação, impacto × probabilidade, técnicas, camada, onde mora, agrupamento e campos do Zephyr.
- **Granularidade (T-27):** um cenário é uma entrada, um estado ou um fluxo diferente. Nas camadas altas, um cenário e um caso **por fluxo**, com todas as verificações; requisitos que são só mais uma verificação da mesma saída vão para a coluna "Verifica".
- **Contexto vivo `qa/contexto.md`:** regras confirmadas, estados, índices, dependências, convenções de teste, riscos recorrentes e decisões. Lido no início de toda tarefa e atualizado ao fim do planejamento e da automação, só com conhecimento durável. Não repete o mapa do sistema.
- **Uma conversa por etapa** (planejar → automatizar por camada → revisar), descrita no núcleo e nas skills.
- **Núcleo enxuto** (8 KB): inegociáveis, camadas, granularidade, checklist RS, ciclo e sessões. O detalhe fica nas skills, carregadas só quando usadas.
- **Gate de CI:** o plano é `qa/historias/<CHAVE>.md`, com `qa/historias/<CHAVE>/plano.md` aceito por compatibilidade.

## Consequências

- Por história, um arquivo em vez de 4 a 7; por repositório, 4 skills a menos em `.github/skills/`.
- Menos tokens de entrada (sem releitura entre etapas, referências lidas uma vez) e de saída (um documento, em tabelas).
- O dev aprova o plano e os casos juntos, como no ADR-0015.
- Planos antigos (`qa/historias/<CHAVE>/plano.md`) continuam válidos no gate e na `qa-automacao`.
- Risco: uma skill longa pode fazer o modelo pular etapas. Mitigação: as seções numeradas, a lista "Antes de entregar" e a validação independente abaixo.

## Validação

Relatório completo: [docs/pesquisa/2026-12-05-validacao-2.0.0.md](../pesquisa/2026-12-05-validacao-2.0.0.md). Em resumo (Sonnet 5.5, PAG-101 e PAG-105, n = 1):

- **Custo:** −27% e −32% por história, com metade do texto gerado, mesmo com a linha de base já rodando cada etapa numa sessão nova.
- **Qualidade:** os dois juízes cegos preferiram o plano da `qa-planejar`. Granularidade passou de 6 e 4 para 8 e 8; usabilidade, de 5,5 e 4 para 7,5 e 8.
- **Cobertura:** a auditoria das 4 skills achou 18 perdas na primeira versão, todas corrigidas. Os juízes acharam dois desvios (resultado tirado do código ou do contrato; risco sem cenário por pergunta aberta), também corrigidos na skill.
- **Pendente:** bateria com n = 3 nos cenários `planejamento-PAG-10{1,2,5}.yaml` antes de tratar o resultado como gate (ADR-0016).
