# 09. Tratar o passivo de testes de um componente existente

**Para quem:** um time cujo componente tem a maior parte dos testes no ambiente integrado (o `<componente>-api-test`, rodando em uat) e poucos testes locais, e que quer redistribuir esses testes entre as camadas, cobrir o que falta e confirmar comportamentos e riscos que nunca foram avaliados.

**Antes:** o framework instalado no componente ([02](02-componente-existente.md)). O mapa do sistema ajuda, mas não é obrigatório: sem ele, alguns riscos viram perguntas.

**Decisões por trás deste guia:** [ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md) (diagnóstico e lotes) e [ADR-0022](../adr/0022-aprovacao-local-do-plano.md) (aprovação na conversa).

## 1. O caminho

```mermaid
flowchart LR
  T["Triagem<br/>(sem IA, vários componentes)"] --> I["Inventário<br/>(sem IA, um componente)"]
  I --> D["Diagnóstico de um escopo<br/>qa-componente-existente"]
  D --> R["Dúvidas respondidas<br/>pelo dev"]
  R --> A["Aprovação<br/>na conversa"]
  A --> L["Lotes<br/>qa-refatoracao-testes e qa-automacao"]
  L --> U["Depois do merge:<br/>-api-test e Zephyr"]
```

| Passo | Ferramenta ou skill | Modelo | Produz |
|---|---|---|---|
| 1. Escolher por onde começar | `QaInventario triagem` | Sem IA | Uma linha por componente |
| 2. Inventariar o componente | `QaInventario` | Sem IA | `qa/diagnosticos/inventario.md` |
| 3. Diagnosticar um escopo | `qa-componente-existente` | Padrão | `qa/diagnosticos/<componente>.md` |
| 4. Atualizar com respostas que chegaram depois | `qa-componente-existente` | Econômico | O mesmo arquivo, com as perguntas resolvidas |
| 5. Executar cada lote | `qa-refatoracao-testes` (testes que mudam de camada) e `qa-automacao` (cenários novos) | Padrão | Testes, em MR |

O nível avançado não é necessário em nenhum passo. O modelo se escolhe no seletor do chat: as skills não o fixam.

## 2. Triagem: por onde começar

Com os repositórios clonados lado a lado, rode na pasta que os contém:

```bash
java <componente>/.qa/bin/QaInventario.java triagem . --saida triagem.md
```

A tabela mostra, por componente, os testes por camada, a proporção em uat, os testes de uat desligados e os com espera fixa. Comece pelo componente com mais uat instável e mais mudança prevista: é onde a descida paga primeiro.

## 3. Inventário do componente

Na raiz do componente:

```bash
java .qa/bin/QaInventario.java . --uat ../<componente>-api-test --saida qa/diagnosticos/inventario.md
```

O inventário é a leitura mecânica que o agente gastaria créditos para fazer: testes por camada, o que cada teste de uat dispara, as asserções, os sinais de instabilidade e os pontos de entrada **sem nenhum teste**. Ele é por texto, sem compilar: o que estiver com `?` o agente confere no código. Detalhes em [ferramentas](../referencia/ferramentas.md#qainventario).

## 4. Diagnóstico de um escopo

**Uma conversa nova, um escopo:** um recurso da API, um tópico ou um pacote do `-api-test`. Escopo grande (mais de ~30 testes de uat ou ~10 comportamentos) a skill propõe dividir.

Prompt sugerido, no modelo padrão:

```text
/qa-componente-existente Diagnostique o escopo POST /contas e GET /contas/{id} deste componente,
com o projeto de uat ../conta-digital-api-test. Os casos do Zephyr estão em <exportação ou MCP>.
```

O que acontece:

1. A skill lê o inventário, o código, os testes dos dois projetos, o mapa e o `qa/contexto.md`.
2. **Ela pergunta uma vez só.** Junta numa mensagem as dúvidas que mais mudam o diagnóstico: comportamento que parece errado, teste que diverge do código, garantia sem prova (idempotência, timeout, lock). Cada dúvida vem com as leituras possíveis e uma sugestão.
3. **Você responde só o que sabe.** "Não sei" e "é com o PO" são respostas válidas: viram perguntas com destinatário. Resposta sua vira regra confirmada, com o seu nome e a data. Se você disser que a regra é X e o código faz Y, isso vira **defeito provável**, e a skill não ajusta o teste ao código.
4. A skill grava `qa/diagnosticos/<componente>.md` com: comportamentos, cobertura por camada, riscos, a decisão para cada teste de uat, as lacunas, as perguntas, o destino dos casos do Zephyr, os lotes e o antes e depois da pirâmide.

**A skill não escreve nem apaga teste.** Ela só diagnostica.

### As decisões

| Decisão | Quer dizer |
|---|---|
| `descer:unitario` / `integrado` / `funcional` / `contrato` | O risco aparece numa camada local: o teste desce |
| `dividir` | Parte desce, e fica no uat só o que o uat revela |
| `manter` | O risco só aparece no uat (configuração real, rede, colaborador real) |
| `manter+corrigir` | Fica no uat, mas precisa perder a espera fixa, a ordem ou o dado fixo |
| `e2e` | É a jornada entre componentes |
| `remover:duplicado` | Outro teste já verifica o mesmo com força igual ou maior, provado asserção por asserção |
| `a-confirmar` | Comportamento duvidoso ou teste desligado sem motivo: espera a resposta |

Na dúvida entre duplicado e não duplicado, a skill mantém.

## 5. Aprovar

Leia o diagnóstico, principalmente as decisões `remover:duplicado` e `manter`, e os riscos de prioridade alta. Peça ajustes na mesma conversa. Quando estiver bom, responda **"aprovo"**: a skill grava `status: aprovado` e o bloco `aprovacao` no arquivo. Não há MR só do diagnóstico; ele vai no MR do primeiro lote, onde o revisor vê a aprovação junto com os testes, e o `gate-plano` a confere na máquina ([06](06-ciclo-da-historia.md#a-aprovação-do-plano-a1-e-a2)).

Respostas que chegarem depois (do PO, de outro time): numa conversa nova, no modelo econômico, peça à skill para atualizar o diagnóstico com elas. Se ele já estava aprovado, volta para aprovação com a versão seguinte. Depois de aplicar as respostas, a skill relê o diagnóstico inteiro e corrige o que elas tornaram falso (fontes, contagens, decisões). Mesmo assim, confira as seções que a resposta muda e o `qa/contexto.md` antes de aprovar de novo: a validação ainda achou fato não confirmado no contexto ([ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md#correção-do-replanejamento-13122026-entra-na-100-rc3)).

## 6. Executar os lotes

Cada lote tem até ~10 testes. A ordem é: descidas de testes instáveis ou lentos, lacunas de prioridade alta, as outras descidas, `manter+corrigir`, lacunas de prioridade média e, por último, `remover:duplicado` e `e2e`. Lacunas de prioridade baixa ficam registradas, fora dos lotes.

**Uma conversa nova por lote**, no modelo padrão:

```text
/qa-refatoracao-testes Execute o lote 1 de qa/diagnosticos/conta-digital.md.
```

```text
/qa-automacao Execute os cenários do lote 2 de qa/diagnosticos/conta-digital.md.
```

Cada lote passa por três MRs, nesta ordem:

| MR | Onde | Quando |
|---|---|---|
| a. Testes novos e descidos | Componente | Primeiro |
| b. Remoção e ajuste no uat | `-api-test`, no build e no framework de teste dele (Maven ou Gradle, TestNG ou JUnit), sem migrar | **Só depois do merge de (a)**, com a suíte verde |
| c. Zephyr | Casos do lote | Depois de (b) |

**Nunca remova um teste de uat antes de o substituto estar na branch principal.** A revisão da suíte confere isso (RV-06).

## 7. Zephyr

| Destino do teste | Caso |
|---|---|
| Funcional, integração entre sistemas, `manter`, `manter+corrigir` | Fica, com o mesmo Tipo, apontando para o teste novo |
| Contrato | Fica, com Tipo `contrato` |
| E2E | Fica, com o Tipo que já tem |
| Unitário ou integrado | `deprecated`, depois que o teste novo estiver na branch principal com a suíte verde |
| `remover:duplicado` | Segue o destino do teste que fica |
| Vários casos que viram um teste parametrizado funcional ou de contrato | Um caso fica, com uma variação por test step; os outros vão para `deprecated` |

Lacuna numa camada cadastrada vira caso novo com `Status: draft`. O agente só grava no Zephyr depois de mostrar o que vai gravar e receber um "sim" (N-08).

## Checklist

- [ ] Triagem rodada e componente escolhido.
- [ ] `qa/diagnosticos/inventario.md` gerado.
- [ ] Diagnóstico de um escopo gravado, dúvidas respondidas e aprovado na conversa.
- [ ] Perguntas sem resposta encaminhadas a quem sabe (PO, outro time).
- [ ] Lote 1 no componente com a suíte verde; só então o MR no `-api-test` e a atualização do Zephyr.
