# qa-kit: próximos passos

**Para quem:** a sessão futura que vai evoluir o **qa-kit**. **Escrito em:** 12/12/2026, no fechamento do lastro-qa 1.0.0-rc.2.

O qa-kit é um projeto à parte, com o código de qualidade que não depende de IA: infra de teste por Testcontainers ou embedded, porta de eventos Kafka, plugins de Gradle, lint e verificação de contratos. O repositório é `claude-code/qa-kit`, na versão **1.0.0-rc.1**, publicada só no `mavenLocal`. "qa-kit" e o grupo Maven `qa.kit` são nomes provisórios.

Em 12/12 o mantenedor decidiu:

- o lastro-qa passa a ser usado **sem** o qa-kit, e a aplicação de referência não depende dele;
- o qa-kit evolui como projeto separado; as etapas 4 e 5 do [ADR-0021](../adr/0021-kit-de-qualidade-separado.md) passam para ele;
- o lastro-qa continua conhecendo o qa-kit só pelo pack opcional [`qa-kit`](../../framework/packs/qa-kit).

## 1. Melhorias C1 a C8 que faltam

O esboço técnico de cada uma está em `docs/06-evoluir-e-dar-suporte.md` do qa-kit.

| # | Melhoria | Situação na rc.1 |
|---|---|---|
| C1 | Núcleo de infra sem Spring | Falta |
| C2 | TestNG (projetos de uat são majoritariamente TestNG) | Falta |
| C3 | BOM Maven publicado e um `pom.xml` de exemplo | Falta |
| C4 | Identificador de infra aberto, no lugar do `enum Infra` | Falta |
| C5 | Trava de inicialização correta nos providers | Falta |
| C6 | Sem referências ao lastro-qa (regra D3) | Feita no texto. Resto: `InfraContextCustomizerFactory` ainda nomeia o `PropertySource` como `qa-framework-infra` |
| C7 | Nomes da API pública em português | Falta (é quebra: etapa 5) |
| C8 | Testar os convention plugins com o Gradle TestKit | Falta |

Capacidades novas, também da etapa 4: falha de rede no Kafka, providers MongoDB, Redis e Oracle, `qa-kit-http-stubs` (`@DependenciasHttpSimuladas`), `qa-kit-contracts` em tempo de teste (`ContratoOpenApi`) e o módulo de evidência, que o CHANGELOG do qa-kit lista como fora da rc.1.

## 2. Etapa 5

Uma RC com a **lista de quebras aprovada pelo mantenedor**: remover o que foi substituído (C4 e C7), trocar pacotes e identificadores para o português e atualizar a matriz de compatibilidade no `pack.yaml` do pack `qa-kit`, no lastro-qa (ADR-0024).

## 3. Defeito do pack `qa-kit`: headers do evento não conferidos

Na automação da camada integrada da história PAG-102, com o pack instalado, **2 de 3 execuções não conferiram os headers `eventType` e `eventVersion`** do evento publicado. Sem o pack (mesma rodada) e na linha de base, as 6 execuções conferiram. O mesmo padrão já tinha aparecido na etapa 1.

- **Hipótese, não testada:** com o pack `qa-kit`, o agente lê menos os packs `kafka` e `java-spring`. Nenhuma das 3 execuções abriu o `pack-java-spring-padroes.md`, e 2 não abriram o `pack-kafka-padroes.md`. A hipótese não explica tudo: uma execução leu o pack `kafka` e não conferiu os headers.
- O `padroes.md` do pack `qa-kit` já pede a conferência, então o texto atual não basta.
- **Como testar:** ajustar o pack (ou a `qa-automacao`) e repetir o braço com o pack, com n = 3, comparando as asserções de headers.
- Dados: [validação da etapa 3](../pesquisa/2026-12-11-validacao-adr-0021-etapa-3.md).

## 4. Cenário de benchmark com o qa-kit

O lastro-qa removeu o `automacao-PAG-102-com-qa-kit.yaml`, porque a aplicação de referência deixou de ter o qa-kit no build. O arquivo está no commit `2739a42` do lastro-qa (`git show 2739a42:benchmark/cenarios/automacao-PAG-102-com-qa-kit.yaml`). Para voltar a rodar, a preparação precisa:

- pôr o qa-kit no build da cópia (a reference-app do mesmo commit mostra como);
- ter `qa.kit:qa-kit-*` no `mavenLocal`;
- instalar o pack `qa-kit` (`packs_adicionais: [qa-kit]`).

## 5. Repositório de artefatos

Só existe o `mavenLocal`. Um runner de CI não resolve `qa.kit:*`, então os jobs de teste e de mutação do template de CI do qa-kit não funcionam para nenhum time. Falta decidir o repositório corporativo (Nexus, Artifactory ou Package Registry) e o grupo Maven definitivo (ADR-0021, pendência 2). Os templates de CI também nunca rodaram num GitLab real, e o plugin publicado não foi exercitado num componente existente.

## 6. Outras pendências

- **Donos e processo de contribuição** do qa-kit: o mantenedor deixou em aberto.
- **Nome definitivo** do projeto, dos módulos e do grupo Maven, antes da 1.0.0 oficial. Onde cada nome provisório aparece: [tabela](../referencia/perfis-e-packs.md#nomes-provisórios).
- **`kit-evidence`:** continua no lastro-qa, em `framework/em-espera/` (ADR-0017). O qa-kit rc.1 não o recebeu.
- **`tools/evidence`:** fica no lastro-qa, porque o gate do plano (`qa:plano-aprovado`) usa. Se a evidência voltar a ser desenhada, decidir onde fica a parte de evidência.
