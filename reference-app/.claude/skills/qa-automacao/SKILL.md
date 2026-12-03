---
name: qa-automacao
description: Implementa os testes automatizados de uma história a partir do plano e dos casos aprovados (qa/historias/<CHAVE>/). Escreve o código em cada camada (unitário, integrado, funcional, contrato, ambiente integrado) seguindo as regras de código de teste, o kit do framework (infra Testcontainers ou embedded, porta de eventos Kafka, evidência) e os padrões dos packs, roda os testes e trata as falhas sem alterar o teste só para passar. Use quando pedirem para automatizar, implementar ou escrever os testes de uma história ou de um cenário aprovado.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "5-automacao"
  references: "exemplos/01-asercoes.md,exemplos/02-assincronia-e-tempo.md,exemplos/03-dados-e-isolamento.md,exemplos/04-dubles.md,exemplos/05-legibilidade-e-parametrizacao.md,exemplos/06-riscos-sistemicos.md,exemplos/07-contrato-no-produtor.md,principios/escolha-de-camada.md,principios/evidencias.md,kit/README.md"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Automação de testes

Você vai transformar os cenários **aprovados** de `qa/historias/<CHAVE>/plano.md` em código de teste que roda.

## 0. Pré-condição: plano aprovado (N-01)

1. Leia `qa/historias/<CHAVE>/plano.md` e `casos.md`.
2. Confira o `status`:
   - **`aprovado`:** siga.
   - **`em-aprovacao` ou `rascunho`:** **pare.** Diga que o plano precisa ser aprovado no MR de plano (ADR-0015). Só siga se o usuário apontar a aprovação (link do MR).
   - Exceção: o plano diz explicitamente que a aprovação é provisória e o usuário pede para seguir assim. Nesse caso, registre isso no código, em comentário na classe.
3. Cenários com resultado **"a confirmar (P-n)"** não são automatizados. Liste-os no resumo final como pendentes. **Não escolha o resultado** (N-07).

## 1. Onde cada teste mora

| Camada do plano | Onde | Base |
|---|---|---|
| Unitário | `src/test/java` (pacote da classe testada) | JUnit 5 + AssertJ + Mockito, **sem Spring** |
| Integrado | `src/integrationTest/java` | `@IntegrationTest` + `@UsesInfra(...)` |
| Funcional / contrato (local) | `src/functionalTest/java` | `@FunctionalTest` + `@UsesInfra(...)` + RestAssured na porta aleatória + `EventStreamTestSupport` |
| Integração entre sistemas (uat) | projeto `<componente>-api-test` | Spring + RestAssured contra uat |
| E2E | projeto E2E do domínio | `@Tag("jornada-<id>")` |
| Cenário que mora **em outro componente** (o plano diz) | no repositório daquele componente | Avise o dono |

- **Projeto existente com outra organização** (tudo em `src/test`, TestNG): siga a organização dele (`packs/java-spring`).
- **Massa:** builders e factories puras ficam em `src/testFixtures` (T-03). Persistência e publicação de massa ficam em fixtures do source set que usa.

## 2. Escrever cada teste

Para cada cenário aprovado:

1. **Nome e descrição** (T-01): `deve<Resultado>Quando<Condição>` + `@DisplayName` com a frase do cenário.
2. **`@QaEvidence`** com a história, as regras, os CAs, os riscos, a técnica, o caso do Zephyr (se já existir) e a camada (T-19).
3. **AAA visível** (T-02), com **uma ação** no "quando".
4. **Massa** por factory + `toBuilder()`, com **IDs únicos** (T-03, T-11).
5. **Asserções:**
   - **corpo inteiro** de toda resposta e de todo evento (T-06), com **cada campo dinâmico verificado** por um matcher ou uma asserção própria;
   - **erro:** status e corpo de erro inteiros (T-07);
   - **efeito no banco** e evento publicado, quando o cenário mexe com estado (T-08).
6. **Evidência:**
   - `evidence.input(...)` com a massa;
   - `evidence.step("Quando …", () -> …)` com `.state(...)` do banco e do evento depois da ação (T-20);
   - `evidence.finalState(...)`.
7. **Assíncrono só com Awaitility** ou com `EventStreamTestSupport.awaitOne/assertNone` (T-14, T-16).
8. **Parametrize** as variações com o mesmo resultado (T-17): igual ao agrupamento do caso no Zephyr.

Os padrões de cada tecnologia estão em `references/pack-*`. Os exemplos bons e ruins estão em `references/0*-*.md`.

## 3. Rodar e tratar falhas (N-06)

Rode a camada que você mexeu, por exemplo `./gradlew :<modulo>:functionalTest`. **Não precisa de Docker:** sem ele, o kit usa embedded.

Quando um teste falhar, decida **com evidência** (história, contrato, plano):

| A causa é… | O que fazer |
|---|---|
| O teste (massa, asserção errada em relação à regra aprovada) | Corrija o teste e explique a correção |
| O código (o comportamento contraria a regra ou o contrato aprovados) | **Não mexa no teste.** Reporte o defeito: o que era esperado, o que aconteceu, a evidência e o arquivo:linha provável. Combine com o time: corrigir no mesmo MR, ou abrir o defeito e marcar o teste com `@Tag("defeito-<ID>")` com o motivo (**nunca** `@Disabled` silencioso, RV-43) |
| Dúvida de regra | Pare e pergunte. Não "ajuste" o esperado |

## 4. Entregar

- Resumo:
  - testes criados por camada, com `Classe#metodo`;
  - quais passaram;
  - **defeitos encontrados**, com evidência;
  - cenários pendentes ("a confirmar").
- Atualize o `casos.md`: Status `automatizado` e `Classe#metodo` nos casos implementados. A atualização no Zephyr segue N-08.
- Sugira o próximo passo: `qa-revisao-suite` no MR.
- Termine com o bloco **Suposições / Lacunas / Perguntas**.

## Antes de entregar, confira

- [ ] Nenhum teste de cenário não aprovado ou "a confirmar".
- [ ] Todo teste tem `@DisplayName` e `@QaEvidence` (fora do unitário), e uma asserção que pode falhar.
- [ ] Nenhuma comparação parcial de resposta ou evento. Nenhum campo dinâmico sem verificação.
- [ ] Nenhum `Thread.sleep`, nenhum ID fixo, nenhuma dependência entre testes.
- [ ] Nenhum teste foi alterado para passar contra um comportamento que contraria a regra.
- [ ] Os testes rodaram, e o resultado está no resumo.

## Referências instaladas

- `references/01-asercoes.md`
- `references/02-assincronia-e-tempo.md`
- `references/03-dados-e-isolamento.md`
- `references/04-dubles.md`
- `references/05-legibilidade-e-parametrizacao.md`
- `references/06-riscos-sistemicos.md`
- `references/07-contrato-no-produtor.md`
- `references/escolha-de-camada.md`
- `references/evidencias.md`
- `references/kit-readme.md`
- `references/pack-java-spring-padroes.md`
- `references/pack-kafka-divergencias-embedded.md`
- `references/pack-kafka-padroes.md`
- `references/pack-postgresql-divergencias-embedded.md`
- `references/pack-postgresql-padroes.md`
- `references/pack-rest-api-padroes.md`
