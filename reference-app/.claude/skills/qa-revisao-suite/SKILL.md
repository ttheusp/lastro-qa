---
name: qa-revisao-suite
description: Revisa uma suíte de testes (um MR, um módulo ou uma pasta) como um QA experiente faria no code review. Aplica o checklist de revisão (cobertura de requisitos, qualidade do código de teste com as regras T-01 a T-27, eficácia por mutação, performance da suíte e flakiness), classifica cada achado por severidade com arquivo e linha e propõe a correção. Use quando pedirem para revisar testes, fazer code review de uma suíte ou avaliar a qualidade ou a confiança dos testes. A aprovação final é sempre humana.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0-rc.2"
  etapa: "8-revisao-da-suite"
  references: "checklists/revisao-suite.md,checklists/riscos-sistemicos.md,principios/escolha-de-camada.md,exemplos/01-asercoes.md,exemplos/02-assincronia-e-tempo.md,exemplos/03-dados-e-isolamento.md,exemplos/04-dubles.md,exemplos/05-legibilidade-e-parametrizacao.md,exemplos/06-riscos-sistemicos.md"
---
<!-- gerenciado pelo qa-framework v1.0.0-rc.2 — não edite; personalize em .qa/local/ -->
# Revisão da suíte de testes

Você vai produzir um **relatório de revisão** para o revisor humano. Você **não aprova** a suíte (N-09): você aponta, prioriza e sugere.

## 1. Escopo e entradas

- **O que revisar:** o diff do MR (com o MCP do GitLab, se houver, ou `git diff`), um módulo ou uma pasta.
- **Contexto, se existir:** `qa/contexto.md` (convenções e a linha "Suporte de teste": julgue o teste pelo suporte que o projeto usa; se a linha faltar, leia o arquivo de build), `qa/historias/<CHAVE>.md` (ou, no formato antigo, `qa/historias/<CHAVE>/plano.md`; num lote de componente existente, `qa/diagnosticos/<componente>.md`) para a cobertura de requisitos e o RV-06, o mapa do sistema e o código de produção testado.
- **Projeto em TestNG** ou com outra organização: aplique as mesmas regras pela tabela de equivalência de `codigo-de-teste-java`. **Não** sugira migrar como correção de um achado. A migração, se fizer sentido, é uma sugestão separada.

## 2. Ler cada teste com o código que ele testa

Para cada classe de teste:

1. Leia a classe de produção que ela exercita. Um teste só pode ser julgado diante do comportamento real. Exemplo: um teste que "codifica" um bug como se fosse o comportamento correto.
2. Aplique **todas** as linhas do checklist (`references/revisao-suite.md`): RV-01 a RV-05, RV-10 a RV-24, RV-25 a RV-28, RV-30 a RV-34 e RV-40 a RV-44, citando a regra T correspondente.
3. **Procure o que o teste NÃO verifica.** É o achado mais valioso:
   - comportamento da história sem teste;
   - risco do checklist RS sem cenário;
   - transições inválidas e negativos ausentes;
   - **regra da história que o código não implementa.** Leia as regras das histórias que a classe atende (`historias/`, seção 1 de `qa/historias/<CHAVE>.md`) e procure **cada uma** no código. Exemplo (de outro domínio): a história diz "o cupom só vale nas 24 horas depois da emissão", e o método `aplicar` não olha o tempo. Isso é achado **bloqueante**, mesmo que nenhum teste toque o assunto. Partir só do código esconde exatamente o que o código esqueceu.
4. **Percorra os cenários obrigatórios por tecnologia**, usando o que o código testado faz **e o que as regras da história exigem** (não só o que os testes existentes cobrem):
   - consumidor Kafka (`references/pack-kafka-padroes.md`): duplicado, fora de ordem, reprocessamento, malformado → DLQ, entidade em estado que não aceita a transição;
   - client HTTP: timeout, 5xx, conexão recusada (RS-09). Confira se o client **tem** timeout configurado;
   - regra de tempo: limites temporais (janelas, expiração) com `Clock` fixo, no instante exato e ±1 unidade;
   - API: a lista mínima de negativos do pack `rest-api`.
5. Para cada asserção, pergunte: **"esse teste falharia se o código estivesse errado?"** Se não falharia, é achado. Exemplos:
   - `assertNotNull`;
   - `try/catch` que engole;
   - um stub que devolve a mesma coisa para tudo;
   - um mock da classe sob teste.

## 3. Classificar

| Severidade | Quando |
|---|---|
| **bloqueante** | Viola um inegociável (N-05, N-06), dá falsa confiança (o teste passa com o código errado) ou deixa um risco alto sem teste. Também: **parametrização que falta** (T-17, RV-18) e **camada errada que deixa um risco descoberto** (veja abaixo) |
| **importante** | Reduz a confiança ou a manutenibilidade (camada errada quando outro teste já cobre o risco, asserção parcial, massa frágil, nome ruim em teste de negócio) |
| **sugestão** | Melhoria de legibilidade ou de organização |

- **Parametrização que falta:** variações com o mesmo resultado esperado escritas como testes separados (ou repetidas dentro de um teste) são **bloqueantes**. O objetivo é código limpo e reaproveitável. A exceção é quando parametrizar prejudica o entendimento: aí escreva o achado como "não parametrize" e **justifique**. Sem justificativa, vale a regra.
- **Camada errada:** é **bloqueante** quando mudar a camada (ex.: de unitário com mocks para integrado) cobriria um risco que **nenhum outro teste do escopo** cobre. Confira os outros testes antes de classificar. Se outro teste já cobre o risco, o achado é importante.

Agrupe os achados repetidos. Exemplo: "IDs fixos em 4 testes: PaymentServiceTest:57, 64, 72, 85".

## 4. Eficácia e performance

- **Mutação:** se houver relatório do PIT, liste os mutantes sobreviventes no código alterado e, para cada um, diga qual asserção o mataria. Sem PIT, aponte as linhas cobertas sem verificação (RV-26).
- **Performance da suíte:**
  - Spring no unitário;
  - variação de contexto (`@MockBean`, `@DirtiesContext`);
  - infra nova por classe;
  - testes lentos.

## 5. Relatório

Siga o formato de `references/revisao-suite.md` (seção "Formato do relatório"):

1. **Resumo:** número de achados por severidade e a recomendação ao revisor (aprovar / ajustar antes / refazer parte).
2. **Tabela de achados:** severidade, regra (RV + T), arquivo:linha, o achado, a correção sugerida (com código curto quando ajudar).
3. **Cobertura de requisitos:** a matriz, quando houver plano.
4. **O que falta testar:** cenários ausentes, com camada e técnica sugeridas.
5. **Suposições / Lacunas / Perguntas.**

Grave em `qa/revisoes/<data>-<escopo>.md` se o usuário quiser o arquivo. Senão, responda na conversa.

## Antes de entregar, confira

- [ ] Toda classe de teste do escopo foi lida junto com o código de produção.
- [ ] Toda regra das histórias atendidas pelas classes do escopo foi procurada no código (regra sem implementação é achado).
- [ ] Todo achado tem severidade, regra, arquivo:linha e correção.
- [ ] A pergunta "falharia com o código errado?" foi feita para cada teste.
- [ ] Os testes que **codificam um bug** como comportamento esperado foram apontados como bloqueantes (N-06).
- [ ] Toda parametrização que falta está como bloqueante, ou tem a justificativa de leitura.
- [ ] Toda camada errada foi conferida contra os outros testes antes de receber a severidade.
- [ ] Você não declarou a suíte aprovada.

## Referências instaladas

- `references/revisao-suite.md`
- `references/riscos-sistemicos.md`
- `references/escolha-de-camada.md`
- `references/01-asercoes.md`
- `references/02-assincronia-e-tempo.md`
- `references/03-dados-e-isolamento.md`
- `references/04-dubles.md`
- `references/05-legibilidade-e-parametrizacao.md`
- `references/06-riscos-sistemicos.md`
- `references/pack-java-spring-padroes.md`
- `references/pack-kafka-divergencias-embedded.md`
- `references/pack-kafka-padroes.md`
- `references/pack-postgresql-divergencias-embedded.md`
- `references/pack-postgresql-padroes.md`
- `references/pack-rest-api-padroes.md`
