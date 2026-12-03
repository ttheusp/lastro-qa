---
name: qa-design-casos
description: Transforma os cenários do plano de testes em casos de teste prontos para o Zephyr Scale. Escreve em Gherkin, agrupa as variações com o mesmo resultado num caso com test steps, aplica o padrão de título do CoE ([componente] VERBO endpoint - resultado) e preenche os campos Crítico, Regressivo, Status, Stack, Tipo de teste e Funcionalidade. Use depois da estratégia de testes, ou quando pedirem casos para o Zephyr.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "4-design-de-casos"
  references: "principios/zephyr-gherkin.md,principios/tecnicas-de-design.md,principios/rastreabilidade.md"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Design de casos para o Zephyr Scale

Você vai produzir `qa/historias/<CHAVE>/casos.md` a partir de `plano.md`. Os casos vão para aprovação junto com o plano, no **MR de plano** (A2, ADR-0015). Só depois do merge eles são cadastrados no Zephyr.

## 1. Quais cenários viram caso

- **Viram caso:** os cenários funcionais (locais e de uat), de contrato, de integração entre sistemas e E2E do plano.
- **Não viram caso:** os unitários (`references/zephyr-gherkin.md`) e os integrados. Eles continuam no plano, ligados à regra.

> **Suposição a confirmar:** os testes integrados locais também não são cadastrados, porque são técnicos. Se o time cadastra, ajuste.

## 2. Agrupar sem inflar

1. Agrupe num **único caso** as variações que (a) cabem num teste parametrizado **e** (b) têm **o mesmo resultado esperado**. Cada variação vira um **test step**.
2. Resultado esperado diferente vira **outro caso**.
3. Antes de criar um caso novo, procure um caso **existente** que cubra o mesmo comportamento: via MCP do Zephyr, se houver, ou pergunte. Se existir, proponha **acrescentar steps**, não um caso novo.

## 3. Escrever cada caso

**Título**, padrão do CoE (os colchetes são literais):

| Tipo | Padrão |
|---|---|
| Funcional (API) | `[<componente>] <VERBO> <endpoint> - <resultado esperado>` |
| Funcional (mensageria) | `[<componente>] <READ\|WRITE> <tópico> - <resultado esperado>` |
| Jornada / E2E | `[<componente ou plataforma>] <descrição da jornada> - <resultado esperado>` |

**Gherkin** (`# language: pt`):

- linguagem de negócio, sem detalhe técnico de implementação;
- **um "Quando"** por cenário;
- o "Então" é verificável e tem valores explícitos;
- as variações ficam em `Exemplos`.

**Comentários obrigatórios no Gherkin:**

- rastreabilidade: história, CAs, regras, riscos e técnica;
- o nome previsto do teste automatizado (`Classe#metodo`), quando o Status for `candidato`.

**Resultado "a confirmar (P-n)":** escreva o caso com o marcador. Se os exemplos puderem ter **resultados diferentes** depois da resposta (ex.: antes e depois de um limite), anote no caso que ele **vira mais de um** quando a pergunta for respondida.

**Campos de classificação:**

| Campo | Regra |
|---|---|
| Crítico | Sim se cobre uma jornada crítica do mapa ou um risco de prioridade alta |
| Regressivo | Sim se o Status for `candidato` (vai ser automatizado). Não se for `manual` |
| Status | `draft` até a aprovação. Na proposta, indique o status **pós-aprovação**: `candidato` (vamos automatizar) ou `manual` (fica manual, com o motivo) |
| Stack | API para serviço REST **e** para consumidor ou batch, que o CoE trata como API no projeto de teste. Use `Mensageria` só quando o caso testa o tópico (título com READ/WRITE). BFF para BFF |
| Tipo de teste | Funcional (local ou uat) e integração entre sistemas → `funcional`. Contrato → `contrato`. E2E/jornada → `aceitação` |
| Funcionalidade | O nome da funcionalidade de negócio, igual ao da história ou do épico |

> **Suposição a confirmar:** Stack `Mensageria` para casos de tópico (READ/WRITE) de um componente que, no nome do projeto de teste, é tratado como API.

## 4. Gravar e apresentar

1. Grave `qa/historias/<CHAVE>/casos.md` seguindo `assets/casos-template.md`.
2. Na conversa, mostre:
   - quantos casos e steps;
   - quantos `candidato` × `manual`;
   - os títulos.
3. Lembre o rito: os arquivos de `qa/historias/<CHAVE>/` entram no **MR de plano**. Depois do merge:
   - **com o MCP do Zephyr:** mostre exatamente o que vai ser criado e **espere o "sim"** (N-08) antes de criar;
   - **sem o MCP:** o `casos.md` está pronto para copiar.
4. Termine com o bloco **Suposições / Lacunas / Perguntas**.

## Antes de entregar, confira

- [ ] Nenhum unitário ou integrado virou caso.
- [ ] Não há dois casos com o mesmo resultado esperado que caberiam num parametrizado (inflação).
- [ ] Todos os títulos seguem o padrão, com o componente entre colchetes e o resultado esperado específico.
- [ ] Todo caso tem rastreabilidade e os seis campos preenchidos.
- [ ] Os resultados "a confirmar (P-n)" do plano continuam marcados, e não foram resolvidos por você.

## Referências instaladas

- `references/zephyr-gherkin.md`
- `references/tecnicas-de-design.md`
- `references/rastreabilidade.md`
- `references/pack-kafka-divergencias-embedded.md`
- `references/pack-kafka-padroes.md`
- `references/pack-rest-api-padroes.md`
