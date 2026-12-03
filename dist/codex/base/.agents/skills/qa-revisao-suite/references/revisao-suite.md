---
id: checklist-revisao-suite
camada: nucleo
descricao: Checklist de revisão da suíte de testes, aplicável por humano e por agente, com formato de saída.
---
# Checklist de revisão da suíte de testes

**Uso:**

- no code review de todo MR que adiciona ou altera testes;
- na revisão de uma suíte existente (`qa-revisao-suite`);
- antes de uma refatoração (`qa-refatoracao-testes`).

O agente produz o relatório, e **o humano aprova** (N-09).

## 1. Cobertura de requisitos

| ID | Verificação |
|---|---|
| **RV-01** | Toda Regra e todo CA da história tem um cenário automatizado **ou** uma justificativa escrita (N-02). Use a matriz de rastreabilidade |
| **RV-02** | Os cenários vão **além** dos CAs: negativos, limites, erros de dependência (`tecnicas-de-design.md`) |
| **RV-03** | Cada `RISCO-n` de prioridade alta tem um teste na camada indicada pelo plano |
| **RV-04** | Cenário crítico tem E2E (N-03) |
| **RV-05** | A camada de cada teste é coerente com `escolha-de-camada.md` (nem tudo em uat, nem tudo mockado) |

## 2. Qualidade do código de teste

As regras T-01 a T-22 estão em `nucleo/regras/codigo-de-teste-java.md`. Cite o ID em cada achado.

| ID | Verificação | Regras |
|---|---|---|
| **RV-10** | Nomes e estrutura AAA legíveis | T-01, T-02 |
| **RV-11** | Setup com builders, sem poluição | T-03 |
| **RV-12** | Toda execução tem asserção que pode falhar | T-05 |
| **RV-13** | Resposta ou objeto grande comparado **inteiro**, com os campos dinâmicos ignorados explicitamente | T-06 |
| **RV-14** | Erros verificados por tipo **e** conteúdo | T-07 |
| **RV-15** | Mock só na fronteira, sem mock da unidade testada | T-08, T-09 |
| **RV-16** | Dados únicos por execução, sem dependência nem ordem | T-11, T-12, T-13 |
| **RV-17** | Sem `Thread.sleep` ou espera fixa. Relógio controlado | T-14, T-15, T-16 |
| **RV-18** | Variações com o mesmo resultado parametrizadas. Limites completos | T-17, T-18 |
| **RV-19** | Rastreabilidade e evidência com estados intermediários | T-19, T-20 |
| **RV-20** | O teste **não foi alterado só para passar**: compare o diff do teste com o diff do código e com a história (N-06) | — |

## 3. Eficácia

| ID | Verificação |
|---|---|
| **RV-25** | Mutation testing (PIT) no código alterado: cada mutante sobrevivente foi analisado. Ou foi morto com uma asserção nova, ou foi justificado como equivalente |
| **RV-26** | A cobertura de linha não é usada como argumento de qualidade. Linhas cobertas sem verificação são apontadas |
| **RV-27** | Contrato: o payload inteiro é validado contra o schema estrito e comparado com o exemplo (ADR-0008) |

## 4. Performance da suíte

| ID | Verificação |
|---|---|
| **RV-30** | O unitário não sobe contexto Spring |
| **RV-31** | O contexto Spring é reutilizado: sem `@MockBean`, `@DirtiesContext` ou propriedades variando entre classes sem necessidade |
| **RV-32** | A infra é reutilizada por JVM (sem container novo por classe) |
| **RV-33** | Testes locais lentos (acima de ~5 s) apontados, com a causa provável |
| **RV-34** | Timeouts do Awaitility proporcionais: nem enormes (mascaram problema), nem curtos demais (flaky) |

## 5. Flakiness (ambiente integrado e E2E)

| ID | Verificação |
|---|---|
| **RV-40** | Nenhuma espera fixa e nenhuma dependência de horário ou de dado pré-existente no ambiente |
| **RV-41** | Massa criada pelo próprio teste, com IDs únicos. Nenhum teste depende de outro ter rodado antes |
| **RV-42** | Asserções toleram a consistência eventual com uma janela explícita (Awaitility), não com retry cego |
| **RV-43** | Histórico de falhas intermitentes (pipeline e jobs) analisado. Teste instável em quarentena explícita com prazo, nunca `@Disabled` silencioso |
| **RV-44** | A evidência registra os estados intermediários, o que permite diagnosticar uma falha sem reexecutar |

## Formato do relatório

```markdown
## Revisão da suíte: <MR ou módulo>

**Resumo:** <n> bloqueantes, <n> importantes, <n> sugestões. Recomendação ao revisor humano: <aprovar | ajustar antes | refazer parte>.

| # | Severidade | Regra | Arquivo:linha | Achado | Correção sugerida |
|---|---|---|---|---|---|
| 1 | bloqueante | RV-13 / T-06 | PaymentApiTest.java:42 | Valida só `status` de uma resposta com 14 campos | `assertThatJson(body).whenIgnoringPaths("paymentId","createdAt").isEqualTo(esperado)` |

**Cobertura de requisitos:** matriz (RV-01).
**Mutação:** <score no código alterado>, <n> sobreviventes analisados.
**Suposições / Lacunas / Perguntas:** …
```

**Severidade:**

- **bloqueante:** viola um inegociável ou deixa um risco alto descoberto. Também a parametrização que falta (RV-18, salvo quando prejudica a leitura, com justificativa) e a camada errada (RV-05) quando nenhum outro teste cobre o risco;
- **importante:** reduz a confiança ou a manutenibilidade;
- **sugestão:** melhoria.
