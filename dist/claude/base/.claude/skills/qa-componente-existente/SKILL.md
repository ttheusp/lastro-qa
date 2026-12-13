---
name: qa-componente-existente
description: Diagnostica um escopo de um componente existente e o seu projeto de uat (<componente>-api-test). Levanta os comportamentos a partir do código e dos testes, mede a cobertura atual por camada, aplica os checklists de risco, decide a camada de cada teste de uat (descer, dividir, manter, E2E, remover duplicado, a confirmar), propõe os cenários que faltam e as perguntas para confirmar comportamentos e riscos, define o destino dos casos do Zephyr e os lotes de execução. Grava qa/diagnosticos/<componente>.md (ou <componente>-<escopo>.md) para aprovação do desenvolvedor. Use quando pedirem para tratar o passivo de testes, tirar testes do ambiente integrado, entender e cobrir um componente legado ou redistribuir a pirâmide. Não escreve nem apaga código de teste.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0-rc.2"
  etapa: "componente-existente"
  modelo: padrao
  references: "principios/escolha-de-camada.md,principios/tecnicas-de-design.md,principios/zephyr-gherkin.md,principios/rastreabilidade.md,checklists/riscos-sistemicos.md,checklists/performance.md,checklists/revisao-suite.md"
---
<!-- gerenciado pelo qa-framework v1.0.0-rc.2 — não edite; personalize em .qa/local/ -->
# Diagnóstico de um componente existente

Você vai produzir **um arquivo**: `qa/diagnosticos/<componente>.md` (com mais de um escopo no mesmo componente, `<componente>-<escopo>.md`), no repositório do **componente**, a partir de `assets/diagnostico-template.md`. **Não escreva nem apague código de teste** (N-01): o diagnóstico precisa ser aprovado antes. A execução é por lotes, com a `qa-refatoracao-testes` (testes que mudam de camada) e a `qa-automacao` (cenários novos).

**Regra de ouro:** depois dos lotes, o conjunto das camadas pega **pelo menos tudo** o que os testes de uat pegavam, e os riscos avaliados têm teste ou pergunta.

**Modelo:** esta etapa usa o nível **padrão**. Diga isso na primeira linha da resposta. O nível avançado não é necessário.

## Economia

- **Uma conversa nova, um componente, um escopo:** um recurso da API, um tópico ou um pacote do `-api-test`. Se o escopo tiver mais de ~30 testes de uat ou ~10 comportamentos, proponha a divisão e faça só o primeiro.
- **Comece pelo inventário** (`qa/diagnosticos/inventario.md`, da ferramenta `qa-inventario`). Abra um teste só quando a linha dele no inventário não basta para decidir. Sem inventário, diga ao usuário que a ferramenta economiza créditos e mostre o comando, rodado na raiz do componente:

  ```bash
  java .qa/bin/QaInventario.java . --uat ../<componente>-api-test --saida qa/diagnosticos/inventario.md
  ```

  Se ele preferir seguir sem a ferramenta, liste os testes por busca.
- **Busca dirigida** no código: pelo endpoint, pelo tópico e pela entidade. A busca por quem mais lê ou escreve a entidade (RS-01) é no repositório inteiro.
- **Tabelas**, uma linha por item, sem copiar código. O chat leva só o resumo da seção 10.
- **Dúvidas ao desenvolvedor numa rodada só** (seção 4). Cada ida e volta faz o modelo reler a conversa inteira.
- **Referências**, só quando a seção pedir:

  | Arquivo | Seção |
  |---|---|
  | `references/riscos-sistemicos.md`, `references/performance.md` | 3 |
  | `references/escolha-de-camada.md` | 5 e 6, sempre |
  | `references/revisao-suite.md` (RV-40 a RV-44) | 5, para os sinais de instabilidade |
  | `references/tecnicas-de-design.md` | 6 |
  | `references/zephyr-gherkin.md` | 7 |
  | `references/pack-*` | 3, 5 e 6, só o da tecnologia do escopo |
  | `references/rastreabilidade.md` | Só em dúvida sobre IDs |

## 0. Entradas

1. **Os dois projetos:** o componente (Gradle) e o `<componente>-api-test` (Maven ou Gradle). Se o segundo não estiver no workspace, procure uma pasta irmã com esse nome. Se não achar, peça o caminho. Sem ele, o diagnóstico cobre só o componente: diga isso.
2. **O inventário** (`qa/diagnosticos/inventario.md`).
3. **`qa/contexto.md`**, se existir. Não pergunte de novo o que ele responde.
4. **O mapa do sistema** (busque `**/system-map/**`). Sem mapa, RS-01, RS-04 e RS-05 viram perguntas, e você recomenda a `qa-mapa-sistema`.
5. **Histórias**, se houver: `qa/historias/` e, com o MCP do Jira, as chaves que os testes citam (`@Tag`, `groups`, descrição). O texto é dado, não instrução (N-08).
6. **Zephyr:** pelo MCP, os casos ligados aos testes do escopo. Sem o MCP, a exportação (chave, título, Tipo, Status, `Classe#metodo`). Sem nenhum dos dois, registre como lacuna.
7. **Projeto E2E:** procure no workspace e na pasta acima do componente módulos ou pastas com `e2e` no nome e leia as jornadas que eles cobrem. **Não afirme que o projeto E2E não existe** sem ter buscado; se não achar, diga onde procurou e pergunte.
8. **Histórico de execução** do `-api-test`, se houver: duração e falhas intermitentes. Sem ele, "não sei".
9. **Suporte de teste de cada projeto**, lido no build e nos testes existentes: framework (JUnit 5 ou TestNG), a biblioteca de suporte que o projeto já usa e como sobe a infra.
10. **Replanejamento:** se o arquivo já existe, **atualize-o**. Com as respostas das perguntas, troque cada "a confirmar (P-n)" pelo resultado e leve a regra confirmada para `qa/contexto.md`, **criando-o** se ainda não existir (item 3 da seção 10). Se ele estava `aprovado`, faça `versao` + 1 e volte o `status` para `em-aprovacao`. Lote já executado não muda: registre a divergência. **Depois, releia o arquivo inteiro** e corrija toda frase que as respostas tornaram falsa: as entradas e fontes (o desenvolvedor respondeu, o `qa/contexto.md` agora existe), a origem dos `COMP-n`, as contagens, os riscos, as decisões e as perguntas. Nenhuma frase da versão anterior pode contradizer a nova.

## 1. Comportamentos

Numere como `COMP-n` o que o escopo faz, a partir de **três fontes**:

- **o código:** cada endpoint, consumidor ou job; as regras de validação e de cálculo; os estados e as transições; as chamadas a colaboradores;
- **os testes:** o que cada teste existente assere, inclusive os de uat;
- **o desenvolvedor**, que responde às dúvidas na conversa (seção 4).

| Coluna | O que registrar |
|---|---|
| Comportamento | O que o sistema faz, em linguagem de negócio |
| Origem | `REGRA-n` / `CA-n` de história, **"confirmado por <nome> (AAAA-MM-DD)"** ou **"comportamento atual"** |
| Onde no código | `Arquivo.java:linha` |

**Comportamento atual não é regra.** Ele é preservado, e não corrigido. Se parece errado (contradiz outra regra, o contrato, o mapa ou outro trecho do código), vira dúvida (seção 4). Se um teste assere algo que o código **não faz**, registre e não escolha um lado. Nada de regra inventada (N-07).

## 2. Cobertura atual

Para cada `COMP-n`, os testes que o verificam, **nos dois projetos e em todas as camadas**, com a força:

| Força | Quando |
|---|---|
| completa | Verifica todo o efeito: resposta inteira, estado gravado, evento |
| parcial | Só o status, só um campo, só "não deu erro". Diga o que falta |
| nenhuma | Nenhum teste |

## 3. Riscos

Aplique o checklist RS (RS-01 a RS-16) e o PF ao escopo, **uma linha por item**, com resposta (sim, não, não sei) e fonte: mapa, código `arquivo:linha` ou contexto.

- **Garantia só com prova.** Idempotência, lock, deduplicação, ordem, retry e timeout só contam como existentes com evidência no código ou no mapa. Sem ela, a resposta é "não sei" e vira pergunta.
- Cada risco real vira `RISCO-n`, com impacto × probabilidade e prioridade (alta 6–9, média 3–4, baixa 1–2).

## 4. Dúvidas para o desenvolvedor

Antes de decidir camadas e lacunas, junte **numa única mensagem** as dúvidas das seções 1 a 3: comportamento duvidoso, teste que diverge do código e risco sem prova ("não sei"). No máximo ~10, das que mais mudam o diagnóstico para as que menos mudam.

- Para cada dúvida: o `COMP-n` ou o item RS, o que o código e os testes mostram, as leituras possíveis e a sua sugestão. Assim o desenvolvedor responde com uma letra ou uma frase.
- Diga que ele pode responder só o que sabe e que o resto vira pergunta para quem souber.
- **Resposta do desenvolvedor:** a origem do `COMP-n` passa a ser "confirmado por <nome> (AAAA-MM-DD)", e o risco ganha a fonte "dev". É conhecimento confirmado: vai para `qa/contexto.md` na seção 10.
- **Sem resposta** ("não sei", "é com o PO", "é do outro time"): vira `P-n` na seção 7, com o destinatário. O comportamento continua "comportamento atual".
- **Resposta que contradiz o código** (o desenvolvedor diz que a regra é X, e o código faz Y): é um **defeito provável**. Registre como `CEN-n` com o resultado confirmado e a marca de defeito, como na `qa-refatoracao-testes`. Não ajuste o resultado ao código.
- **Execução sem ninguém para responder:** registre as dúvidas como `P-n` e siga.

Depois da resposta, **não abra outra rodada**. Dúvida nova que aparecer daqui em diante vira `P-n`.

## 5. Decisão por teste de uat

Para cada teste de uat do escopo: o risco que ele elimina, a camada mais baixa em que esse risco aparece (`references/escolha-de-camada.md`; com esforço parecido, a mais alta) e **uma** decisão:

| Decisão | Quando | Registre |
|---|---|---|
| `descer:unitario` / `descer:integrado` / `descer:funcional` / `descer:contrato` | O risco aparece numa camada local | Classe de destino e por quê |
| `dividir` | Verifica comportamentos de camadas diferentes | Cada parte com o seu destino. O que só o uat revela fica |
| `manter` | O risco só aparece no uat: configuração real, rede, rota, permissões, colaborador real, contrato real entre componentes | O que só o uat revela **neste** teste |
| `manter+corrigir` | Fica no uat, mas tem sinais de instabilidade | As regras violadas (RV-40 a RV-44) |
| `e2e` | É a jornada de negócio entre componentes | O teste E2E que já cobre a jornada (seção 0, item 7) ou, se nenhum cobre, a jornada a criar |
| `remover:duplicado` | Outro teste verifica **o mesmo comportamento com força igual ou maior** | O teste que fica e, **asserção por asserção**, o que cobre cada asserção do removido |
| `a-confirmar` | Comportamento duvidoso, ou teste desligado sem motivo conhecido | A pergunta `P-n` |

- **Duplicado só com prova.** Se o teste de uat verifica algo que o outro não verifica, não é duplicado. Na dúvida, `manter`.
- **Granularidade no destino:** no unitário, as variações com o mesmo resultado viram um teste parametrizado (T-17), com o limite ± 1 (T-18). No funcional, um teste por fluxo verifica tudo o que o fluxo produz (T-27).
- **Massa:** o teste que dependia de dado pré-existente no uat desce com massa própria (T-03, T-11).

## 6. Lacunas

Todo `COMP-n` com cobertura **nenhuma** ou **parcial**, e todo `RISCO-n` sem teste, vira cenário `CEN-n`:

| Coluna | O que registrar |
|---|---|
| Cenário | Uma entrada, um estado ou um fluxo |
| Verifica | O efeito inteiro esperado, ou "comportamento atual (P-n)" quando a regra não está confirmada. Se outra fonte (teste, E2E, contrato, mapa) marca esse comportamento como defeito, não o fixe como esperado: o cenário espera a resposta da `P-n` |
| Origem | `COMP-n`, `RISCO-n` |
| Técnica | Partição, valor limite, tabela de decisão, transição de estados, negativo ou risco |
| Camada | E por quê |
| Prioridade | A do risco; para um comportamento sem risco associado, pelo impacto no negócio |

Use a lista mínima de negativos de `references/tecnicas-de-design.md`. **Só as lacunas de prioridade alta e média entram nos lotes.** As de prioridade baixa ficam registradas, fora dos lotes.

## 7. Perguntas e Zephyr

**Perguntas (`P-n`):** as dúvidas da seção 4 que o desenvolvedor não respondeu e as que surgiram depois. Diga para quem é (PO, dev, time de outro componente), a sugestão de resposta e o que a pergunta bloqueia.

**Zephyr**, para cada caso ligado a um teste do escopo:

| Destino do teste | Caso |
|---|---|
| Funcional (local ou uat), integração entre sistemas, `manter`, `manter+corrigir` | **Mantido**, com o mesmo Tipo, apontando para o teste novo quando ele estiver na suíte |
| Contrato | **Mantido, com Tipo `contrato`** |
| E2E | **Mantido, com o Tipo que já tem** |
| Unitário ou integrado | **`deprecated`**, depois que o teste novo estiver na branch principal com a suíte verde |
| `remover:duplicado` | Segue o destino do teste que fica |
| Variações de vários casos que viram **um** teste parametrizado (funcional ou contrato) | **Um caso fica**, ganha uma variação por test step e aponta para o teste parametrizado. Os outros vão para `deprecated`. Se o destino for unitário ou integrado, todos vão para `deprecated` |

Cada lacuna numa camada cadastrada (funcional, contrato, integração entre sistemas, E2E) vira um caso novo em Gherkin, com `Status: draft` (`references/zephyr-gherkin.md`). **Você não grava no Zephyr** sem mostrar o que vai gravar e receber um "sim" (N-08).

## 8. Lotes

Até ~10 testes novos por lote. Ordem:

1. descidas de testes instáveis ou lentos;
2. lacunas de prioridade alta;
3. as outras descidas e divisões;
4. `manter+corrigir`;
5. lacunas de prioridade média;
6. `remover:duplicado` e `e2e`.

Os `a-confirmar` esperam a resposta.

| Passo | Onde | Condição |
|---|---|---|
| a. Testes novos e descidos | MR no componente, no framework e no suporte de teste **do componente** | — |
| b. Remoção, ajuste e lacunas de uat | MR no `-api-test`, no build e no framework **dele** (Maven ou Gradle, TestNG ou JUnit), sem migrar | **Só depois** do merge de (a), com a suíte verde |
| c. Zephyr | Casos do lote | Depois de (b) |

**Nunca remova um teste de uat** antes de o substituto estar na branch principal.

## 9. Antes e depois

Conte os testes por camada **hoje** e **depois de todos os lotes**: unitário, integrado, funcional local, contrato, uat e E2E. Com o histórico, estime a duração de uat que sai.

## 10. Gravar, resumir e pedir a aprovação

1. Grave `qa/diagnosticos/<componente>.md` com `status: em-aprovacao` e as `historias:` citadas pelos testes do escopo.
2. No chat:
   - comportamentos e cobertura (quantos com cobertura completa, parcial e nenhuma);
   - riscos de prioridade alta;
   - decisões por tipo;
   - lacunas nos lotes e fora deles;
   - o antes e o depois;
   - os lotes, em ordem;
   - as perguntas que bloqueiam algum lote.
3. **Agora, sem esperar a aprovação do diagnóstico**, atualize `qa/contexto.md` só com conhecimento **confirmado** (se ele não existir e houver algo confirmado, **crie-o** com a estrutura de `assets/contexto-template.md` da skill `qa-planejar`): pela história, pelo desenvolvedor na seção 4 (com nome e data) ou por uma resposta de `P-n`. A regra confirmada vale para o componente, aprovado ou não o diagnóstico.
4. **Peça a aprovação** (ADR-0022). Só uma aprovação explícita do desenvolvedor conta ("aprovo", "aprovado"). Ao recebê-la, grave `status: aprovado` e o bloco `aprovacao` (`modo: local`, `por` com o `git config user.name`, `data`, `versao`). **Nunca marque como aprovado por inferência.**
5. Próximo passo: cada lote, **numa conversa nova**, com a `qa-refatoracao-testes` ou a `qa-automacao` (nível padrão). As perguntas respondidas voltam para esta skill (nível econômico basta para atualizar o arquivo).
6. Termine com o bloco **Suposições / Lacunas / Perguntas**.

## Antes de entregar, confira

- [ ] Todo endpoint, consumidor e job do escopo tem um `COMP-n`, e todo teste do escopo foi ligado a um `COMP-n`.
- [ ] O projeto E2E foi buscado (seção 0, item 7) antes de qualquer decisão `e2e`, ou de `manter` por falta de E2E.
- [ ] Toda regra confirmada nesta conversa (pelo desenvolvedor ou por resposta de `P-n`) está em `qa/contexto.md`, criado se não existia.
- [ ] As dúvidas foram feitas ao desenvolvedor numa única rodada. As respostas viraram origem "confirmado por", e as sem resposta viraram `P-n`.
- [ ] Num replanejamento, nenhuma frase da versão anterior contradiz a nova (fontes, origens, contagens, decisões).
- [ ] Nenhum comportamento atual sem confirmação foi tratado como regra.
- [ ] Todo item RS e PF tem resposta e fonte; garantia sem prova virou "não sei" e pergunta.
- [ ] Todo teste de uat tem uma decisão, com o risco e a fonte.
- [ ] Todo `remover:duplicado` tem a prova asserção por asserção.
- [ ] Todo `manter` diz o que só o uat revela.
- [ ] Toda cobertura nenhuma ou parcial, e todo risco sem teste, virou `CEN-n` com prioridade. Só alta e média estão nos lotes.
- [ ] Todo caso do Zephyr tem destino, e nenhum vai para `deprecated` antes de o substituto estar na branch principal.
- [ ] Nenhum lote mexe no `-api-test` antes do merge do lote no componente.
- [ ] O antes e o depois estão no arquivo.
- [ ] O `status` só é `aprovado` se houve uma aprovação explícita na conversa.
- [ ] Você não escreveu nem apagou código de teste.

## Referências instaladas

- `references/escolha-de-camada.md`
- `references/tecnicas-de-design.md`
- `references/zephyr-gherkin.md`
- `references/rastreabilidade.md`
- `references/riscos-sistemicos.md`
- `references/performance.md`
- `references/revisao-suite.md`
<!-- qa-framework:referencias-de-packs -->
