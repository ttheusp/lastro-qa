# 03 – Evidência: `kit-evidence` (em espera)

[← qa-kit](README.md)

> **Em espera** ([ADR-0017](../adr/0017-evidencia-em-espera.md)). O código está guardado em [framework/em-espera/kit](../../framework/em-espera/kit), fora do build e da distribuição. Esta página existe para que a biblioteca de evidência, quando for desenhada, aproveite o que funcionou e evite o que não funcionou.

Código: [kit-evidence](../../framework/em-espera/kit/kit-evidence/src/main/java/qa/framework/kit/evidence), [EvidenceRecorderContract](../../framework/em-espera/kit/kit-evidence-tck/src/main/java/qa/framework/kit/evidence/tck/EvidenceRecorderContract.java), schema [evidence.schema.json](../../framework/em-espera/schemas/evidence.schema.json), exemplo gerado em [docs/exemplos/evidencia-PAG-103-CA-1](../exemplos/evidencia-PAG-103-CA-1/index.html). Decisão de origem: [ADR-0011](../adr/0011-modelo-de-evidencia.md).

## O problema

A evidência é exigência de auditoria (briefing 6.8). Hoje ela sai de uma lib interna baseada no Extent Report. A empresa quer trocar essa lib sem reescrever os testes, e a evidência precisa contar a história de negócio: entradas, cada passo, estados intermediários e resultado. A decisão D3 pediu **um modelo independente da biblioteca**.

## A abstração

```mermaid
flowchart LR
    teste["Teste<br/>@QaEvidence + EvidenceRecorder"] --> porta["Porta EvidenceRecorder"]
    junit["QaEvidenceExtension<br/>(JUnit 5)"] --> ciclo["Evidence<br/>(ciclo de vida)"]
    testng["QaEvidenceTestNGListener<br/>(TestNG)"] --> ciclo
    ciclo -- "ServiceLoader, maior prioridade" --> spi["SPI EvidenceRecorderProvider"]
    spi -.-> simples["SimpleEvidenceRecorderProvider<br/>(prioridade 0): JSON + HTML"]
    spi -.-> corp["Biblioteca corporativa<br/>(prioridade maior)"]
    tck["EvidenceRecorderContract (TCK)"] -- valida --> simples
    tck -- valida --> corp
```

| Peça | Papel |
|---|---|
| `@QaEvidence` | Liga o teste à história (`historia`, `regras`, `criterios`, `riscos`, `tecnica`, `casoZephyr`, `camada`, `objetivo`) e ativa a gravação. No método, **substitui** a da classe (não mescla) |
| `EvidenceRecorder` | A porta usada no teste: `input`, `step` (com e sem ação), `verified`, `finalState`, `attach`. `Step` recebe `state` e `verified` |
| `Evidence` | Ciclo de vida: `start` (abre a sessão se houver `@QaEvidence`), `finish`, `current()` (por `ThreadLocal`) |
| `EvidenceSession` (SPI) | Uma execução de teste: `finish(Outcome)` e `export()`, o JSON canônico |
| `EvidenceRecorderProvider` (SPI) | Fábrica de sessões com `priority()`. Vence a maior |
| `QaEvidenceExtension` | Integração JUnit 5 por **autodetecção** (`META-INF/services/org.junit.jupiter.api.extension.Extension`); injeta `EvidenceRecorder` como parâmetro |
| `QaEvidenceTestNGListener` | Integração TestNG por `META-INF/services/org.testng.ITestNGListener`; o teste usa `Evidence.current()` |
| `SimpleEvidenceRecorderProvider` / `SimpleEvidenceSession` | Implementação simples: memória → `evidence.json` + `index.html` |
| `EvidenceRecorderContract` | TCK: 9 casos que toda implementação precisa passar |

JUnit e TestNG são `compileOnly` no módulo: o kit não impõe nenhum dos dois.

## Como funciona

```mermaid
sequenceDiagram
    autonumber
    participant J as JUnit 5
    participant X as QaEvidenceExtension
    participant E as Evidence
    participant P as Provider (maior prioridade)
    participant S as EvidenceSession
    J->>X: resolveParameter(EvidenceRecorder) ou beforeTestExecution
    X->>E: start(classe, método, displayName, parâmetros)
    E->>E: lê @QaEvidence (método, senão classe); sem anotação → nada
    E->>P: open(metadados + ambiente, modo de infra, commit, pipeline)
    P-->>E: sessão
    E->>E: ThreadLocal CURRENT = sessão
    X-->>J: sessão (como EvidenceRecorder)
    J->>S: o teste chama input / step / state / verified / finalState
    J->>X: afterTestExecution
    X->>E: finish(sessão, PASSED | FAILED | SKIPPED)
    E->>S: finish(outcome): grava evidence.json, index.html e anexos/
    E->>E: limpa o ThreadLocal
```

- **Metadados de execução** lidos do ambiente: `qa.environment`/`QA_ENVIRONMENT` (padrão `local`), `qa.infra.mode.resolved` (publicado pelo `InfraMode`), `CI_COMMIT_SHA` e `CI_JOB_URL`.
- **Resultado:** a extensão traduz `TestAbortedException` (`assumeTrue`) em `SKIPPED` e qualquer outra exceção em `FAILED`.
- **`step(descrição, ação)`:** se a ação falhar, o passo vira `FAILED` com a mensagem, e a exceção **original** é relançada sem alteração.
- **Destino:** `<qa.evidence.dir>/<ClasseSimples>/<método>[-parâmetros]/` (padrão `build/qa-evidences`).

### O formato canônico

`export()` produz o documento validado pelo schema `evidence.schema.json` (versão `1.0`):

| Seção | Conteúdo |
|---|---|
| `traceability` | História, regras, CAs, riscos, técnica, caso Zephyr, classe/método/descrição/parâmetros, camada |
| `execution` | Ambiente, modo de infra, commit, pipeline, início, fim, resultado e falha (tipo e mensagem) |
| `narrative` | Título (o `@DisplayName`) e objetivo |
| `inputs` | Entradas nomeadas, com `contentType` (`application/json` ou `text/plain`) |
| `steps` | Ordem, descrição, início, fim, status, erro, estados intermediários e verificações |
| `outcome.states` | Estado final das entidades |
| `attachments` | Arquivos copiados para `anexos/` |
| `redactions` | Chaves que foram mascaradas |

Fidelidade para auditoria: decimais lidos como `BigDecimal`, sem cortar zeros (`150.00` continua `150.00`). Uma `String` que parece JSON vira JSON; outra vira texto.

**Mascaramento:** só credenciais. Chaves (sem diferenciar maiúsculas) de `qa.evidence.redact-keys`, com o padrão `authorization, password, senha, token, access_token, refresh_token, secret, client_secret, apikey, api-key, x-api-key`. Dados de negócio **não** são mascarados: o briefing (3) diz que os ambientes de teste não mascaram dados.

## Por que está em espera

No primeiro uso (05/12/2026), a evidência ficou boa, mas o teste ficou poluído (ADR-0017):

- 3 a 4 linhas de `@QaEvidence` por teste;
- o `EvidenceRecorder` passado como parâmetro para todo helper;
- `input`, `verified` e `finalState` repetidos.

Num teste funcional de ~65 linhas, ~10 eram de evidência. A porta e o formato funcionaram; **a forma de alimentar a porta**, não.

## O que levar para a biblioteca de evidência

| Manter | Por quê |
|---|---|
| Porta + SPI com prioridade + TCK | Trocar a biblioteca sem tocar nos testes (D3) |
| Formato canônico versionado (`schemaVersion`) | Relatório, auditoria e o futuro envio ao Zephyr (ADR-0013) leem um formato só |
| Integração JUnit **e** TestNG, ambas opcionais | Projetos de uat majoritariamente TestNG |
| Passo que relança a exceção original | A evidência nunca muda o resultado do teste |
| Fidelidade dos números e mascaramento só de credenciais | Auditoria compara a evidência com o contrato |

| Repensar | Direções a avaliar (não decididas) |
|---|---|
| Rastreabilidade na anotação | Ler `@Tag("<CHAVE>")` e os IDs no começo do `@DisplayName` (T-19), que os testes já têm; regras, riscos e técnica vêm do plano da história |
| Gravador passado de mão em mão | Captura nas fronteiras que o teste já usa: filtro do RestAssured (requisição e resposta), `EventStreamTestSupport` (eventos publicados e recebidos), *listener* de JDBC ou do repositório (estado no banco) |
| Diretório pelo nome simples da classe | Usar o nome qualificado (ver E3 abaixo) |

## Limitações e dívidas

| # | Limitação |
|---|---|
| E1 | `Evidence.current()` usa `ThreadLocal`: código que roda em outra *thread* (`CompletableFuture`, *callback* do Awaitility) não acha a sessão |
| E2 | `@QaEvidence` do método substitui a da classe, sem mesclar: a história da classe se perde se o método declarar só os CAs |
| E3 | O diretório usa o **nome simples** da classe: duas classes com o mesmo nome em pacotes diferentes se sobrescrevem |
| E4 | Parâmetros sanitizados e cortados em 60 caracteres: execuções parametrizadas com prefixo igual podem colidir |
| E5 | A extensão JUnit depende de `junit.jupiter.extensions.autodetection.enabled=true` (o build-logic liga); sem isso, `@ExtendWith(QaEvidenceExtension.class)` |
| E6 | O provider é buscado com `ServiceLoader` a cada teste |

## Reativar

Siga [framework/em-espera/README.md](../../framework/em-espera/README.md). Pela [ADR-0021](../adr/0021-kit-de-qualidade-separado.md), a reativação acontece no qa-kit (`qa-kit-evidence`), não no lastro-qa.
