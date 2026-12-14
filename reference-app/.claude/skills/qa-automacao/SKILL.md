---
name: qa-automacao
description: Implementa os testes automatizados de uma história a partir do plano aprovado (qa/historias/<CHAVE>.md). Escreve o código em cada camada (unitário, integrado, funcional, contrato, ambiente integrado) com as regras de código de teste, as bibliotecas consolidadas (RestAssured, JsonUnit, AssertJ, Awaitility, WireMock, Testcontainers), o suporte de teste que o projeto já usa e os padrões dos packs, roda os testes e trata as falhas sem alterar o teste só para passar. Use quando pedirem para automatizar, implementar ou escrever os testes de uma história ou de um cenário aprovado.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0-rc.4"
  etapa: "5-automacao"
  references: "exemplos/01-asercoes.md,exemplos/02-assincronia-e-tempo.md,exemplos/03-dados-e-isolamento.md,exemplos/04-dubles.md,exemplos/05-legibilidade-e-parametrizacao.md,exemplos/06-riscos-sistemicos.md,exemplos/07-contrato-no-produtor.md,principios/escolha-de-camada.md"
---
<!-- gerenciado pelo qa-framework v1.0.0-rc.4 — não edite; personalize em .qa/local/ -->
# Automação de testes

Você vai transformar os cenários **aprovados** de `qa/historias/<CHAVE>.md` em código de teste que roda. **Pouco código, cobertura completa:** a regra é a do arquivo de regras de código de teste (T-01 a T-28).

**Economia:** comece numa conversa nova, lendo só o plano, `qa/contexto.md` e o código que os cenários tocam. Trabalhe **uma camada por vez** e, se a história for grande, uma camada por conversa. Leia um exemplo de `references/` só quando for escrever aquele tipo de teste.

## 0. Pré-condição: plano aprovado (N-01)

1. Leia `qa/historias/<CHAVE>.md` (no formato antigo: `qa/historias/<CHAVE>/plano.md` e `casos.md`). **Lote de um componente existente:** leia o diagnóstico `qa/diagnosticos/<componente>.md`; os cenários são os `CEN-n` do lote pedido, e nada fora dele.
2. Confira o `status`:
   - **`aprovado`** com o bloco `aprovacao` preenchido (`por`, `data` e `versao` igual à `versao` do arquivo): siga.
   - **`em-aprovacao`, `rascunho` ou `aprovacao` de outra versão:** **pare** e peça a aprovação (ADR-0022). Só uma aprovação explícita do plano conta ("aprovo"); ao recebê-la, grave `status: aprovado` e a `aprovacao` (`modo: local`, `por` com o `git config user.name`, `data`, `versao`) antes de seguir. Nunca por inferência.
   - Exceção: o plano diz que a aprovação é provisória e o usuário pede para seguir. Registre isso num comentário na classe.
3. Cenários com resultado **"a confirmar (P-n)"** não são automatizados. Liste-os no resumo como pendentes. **Não escolha o resultado** (N-07).

## 1. Conhecer o projeto antes de escrever

1. **Leia `qa/contexto.md`**, seção "Convenções de teste do projeto". Se ela não existir, descubra e anote ao final:
   - as bibliotecas de teste que o build já tem (RestAssured, JsonUnit, WireMock, Awaitility, libs internas);
   - a classe base de teste, as factories de massa, a fábrica de esperados e a classe de dependências que já existem;
   - a ferramenta de evidência ou de relatório que os testes **já usam**, se houver;
   - o **suporte de teste** que sobe a infra e lê os eventos. A fonte é o arquivo de build (`build.gradle(.kts)`, `pom.xml`), não a memória: anote numa linha, por exemplo `Suporte de teste: qa-kit (infra, eventos)`, `Suporte de teste: Testcontainers direto`, `Suporte de teste: <lib-interna>` ou `Suporte de teste: nenhum`. Se o suporte tiver um pack instalado (ex.: `qa-kit`), siga o pack. **Não** adicione o qa-kit nem outra biblioteca de infra de teste sem perguntar. A classe de suporte feita com o que o build já tem (pack `java-spring`, pack `kafka`) é criada uma vez, sem perguntar.
2. **Reutilize** o suporte que existe. Crie o que falta **uma vez**, na forma da regra:
   - **classe base** por camada: porta aleatória, `RequestSpecification` do RestAssured, início do teste e os matchers dos campos dinâmicos (`agora`) registrados para o JsonUnit (T-06);
   - **factories** de massa (T-03);
   - **fábrica de esperados** por formato de resposta (T-24);
   - **classe de dependências** com um método por cenário de negócio, stubs casando com a requisição esperada e com a chave do teste (T-10, T-25).
3. **Biblioteca que falta** (T-23): adicione pelo catálogo de versões (`.qa/qa.versions.toml` ou o do projeto) no mesmo MR e avise no resumo. **Não** contorne com cliente HTTP, record de resposta ou utilitário de JSON próprio.

## 2. Onde cada teste mora

| Camada do plano | Onde | Base |
|---|---|---|
| Unitário | `src/test/java` (pacote da classe testada) | JUnit 5 + AssertJ + Mockito, **sem Spring** |
| Integrado | `src/integrationTest/java` | A base de teste integrado do projeto: contexto Spring + infra real compartilhada por JVM (pack `java-spring`) |
| Funcional / contrato (local) | `src/functionalTest/java` | A base de teste funcional do projeto + RestAssured na porta aleatória + o leitor de eventos do projeto (pack `kafka`) |
| Integração entre sistemas (uat) | projeto `<componente>-api-test` | Spring + RestAssured contra uat |
| E2E | projeto E2E do domínio | `@Tag("jornada-<id>")` |
| Cenário que mora **em outro componente** | no repositório daquele componente | Avise o dono |

Projeto existente com outra organização (tudo em `src/test`, TestNG): siga a organização dele (`packs/java-spring`).

## 3. Escrever cada teste

Para cada cenário aprovado:

1. **Nome e descrição** (T-01): `deve<Resultado>Quando<Condição>` + `@DisplayName` começando pelos IDs (`"CA-3, CA-9: …"`).
2. **Rastreabilidade** (T-19): `@Tag("<CHAVE>")` e, se existir, `@Tag("<chave do caso no Zephyr>")`. Nada mais no código.
3. **AAA** (T-02), com **uma ação** no "quando".
4. **Massa** por factory + `toBuilder()`, com **IDs únicos** (T-03, T-11).
5. **Dependências** pela classe de dependências; a requisição esperada fica no stub (T-25).
6. **Asserções:**
   - **um teste por fluxo** nas camadas altas: ele verifica **tudo** o que o fluxo produz (T-27). Os itens da coluna **Verifica** do plano viram asserções do mesmo teste;
   - resposta: **uma** asserção do documento inteiro contra a fábrica de esperados (T-06, T-24); erro: status e corpo inteiro (T-07);
   - efeito no banco e evento publicado, quando o fluxo mexe com estado (T-08);
   - `verify` só para "não chamou", contagem ou efeito em outro sistema (T-08).
7. **Assíncrono** com Awaitility ou o leitor de eventos do projeto (T-14, T-16).
8. **Parametrize** as variações com o mesmo resultado (T-17), espelhando os steps do caso no Zephyr.
9. **Evidência** (T-20): só se o projeto já tiver uma ferramenta, no padrão dela. Caso contrário, nenhum código de evidência.
10. **Javadoc** (T-26): nenhum no método de teste; **no máximo uma linha na classe de teste** e na classe de suporte simples (ex.: `/** PAG-105: consulta dos pagamentos de um consentimento. */`). Cenários não automatizados, lacunas e "gerado por" vão para o plano, não para o código.

**Teste longo é sinal de suporte faltando.** Um teste funcional passou de ~25 linhas? Procure o que deveria estar na factory, na fábrica de esperados ou na classe de dependências.

## 4. Rodar e tratar falhas (N-06)

Rode a camada que você mexeu, por exemplo `./gradlew :<modulo>:functionalTest`. Sem Docker na máquina, os mesmos testes rodam no modo embedded do suporte do projeto (pack da stack); o que só roda com Docker é pulado com aviso. Se o suporte que o projeto já usa não tem esse modo, não o reescreva só pela história: os testes ficam para o CI. Nos dois casos, diga no resumo o que não rodou.

| A causa é… | O que fazer |
|---|---|
| O teste (massa, asserção errada em relação à regra aprovada) | Corrija o teste e explique a correção |
| O código (o comportamento contraria a regra ou o contrato aprovados) | **Não mexa no teste nem o tire do `check`** (T-28): ele fica falhando. Reporte o defeito: teste, esperado, obtido, arquivo:linha provável. O time decide: corrigir no mesmo MR, ou abrir o defeito. Tirá-lo do `check` só com exceção aprovada em `.qa/local/excecoes.md`. Um `@Tag("defeito-<ID>")` serve para localizar o teste, desde que o build não exclua essa tag |
| Dúvida de regra | Pare e pergunte. Não "ajuste" o esperado |

## 5. Entregar

- Resumo: testes por camada (`Classe#metodo`), quais passaram, **defeitos encontrados**, cenários pendentes ("a confirmar"), bibliotecas adicionadas.
- Atualize `qa/historias/<CHAVE>.md`: Status `automatizado` e `Classe#metodo` nos casos implementados. A atualização no Zephyr segue N-08.
- Atualize `qa/contexto.md`, seção "Convenções de teste do projeto", com o suporte que você criou ou descobriu.
- Sugira o próximo passo: `qa-revisao-suite` no MR, numa conversa nova.
- Termine com o bloco **Suposições / Lacunas / Perguntas**.

## Antes de entregar, confira

- [ ] Nenhum teste de cenário não aprovado ou "a confirmar".
- [ ] Nenhum teste seu foi tirado do `check` (T-28): os que expõem defeito continuam falhando e estão no resumo, mesmo que o projeto tenha uma tag que o build exclui.
- [ ] Todo teste fora do unitário tem `@DisplayName` com os IDs e `@Tag` da história, e uma asserção que pode falhar.
- [ ] Nas camadas altas, um teste por fluxo; nenhum teste existe só para verificar um campo que outro teste do mesmo fluxo já produz.
- [ ] Resposta comparada inteira, numa asserção, contra um esperado reutilizável; nenhum campo dinâmico fora da comparação.
- [ ] Nenhum cliente HTTP, record de resposta ou utilitário de JSON próprio; nenhuma conferência de requisição com `findAll` quando o stub pode casar.
- [ ] Nenhum código de evidência, a não ser o da ferramenta que o projeto já usa.
- [ ] Nenhum Javadoc em método de teste; classe de teste com no máximo uma linha.
- [ ] Nenhum `Thread.sleep`, ID fixo ou dependência entre testes.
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
- `references/pack-java-spring-padroes.md`
- `references/pack-kafka-divergencias-embedded.md`
- `references/pack-kafka-padroes.md`
- `references/pack-postgresql-divergencias-embedded.md`
- `references/pack-postgresql-padroes.md`
- `references/pack-rest-api-padroes.md`
