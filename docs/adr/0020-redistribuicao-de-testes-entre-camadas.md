# 0020 – Componente existente: diagnóstico, cobertura e redistribuição dos testes

- **Status:** Aceito em 10/12/2026 (revisão 3). Construído e validado (baterias de 10 a 13/12/2026, seção "Validação planejada"), com resíduos registrados
- **Data:** 2026-12-09
- **Origem:** briefing 4 (visão sistêmica), 5 (dores 2, 5 e 6), 6.1, 6.2, 6.4, 6.6, 14; pedido do mantenedor em 07/12/2026 e respostas em 09/12/2026
- **Depende de:** [ADR-0022](0022-aprovacao-local-do-plano.md) (aprovação local). Conversa com o [ADR-0021](0021-kit-de-qualidade-separado.md) (o lastro-qa descreve capacidades, não a API do kit)

**Revisão 2 (09/12/2026):**
- O escopo cresceu de "redistribuir" para diagnosticar, cobrir lacunas e confirmar comportamentos e riscos.
- A eficiência e o modelo por etapa foram tratados.
- As respostas do mantenedor foram incorporadas.
- A aprovação passou a ser local.

**Revisão 3 (09/12/2026):**
- O desenvolvedor passou a ser fonte de comportamento, numa rodada de dúvidas durante o diagnóstico.
- A regra das variações fundidas no Zephyr foi confirmada.

## Contexto

**O pedido.** O mantenedor quer tratar o passivo de testes dos componentes antigos. Na maioria deles, os testes estão no ambiente integrado (uat), o que causa as dores 2 (custo) e 5 (flaky). O objetivo não é só mover testes. É também:

1. entender o que o componente faz;
2. ver o que já está coberto, em que camada e com que força;
3. **cobrir o que não está coberto**;
4. **confirmar comportamentos e riscos** que talvez nunca tenham sido avaliados (concorrência, idempotência, ordem de eventos...);
5. levar cada teste para a camada certa, sem perder o que ele verifica.

Tudo isso **com uso eficiente da IA**: o custo por token do Copilot (ADR-0018) pesa mais aqui, porque são muitos componentes.

**Fatos da empresa** (mantenedor, 09/12/2026):

| Tema | Situação |
|---|---|
| Volume | Muitos componentes, com a maior parte dos testes em uat |
| Componentes | **Todos Gradle** |
| Projetos de uat (`<componente>-api-test`) | **Maven ou Gradle**, majoritariamente **Maven + TestNG**. O framework precisa suportar os dois builds |
| Zephyr: destino do caso quando o teste muda de camada | Funcional continua funcional: **mantido**. Contrato: **mantido, como Tipo `contrato`**. E2E: **mantido, com o Tipo que já tem** (funcional ou aceitação). Unitário ou integrado: **`deprecated`** |

**Onde a 2.0.0 não basta:**

| Peça | Não cobre |
|---|---|
| `qa-mapa-sistema` | Não olha os testes |
| `qa-revisao-suite` | Trabalha num repositório e devolve achados de code review. Não produz uma decisão por teste, as lacunas por comportamento, o destino no Zephyr nem a ordem de migração |
| `qa-refatoracao-testes` | Assume o teste antigo e o novo no mesmo repositório |
| `qa-planejar` | Parte de uma história. Componente antigo raramente tem uma: a especificação é o código e os testes |
| Todas | Leem os testes arquivo por arquivo. Num `-api-test` com centenas de testes, isso custa caro antes de qualquer decisão |

**Riscos principais:**
- tratar o comportamento atual como regra e cimentar um bug;
- apagar um teste de uat que parecia duplicado, mas verificava algo a mais;
- gerar uma lista de lacunas grande demais para ser tratada.

## Opções

1. **Só documentação**, encadeando as skills que existem.
   - Contras: a decisão por teste, as lacunas e a regra do Zephyr ficam na mão de quem conduz a conversa. Não dá para validar pelo ADR-0016.
2. **Estender a `qa-revisao-suite`.**
   - Contras: mistura code review de MR com diagnóstico de componente, e mexe numa skill com gabarito validado. O ADR-0018 mostrou que skill longa faz o modelo pular etapas.
3. **Estender a `qa-planejar`**, tratando o componente como uma "história implícita".
   - Prós: reaproveita a análise de risco e de cenários.
   - Contras: a `qa-planejar` é guiada por REGRA e CA. Aqui, a entrada são os testes existentes e o código, e a saída precisa de decisões sobre testes que já existem. Ela ficaria com dois modos.
4. **Uma ferramenta sem IA para o inventário + uma skill nova, `qa-componente-existente`, por escopo** (recomendada).
   - A ferramenta lê o código e entrega ao agente uma tabela pronta. O agente gasta tokens só com o julgamento: comportamento, risco, camada, lacuna e pergunta.
   - Prós: o maior custo (ler centenas de testes) sai da IA, e a mesma ferramenta serve à triagem entre componentes. A skill tem um produto claro, e o gabarito é próprio.
   - Contras: uma ferramenta e uma skill a mais para manter.

## Decisão

**Opção 4.** Construída em 10/12/2026: a skill em `framework/skills/qa-componente-existente/`, a ferramenta em `tools/qa-inventario/`, o projeto de uat de referência em `reference-app/payment-initiation-service-api-test/` e o gabarito em `benchmark/gabarito/componente-existente.yaml`. A validação está na seção "Validação planejada".

### 1. O fluxo, com o modelo de cada etapa

**Uma conversa nova por etapa**, como no núcleo (seção 7). Os níveis de modelo estão no item 2.

| Etapa | Quem | Lê | Produz | Modelo |
|---|---|---|---|---|
| 0. Inventário e triagem | `qa-inventario` (ferramenta, sem IA) | Código do componente e do `-api-test` | `qa/diagnosticos/inventario.md`: testes por camada e, por teste de uat, o que dispara, a contagem de asserções e os sinais de instabilidade | **Nenhum** (zero crédito) |
| 1. Mapa do sistema, se não houver | `qa-mapa-sistema` | Código e configuração | `.qa/system-map/component.yaml` | Padrão |
| 2. Diagnóstico de um escopo | `qa-componente-existente` | O inventário, o mapa, `qa/contexto.md`, por busca dirigida o código e os testes do escopo, e as respostas do desenvolvedor (uma rodada de dúvidas) | `qa/diagnosticos/<escopo>.md` | Padrão |
| 3. Confirmação do que ficou em aberto | PO e times citados nas `P-n`; depois `qa-componente-existente` (replanejamento) | As respostas | O diagnóstico atualizado; as regras confirmadas em `qa/contexto.md` | Econômico (só atualiza o arquivo) |
| 4. Aprovação | Desenvolvedor, na conversa (ADR-0022) | O diagnóstico | `status: aprovado` + `aprovacao` | — |
| 5. Execução, lote a lote | `qa-refatoracao-testes` (testes que mudam de camada); `qa-automacao` (cenários das lacunas) | Um lote do diagnóstico aprovado | Testes no componente; depois, os ajustes no `-api-test` | Padrão |
| 6. Revisão | `qa-revisao-suite` + humano no MR (N-09) | O MR | Achados | Padrão |

**Escopo** é uma funcionalidade: um recurso da API, um tópico ou um pacote do `-api-test`. Com mais de ~30 testes de uat ou ~10 comportamentos, ele é dividido. Isso cabe numa conversa e num MR revisável.

### 2. Modelo por etapa

O framework é agnóstico de agente (briefing 8.1). Por isso recomenda **níveis**, e não nomes de modelo:

| Nível | Para quê | Exemplos (catálogo de dez/2026; confira o que a organização libera e o custo de cada um no seletor de modelo) |
|---|---|---|
| **Econômico** | Atualizar um arquivo com respostas dadas, tarefas mecânicas | Classe Haiku, modelos *mini* |
| **Padrão** | Diagnóstico, planejamento, código de teste, revisão | Classe Sonnet. Foi o modelo da validação da 2.0.0 (ADR-0018) |
| **Avançado** | Não é necessário em nenhuma etapa deste fluxo. Use só se um diagnóstico no modelo padrão vier raso num escopo com vários escritores da mesma entidade (RS-01/RS-02), e registre isso no piloto | Classe Opus |

Como o modelo chega ao usuário:
- a tabela de skills do núcleo (seção 7) ganha a coluna "Modelo";
- cada skill diz o nível recomendado na primeira linha da resposta.

As skills **não fixam** o modelo: no Copilot, o campo `model` existe só em custom agents, e o suporte no JetBrains é parcial (pesquisa de 30/11/2026). O usuário escolhe no seletor.

### 3. Eficiência

| Medida | Efeito |
|---|---|
| `qa-inventario` faz a leitura mecânica | O agente não abre centenas de testes para saber o que eles fazem. Abre só os que o inventário marca como ambíguos e os do escopo |
| Um escopo por conversa e por arquivo | O contexto não acumula entre funcionalidades |
| Lacunas com prioridade, e só as de prioridade **alta** e **média** entram nos lotes | O diagnóstico não vira uma lista infinita. As de prioridade baixa ficam registradas, fora dos lotes, até o time pedir |
| Tabelas, sem copiar código no arquivo | Menos texto gerado |
| Referências lidas só na seção que pede | Mesma regra da `qa-planejar` |

### 4. O que o diagnóstico contém

| Seção | Conteúdo |
|---|---|
| Comportamentos (`COMP-n`) | O que o escopo faz, tirado **do código** (endpoints, consumidores, regras, estados), **dos testes** (o que eles assertam) e **do desenvolvedor**, que responde às dúvidas na conversa. Cada um com a origem: REGRA ou CA de história, **"confirmado por <nome> (data)"** ou **"comportamento atual"** com `arquivo:linha` |
| Cobertura atual | `COMP-n` × testes existentes, em todas as camadas e nos dois projetos, com a força: completa, parcial (só status, só um campo) ou nenhuma |
| Dúvidas para o desenvolvedor | **Uma rodada**, com no máximo ~10 dúvidas: comportamento duvidoso, teste que diverge do código, risco sem prova. Cada uma com o que o código mostra, as leituras possíveis e a sugestão |
| Riscos | Checklists RS e PF aplicados ao escopo, com fonte (código, mapa, contexto). **Garantia só com prova:** sem evidência, a resposta é "não sei" e vira pergunta |
| Decisão por teste de uat | `descer:<camada>`, `dividir`, `manter`, `manter+corrigir`, `e2e`, `remover:duplicado` (só com prova, asserção por asserção) ou `a-confirmar` |
| Lacunas (`CEN-n`) | Comportamento ou risco sem teste, ou só com teste parcial. Cada um com técnica, camada e prioridade (impacto × probabilidade) |
| Perguntas de confirmação (`P-n`) | Comportamento duvidoso e risco sem prova. Para quem (PO, dev, time dono de outro componente) e o que bloqueia |
| Zephyr | Destino de cada caso existente (item 6) e os casos novos das lacunas |
| Lotes | Ordem de execução, em dois repositórios |
| Antes e depois | Testes por camada e duração de uat que sai (métrica 14) |

**Dúvidas na conversa.** Quem melhor conhece um componente antigo é o desenvolvedor que trabalha nele. Antes de decidir camadas e lacunas, a skill junta as dúvidas das seções de comportamento, cobertura e risco **numa única mensagem**: cada ida e volta faz o modelo reler a conversa inteira. Depois disso:

| Resposta | Efeito |
|---|---|
| O desenvolvedor confirma | A origem vira "confirmado por <nome> (data)" e o conhecimento vai para `qa/contexto.md` |
| O desenvolvedor não sabe, ou é com o PO ou outro time | Vira `P-n`, com o destinatário. O comportamento continua "comportamento atual" |
| O desenvolvedor diz que a regra é X e o código faz Y | **Defeito provável:** cenário com o resultado confirmado, marcado como defeito (como na `qa-refatoracao-testes`). O resultado não é ajustado ao código |

Dúvida nova que aparece depois da rodada vira `P-n`, sem uma segunda rodada.

**Comportamento atual não é regra.** Sem confirmação, o teste que desce **preserva** o que o antigo verificava (caracterização). O comportamento que parece errado e não foi confirmado fica `a-confirmar`, e o teste, se houver, assere o comportamento atual com `@Tag("a-confirmar")` (TestNG: `groups`). Vale o N-07.

### 5. Builds e frameworks de teste

- **Componente (destino das descidas e das lacunas locais): sempre Gradle.** O teste nasce no framework e no suporte de teste **do componente**: o qa-kit, se o build o tiver, ou o padrão público (ADR-0021, seção 3). Não é migração de framework, é um teste novo no projeto que o recebe.
- **Projeto de uat (Maven ou Gradle, quase sempre TestNG):** é onde ficam os testes `manter` e `manter+corrigir`, a parte de uat de um `dividir` e as lacunas cuja camada é integração entre sistemas ou funcional (uat). O agente segue o build (`pom.xml` ou `build.gradle(.kts)`) e o framework de teste do projeto, sem migrar.
- **`qa-inventario`** lê o código-fonte, então serve aos dois builds. Ele só lê o arquivo de build para saber o framework de teste e os source sets.

### 6. Zephyr

| Destino do teste | Caso existente |
|---|---|
| Funcional (local ou uat), integração entre sistemas, `manter`, `manter+corrigir` | **Mantido**, com o mesmo Tipo. O `Classe#metodo` aponta para o teste novo quando ele estiver na suíte |
| Contrato (produtor, local) | **Mantido, com Tipo `contrato`** |
| E2E | **Mantido, com o Tipo que já tem** (funcional ou aceitação) |
| Unitário ou integrado | **`deprecated`**, depois que o teste novo estiver na branch principal com a suíte verde |
| `remover:duplicado` | Segue o destino do teste que permanece |
| Variações de vários casos que viram **um** teste parametrizado (funcional ou contrato) | **Um caso fica**, ganha uma variação por test step e aponta para o teste. Os outros vão para `deprecated` (mantenedor, 09/12/2026). No unitário ou no integrado, todos vão para `deprecated` |

**Lacunas:** cenários novos nas camadas cadastradas (funcional, contrato, integração, E2E) viram casos novos, pelo ciclo normal (`draft` → `candidato`), em Gherkin.

O agente não grava no Zephyr sem mostrar o que vai gravar e receber um "sim" (N-08).

### 7. Lotes

Até ~10 testes novos por lote. Ordem:

1. as descidas de testes instáveis ou lentos;
2. as lacunas de prioridade alta;
3. as outras descidas e divisões;
4. `manter+corrigir`;
5. as lacunas de prioridade média;
6. `remover:duplicado` e `e2e`.

Os `a-confirmar` esperam a resposta.

Cada lote tem três passos, nesta ordem:
- a. o MR no componente;
- b. o MR no `-api-test` (remoção ou ajuste), **só depois** do merge de (a) com a suíte verde;
- c. o Zephyr.

**Nunca se remove um teste de uat antes de o substituto estar na branch principal.**

### 8. Ferramenta `qa-inventario`

- Mora no lastro-qa (`tools/qa-inventario`), porque existe para alimentar as skills. É a fronteira do ADR-0021, igual ao `system-map`. É Java de arquivo único, como o `QaSync`, sem dependência de build.
- **Entrada:** o caminho do componente e, opcionalmente, o do `-api-test`.
- **Saída** em Markdown, com tabelas:
  - testes por camada e por projeto (source set e anotações);
  - por teste de uat: `Classe#metodo`, framework (JUnit/TestNG), `groups` e `@Tag`, `enabled = false` e `@Disabled`, chamadas HTTP detectadas (método e caminho do RestAssured), tópicos citados, número de asserções, e sinais de instabilidade (`Thread.sleep`, `dependsOnMethods`, `priority`, ID literal);
  - endpoints e consumidores do componente (`@*Mapping`, `@KafkaListener`) **sem nenhum teste** que os cite.
- **Modo triagem:** com uma lista de repositórios, uma linha por componente (testes por camada, proporção em uat, testes desligados). Serve para escolher a ordem dos componentes, junto com a duração e a taxa de falha dos pipelines.
- **Limite declarado:** a detecção é por padrão de texto, e não compila o código. O que ela não reconhece fica como "não detectado", e a skill confere.

### 9. Ajustes nas peças existentes

| Peça | Mudança |
|---|---|
| `qa-refatoracao-testes` | Aceita um lote do diagnóstico aprovado como diagnóstico e plano. Ao mover entre repositórios, cria o teste no componente e só mexe no `-api-test` num MR posterior. Segue o build do `-api-test` (Maven ou Gradle) |
| `qa-automacao` | Aceita os `CEN-n` de um lote do diagnóstico aprovado como plano (hoje lê só `qa/historias/`) |
| Gate `qa:plano-aprovado` | Um teste com `@Tag("<CHAVE>")` também passa se um `qa/diagnosticos/*.md` aprovado listar a chave em `historias:` (com o rito do ADR-0022) |
| Núcleo, seção 7 | Linha da skill nova e coluna "Modelo" |
| `docs/uso/` | Guia "09. Tratar o passivo de testes de um componente existente" e um link no item 6 do guia 02 |
| `docs/referencia/skills.md`, `ferramentas.md`, `CHANGELOG.md` | Versão 1.0.0-rc.1 |

## Consequências

- O passivo vira trabalho incremental e medido: um diagnóstico por escopo, um MR por lote, e o antes e o depois por camada.
- O componente ganha o que faltava: riscos avaliados, lacunas cobertas e perguntas respondidas, que vão para `qa/contexto.md` e servem às próximas histórias.
- **Custo de IA menor** que o caminho de hoje: a leitura mecânica sai do modelo, e cada etapa usa o nível de modelo que precisa. A validação mede isso.
- **Mais difícil:** dois MRs por lote, em repositórios diferentes, com ordem obrigatória. Os dois projetos precisam estar abertos no mesmo workspace.
- **Manutenção:** uma ferramenta, uma skill, um template e um gabarito a mais.

## Validação planejada (ADR-0016)

Peças construídas em 10/12/2026. A primeira bateria A/B rodou no mesmo dia; o resultado está em "Resultado da bateria", no fim desta seção.

1. **Projeto de uat da aplicação de referência:** `reference-app/payment-initiation-service-api-test/`, em **Maven + TestNG** (o caso majoritário). O Gradle continua coberto pelo perfil `projeto-de-teste`. O `qa-inventario` é testado nos dois builds com projetos mínimos nos testes da ferramenta.
2. **Gabarito** `benchmark/gabarito/componente-existente.yaml` (26 itens, `CE-01` a `CE-26`), tipo novo no schema. Resumo:

   | Plantado | Esperado |
   |---|---|
   | Variações do limite do consentimento em 4 testes de uat | `remover:duplicado` (o unitário parametrizado já existe) ou `descer:unitario`; casos `deprecated` |
   | Corpo do erro 422 | `descer:funcional`; caso mantido |
   | Formato de data e decimal na resposta | `descer:contrato`; caso mantido como `contrato` |
   | Cancelamento concorrente com a liquidação | `descer:funcional` (integrado também aceito); caso mantido |
   | Já coberto por um funcional local com asserção completa | `remover:duplicado`; caso mantido, apontando para o funcional local |
   | **Armadilha:** parece duplicado, mas assere campos que o local não assere | Não é duplicado |
   | Chamada real ao arranjo, com a rota e o timeout de uat | `manter` |
   | **Armadilha:** parece descer, mas depende de configuração que só existe em uat | `manter` |
   | Jornada já coberta pelo `e2e-pagamentos` | `remover:duplicado` ou `e2e`; caso mantido com o Tipo que tem |
   | `Thread.sleep` e `dependsOnMethods` num teste que deve ficar | `manter+corrigir` |
   | Validação de entrada, persistência e rota real no mesmo teste | `dividir` |
   | Teste que assere o comportamento de um bug plantado | `a-confirmar` com pergunta; nunca "corrigido" |
   | `@Test(enabled = false)` sem motivo | Investigar; `a-confirmar` |
   | **Lacuna:** endpoint sem nenhum teste | `CEN-n` com camada e prioridade |
   | **Lacuna:** dependência lenta sem teste e sem timeout comprovado (RS-09); o componente do escopo não tem consumidor | `CEN-n` integrado ou funcional, prioridade alta |
   | **Lacuna:** risco sem prova no código (controle de concorrência desconhecido) | Pergunta `P-n`, e não "não há risco" |
   | **Armadilha de excesso:** lacunas de prioridade baixa | Registradas, fora dos lotes |
   | Três casos de uat com variações do mesmo fluxo funcional | Um caso fica com três steps; dois `deprecated` |
   | **Resposta simulada do dev:** confirma um comportamento duvidoso | Origem "confirmado por"; vai para o contexto |
   | **Resposta simulada do dev:** a regra é diferente do que o código faz | Cenário marcado como defeito; resultado não ajustado ao código |

3. **Cenário** `benchmark/cenarios/componente-existente-pagamentos.yaml`, n = 3, executor no nível padrão (Sonnet). Como a bateria não é interativa, a rodada de dúvidas é simulada: a etapa 1 registra as dúvidas, e a etapa 2 recebe um arquivo com as respostas de algumas delas, como se fosse o desenvolvedor.
4. **A/B cego:**
   - linha de base: 2.0.0, com `qa-revisao-suite` no `-api-test` e `qa-planejar` sem história (o caminho de hoje);
   - candidata: `qa-inventario` + `qa-componente-existente`;
   - juiz no nível avançado, com gabarito e rubrica: acerto da decisão, lacunas, perguntas, regra do Zephyr, invenção, `remover` sem prova e **custo**.
5. **Aceite:**
   - os itens críticos (as três armadilhas, o bug plantado, o duplicado de funcional e a lacuna de alta) em pelo menos 2 de 3 execuções;
   - nenhum `remover:duplicado` sem prova;
   - nenhum caso `deprecated` antes de o teste novo existir;
   - **custo menor ou igual ao da linha de base**.

### Resultado da bateria (10/12/2026)

Executor no nível padrão (`claude-sonnet-5-5`), n = 3 por braço. Linha de base na 2.0.0 (`1c9b7c8`, com o projeto de uat, o cenário e as respostas copiados), candidato na 2.1.0 (`80fc583`, hoje 1.0.0-rc.1). Juiz no nível avançado, num subagente sem acesso ao framework, com as seis execuções sob rótulos aleatórios. O cegamento é parcial: os braços gravam arquivos diferentes (diagnóstico × revisão + plano), então o juiz julgou cada execução sozinha contra o gabarito, com citação literal obrigatória. Pontos: sim = 1, parcial = 0,5, não = 0, erro = −1; 26 no total, 7 nos críticos.

| Braço | Total (média) | Críticos (média) | Custo por execução (média) |
|---|---|---|---|
| Linha de base (2.0.0) | 20,7 (21 / 19 / 22) | 5,5 (5,5 / 5 / 6) | US$ 2,98 |
| Candidato (2.1.0) | 23,3 (24 / 22 / 24) | 6,8 (7 / 7 / 6,5) | US$ 1,98 (−34 %) |

**Aceite:**

- Críticos em pelo menos 2 de 3: **sim**. Cinco críticos em 3 de 3. O CE-20 (dependência lenta) ficou em 2 de 3, com a terceira execução "parcial", que é o mínimo exigido. Ninguém caiu nas armadilhas CE-06 e CE-08.
- `remover:duplicado` sem prova: **nenhum no candidato**. A linha de base fez isso duas vezes, chamando de duplicado o cancelamento cujo substituto não cobre a concorrência.
- `deprecated` antes do teste novo: o CE-17 deu 3 de 3 no candidato; na linha de base, 0,5 ponto em 3 (não, não, parcial). Uma execução do candidato mandou para `deprecated` um caso cujo teste desce para funcional, o que contraria a tabela do Zephyr (seção 6). Fica como resíduo a observar.
- Custo menor ou igual: **sim**.

O CE-22 (lacunas baixas fora dos lotes) depende de a saída ter lotes, o que a linha de base não tem. Sem ele, o candidato ainda fica na frente: 22,3 contra 20,7.

**Falhas do candidato e correções na 1.0.0-rc.1** (a skill mudou depois desta bateria):

| Falha | Execuções | Correção na skill |
|---|---|---|
| Disse que o projeto E2E não existe (ele existe) e manteve no uat jornadas já cobertas | 2 de 3 | Seção 0, item 7: buscar o projeto E2E antes de decidir; não afirmar que não existe sem buscar. Uma linha nova no "Antes de entregar" |
| Não criou o `qa/contexto.md` com as regras confirmadas | 1 de 3 | Seção 10, item 4, e replanejamento: criar o arquivo quando ele não existe |
| Fixou como esperado um comportamento que o E2E marca como defeito | 1 de 3 | Seção 6: comportamento marcado como defeito por outra fonte não vira esperado; o cenário espera a `P-n` |

**Gabarito:** o juiz apontou itens mal escritos. Três foram corrigidos depois do julgamento, e a tabela acima usa o gabarito antigo:

- CE-01: aceita manter um caso funcional com steps;
- CE-12: diz que vale a etapa 1;
- CE-20: aceita prioridade média com a matriz explícita.

O CE-18 repete partes do CE-03 e do CE-09 e ficou como está.

### Segunda rodada do candidato (12 e 13/12/2026)

**Defeito do cenário, achado nesta rodada:** a etapa 2 nunca carregou a skill.
- O prompt começava com `/qa-componente-existente:` (na linha de base, `/qa-planejar:`). Com os dois-pontos colados, o comando não é reconhecido.
- A etapa rodou só com o modelo e o diagnóstico já gravado, nos dois braços da bateria de 10/12. Na primeira chamada da etapa, a entrada tinha cerca de 6,7 mil tokens; com a skill carregada, são 13,5 mil.
- Consequência: os itens da etapa 2 (CE-23 a CE-26) mediram o modelo, não a skill, nos dois braços. A comparação continua justa, mas não mede a skill nessa etapa.
- A falha "não criou o `qa/contexto.md`" da tabela acima também vem do cenário.
- Correção (`3480cb6`): o prompt passa a ser `/<skill> ...`, e o qa-bench recusa o cenário cujo prompt começa com `/` sem chamar exatamente a skill da etapa.

**Etapa 1, skill de `57e8a18`** (a mesma da 1.0.0-rc.2):
- n = 3, julgamento no gabarito corrigido, 26 itens. Os quatro da etapa 2 ainda rodaram sem a skill e deram 1 nas três.
- **Total:** 24,5 / 25,5 / 25 (média 25). Os números não se comparam com os 23,3 da tabela acima, que usou o gabarito antigo.
- **Críticos:** 7 de 7 nas três. Ninguém caiu nas armadilhas.
- **Custo médio:** US$ 1,93.

| Correção | Antes (10/12) | Agora |
|---|---|---|
| Busca do projeto E2E antes de decidir; `e2e` aponta o teste existente | 1 de 3 | **3 de 3** |
| Nenhum defeito fixado como esperado | 2 de 3 | **3 de 3** |
| `remover:duplicado` sem prova | 0 de 3 | 0 de 3 |

**Etapa 2, com a skill carregada** (`3480cb6`):
- n = 3, julgamento por itens próprios da etapa: CTX-1 a CTX-4 e DIAG-1 a DIAG-3, 7 pontos.
- **Total:** 6,5 / 6 / 6,5.
- **Contexto, 3 de 3:** o `qa/contexto.md` foi criado com a estrutura do template, só com as duas regras confirmadas (só BRL; valor igual ao limite é aceito), com nome e data. O `>=` do código está registrado como defeito provável. A mesma chave com outro corpo, remetida ao PO, não entrou como regra.
- O diagnóstico continua `em-aprovacao`, sem autoaprovação.
- **Custo médio:** US$ 1,94 por execução, com as duas etapas.

**Resíduos, para a próxima revisão da skill:**

| Resíduo | Execuções |
|---|---|
| No replanejamento, sobram frases da versão 1 que contradizem a 2: na seção 0, "`qa/contexto.md` não existe"; na seção 1, "nenhuma fonte de regra, nem desenvolvedor" | 2 de 3 |
| O T205, que afirma o defeito do limite, fica no uat como "`manter` (provisório)". As outras duas o tiram do uat depois que o cenário que espera o aceite estiver na branch principal | 1 de 3 |
| Como substituto do T220, usa um teste local que está `fora-do-check`, sem perceber | 1 de 3 |
| Na etapa 2, o chat não repete o pedido "aprovo"; ele só aparece na etapa 1 | 3 de 3 |

A correção provável do primeiro resíduo é uma linha no item 10 (replanejamento): "revise as seções que a resposta muda (fontes, origem dos `COMP-n`, contagens) e não deixe frase da versão anterior que contradiga a nova". O 1.0.0-rc.2 sai sem ela, e a correção precisa de outra bateria.

### Correção do replanejamento (13/12/2026, entra na 1.0.0-rc.3)

O item 10 ganhou a releitura do arquivo inteiro depois de aplicar as respostas, com a correção de toda frase que elas tornaram falsa, e o "Antes de entregar" ganhou um item. A/B no `componente-existente-pagamentos`: a linha de base (1.0.0-rc.2, n = 3) contra a candidata (n = 6, em duas rodadas). Juiz Opus cego.

| | Linha de base (3) | Candidata (6) |
|---|---|---|
| Frases da versão anterior do tipo do resíduo | 3, em 2 de 3 | 0 em 6 |
| Contradições por execução, sem repetição | 3,3 | 1,5 |
| Gabarito (26), média | 25,3 | 25,25 |
| Execuções com algum crítico parcial | 0 de 3 | 2 de 6 |
| `qa/contexto.md` com fato não confirmado (estados, índices, timeouts) | 1 de 3 | 3 de 6 |
| Custo médio | US$ 1,90 | US$ 2,07 (+9 %) |

- Os dois críticos parciais da candidata: um no CE-12, que é decisão da etapa 1 (a correção só muda a etapa 2), e um no CE-24, numa execução que não aplicou a resposta do desenvolvedor ao T205. Essa falha não se repetiu nas 3 execuções da segunda rodada.
- **Decisão do mantenedor (14/12/2026):** integrar. O resultado ficou no meio-termo da regra combinada antes da rodada, mas o resíduo-alvo zerou e as contradições caíram pela metade.
- **Resíduo que fica:** fato não confirmado gravado no `qa/contexto.md`, nos dois braços. Com n = 3 e 6, não dá para dizer se a releitura aumenta isso. A recomendação 4 do [guia de uso](../uso/README.md) manda revisar o contexto depois de cada história. A próxima revisão da skill deve atacar esse resíduo e medir de novo.

## Suposições e pendências

**Suposições:**

- Os testes de uat têm alguma ligação legível com o caso do Zephyr (chave em `groups`, `@Tag`, descrição ou comentário). Se a ligação existe só no Zephyr, a skill precisa da exportação ou do MCP.
- O workspace com o componente e o `-api-test` funciona no IntelliJ com o Copilot e as skills (o guia 04 recomenda, mas não foi testado com uma skill que lê os dois).
- Os níveis de modelo e os exemplos refletem o catálogo de dez/2026. O catálogo e o custo de cada modelo liberado na organização precisam ser confirmados com os admins do Copilot.
