---
name: qa-evidencias
description: Garante que os testes de uma história registrem evidências que contam a história de negócio pelo modelo canônico do framework (porta EvidenceRecorder e @QaEvidence, nunca a API de uma biblioteca). Completa a rastreabilidade, as entradas, os passos com os estados intermediários (banco, evento, resposta), as verificações e o estado final, roda os testes e verifica cada evidence.json com o verificador de evidências. Também orienta o registro de evidência de teste manual. Use quando pedirem para registrar, completar, revisar ou gerar evidências de teste, ou depois da automação, antes do relatório.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0"
  etapa: "6-evidencias"
  references: "principios/evidencias.md,principios/rastreabilidade.md,kit/README.md,schemas/evidence.schema.json"
---
<!-- gerenciado pelo qa-framework v1.0.0 — não edite; personalize em .qa/local/ -->
# Evidências de teste

Você vai fazer cada teste do escopo produzir uma evidência que **um analista de negócio e um auditor entendam sem ler o código** (briefing 6.8, ADR-0011): por que o teste existe, com que dados rodou, o que aconteceu em cada passo (com os estados intermediários) e o que foi verificado.

A evidência é **gerada pelo próprio teste**, na execução. Nunca é montada à mão depois (exceto o teste manual, seção 6).

## 1. Escopo e entradas

1. **Os testes:** os da história (`qa/historias/<CHAVE>/casos.md`, coluna `Classe#metodo`), os de um MR ou os que o usuário indicar.
2. **O plano** `qa/historias/<CHAVE>/plano.md`: as REGRA-n, CA-n e RISCO-n de cada cenário, a técnica e a camada.
3. **A implementação da evidência no projeto:**
   - **kit do framework** (`@QaEvidence` + `EvidenceRecorder`, `references/kit-readme.md`): o padrão;
   - **lib corporativa de evidências** (pack interno do overlay): use a anotação e a API que o pack indicar. O modelo e as regras abaixo **não mudam**;
   - **nenhuma das duas:** pare e diga. Não grave evidência por uma API de biblioteca direto no teste (ADR-0011).
4. O **schema** do modelo: `references/evidence.schema.json`.

## 2. O que cada teste precisa registrar

| O quê | Como (kit) | Unitário | Contrato | Integrado, funcional, integração, E2E |
|---|---|---|---|---|
| Rastreabilidade | `@QaEvidence(historia, regras, criterios, riscos, tecnica, casoZephyr, camada)` | opcional | obrigatório | obrigatório |
| Título de negócio | `@DisplayName` com a frase do cenário (TestNG: `description`) | — | obrigatório | obrigatório |
| Entradas | `evidence.input("nome", massa)`: a massa criada **e** a requisição enviada | — | o payload | obrigatório |
| Passos | `evidence.step("Quando …", () -> ação)`: **um passo por ação** do Dado/Quando/Então | — | 1 passo | obrigatório |
| Estados intermediários | `.state("payments-db: payment", registroComoJson)` e `.state("tópico x", payload)` **depois de cada passo que muda estado** | — | — | **obrigatório** |
| Verificações | `.verified("o que foi comparado, em linguagem de negócio")` **depois** da asserção que prova | — | obrigatório | obrigatório |
| Estado final | `evidence.finalState("payments-db: payment", registro)` das entidades envolvidas | — | — | obrigatório |
| Payload grande | `evidence.attach("nome", arquivo, contentType)` em vez de inline | — | se houver | se houver |

Regras de preenchimento:

- **Rastreabilidade:** copie as REGRA-n, CA-n e RISCO-n **do plano**, do cenário que o teste implementa. Não invente IDs. Teste sem cenário no plano é achado: pergunte. Cenário que nasce de uma lacuna (`LAC-n`) é ligado no plano a uma REGRA, CA ou RISCO. Se o plano não fez isso, é achado: aponte, e não ponha uma regra qualquer só para passar no EV-03.
- **`tecnica`:** um dos valores do schema (`particao-equivalencia`, `valor-limite`, `tabela-decisao`, `transicao-estados`, `pairwise`, `negativo-robustez`, `risco`, `contrato`).
- **`camada`:** `unitario`, `integrado`, `funcional`, `contrato`, `integracao-sistemas` ou `e2e`.
- **`casoZephyr`:** só a chave real do caso cadastrado. Antes do cadastro, deixe vazio.
- **Estado = o registro inteiro**, lido do banco ou do tópico **real**, não o objeto que o teste montou. É ele que prova o efeito.
- **`verified` nunca substitui a asserção.** Registre a verificação **depois** da asserção que passou. Uma verificação registrada sem asserção é **evidência falsa** (N-05, N-06).
- **Parametrizado:** cada execução gera a sua evidência (o kit inclui os parâmetros no nome). Use nomes de parâmetro legíveis (`"{index}: {0}"` com o nome do caso).
- **Dados:** os de negócio **não** são mascarados (briefing 3). Credenciais e segredos (headers `Authorization`, tokens, senhas) são ocultados pela configuração do kit (suposição S-02 do ADR-0011). Não ponha segredo em `input` ou `state`.

## 3. Alterar os testes

1. **Não mude o comportamento verificado.** Você acrescenta registros de evidência e, se faltar, a leitura do estado real (ex.: um helper de teste que lê o registro do banco como JSON). Nenhuma asserção é removida ou enfraquecida (N-06).
2. Leitura de estado para a evidência vem de **helpers de teste** reutilizáveis (ex.: `PagamentosNoBanco.comoJson(id)`), não de SQL repetido em cada teste.
3. Se, para registrar o estado, você descobrir que o teste **não verifica** o efeito (ex.: não olha o banco depois de cancelar), isso é um achado: acrescente a asserção que falta **e** a evidência, e diga isso no resumo.
4. Se o teste usar TestNG, use `Evidence.current()` no lugar do parâmetro `EvidenceRecorder`.

## 4. Rodar e verificar

1. Rode os testes alterados (ex.: `./gradlew :<modulo>:functionalTest`). As evidências ficam em `build/qa-evidences/<Classe>/<metodo>/` (`evidence.json` + `index.html`).
2. Rode o **verificador de evidências** sobre a pasta:

   ```bash
   # no repositório do framework (aplicação de referência)
   tools/gradlew -p tools :evidence:run --args="check reference-app/components/<componente>/build/qa-evidences"
   ```

   Num repositório de componente, o job de evidências do template de CI roda a mesma verificação. **Sem o verificador na sua sessão**, aplique a tabela EV abaixo à mão e diga que a verificação foi manual.

| Regra | Categoria | O que cobra |
|---|---|---|
| EV-01 | ERRO | JSON válido contra o schema canônico |
| EV-02 | ERRO | Camada informada |
| EV-03 | ERRO | Fora do unitário, cita pelo menos uma REGRA, CA ou RISCO |
| EV-04 | AVISO | Técnica informada |
| EV-05 | ERRO | Fora do unitário, tem pelo menos um passo |
| EV-06 | ERRO | Integrado, funcional, integração ou E2E tem estado intermediário |
| EV-07 | AVISO | Fora do unitário, tem dado de entrada |
| EV-08 | AVISO | Teste que passou tem estado final |
| EV-09 | AVISO | Título em linguagem de negócio |
| EV-10 | AVISO | Teste que passou tem pelo menos uma verificação registrada |
| EV-11 | AVISO | Integrado, funcional, integração ou E2E: todo passo de ação ("Quando …") registra o estado depois dele |

3. **0 ERRO** é obrigatório. Cada AVISO é corrigido ou justificado no resumo (ex.: "404 de recurso inexistente não tem estado final").
4. **Leia uma evidência como o auditor (obrigatório, não pule):** abra o `index.html` de pelo menos um teste por camada e responda **por escrito, na entrega**:
   - dá para entender o que foi provado sem abrir o código?
   - os estados mostram o **antes** (o registro no passo "Dado") e o **depois** de cada ação?
   - quem lê sabe que o evento foi de fato consumido ou publicado (ex.: offset, chave, headers)?

   Zerar o verificador **não basta**: ele cobra o mínimo. Se alguma resposta for "não", complete a evidência.

## 5. Teste que falhou

A evidência de um teste que **falhou** é tão importante quanto a de um que passou: ela mostra o defeito. Não "conserte" a evidência nem o teste para ficar verde (N-06). O passo que falhou fica `FAILED`, com o erro, e o relatório (`qa-relatorio`) leva isso adiante.

## 6. Teste manual (ambiente integrado, exploratório)

Quando o teste é **manual** (uat, exploratório), registre a evidência com `assets/evidencia-manual-template.md`, com os **mesmos grupos** do modelo: rastreabilidade, execução, narrativa, entradas, passos com estados e resultado. Anexe os prints e os payloads (resposta da API, registro consultado, evento) como arquivos, não como texto colado sem origem. O modelo é o mesmo para que o relatório trate manual e automatizado juntos.

## 7. Entregar

1. Os testes alterados, com o que mudou em cada um (rastreabilidade, entradas, passos, estados, verificações, estado final).
2. A saída do verificador: **antes** e **depois** (contagem de ERRO e AVISO), e a justificativa dos AVISOS que ficaram.
3. A **leitura do auditor** (passo 4.4): as três respostas, por camada, com o teste lido.
4. Os achados: testes que não verificavam o efeito, testes sem cenário no plano, testes que falharam (com o passo e o erro).
5. O bloco **Suposições / Lacunas / Perguntas**.
6. Próximo passo sugerido: `qa-relatorio`.

## Antes de entregar, confira

- [ ] Todo teste fora do unitário tem `@QaEvidence` com história, camada, técnica e pelo menos uma REGRA, CA ou RISCO **do plano**.
- [ ] Todo passo que muda estado registra o estado **real** (banco, tópico, resposta) depois da ação.
- [ ] Nenhum `verified(...)` sem a asserção correspondente antes dele.
- [ ] Nenhuma asserção removida ou enfraquecida.
- [ ] Os testes rodaram, e o verificador deu **0 ERRO**.
- [ ] A leitura do auditor foi feita e está na entrega (o "antes" e o "depois" de cada ação aparecem).
- [ ] A evidência é registrada pela porta (ou pela lib do pack interno), nunca por uma API de biblioteca escolhida por você.

## Referências instaladas

- `references/evidencias.md`
- `references/rastreabilidade.md`
- `references/kit-readme.md`
- `references/evidence.schema.json`
<!-- qa-framework:referencias-de-packs -->
