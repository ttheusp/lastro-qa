# Pack rest-api: padrões de teste de API e de contrato

## 1. Convenções de serialização: o contrato decide, o teste verifica

Hoje as convenções (valor monetário, moeda, data e hora, erro) **variam entre os times**. O framework **não impõe valores**. Ele exige que **cada API declare a sua convenção no contrato** (OpenAPI) e que os testes verifiquem o que foi declarado. Se uma decisão não está no contrato, isso é uma **lacuna**: pergunte ao time.

| Decisão que o contrato precisa tomar | Opções comuns | O que o teste verifica |
|---|---|---|
| **Valor monetário** | String com 2 casas (`"1500.00"`) ou número (`1500.00`). Precisão e separador | Tipo e formato exatos (`pattern` no schema) e o valor esperado |
| **Moeda** | Campo separado (`"BRL"`) ou implícita | Presença e valor |
| **Data e hora** | Fuso (`Z` ou offset). **Frações de segundo: sempre 3 casas, até 9 casas ou nenhuma** | Formato pelo `pattern`. Valor dentro da janela do teste (T-06) |
| **Data** | `"2026-11-30"` | Formato e valor |
| **`null` × ausente** | Por campo: "sempre presente, podendo ser `null`" ou "ausente quando não se aplica" | Exatamente o declarado. Os dois não podem acontecer ao mesmo tempo |
| **Enums** | Lista fechada, convenção de caixa | Só valores da lista |
| **Nomes de campo** | `camelCase` ou `snake_case` | Nenhum campo a mais ou a menos (`additionalProperties: false`) |
| **Corpo de erro** | Ver a seção 2 | O corpo inteiro (T-07) |

**Frações de segundo: atenção.**

- O Jackson serializa `Instant` com um **número variável** de casas. Na aplicação de referência aparecem `…21.428617686Z` e `…21.428618Z`.
- Se o contrato diz "3 milissegundos" e a API às vezes manda 6 ou nenhum, o consumidor que espera 3 quebra.
- Decida uma das duas opções:
  1. **Precisão fixa**, configurada na serialização. O `pattern` exige exatamente aquilo, por exemplo `^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$`.
  2. **Precisão variável** declarada no contrato, por exemplo `(\.\d{1,9})?Z$`. Nesse caso, os testes do **consumidor** cobrem os dois formatos: com e sem frações.

**A aplicação de referência** (fictícia) usa: valor como string com 2 casas, moeda separada, UTC com `Z` e frações variáveis. **É um exemplo, não uma regra corporativa.**

## 2. Corpo de erro

O formato mais comum hoje na empresa, informado pelo mantenedor, é:

```json
{
  "timestamp": "2026-11-30T12:00:00.000Z",
  "code": "AMOUNT_ABOVE_CONSENT_LIMIT",
  "message": "Pagamento recusado: valor acima do limite do consentimento",
  "error": "Unprocessable Content",
  "details": [
    { "reference": "amount", "message": "Valor acima do limite do consentimento" }
  ]
}
```

- `error`: a frase do status HTTP (ex.: `Unprocessable Content`, `Bad Request`).
- `details[].reference`: o caminho do campo (ex.: `creditor.account`). `details[].message`: o problema com aquele campo.
- `details` sempre presente na aplicação de referência (lista vazia quando não há detalhe). **Confirme isso no contrato do seu time:** alguns podem omitir o campo.

Se o time usa outro formato, ele está no contrato e o teste verifica **aquele** formato inteiro.

## 3. Testes de API (funcional)

- **Status + corpo inteiro** em todo teste, numa asserção do JsonUnit contra uma **fábrica de esperados** por formato de resposta, com os campos dinâmicos verificados por matcher nomeado (T-06, T-07, T-24). Os metadados (`meta`, `links`, datas, origem do dado) fazem parte do documento comparado.
- **Um teste por fluxo** (T-27): a consulta que busca na origem e grava no cache é **um** teste, que verifica a resposta inteira, os metadados e o cache. Formato de data e campo de origem não ganham teste próprio.
- **RestAssured** para chamar a API, com um `RequestSpecification` na classe base (porta, cabeçalhos do escopo do teste). Nada de cliente HTTP próprio (T-23).
- **Dependências HTTP** numa classe de dependências por cenário, com o stub casando com a requisição esperada (T-10, T-25).
- **Filtro de contrato** em todos os testes funcionais (seção 4).
- **Lista mínima de negativos por operação**, o que se aplicar:
  - **sem autenticação** (sem token, token inválido, token expirado) → 401;
  - **sem permissão** (autenticado, sem acesso ao recurso ou à operação) → 403;
  - campo obrigatório **ausente**, **`null`**, **vazio** (`""`) e **só com espaços** (`"   "`): quatro casos;
  - tipo errado;
  - formato inválido (data, decimal com 3 casas, enum desconhecido);
  - tamanho máximo;
  - corpo vazio;
  - `Content-Type` errado;
  - recurso inexistente → 404;
  - transição inválida → 409/422.
- **Idempotência (RS-03):** para operações com `Idempotency-Key`, teste:
  - mesma chave e mesmo corpo → mesmo resultado, um efeito;
  - mesma chave e corpo diferente → o erro definido;
  - requisições **concorrentes** com a mesma chave → um efeito;
  - chaves diferentes → efeitos diferentes.
- **Dependências (RS-09):** WireMock com atraso maior que o timeout, 5xx, conexão recusada e corpo inválido. Verifique o erro devolvido **e** que nenhum efeito parcial ficou gravado (RS-10).
  - **WireMock 3.x com h2c desligado:** `new WireMockServer(options().dynamicPort().http2PlainDisabled(true))`. Com h2c (HTTP/2 sem TLS) ligado, o `RestClient` do Spring sobre o `HttpClient` do JDK negocia HTTP/2 e o POST falha. Os produtores reais (Spring Boot com Tomcat) não fazem h2c, então desligar deixa o stub mais fiel. Achado da Fase 4 (01/12/2026), no payment-initiation-service da aplicação de referência.
- **Funcionalidade não crítica (RS-16):** se uma dependência secundária falha (notificação, auditoria, enriquecimento), o fluxo principal **conclui** e a falha fica registrada conforme a regra.

## 4. Filtro de contrato: o que ele garante e o que não garante

O filtro valida **toda resposta** dos testes funcionais contra o OpenAPI do componente. **O que ele garante depende da qualidade do contrato.** Um contrato genérico (só `type: object`, sem `required`, sem `pattern`) passa qualquer coisa.

| Com o contrato estrito, o filtro garante | O filtro **não** garante |
|---|---|
| Todos os campos obrigatórios estão presentes (`required`) | Que os **valores** estão certos (status correto, valor calculado certo) |
| Nenhum campo a mais (`additionalProperties: false`) | Que o campo certo foi preenchido com o dado certo (ex.: `consentId` trocado por outro ID válido) |
| Tipo, formato e precisão (`format` com asserção ligada, `pattern`, `enum`, `maxLength`) | Regras entre campos que o schema não expressa |
| `null` só onde foi declarado | O comportamento (efeitos no banco, eventos) |

Por isso o filtro **complementa** a comparação inteira do T-06, mas não a substitui: o filtro cuida da **estrutura e do formato**, a comparação cuida dos **valores**.

**Para o contrato não ficar genérico**, ele passa por um *lint* de rigor (uma verificação de contratos que o time pode ligar no CI; o lint de rigor é do qa-kit, projeto à parte, e não é obrigatório). As regras são:

- todo `object` declara `properties`, `required` e `additionalProperties: false`;
- todo campo está em `required` ou é marcado como opcional de propósito (com descrição);
- toda `string` tem `format`, `pattern`, `enum` ou `maxLength`;
- todo número tem `minimum`/`maximum` ou `multipleOf` quando é valor monetário;
- toda resposta documentada (200, 4xx) tem schema e exemplo.

Se o OpenAPI do time é **gerado do código** (ex.: springdoc) e sai genérico, o lint aponta. É um achado de revisão, não um motivo para desligar o filtro.

## 5. Contrato no produtor (ADR-0008)

1. O OpenAPI fica em `contracts/openapi/<api>.yaml`. É versionado e escrito, não gerado do código.
2. Cada operação tem um teste de contrato que, para cada resposta documentada:
   - gera a resposta real;
   - valida contra o schema estrito;
   - compara o JSON inteiro com o exemplo.
3. **Diff de compatibilidade no CI (proposta nova do framework):**
   - **O que é.** Em todo MR que altera um arquivo de `contracts/`, um job compara o contrato do MR com o da versão em produção (a última tag) e classifica cada mudança:

     | Mudança | Classificação |
     |---|---|
     | Campo novo opcional na resposta | Compatível |
     | Campo removido ou renomeado | **Quebra** |
     | Tipo alterado (`string` → `number`) | **Quebra** |
     | Campo novo **obrigatório** na requisição | **Quebra** |
     | Valor novo num `enum` de resposta | **Quebra** para quem tem lista fechada |
     | Formato de data alterado | **Quebra** |

   - **Por quê.** Hoje uma quebra de contrato só aparece quando o consumidor falha em uat ou em produção. Com o diff, ela aparece **no MR do produtor**, antes do merge, junto com a lista de consumidores afetados (vem do mapa do sistema).
   - **O que acontece numa quebra.** O job falha. O time escolhe entre (a) tornar a mudança compatível, (b) criar uma versão nova (`/v2`, tópico `….v2`) mantendo a antiga, ou (c) registrar a quebra como aceita, com os consumidores avisados (exceção registrada).
   - **Situação.** É uma proposta nova, que não existe hoje na empresa. A ferramenta será escolhida e testada na Fase 4.

## 6. Contrato no consumidor

**O problema:** o consumidor escreve stubs (WireMock) e massas de evento que imitam o produtor. Se o stub não bate com o que o produtor realmente devolve, o teste do consumidor passa e a integração falha em uat.

**A proposta:** o consumidor guarda uma **cópia do contrato do produtor**, versionada no próprio repositório, e **valida os seus stubs e massas contra ela**.

```text
contracts/
├── openapi/payments-api.yaml                       # o que ESTE componente produz
└── consumidos/
    └── consent-service/
        └── consents-api.yaml                       # cópia do contrato do produtor
            # primeira linha: "origem: <repositório do consent-service>, tag v1.4.0, copiado em 2026-11-30"
```

- Os stubs do WireMock usam os **exemplos** do contrato consumido, ou são validados contra o schema dele. Um stub inventado, que o produtor nunca devolveria, é um achado de revisão.
- Há um teste de desserialização tolerante com os exemplos do produtor: o consumidor não pode quebrar com um campo novo opcional.
- **Para atualizar a cópia:** o dev copia a nova versão (ou a skill `qa-automacao` faz isso via GitLab MCP), e a diferença aparece no MR. Se um stub do consumidor não valida mais contra a nova versão, o teste falha **antes** de uat.

> Na Fase 1, o ADR-0008 descrevia um arquivo `contracts.lock` com repositório, tag e caminhos, mais um download no build. Esta cópia com a origem no cabeçalho **substitui** essa ideia: não cria um formato novo nem exige acesso de rede no build. A decisão final é do mantenedor.
