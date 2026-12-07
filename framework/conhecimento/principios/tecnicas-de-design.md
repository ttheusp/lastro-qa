---
id: tecnicas-de-design
camada: nucleo
descricao: Técnicas de design de casos de teste, quando usar cada uma e como registrar a técnica que gerou cada cenário.
---
# Técnicas de design de casos

**Objetivo:** cada Regra e cada Critério de aceite (CA) vira **N cenários**, e cada cenário registra a **técnica** que o gerou. O registro permite revisar a cobertura ("faltou o limite superior?") e explica o porquê de cada teste.

**O que conta como cenário novo:** uma **entrada, um estado ou um fluxo diferente**, que as técnicas abaixo produzem (outra partição, outro limite, outra combinação, outra transição). Um requisito que é só **mais uma verificação da mesma saída** (o formato de um campo, um metadado, o registro gravado pelo mesmo fluxo) não vira cenário: ele entra na coluna **Verifica** do cenário daquele fluxo. Nas camadas altas, um cenário costuma cobrir várias REGRAs e CAs ao mesmo tempo, e a matriz de rastreabilidade mostra isso.

## Como registrar

Cada cenário do plano tem:

```text
ID: CEN-07 | Origem: CA-2, REGRA-3 | Técnica: valor-limite | Risco: RISCO-1
Cenário: pagamento de exatamente o valor máximo do consentimento é aceito
Camada: unitário (+ funcional para 1 representante) | Justificativa: comparação de valores em PaymentPolicy
```

Os valores aceitos em `Técnica` são:

- `particao-equivalencia`
- `valor-limite`
- `tabela-decisao`
- `transicao-estados`
- `pairwise`
- `negativo-robustez`
- `risco`

## Partição de equivalência

**Quando usar:** a entrada tem faixas ou categorias que o sistema trata de forma igual.

**Como fazer:**
1. Liste as partições válidas e inválidas de cada entrada.
2. Escolha **um representante** por partição.
3. Combine as partições válidas num caso só, mas **cada inválida isolada** (para saber qual causou a falha).

**Exemplo:** o tipo de consentimento é `SINGLE` ou `RECURRING` (válidos) ou desconhecido (inválido). São 3 partições, logo 3 representantes.

## Análise de valor limite

**Quando usar:** existem limites numéricos, de data ou de tamanho.

**Como fazer:** para cada limite, teste **o limite, o limite − ε e o limite + ε**, onde ε é a menor unidade do domínio: `0.01` para valores em reais, 1 segundo ou 1 dia para datas, 1 caractere para tamanho.

**Exemplo:** "o desconto do cupom vale até R$ 200,00 por pedido".

| Valor | Esperado |
|---|---|
| 199.99 | aceito |
| 200.00 | aceito |
| 200.01 | rejeitado |
| 0.00 | rejeitado (limite inferior, se a regra disser que o valor é > 0) |

> Se a Regra não disser se o limite é inclusivo, **isso é uma lacuna**. Pergunte. Não presuma.

## Tabela de decisão / tabela verdade

**Quando usar:** o resultado depende da **combinação** de condições.

**Como fazer:**
1. Uma coluna por condição e uma linha por combinação relevante, com o resultado esperado.
2. Colapse as linhas em que uma condição não importa (`—`).
3. Cada linha vira um cenário ou uma linha de parâmetro.

**Exemplo:** criação de pagamento.

| Consentimento autorizado? | Expirado? | Valor ≤ limite? | Resultado |
|---|---|---|---|
| Não | — | — | rejeita: consentimento inválido |
| Sim | Sim | — | rejeita: consentimento expirado |
| Sim | Não | Não | rejeita: valor acima do limite |
| Sim | Não | Sim | aceita |

## Transição de estados

**Quando usar:** a entidade tem uma máquina de estados (pagamento, consentimento). Use o mapa do sistema.

**Como fazer:**
1. Desenhe ou leia a máquina.
2. Cubra **toda transição válida** (cobertura de transições).
3. Cubra as **transições inválidas relevantes**: a partir de estados finais, para trás (regressão) e eventos fora de ordem.
4. Para cada transição, verifique **o estado final e o efeito colateral** (evento publicado, campo de data).

**Exemplo:** o pagamento é `CANCELLED`, e chega o evento de liquidação `SETTLED` para ele. O esperado é **não regredir nem sobrescrever**: o estado continua `CANCELLED`, e o evento é registrado ou descartado conforme a regra. Se a regra não existir, **pergunte**: é uma lacuna clássica.

## Pairwise / combinatória

**Quando usar:** há 3 ou mais variáveis com vários valores e o produto cartesiano é grande demais.

**Como fazer:**
1. Gere um conjunto que cubra **todos os pares** de valores. Registre a ferramenta ou o método no plano (ex.: gerado com PICT, ou montado à mão para poucos parâmetros).
2. Some os casos de alto risco que o pairwise pode ter deixado de fora.

## Negativos e robustez

**Quando usar:** sempre. É o que mais falta quando os CAs são simplistas.

**Lista mínima** (o que se aplicar à operação):

- **sem autenticação** (sem token, token inválido ou expirado);
- **sem permissão** (autenticado, mas sem acesso ao recurso ou à operação);
- campo obrigatório **ausente**, **`null`**, **vazio** (`""`) e **só com espaços** (`"   "`): quatro casos diferentes;
- valor de **enum ou código**: fora da lista, caixa diferente (`settled`), com espaços, no idioma do negócio (`liquidado`); **identificador**: formato e tamanho inválidos;
- tipo errado;
- formato inválido (data, decimal com 3 casas);
- tamanho máximo;
- enum desconhecido;
- payload vazio;
- requisição repetida (idempotência);
- dependência fora do ar ou lenta (timeout);
- resposta inesperada da dependência;
- evento duplicado;
- evento malformado (deve ir para a DLQ, não travar o consumidor);
- falha numa funcionalidade **não crítica** no meio do fluxo, que não pode interromper o fluxo principal (RS-16).

## Teste baseado em risco (priorização)

**Quando usar:** para ordenar e cortar. Classifique os cenários por **impacto × probabilidade**, cada um de 1 a 3, usando os riscos da análise sistêmica.

| Prioridade | Critério | Tratamento |
|---|---|---|
| Alta (6–9) | Dinheiro, estado de pagamento, regra regulatória, dados de cliente | Obrigatório, na camada certa, e com E2E se for crítico |
| Média (3–4) | Comportamento visível com contorno | Obrigatório na camada mais baixa |
| Baixa (1–2) | Cosmético ou raro, sem impacto financeiro | Pode ser justificado e deixado de fora, **por escrito** (N-02) |

## Exemplo completo: 1 CA → N cenários

**CA-1 (história fictícia):**

```gherkin
Dado um consentimento autorizado com limite de R$ 1.000,00
Quando o cliente inicia um pagamento de R$ 500,00
Então o pagamento é criado com status PENDING_SETTLEMENT
```

**Cenários derivados:**

| ID | Cenário | Técnica | Camada |
|---|---|---|---|
| CEN-01 | Valor dentro do limite → criado (o próprio CA) | particao-equivalencia | funcional |
| CEN-02 | 999.99 / 1000.00 → criado; 1000.01 → rejeitado | valor-limite | unitário (parametrizado) + 1 funcional (1000.01) |
| CEN-03 | Consentimento não autorizado, expirado ou revogado → rejeitado | tabela-decisao | unitário + funcional |
| CEN-04 | Valor 0.00, negativo, com 3 casas, ausente → 400 com o erro do contrato | negativo-robustez | funcional |
| CEN-05 | Mesma requisição com a mesma `Idempotency-Key` → um único pagamento | negativo-robustez / risco | integrado |
| CEN-06 | consent-service fora do ar ou lento → erro definido, nenhum pagamento criado | negativo-robustez | integrado (WireMock com atraso) |
| CEN-07 | Dois pagamentos simultâneos que somados excedem o limite | risco (concorrência) | integrado |
| CEN-08 | Payload de resposta e evento `payments.created.v1` conferem com o contrato inteiro | contrato | contrato (produtor) |

Perguntas que a derivação gerou: o limite é por pagamento ou acumulado? (CEN-07 depende disso.) O limite é inclusivo? Que erro devolver quando o consent-service está fora do ar?
