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
| **RV-06** | O plano aprovado (ou o diagnóstico aprovado, num lote de componente existente) está no MR ou na branch de destino, com a `aprovacao` da versão atual, e os testes seguem o plano: nenhum cenário fora dele, e cada cenário aprovado tem teste ou justificativa. Num lote de componente existente, o teste de uat só sai depois de o substituto estar na branch principal |

## 2. Qualidade do código de teste

As regras T-01 a T-28 estão em `nucleo/regras/codigo-de-teste-java.md`. Cite o ID em cada achado.

| ID | Verificação | Regras |
|---|---|---|
| **RV-10** | Nomes e estrutura AAA legíveis | T-01, T-02 |
| **RV-11** | Setup com builders, sem poluição | T-03 |
| **RV-12** | Toda execução tem asserção que pode falhar | T-05 |
| **RV-13** | Resposta ou objeto grande comparado **inteiro**, numa asserção, com os campos dinâmicos verificados por matcher dentro da comparação (não ignorados, não extraídos). O esperado vem de uma fábrica reutilizável, não de `put(...)` inline | T-06, T-24 |
| **RV-14** | Erros verificados por tipo **e** conteúdo | T-07 |
| **RV-15** | Mock só na fronteira, sem mock da unidade testada. Efeito local verificado no efeito; `verify` só para "não chamou", contagem ou efeito em outro sistema | T-08, T-09 |
| **RV-21** | Stubs HTTP numa classe de dependências por cenário, casando com a requisição esperada e com a chave do teste. Nenhuma conferência do corpo da requisição depois, com `findAll` | T-10, T-25 |
| **RV-22** | Nada reinventado: RestAssured, JsonUnit, AssertJ, Awaitility e WireMock (ou a ferramenta própria do projeto). Nenhum cliente HTTP, record de resposta ou utilitário de JSON próprio | T-23 |
| **RV-23** | Granularidade pela camada: nas camadas altas, um teste por fluxo verifica todos os efeitos. Nenhum fluxo funcional quebrado em um teste por campo | T-27 |
| **RV-24** | Javadoc proporcional: nenhum em método de teste, no máximo uma linha em classe de suporte simples | T-26 |
| **RV-16** | Dados únicos por execução, sem dependência nem ordem | T-11, T-12, T-13 |
| **RV-17** | Sem `Thread.sleep` ou espera fixa. Relógio controlado | T-14, T-15, T-16 |
| **RV-18** | Variações com o mesmo resultado parametrizadas. Limites completos | T-17, T-18 |
| **RV-19** | Rastreabilidade por `@Tag` da história e IDs no `@DisplayName`. Código de evidência só com a ferramenta que o projeto já usa | T-19, T-20 |
| **RV-20** | O teste **não foi alterado só para passar**: compare o diff do teste com o diff do código e com a história (N-06) | — |

## 3. Eficácia

| ID | Verificação |
|---|---|
| **RV-25** | Mutation testing (PIT) no código alterado: cada mutante sobrevivente foi analisado. Ou foi morto com uma asserção nova, ou foi justificado como equivalente |
| **RV-26** | A cobertura de linha não é usada como argumento de qualidade. Linhas cobertas sem verificação são apontadas |
| **RV-27** | Contrato: o payload inteiro é validado contra o schema estrito e comparado com o exemplo (ADR-0008) |
| **RV-28** | Nenhum teste que expõe um defeito foi tirado do `check` (tag excluída pelo build, `@Disabled`, `assumeTrue`, filtro) sem exceção aprovada em `.qa/local/excecoes.md` | T-28, N-06 |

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
| **RV-44** | A mensagem de falha basta para diagnosticar sem reexecutar: diff do JsonUnit, *near miss* do WireMock, `as(...)` nas asserções que não se explicam sozinhas |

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
