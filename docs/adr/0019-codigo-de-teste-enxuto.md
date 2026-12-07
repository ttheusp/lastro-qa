# 0019 – Código de teste enxuto: bibliotecas consolidadas, esperado reutilizável e expectativa no stub

- **Status:** Aceito em 05/12/2026.
- **Data:** 2026-12-05
- **Origem:** briefing 6.9 (asserção completa, legibilidade) e 7.1 (RestAssured, JsonUnit, AssertJ, WireMock); feedback do primeiro uso.

## Contexto

No primeiro uso, a cobertura das asserções estava certa (todos os campos), mas o código ficou verboso:

- **cliente HTTP próprio** sobre o `HttpClient` do JDK, um **record de resposta** com os instantes de envio e recebimento, e utilitários `Json` e `Respostas`. O projeto não tinha RestAssured nem JsonUnit, e a skill não mandava adicioná-los;
- **"extrai, remove, compara o resto":** cada data do metadado era tirada do documento, conferida à parte e só então o resto era comparado;
- **esperado montado inline**, com `objeto().put(...).put(...)`, repetido em todo teste do mesmo formato;
- **conferência da requisição depois**, com `findAll` + comparação campo a campo (cerca de 25 linhas por teste), em vez de o stub casar com a requisição certa. Os stubs casavam só pelo caminho, o que também deixa um teste receber a resposta preparada para outro;
- **Javadoc** em toda classe e método, mesmo nos óbvios.

O que funcionou e virou padrão: a **classe de dependências** com um método por cenário de negócio.

## Decisão

Regras novas ou revistas em `codigo-de-teste-java.md`, com exemplos em `conhecimento/exemplos/01-asercoes.md` e `04-dubles.md` (num domínio fictício de cotação de frete):

| Regra | O quê |
|---|---|
| T-06 (revista) | Documento inteiro numa asserção. Campo dinâmico verificado **dentro** da comparação, por matcher nomeado registrado na classe base (`${json-unit.matches:agora}`). Proibido "extrai, remove, compara" |
| T-08 (revista) | Efeito local é verificado no efeito. `verify` só para "não chamou", contagem ou efeito em outro sistema |
| T-10 (revista) | WireMock numa classe de dependências com um método por cenário |
| T-23 (nova) | Não reinvente: RestAssured, JsonUnit, AssertJ, Awaitility, WireMock. A lib que falta é adicionada pelo catálogo. A ferramenta própria do projeto tem preferência |
| T-24 (nova) | Esperado vindo de uma fábrica reutilizável, derivado da massa e dos stubs |
| T-25 (nova) | A requisição esperada fica no stub, que casa também pela chave única do teste |
| T-26 (nova) | Javadoc proporcional: nunca em método de teste; uma linha em classe simples; completo só no que é complexo |
| T-27 (nova) | Granularidade pela camada: um teste por fluxo nas camadas altas |

A revisão da suíte ganhou as verificações RV-21 a RV-24.

## Consequências

- **A cobertura não muda:** o documento inteiro continua comparado (briefing 6.9), as datas continuam verificadas no formato e no valor, e a requisição enviada continua verificada (pelo stub).
- O teste funcional do exemplo cai de cerca de 65 para cerca de 20 linhas. O formato de cada resposta fica num lugar só.
- Uma falha de requisição aparece como *near miss* do WireMock e falha do fluxo, não como diff de uma asserção. A mensagem é diferente, mas diagnosticável (RV-44).
