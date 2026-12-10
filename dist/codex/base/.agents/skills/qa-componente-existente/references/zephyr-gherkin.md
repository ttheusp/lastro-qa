---
id: zephyr-gherkin
camada: nucleo
descricao: Como escrever casos de teste em Gherkin para o Zephyr Scale e a regra de agrupamento em casos com test steps.
---
# Casos de teste no Zephyr Scale (Gherkin)

## Regra de agrupamento

1. Agrupe num **único caso de teste** as variações que **(a)** cabem num único teste parametrizado na automação **e** **(b)** têm **o mesmo resultado esperado**.
2. Cada variação vira um **test step** do caso.
3. Se o resultado esperado for **diferente**, é **outro caso**.
4. **Testes unitários não são cadastrados.** O plano registra que estão cobertos por unitário, mas eles não vão para o Zephyr.
5. O objetivo é **não inflar** a quantidade de casos. Antes de criar um caso, verifique se ele não é um step de um caso existente.

| Situação | Casos |
|---|---|
| "Criar pagamento com sucesso" para valor mínimo, valor típico e valor igual ao limite (todos → `PENDING_SETTLEMENT`) | **1 caso**, 3 steps |
| Valor acima do limite (→ 422 `VALOR_ACIMA_DO_LIMITE`) e consentimento expirado (→ 422 `CONSENTIMENTO_EXPIRADO`) | **2 casos** (erros diferentes) |
| Valor 0.00 e valor negativo, ambos → 400 com o mesmo código de erro | **1 caso**, 2 steps |

### Um caso por fluxo, não por verificação

Nas camadas altas (funcional, contrato, integração entre sistemas, E2E), **um caso cobre um fluxo** e o seu "Então" lista **tudo** o que o fluxo produz. Um requisito sobre um campo da resposta, um metadado, o formato de uma data ou o registro gravado é uma **verificação** do caso daquele fluxo, não um caso novo.

| Situação | Casos |
|---|---|
| Consulta que busca na origem externa: devolve os dados, as datas do metadado em UTC, a origem `EXTERNA` no metadado e grava no cache | **1 caso** (um fluxo), com as quatro verificações no "Então" |
| A mesma consulta com o cache já populado: devolve do cache, origem `CACHE`, não chama a origem externa | **outro caso** (outro estado de entrada, outro resultado) |
| "Datas em UTC" como caso próprio, repetindo o mesmo "Dado" e "Quando" do primeiro | **errado**: infla o Zephyr e duplica a automação (T-27) |

Uma verificação vira caso próprio só quando exige **outra entrada, outro estado ou outro fluxo** para aparecer. Ao contrário: uma verificação só pode ficar no caso do fluxo se a massa dele a torna observável (a origem devolve a data com offset, para provar a conversão para UTC). No **unitário**, que não vai para o Zephyr, a granularidade fina continua certa: uma regra de conversão de data pode ter o seu teste.

## Título do caso (padrão do CoE de qualidade)

| Tipo | Padrão | Exemplo (aplicação de referência) |
|---|---|---|
| Funcional (API) | `[<componente>] <VERBO HTTP> <endpoint> - <resultado esperado>` | `[payment-initiation-service] POST /payments - Pagamento criado pendente de liquidação` |
| Funcional (mensageria) | `[<componente>] <READ\|WRITE> <tópico> - <resultado esperado>` | `[payment-status-processor] READ settlement.result.v1 - Pagamento liquidado com data de liquidação` |
| Jornada / E2E | `[<componente ou plataforma>] <descrição da jornada> - <resultado esperado>` | `[Pagamentos] Pagamento com consentimento único - Pagamento liquidado e consentimento consumido` |

- Os **colchetes são literais**: o título começa com o nome do componente (ou plataforma) entre colchetes.
- `READ`: o componente **consome** o tópico. `WRITE`: o componente **publica** no tópico.
- O **resultado esperado** é o mesmo do "Então", resumido. Dois casos com o mesmo título e resultados diferentes indicam que o resultado está vago demais.

## Campos de classificação

Todo caso cadastrado preenche os campos customizados do Zephyr. O agente **propõe** os valores e o humano confirma na aprovação dos cenários (A2).

| Campo | Valores | Como o agente propõe |
|---|---|---|
| **Crítico** (checkbox) | sim / não | Sim quando o caso cobre uma jornada crítica do mapa (`critical: true`) ou um risco de prioridade alta (6–9). Esse caso também precisa de E2E (N-03) |
| **Regressivo** (checkbox) | sim / não | **Sim para tudo o que vai ser automatizado** (Status `candidato` ou `automatizado`). Não para o que fica `manual` |
| **Status** | draft, candidato, manual, automatizado, deprecated | Ver o ciclo abaixo |
| **Stack** | Mobile, API, BATCH, BFF, WEB, Mensageria | API para serviço REST **e** para consumidor ou batch, que o CoE trata como API no projeto de teste. `Mensageria` só quando o caso testa o tópico (título READ/WRITE). BFF para BFF. Mobile e WEB estão fora do escopo do framework hoje. **Suposição a confirmar** com o CoE |
| **Tipo de teste** | funcional, contrato, aceitação | Funcional (local) e integração entre sistemas (uat) → `funcional`. Contrato → `contrato`. Jornada/E2E → `aceitação`. **`Smoke` não é usado** |
| **Funcionalidade** | Texto | A funcionalidade de negócio coberta, com o mesmo nome usado na história ou no épico (ex.: "Iniciação de pagamento") |

**Ciclo de Status:**

```text
draft ──aprovação (A2)──┬──> candidato ──teste automatizado na suíte──> automatizado
                        └──> manual
   qualquer status ──substituído ou não se aplica mais──> deprecated
```

1. `draft`: criado pelo workflow, ainda não aprovado.
2. `candidato`: aprovado, e **pretendemos automatizar**. Regressivo = sim.
3. `manual`: aprovado, e **vai continuar manual**. Regressivo = não.
4. `automatizado`: o teste automatizado existe e está na suíte, com a `Classe#metodo` ligada ao caso. Regressivo = sim.
5. `deprecated`: substituído ou não se aplica mais.

## Estilo do Gherkin

- **Linguagem de negócio**, sem detalhes técnicos de implementação. Use "o cliente inicia um pagamento", não "POST /payments com JSON…". Os detalhes técnicos ficam na automação.
- **Um fluxo por caso.** Um único "Quando" por cenário; o "Então" lista tudo o que esse fluxo produz.
- O **"Então" é verificável**, com valores explícitos ("o pagamento fica com status Pendente de liquidação"), nunca "funciona corretamente".
- Use o **mesmo vocabulário** da história (Regras e CAs) e do mapa do sistema.
- **Dados concretos e relevantes** no texto. Os irrelevantes ficam fora.

## Template

```text
Título:          [payment-initiation-service] POST /payments - Pagamento criado pendente de liquidação
Crítico: sim     Regressivo: sim     Status: draft     Stack: API     Tipo de teste: funcional
Funcionalidade:  Iniciação de pagamento
```

```gherkin
# language: pt
Funcionalidade: Iniciação de pagamento com consentimento
  # Rastreabilidade: História PAG-101 | CA-1, CA-2 | REGRA-2 | RISCO-1

  Cenário: Criar pagamento dentro do limite do consentimento
    # Técnica: particao-equivalencia, valor-limite | Automação: PaymentCreationFunctionalTest#deveCriarPagamentoDentroDoLimite
    Dado um consentimento autorizado com limite de R$ 1.000,00
    Quando o cliente inicia um pagamento de <valor>
    Então o pagamento é criado com status "Pendente de liquidação"
    E o evento de pagamento criado é publicado

    Exemplos:
      | valor      |
      | R$ 0,01    |
      | R$ 500,00  |
      | R$ 1.000,00|
```

Cada linha de `Exemplos` vira **um test step** no Zephyr. O nome da classe#método de automação fica no comentário, para fazer a rastreabilidade reversa.

## Exemplo ruim × bom

Ruim (técnico, vago, dois comportamentos):

```gherkin
Cenário: Teste do endpoint de pagamento
  Dado que envio um POST para /payments
  Quando a API responde
  Então o retorno está ok e o cancelamento também funciona
```

Bom: o cenário do template acima, mais um caso separado para o cancelamento.

## Antes de cadastrar

- Confira se todo CA e toda Regra têm caso **ou** cobertura por unitário justificada (N-02).
- Mostre a lista de casos e steps para aprovação (N-01). Só depois crie no Zephyr: via MCP, com confirmação (N-08), ou o usuário cola.
