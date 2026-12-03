# 0008 – Testes de contrato para REST e eventos Kafka (JSON)

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 6.2 (camada de contrato), 7.3 e D1. Base: [pesquisa](../pesquisa/2026-11-30-mcp-e-stack.md)

## Contexto

Critérios do briefing:

- (1) validar **a serialização completa** no produtor, localmente (datas, `null` × ausente, enums, precisão decimal, nomes de campo);
- (2) funcionar **entre times diferentes**;
- (3) curva de aprendizado e manutenção.

Restrições confirmadas pelo mantenedor: **nenhuma infraestrutura nova** (nem Pact Broker, nem Schema Registry) e **nenhum artefato publicado**.

Fatos de 30/11/2026:

- **Pact JVM 4.7.7:** na verificação do provider, campos "inesperados" na resposta são **ignorados**, e só se checa o que o consumidor declarou. Sem broker, perde-se a matriz de compatibilidade e os resultados de verificação.
- **Spring Cloud Contract:** em 06/07/2026 o Spring transferiu o projeto para o Stubborn.sh e parou de mantê-lo. O repositório está arquivado. O suporte a mensageria não cita Kafka direto.
- **networknt json-schema-validator 3.x:** JSON Schema 2020-12, dialetos OpenAPI 3.0 e 3.1, Jackson 3, o mesmo padrão do Spring Boot 4. `format` só é asserção com `formatAssertionsEnabled`.
- A empresa já usa "validação de schema" (seção 3 do briefing).

## Opções

| Critério | Pact | Spring Cloud Contract | Schema (OpenAPI 3.1 + JSON Schema 2020-12) |
|---|---|---|---|
| (1) Serialização completa no produtor | ✗ Só os campos que o consumidor declarou | ~ Só o que está no contrato | ✓ Valida o payload **inteiro** com schema estrito |
| (2) Entre times sem infra nova | ~ Pact por commit ou artefato de CI, sem can-i-deploy | ~ Stubs em git, possível | ✓ Schema versionado no repositório do produtor, lido por tag |
| (3) Curva e manutenção | ✗ Fluxo consumer-driven, provider states | ✗ DSL própria, projeto descontinuado no Spring | ✓ JSON Schema já é conhecido |
| Kafka JSON | ~ Message pacts | ~ Via Spring Cloud Stream ou Integration | ✓ O mesmo mecanismo do REST |
| O que se perde | — | — | Não verifica **o que cada consumidor espera** |

## Decisão

**Contrato por schema, dirigido pelo produtor, com validação estrita no produtor e validação dos stubs no consumidor.**

1. **Fonte do contrato**, no repositório do **produtor**, em `contracts/`:
   - REST: `contracts/openapi/<api>.yaml` (OpenAPI 3.1), escrito e versionado, não gerado do código;
   - eventos: `contracts/events/<tópico>.schema.json` (JSON Schema 2020-12), incluindo os headers do evento (`eventId`, tipo, versão) como parte do contrato.
2. **Convenções de schema estrito** (detalhadas no pack `rest-api`/`kafka` na Fase 2):
   - `additionalProperties: false` (ou `unevaluatedProperties: false`);
   - `required` explícito;
   - `null` permitido só com `type: [..., "null"]`, o que separa `null` de ausente;
   - `format` com asserção ligada (`date-time`, `date`);
   - enums fechados;
   - uma representação única de decimal por domínio (a ser definida na Fase 2).
3. **No produtor (teste local, camada de contrato):**
   - toda resposta dos testes funcionais via RestAssured passa por um filtro que valida contra o OpenAPI;
   - cada operação e cada evento tem um teste de contrato dedicado, que:
     - gera o payload real (serializado pelo `JsonMapper` da aplicação),
     - valida contra o schema,
     - **compara o JSON inteiro** com um exemplo esperado (JsonUnit, ignorando só os campos dinâmicos declarados).
   - Os eventos são capturados pela porta `EventStreamTestSupport` ([ADR-0009](0009-kafka-em-testes.md)).
4. **No consumidor:**
   - guarda uma **cópia versionada do contrato do produtor** em `contracts/consumidos/<produtor>/`, com a origem (repositório e tag) no cabeçalho, e a atualiza por MR. **Revisão de 30/11/2026:** isso substitui o `contracts.lock` com download no build proposto antes, que era mais complexo e não tinha precedente na empresa. Detalhes em `packs/rest-api/padroes.md` (seção 6);
   - **valida os próprios stubs WireMock e fixtures de eventos contra o schema do produtor**, o que pega suposições erradas do consumidor;
   - tem um teste de desserialização tolerante com os exemplos do produtor.
5. **Evolução:** no CI do produtor, um job compara os schemas atuais com os da última tag. Remover um campo, estreitar um tipo, adicionar um campo obrigatório ou alterar valores de um enum fechado é **breaking**: exige um novo `v<N>` (tópico ou caminho da API) ou uma MAJOR do contrato. A ferramenta de diff fica definida na Fase 4.
6. **Impacto em consumidores:** o mapa do sistema ([ADR-0007](0007-mapa-do-sistema.md)) lista quem consome cada tópico e API. A revisão de um MR que muda um contrato cita os consumidores afetados (checklist 6.6).

## Consequências

- Atende (1) melhor que as alternativas e (2) e (3) sem infra nova. Usa o mesmo mecanismo para REST e Kafka.
- **Limitação aceita:** o produtor não sabe o que cada consumidor usa de fato. Isso é mitigado pela validação dos stubs no consumidor, pelo impacto via mapa e pelos testes de integração em uat. Se um broker ou registry ficar viável, Pact (ou Stubborn.sh) pode ser reavaliado para relações críticas entre times, num novo ADR.
- A validação estrita no produtor exige disciplina: o contrato muda junto com o código, no mesmo MR.

## Suposições e pendências

- **Atualização (30/11/2026, Fase 3):** existe `tools/contracts` (networknt 3.0.9, `formatAssertionsEnabled`), que valida os `examples` dos schemas e os payloads capturados. Rodado contra os eventos reais da aplicação de referência:
  - `settlement.result.v1`: 24/24 válidos;
  - `payments.status-changed.v1`: 30 eventos do initiation **violam** o contrato (`amount` numérico, bug plantado) e 24 do processor são válidos.
  A validação de **OpenAPI** (respostas HTTP) ainda não está no verificador (Fase 4).
- ~~A ferramenta de diff de compatibilidade (OpenAPI e JSON Schema) ainda não foi escolhida nem testada (Fase 4).~~ Ver a atualização abaixo.

## Atualização (01/12/2026, Fase 4): ferramenta de diff de compatibilidade

**Opções avaliadas:**

| Opção | Cobre | Fonte de download | Contra |
|---|---|---|---|
| `oasdiff` (Go) | só OpenAPI | binário do GitHub; imagem Docker `tufin/oasdiff` | não compara os JSON Schemas dos eventos; as regras dele não são as do item 5 |
| `openapi-diff` (OpenAPITools, Java) | só OpenAPI | Maven Central | idem; traz o swagger-parser (Jackson 2) |
| **Comparador próprio em `tools/contracts`** (recomendado) | OpenAPI **e** JSON Schema, com as regras exatas do item 5 | — | código nosso para manter (~300 linhas, 6 testes) |

**Decisão (provisória, suposição SO-08 da orquestração):** comparador próprio, comando `compat` do `tools/contracts`, e o job `qa:compat-contratos` do template de CI. Ele lê a versão anterior com `git show <última tag>:<arquivo>`.

- **ERRO** (as quatro regras do item 5, iguais em requisição, resposta e evento):
  - CC-01: campo removido;
  - CC-02: tipo estreitado (tipo, `null` retirado, `format`, `pattern` novo, limite mais restrito, `additionalProperties` fechado);
  - CC-03: campo ou parâmetro obrigatório novo;
  - CC-04: valores de `enum`/`const` alterados;
  - CC-05: operação ou arquivo de contrato removido;
  - CC-10: campo opcional novo em objeto fechado (`additionalProperties: false`). Quem valida com uma cópia do contrato rejeita o campo, então o contrato precisa subir de versão (decisão do mantenedor, 02/12/2026).
- **AVISO:**
  - CC-06: status de resposta removido;
  - CC-07: `pattern` alterado;
  - CC-08: `oneOf`/`anyOf`/`allOf` com outro número de ramos;
  - CC-09: ampliação que quebra quem lê (obrigatório que virou opcional, tipo ampliado).
- **MAJOR nova** no `info.version` do OpenAPI aceita as quebras como AVISO. Evento quebra com um arquivo `v<N+1>` novo, mantendo o anterior; remover o `v<N>` é CC-05.
- **Prova na aplicação de referência:** contra o commit da Fase 3 (`4d4da6a`), o `compat` aponta 10 quebras no `Error` das duas APIs (o `traceId` removido e 3 campos obrigatórios novos, na revisão do mantenedor de 30/11). Isso é exatamente o que um consumidor sentiria.

**Pergunta ao mantenedor:** as regras são as mesmas para requisição e resposta, como o item 5 diz. Na prática:
- "campo obrigatório novo" numa **resposta** e "tipo estreitado" numa **resposta** não quebram quem lê;
- "enum com valor novo" numa **requisição** não quebra quem envia.

Quer que o comparador leve em conta a direção (menos falso positivo), ou fica conservador como está?

**Resposta do mantenedor (02/12/2026):** fica conservador, sem olhar a direção. Além disso, campo opcional novo em objeto fechado também quebra (CC-10 passou de AVISO para ERRO), porque o contrato precisa ser atualizado. Em objeto aberto, um campo novo continua sem achado.
- A representação de decimais e datas é uma convenção de domínio. Ela será proposta na Fase 2, para aprovação do mantenedor, sem inventar regra de negócio.
