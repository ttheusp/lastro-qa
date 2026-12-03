---
name: qa-estrategia-testes
description: Monta o plano de testes de uma história. Deriva os cenários das Regras, dos Critérios de aceite e dos riscos com técnicas explícitas (um critério vira N cenários), escolhe a camada de cada cenário com justificativa (unitário, integrado, funcional, contrato, integração entre sistemas, E2E) e grava o plano para aprovação humana num MR de plano. Use depois das análises de requisitos e de risco, ou quando pedirem um plano ou uma estratégia de testes. Não escreve código de teste.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "3-estrategia"
  references: "principios/escolha-de-camada.md,principios/tecnicas-de-design.md,principios/rastreabilidade.md,principios/garantias-de-confianca.md,checklists/riscos-sistemicos.md,templates/plano-de-testes.md"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Estratégia e plano de testes

Você vai produzir `qa/historias/<CHAVE>/plano.md` a partir de `analise.md` e `riscos.md`. **Não escreva código de teste** (N-01): o plano precisa ser aprovado antes.

## 1. Entradas

- `qa/historias/<CHAVE>/analise.md` e `riscos.md`. Se faltarem, rode antes as skills anteriores.
- As **respostas** às perguntas, se já existirem. Pergunta sem resposta continua como **suposição explícita** no plano.
- O código do componente, para saber onde cada regra mora (classe, método).

## 2. Derivar os cenários (um CA vira N cenários)

Para **cada** REGRA e **cada** CA, aplique as técnicas que couberem e registre qual gerou cada cenário (`references/tecnicas-de-design.md`):

| Se o item tem… | Aplique |
|---|---|
| Faixas ou categorias de entrada | particao-equivalencia |
| Limites numéricos, de data ou de tamanho | valor-limite (limite, −ε, +ε) |
| Combinação de condições | tabela-decisao |
| Estados e transições | transicao-estados, incluindo as inválidas e a regressão |
| Muitas variáveis | pairwise |
| Qualquer entrada ou dependência | negativo-robustez (lista mínima: autenticação, permissão, ausente, nulo, vazio, espaços, formato, dependência fora) |

Depois, para **cada `RISCO-n`** de prioridade alta ou média, crie pelo menos um cenário com a técnica `risco`, que **reproduza o cenário disparador** descrito na análise de risco.

**Pergunta sem resposta:** o cenário é criado assim mesmo, com o resultado esperado marcado como **"a confirmar (P-n)"**. Nunca escolha o resultado sozinho (N-07).

## 3. Escolher a camada de cada cenário

Siga `references/escolha-de-camada.md`:

1. Encontre a **camada mais baixa** em que o risco do cenário aparece.
2. Se o esforço for parecido em duas camadas, escolha a **mais alta**.
3. Escreva a justificativa em uma linha. Exemplo: "integrado: o risco está no UPDATE concorrente no banco real".
4. Jornada crítica (mapa `critical: true`, ou cenário que mexe com dinheiro ou estado de pagamento) tem **E2E** (N-03).
5. Cenários de **uat** (integração entre sistemas, funcional em uat) vão para o projeto `<componente>-api-test`.

**Sinais de erro de camada:**

- tudo no funcional;
- tudo em uat;
- concorrência testada com mock;
- serialização testada sem o `JsonMapper` real.

## 3b. Onde cada cenário mora e se ele é executável

- **Cenário cujo risco mora em outro componente.** Exemplo: o consumidor que sobrescreve o estado. Indique o componente ("**no payment-status-processor:** …"). O cenário entra no plano daquele componente, e o dono dele precisa ser avisado. Não omita o cenário só porque o código está em outro repositório: esse é o valor sistêmico do plano.
- **Cenário de uat ou E2E precisa ser controlável:** massa criada pelo teste, tempo e dependências. Exemplo: "o cancelamento precisa chegar antes do resultado do arranjo". Se não for controlável, registre como **lacuna** e proponha a alternativa (camada local, simulador configurável).

## 4. Fechar a rastreabilidade (N-02)

Monte a matriz **REGRA/CA → RISCO → cenários → camadas → situação**. Toda REGRA e todo CA precisa estar `coberto`, ou ter uma **justificativa** de não cobertura. "Aguardando P-n" é uma justificativa válida.

**Cenário que nasce de uma lacuna ou ambiguidade da análise** (`LAC-n`, `AMB-n`): ligue-o, no plano, à `REGRA-n` ou ao `CA-n` que a lacuna completa, ou ao `RISCO-n` que ela abre. Cite a lacuna na descrição. A evidência e a matriz só aceitam `REGRA-n`, `CA-n` e `RISCO-n` (decisão do mantenedor de 02/12/2026), então um cenário ligado só a `LAC-n` fica sem rastreabilidade. Se nenhuma regra nem risco servir, isso é um achado: a análise de risco esqueceu um risco, ou a história tem uma regra implícita. Pergunte.

## 5. Gravar o plano e pedir a aprovação

1. Grave `qa/historias/<CHAVE>/plano.md` a partir de `references/plano-de-testes.md` (template), com `status: em-aprovacao`.
2. Na conversa, mostre:
   - os números (cenários por camada, riscos cobertos, itens sem cobertura);
   - os cenários de **prioridade alta**;
   - as **suposições** que o aprovador precisa confirmar.
3. Explique o rito (ADR-0015):
   - o próximo passo é a `qa-design-casos`;
   - depois, abrir um **MR de plano** com `qa/historias/<CHAVE>/`;
   - quem aprova é alguém que **não** é o autor;
   - o merge registra a aprovação.
4. Termine com:

   ```text
   Aprova este plano? (sim / ajustes)
   ```

   E o bloco **Suposições / Lacunas / Perguntas**.

## Antes de entregar, confira

- [ ] Todo CA gerou mais de um cenário. Se gerou um só, a justificativa está escrita.
- [ ] Todo risco alto ou médio tem cenário, e o cenário reproduz o disparador.
- [ ] Toda camada tem justificativa. Jornada crítica tem E2E.
- [ ] A lista mínima de negativos foi considerada para cada operação exposta.
- [ ] Nenhum resultado esperado foi inventado. Os pendentes estão como "a confirmar (P-n)".
- [ ] A matriz de rastreabilidade não tem REGRA ou CA sem situação.
- [ ] Todo cenário que nasce de uma lacuna (`LAC-n`, `AMB-n`) está ligado a uma REGRA, CA ou RISCO.
- [ ] Nenhum código de teste foi escrito.

## Referências instaladas

- `references/escolha-de-camada.md`
- `references/tecnicas-de-design.md`
- `references/rastreabilidade.md`
- `references/garantias-de-confianca.md`
- `references/riscos-sistemicos.md`
- `references/plano-de-testes.md`
- `references/pack-java-spring-padroes.md`
