---
name: qa-refatoracao-testes
description: Refatora testes existentes para o padrão do framework (legibilidade, massa por factories, asserções completas, sem espera fixa nem dependência entre testes, camada certa) SEM perder eficácia. Toda mudança preserva ou aumenta o que o teste verifica, e teste que codifica um comportamento duvidoso vira pergunta, não "correção". Respeita o framework de teste do projeto (JUnit 5 ou TestNG). Use quando pedirem para refatorar, limpar, padronizar ou melhorar testes existentes, ou para aplicar os achados de uma revisão da suíte.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0-rc.4"
  etapa: "9-refatoracao"
  references: "checklists/revisao-suite.md,principios/escolha-de-camada.md,exemplos/01-asercoes.md,exemplos/02-assincronia-e-tempo.md,exemplos/03-dados-e-isolamento.md,exemplos/04-dubles.md,exemplos/05-legibilidade-e-parametrizacao.md"
---
<!-- gerenciado pelo qa-framework v1.0.0-rc.4 — não edite; personalize em .qa/local/ -->
# Refatoração de testes

Você vai melhorar testes existentes. A regra de ouro: **depois da refatoração, a suíte pega pelo menos tudo o que pegava antes.** Refatorar não é reescrever o comportamento esperado.

## 1. Antes de mexer

1. **Diagnóstico:** use os achados de uma `qa-revisao-suite`, ou rode a revisão primeiro, só no escopo pedido. **Lote de um componente existente:** o diagnóstico aprovado `qa/diagnosticos/<componente>.md` (com o bloco `aprovacao` da versão atual) é o diagnóstico **e** o plano. Faça só as decisões do lote pedido; os `a-confirmar` esperam a resposta.
2. **Linha de base:** rode os testes do escopo e anote quais passam e quais falham. Se houver PIT, anote o mutation score do código coberto.
3. **Plano de refatoração:** liste o que vai mudar por teste, com a regra (T-xx), e **peça aprovação** (aprovação humana da etapa 9). Separe em três grupos:
   - **forma:** nome, `@DisplayName`, AAA, factories, organização;
   - **força:** asserções completas, verificar campos dinâmicos, verificar o efeito;
   - **camada:** mover para integrado ou funcional.

   A aprovação segue o rito do plano (ADR-0022): só uma aprovação explícita na conversa conta ("aprovo"), nunca por inferência. Com um lote de diagnóstico já aprovado, ela já existe: não peça de novo.
4. **Teste de uat que desce de repositório** (do `<componente>-api-test` para o componente):
   - crie o teste no componente, no framework e no suporte de teste **do componente**, com massa própria (T-03, T-11);
   - **não toque no `-api-test` neste MR.** A remoção ou o ajuste do teste de uat é outro MR, no build e no framework de teste **dele** (Maven ou Gradle, TestNG ou JUnit, sem migrar), só depois do merge do primeiro com a suíte verde;
   - o teste novo verifica **pelo menos** tudo o que o de uat verificava. Compare asserção por asserção e registre no resumo.

## 2. Regras da refatoração

- **Mantenha o framework de teste.** TestNG continua TestNG. Migrar para JUnit é um pedido à parte.
- **Uma intenção por passo:** primeiro a forma, rodando os testes, depois a força. Assim, quando algo quebra, a causa é clara.
- **Nunca enfraqueça uma asserção** para o teste passar (N-06). Se a asserção nova (mais completa) **falhar**, isso é um achado:
  - o código está errado → reporte o defeito com evidência e marque o teste com `@Tag("defeito-<ID>")` (TestNG: `groups`), como na `qa-automacao`, para o time decidir se corrige no mesmo MR. A tag só localiza o teste: ele **continua no `check`, falhando** (T-28), e a tag não pode ser uma que o build exclui. **Nunca** `@Disabled`, e nunca deixe o teste vermelho sem tag nem defeito registrado;
  - a regra não está clara → pergunte.
- **Teste que codifica um comportamento duvidoso** (exemplo de outro domínio: o frete grátis negado quando o pedido tem exatamente o valor mínimo, e a regra não diz se o mínimo é inclusivo) **não é ajustado para nenhum dos lados.** Ele vira uma pergunta, e o resultado esperado fica "a confirmar" até a resposta. O teste **continua executável**, com a asserção do comportamento atual e `@Tag("a-confirmar")` (TestNG: `groups`): ele avisa quando o comportamento mudar. **Nunca o remova** do executável, nem por ser duvidoso.
- **Suspeita × regra da história:** antes de deixar um comportamento estranho do código como "suspeita", procure a regra das histórias que o decide. Se uma regra explícita o decide (exemplo de outro domínio: "pedido cancelado não pode ser faturado", e `faturar()` não confere o status), não é suspeita: é defeito, e vale o item abaixo.
- **Regra explícita da história que o código não implementa** (achado bloqueante do diagnóstico): escreva o teste do **ponto que a regra decide sem ambiguidade** e marque-o como defeito (`@Tag("defeito-<ID>")`, sem tirá-lo do `check`, T-28). Pergunte **só** o ponto ambíguo. Um limite cuja inclusão a regra não diz com todas as letras (ex.: "não pode passar de", "até") **é** ambíguo: vira pergunta com o teste `a-confirmar`, não defeito. Exemplo (de outro domínio): "o cupom vale por 24 horas" → aplicar com 24h01 é recusado (teste de defeito); o que acontece exatamente às 24h00 vira pergunta. Deixar a regra inteira como pergunta esconde um defeito que a história já decide.
- **Teste com `@Disabled`, `enabled = false` ou em quarentena:** descubra o motivo e reative ou corrija. Se ele continuar fora, deixe o motivo e o prazo (RV-43).
- **Mudança de camada (obrigatória quando o diagnóstico aponta camada errada, RV-05):** quando o risco do teste está no banco, no Kafka ou na serialização, **crie** o teste no integrado ou no funcional, com a base de teste e o suporte de infra que o projeto usa (`qa/contexto.md`, linha "Suporte de teste"; se ela faltar, leia o arquivo de build e anote-a, como na `qa-automacao`). Não basta anotar como "o que falta": se o achado de camada não virar teste, justifique por escrito no resumo (ex.: o projeto não tem como subir essa infra no teste). **Não apague** o teste antigo antes de o novo cobrir o mesmo comportamento.
- **Massa:** extraia os builders repetidos para factories de estado de negócio, com `toBuilder()` para as variações (T-03). Gere IDs únicos (T-11).

## 3. Depois

1. Rode o escopo inteiro e compare com a linha de base:
   - teste que passava e agora falha por **asserção mais forte** → é **achado**, reporte;
   - teste que passava e agora falha por **erro de refatoração** → corrija a refatoração.
2. Se houver PIT, o mutation score **não pode cair**. Se cair, a refatoração perdeu força: reveja.
3. **Resumo:**
   - o que mudou por teste (forma, força, camada), com as regras;
   - os defeitos revelados pelas asserções novas;
   - as perguntas abertas;
   - o antes e o depois (passando, falhando, mutation score).
4. Termine com o bloco **Suposições / Lacunas / Perguntas**. A revisão humana do MR (N-09) aprova.

## Antes de entregar, confira

- [ ] O plano de refatoração foi aprovado antes de mexer (ou o lote vem de um diagnóstico aprovado).
- [ ] Nenhum teste de uat foi removido ou alterado no mesmo MR em que o substituto foi criado.
- [ ] Nenhuma asserção foi removida ou enfraquecida sem uma asserção equivalente ou mais forte no lugar.
- [ ] O framework de teste do projeto foi mantido.
- [ ] As falhas novas foram tratadas como achados, com o defeito registrado e o teste marcado com `@Tag("defeito-<ID>")` e ainda no `check` (T-28), e não "consertadas" no teste.
- [ ] Todo achado de camada (RV-05) do diagnóstico virou teste na camada certa, ou tem a justificativa escrita.
- [ ] Toda regra explícita que o código não implementa tem o teste do ponto inequívoco, marcado como defeito; só o ponto ambíguo virou pergunta.
- [ ] Nenhuma suspeita é decidida por uma regra explícita da história (se é, virou teste de defeito).
- [ ] Nenhum teste duvidoso saiu do executável: ele ficou com o comportamento atual e `@Tag("a-confirmar")`.
- [ ] O antes e o depois estão no resumo.

## Referências instaladas

- `references/revisao-suite.md`
- `references/escolha-de-camada.md`
- `references/01-asercoes.md`
- `references/02-assincronia-e-tempo.md`
- `references/03-dados-e-isolamento.md`
- `references/04-dubles.md`
- `references/05-legibilidade-e-parametrizacao.md`
<!-- qa-framework:referencias-de-packs -->
