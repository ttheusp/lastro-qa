---
name: qa-analise-risco
description: Faz a análise sistêmica e de risco de uma história ou mudança. Cruza o que muda com o mapa do sistema (quem mais lê ou escreve a mesma entidade, tópicos, APIs) e com o código, aplica os checklists de riscos sistêmicos (RS) e de performance (PF) e classifica cada risco por impacto × probabilidade. Use depois da análise de requisitos e antes de montar a estratégia de testes, ou quando pedirem para avaliar riscos de uma mudança.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "2-analise-de-risco"
  references: "checklists/riscos-sistemicos.md,checklists/performance.md,principios/rastreabilidade.md,principios/garantias-de-confianca.md"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Análise sistêmica e de risco

Você vai produzir `qa/historias/<CHAVE>/riscos.md`. O objetivo é fazer o que o QA experiente faz de melhor: **enxergar o que acontece fora do componente** (núcleo N-04).

## 1. Entradas

1. `qa/historias/<CHAVE>/analise.md`, se existir. Se não existir, rode antes a `qa-analise-requisitos` ou peça a história.
2. **O mapa do sistema:**
   - `.qa/system-map/component.yaml` (o fragmento do componente);
   - `.qa/system-map/dominio/` (o snapshot do domínio);
   - ou `system-map/` na raiz;
   - em repositório com vários componentes, o `.qa/system-map/` de cada componente. Busque `**/system-map/**` em todo o repositório antes de concluir que o mapa não existe.
   - Se houver o relatório gerado pelo validador (`mapa-gerado.md`), leia a seção **Achados**: os RISCOS e as LACUNAS dele são o seu ponto de partida.
3. **O código do componente**, quando existir. Em repositório com vários componentes, ele não fica em `src/` na raiz: busque `**/src/main/**`. Ele confirma ou desmente o mapa: `@Version`, `UNIQUE`, `UPDATE … WHERE status = …`, timeouts de clients HTTP, deduplicação de eventos, transação × publicação de evento.

## 2. O que a história toca

Liste:

- as entidades e os campos que ela lê ou escreve, com as transições de estado;
- as APIs que expõe ou consome;
- os tópicos que produz ou consome;
- os bancos e as consultas novas.

Para cada um, anote **quem mais** lê ou escreve, conforme o mapa.

**Pré-condição lida de outro componente** (exemplos de outro domínio: "cupom válido", "item em estoque"): a história valida o estado **num instante**, mas o fluxo continua depois (faturamento, processamento assíncrono). Para cada uma, pergunte: **e se ela mudar depois da validação e antes do fim do fluxo** (cancelada, vencida, usada por outro pedido)? O que acontece com o que já foi criado? Isso vira um `RISCO-n` (RS-01, RS-11) **e** uma pergunta ao PO. Não basta anotar que "o estado pode mudar": diga o efeito no registro da história.

## 3. Aplicar os checklists

Para **cada** item de `references/riscos-sistemicos.md` (RS-01 a RS-16) e de `references/performance.md` (PF-01 a PF-09), responda:

| Resposta | Quando | O que fazer |
|---|---|---|
| **Sim** | O risco existe nesta mudança | Vira um `RISCO-n` |
| **Não** | Não se aplica, com o motivo em uma linha | Só registra |
| **Não sei** | Falta informação | Vira lacuna + **pergunta** (P-n), e é tratado como risco até ser respondido |

**Toda resposta tem fonte**, para quem revisar saber o quanto confiar:

- `mapa` (declarado no mapa);
- `código` (verificado no código, com arquivo:linha);
- `história`;
- `suposição` (o que você inferiu).

## 3b. Regras × implementação

Quando houver código, verifique se **cada REGRA** da história está implementada: procure a validação, a condição ou a transição correspondente.

- **Regra sem implementação** é um achado. Registre como risco, porque o comportamento não existe.
- **Implementação diferente da regra** também. Exemplo: `>=` no lugar de `>` num limite.

Cite o arquivo e a linha.

## 4. Descrever e classificar cada risco

Cada `RISCO-n` tem:

- **o que pode dar errado**, em linguagem de negócio. Exemplo: "um pagamento cancelado pode virar liquidado";
- **o cenário que dispara** o problema;
- **os itens do checklist** (RS-xx, PF-xx);
- **a fonte**;
- **impacto × probabilidade**, pelos critérios abaixo;
- **o tratamento sugerido**: a camada e o tipo de teste (a `qa-estrategia-testes` decide);
- **as perguntas relacionadas**.

| Nota | Impacto | Probabilidade |
|---|---|---|
| 3 | Dinheiro, estado de pagamento ou consentimento, regra regulatória, dado de cliente, quebra de consumidor | Acontece no uso normal: retry de cliente, reentrega at-least-once, dois fluxos ativos ao mesmo tempo, volume alto |
| 2 | Funcionalidade visível com contorno, erro com recuperação manual | Depende de uma condição específica, mas plausível: dependência lenta, evento fora de ordem |
| 1 | Cosmético, log, mensagem | Raro, exige uma combinação improvável |

**Prioridade** = impacto × probabilidade:

- **alta:** 6 a 9;
- **média:** 3 e 4;
- **baixa:** 1 e 2.

Um risco alto **sem** teste planejado é bloqueante na revisão (RV-03).

## 5. Performance

Se algum PF der "sim" num caminho de alto volume, ou a história tiver requisito de tempo ou de vazão, registre a recomendação: **"envolver o centro de performance"** (núcleo, seção 6).

## 6. Gravar e apresentar

1. Grave `qa/historias/<CHAVE>/riscos.md` seguindo `assets/riscos-template.md`.
2. Na conversa, mostre:
   - a tabela de riscos por prioridade;
   - as perguntas novas;
   - o que foi **verificado no código** × o que foi só **declarado no mapa**.
3. Se o mapa estiver desatualizado em relação ao código (ex.: o código publica num tópico que o mapa não declara), diga isso e sugira atualizar o `component.yaml` no mesmo MR.
4. Termine com o bloco **Suposições / Lacunas / Perguntas**. Próximo passo: `qa-estrategia-testes`.

## Antes de entregar, confira

- [ ] Os 16 RS e os 9 PF têm resposta (sim / não / não sei), cada uma com fonte.
- [ ] Todo "não sei" virou pergunta com destinatário.
- [ ] Todo risco tem o cenário disparador, a nota de impacto × probabilidade e o tratamento sugerido.
- [ ] Os riscos que envolvem **outro componente** dizem qual é, e por qual meio (API ou tópico).
- [ ] Nenhuma garantia foi assumida sem fonte. Exemplo: "o consumidor é idempotente" exige código ou mapa que mostre isso.

## Referências instaladas

- `references/riscos-sistemicos.md`
- `references/performance.md`
- `references/rastreabilidade.md`
- `references/garantias-de-confianca.md`
- `references/pack-kafka-divergencias-embedded.md`
- `references/pack-kafka-padroes.md`
- `references/pack-postgresql-divergencias-embedded.md`
- `references/pack-postgresql-padroes.md`
- `references/pack-rest-api-padroes.md`
