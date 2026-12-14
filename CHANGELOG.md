# Changelog

Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/). Versionamento semântico: a versão do framework está em [framework/VERSAO](framework/VERSAO) e cada versão publicada é uma tag `vX.Y.Z`, que o `QaSync` clona ([ADR-0004](docs/adr/0004-distribuicao-e-sincronizacao-gitlab.md)). **Até a 1.0.0 oficial, as versões são RCs** (`1.0.0-rc.N`, tag `v1.0.0-rc.N`): entre RCs uma quebra é permitida, e cada item diz o que seria numa versão estável (**quebra**, **novo** ou **correção**). A 1.0.0 oficial sai depois do piloto com um time real e da revisão dos nomes provisórios ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md)).

## [1.0.0-rc.4] - 2026-12-14

O lastro-qa **deixa de distribuir templates de CI** ([ADR-0026](docs/adr/0026-sem-templates-de-ci.md)). Ele passa a funcionar inteiro com o framework numa pasta local, sem GitLab. Para quem está na rc.3: `update --para 1.0.0-rc.4`; quem incluía os templates segue antes o guia [Sair dos templates de CI](docs/uso/07-manter-e-atualizar.md#sair-dos-templates-de-ci).

### Saiu do repositório

- **Quebra:** a pasta `framework/ci/` inteira. Saem `qa-framework.gitlab-ci.yml` (jobs `qa-framework:check`, `qa:mapa-sistema`, `qa:plano-aprovado` e o oculto `.qa-api-test-disparo`), `qa-api-test.gitlab-ci.yml` (`qa:api-test`) e `qa-e2e.gitlab-ci.yml` (`qa:e2e`, `.qa-e2e-calcular`, `.qa-e2e-disparo`). Um `include:` que aponte para uma tag nova falha.
- **Quebra:** nada automático barra no MR um teste sem plano aprovado, um mapa desatualizado ou um arquivo do framework editado à mão. As ferramentas ficam e fazem as mesmas verificações na máquina: `QaSync check`, `system-map extract` + `validate` e `gate-plano` ([guia 05, item 4](docs/uso/05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)).

### Mudou

- **Correção:** `qa-planejar`, `qa-componente-existente` (modelo do diagnóstico) e o formato do mapa (`qa-mapa-sistema`) não citam mais os jobs de CI.
- **Correção:** o pipeline de exemplo da reference-app fica só com o `app:testes`. O CI do próprio repositório (ferramentas e `dist/`) não muda.

### Documentação

- **Novo:** guia 05, item 4: as três verificações na máquina. Guia 07: como sair dos templates e como trocar a fonte. Guia 01: instalar a partir de uma pasta local para experimentar sozinho.
- **Correção:** guia 04: exemplo de job da suíte de uat e de disparo a partir do componente, escritos pelo time. A referência de CI passa a dizer o que considerar para pôr as verificações no pipeline do time. Briefing (6.10 e seção 10) e ADRs 0002, 0004, 0007, 0012 e 0022 com nota.

## [1.0.0-rc.3] - 2026-12-14

Correção da `qa-componente-existente` e documentação de uso revista. Nada quebra para quem está na rc.2: basta o `update --para 1.0.0-rc.3` ([guia 07](docs/uso/07-manter-e-atualizar.md)).

### Corrigido

- **Correção:** `qa-componente-existente`, replanejamento. Depois de aplicar as respostas do desenvolvedor, a skill relê o diagnóstico inteiro e corrige as frases que ficaram falsas: fontes, origem dos `COMP-n`, contagens, decisões. Antes, sobravam frases da versão anterior, como "o `qa/contexto.md` não existe" ou "nenhuma regra foi confirmada pelo desenvolvedor", que contradiziam a nova (2 de 3 execuções na bateria do [ADR-0020](docs/adr/0020-redistribuicao-de-testes-entre-camadas.md)). Uma linha nova no "Antes de entregar".
- **Correção:** a validação do replanejamento ([ADR-0020](docs/adr/0020-redistribuicao-de-testes-entre-camadas.md), 6 execuções contra 3) zerou as frases da versão anterior e reduziu as contradições pela metade. Fica um resíduo: fato não confirmado gravado no `qa/contexto.md`, nos dois braços.

### Documentação

- **Novo:** "Recomendações para começar" no [guia de uso](docs/uso/README.md): por onde começar, o que revisar antes de aprovar, o `check` vermelho de propósito (T-28), Docker × embedded e o que ainda não foi validado.
- **Correção:** os guias de uso cobrem o modo de infra (Testcontainers ou embedded, `-Pinfra`, `CI=true`), o que o agente faz quando o projeto não tem suporte de infra, como aprovar uma exceção à T-28, e três linhas novas em problemas comuns. Toda menção ao qa-kit diz que ele é opcional.
- **Correção:** a 1.0.0-rc.1 é a primeira versão. Saiu da documentação de uso o histórico das versões 1.0.0 e 2.0.0, cujas tags foram apagadas ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md), nota de 13/12/2026).

## [1.0.0-rc.2] - 2026-12-12

Etapa 3 do [ADR-0021](docs/adr/0021-kit-de-qualidade-separado.md): o lastro-qa **deixa de carregar o código do kit**, que virou o **qa-kit** (projeto à parte e opcional). O framework não depende dele, e a reference-app também não. Entre RCs a quebra é permitida ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md)): cada item abaixo diz se é **quebra**, **novo** ou **correção**. Quem está na rc.1 segue o guia [Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2](docs/uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).

### Saiu do repositório

- **Quebra:** `framework/kit`, `framework/build-logic` e `framework/perfis` (kit de teste, plugins `qa.java-conventions` e `qa.spring-service`, catálogo `qa.versions.toml` e esqueletos `api` e `projeto-de-teste`) foram para o qa-kit. Os IDs dos plugins e os pacotes Java (`qa.framework.kit.*`) **não mudaram**.
- **Quebra:** `tools/test-lint` e `tools/contracts` (lint do código de teste e validação de contratos) foram para o qa-kit, junto com a documentação `docs/qa-kit/` (agora um ponteiro).
- **Quebra:** o `dist/` não traz mais `comum/kit`, `comum/build-logic`, `comum/perfis` nem o catálogo. O `QaSync` deixa de instalar `.qa/kit/`, `.qa/build-logic/` e `.qa/qa.versions.toml`.
- **Quebra:** os jobs `qa:lint-testes`, `qa:contratos`, `qa:compat-contratos`, `qa:testes` e `qa:mutacao` saíram dos templates de CI do framework. Eles estão no template `ci/qualidade.gitlab-ci.yml` do qa-kit. **Quem não incluir esse template perde os cinco gates sem erro.** O framework fica com `qa-framework:check`, `qa:plano-aprovado` e `qa:mapa-sistema`.
- **Correção:** o job oculto do template do framework passou de `.qa-base` para `.qa-framework-base`, para não colidir com o `.qa-base` do template do qa-kit quando os dois são incluídos.
- **Quebra (CI):** para ter de volta os testes, o lint, os contratos e a mutação no pipeline, o time cria os próprios jobs ou inclui o template do qa-kit (cujos jobs de teste não resolvem `qa.kit:*` num runner enquanto o qa-kit só existir no `mavenLocal`).
- **Quebra:** o `qa-api-test.gitlab-ci.yml` não roda mais o lint: o `qa:lint-testes` vem do template do qa-kit, incluído ao lado, com os outros jobs desligados (`QA_TESTES`, `QA_MUTACAO`, `QA_CONTRATOS`, `QA_COMPAT_CONTRATOS` em `"false"`). Escolhido em vez de duplicar o job porque o qa-kit já traz os desligadores `QA_*` e o lastro-qa continua sem depender dele (D1).

### QaSync

- **Quebra:** as opções `--sem-kit`, `--perfil`, `--componente` e `--pacote` saíram. Usá-las termina com código 2 e uma mensagem que aponta o guia de migração.
- **Novo (migração segura):** num repositório da rc.1, o `update` **não apaga** `.qa/kit/`, `.qa/build-logic/` nem `.qa/qa.versions.toml`: ele os tira do lock e imprime um AVISO com o guia. O `check` repete o aviso (sem falhar) enquanto as pastas existirem. As chaves `kit=` e `perfil=` do manifesto antigo geram aviso, são ignoradas e saem do manifesto no próximo `update`. Um arquivo do time em `.qa/kit/` que nunca esteve no lock não é apagado nem vira conflito.
- **Atenção (quebra de procedimento):** quem roda o `update` com o `QaSync` **da rc.1** apaga `.qa/kit/` (o kit some do `dist/`). Copie antes o `QaSync.java` da rc.2 para `.qa/bin/`. Recuperação: `git checkout -- .qa/kit`.
- **Correção:** os avisos do manifesto (`kit=`, `perfil=`) saem antes do plano, então não se perdem se o plano falhar.
- **Novo:** testes no `QaSyncTest` para o repositório vindo da rc.1 com kit e perfil.

### Pack `qa-kit`

- **Novo:** `versoes-conhecidas: "qa-kit 1.0.0-rc.1"`. O `padroes.md` e o `diagnostico.md` usam as coordenadas `qa.kit:qa-kit-*`, o `mavenLocal` restrito ao grupo `qa.kit` e o plugin com versão. Nenhuma menção a `.qa/kit`. A regra D2 do `QaBuild` continua valendo: a API do qa-kit só aparece nesse pack.

### reference-app

- **Quebra (só do exemplo):** os testes deixaram de usar o kit. Usam Testcontainers e Spring Boot direto, com o suporte da própria aplicação no módulo `apoio-de-teste` (`InfraDeTeste`, `@TesteIntegrado`, `@TesteFuncional`, `EventosKafka`), no padrão do pack `java-spring`. Classes e métodos de teste não mudaram de nome, e o resultado é o mesmo da rc.1 (106 testes, 87 passam, 18 falham pelos bugs plantados, 1 pulado). Como na rc.1, rodam com Testcontainers ou, sem Docker, com embedded (PostgreSQL zonky 17.12 e Kafka do `spring-kafka-test`); `-Pinfra=auto|containers|embedded` escolhe, `CI=true` força containers e `@SoComDocker` pula, com aviso, o que o embedded não reproduz.
- **Correção (suporte):** ler um tópico que o componente só cria ao publicar falhava com "Tópico sem partições"; o leitor agora espera até 30 s.
- **Novo:** o CI do repositório volta a rodar o `check` da aplicação, no job `app:testes`.

### Regras, packs e skills

- **Novo (quebra de comportamento do agente):** regra **T-28** e item **RV-28**: um teste que falha porque expõe um defeito **fica no `check`**; tirar (tag excluída, `@Disabled`, `assumeTrue`) só com exceção aprovada em `.qa/local/excecoes.md`. A N-06 e a `qa-automacao` citam a regra; antes a skill sugeria marcar o teste com `@Tag("defeito-<ID>")`, e o agente copiava a convenção do projeto de tirar essa tag do `check`.
- **Correção (quebra em relação às versões anteriores desta RC):** o pack `java-spring` volta a ensinar os **mesmos testes com Testcontainers ou embedded** (briefing, seção 7.2): um suporte pequeno no projeto escolhe o modo e o CI força containers. Saem o "sem Docker: pulado" e o "não construa um mecanismo de troca". Os packs `kafka`, `postgresql`, `mongodb` e `redis` foram alinhados; o `oracle` continua só Testcontainers. Exceção: suporte que o projeto já usa e que não tem embedded não é reescrito por causa de uma história.

### Benchmark

- **Novo:** `REAL-04` no gabarito: resultado de liquidação ausente ou desconhecido vira `REJECTED` e é publicado.
- **Novo:** `REAL-05` no gabarito: evento sem `eventId` (ou `SETTLED` sem `reason`), obrigatórios no contrato, é processado em vez de ir para a DLQ.
- **Quebra:** sobra um cenário de automação (`automacao-PAG-102`), agora sobre a reference-app sem o kit. O `-sem-kit` ficou redundante e saiu; o `-com-qa-kit` saiu e é pendência do projeto qa-kit.

### Documentação

- **Novo:** parágrafo de migração rc.1 → rc.2 no [07](docs/uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2).
- **Quebra:** os guias de uso 00 a 05, 07 e 08 não usam mais `--perfil` nem `.qa/kit`. Nenhum passo exige o qa-kit: o build é do time ([03](docs/uso/03-componente-novo.md), [04](docs/uso/04-projeto-de-teste-do-ambiente-integrado.md)).
- **Novo:** `docs/referencia/kit.md` virou ponteiro para o qa-kit; as partes de lint e contratos do `ferramentas.md` e a de perfis, build-logic e catálogo do `perfis-e-packs.md` apontam para ele. A tabela de nomes provisórios continua em [perfis-e-packs](docs/referencia/perfis-e-packs.md#nomes-provisórios).
- **Novo:** notas nos ADRs 0004, 0009, 0010, 0014 e 0021.

### Pendências conhecidas

- As melhorias do qa-kit (etapas 4 e 5 do ADR-0021) passaram para o projeto dele: [próximos passos](docs/propostas/qa-kit-proximos-passos.md).
- Os templates de CI do framework e o job `app:testes` **não foram exercitados** num GitLab real.
- O `kit-evidence` continua em `framework/em-espera/` (o qa-kit rc.1 não o recebeu).

## [1.0.0-rc.1] - 2026-12-10

Primeira versão do lastro-qa. O framework fica independente do kit de teste, ganha uma skill para componentes existentes e a aprovação do plano passa a valer na conversa. A remoção do kit fica para a RC seguinte.

### Versionamento antes da 1.0 ([ADR-0024](docs/adr/0024-versionamento-antes-da-1-0.md))

- **Novo:** o `QaSync` aceita pré-release (`--versao 1.0.0-rc.1`) com a precedência do semver (`1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0`). Recusa `v1.0.0` e metadado de build antes de clonar, com uma mensagem que diz o formato. O aviso de versão nova do `check` oferece primeiro a estável mais nova, só oferece RC a quem já está numa RC.
- **Quebra:** na faixa `requer-publico` do overlay, uma pré-release só satisfaz se for exatamente a mínima (`^1.0.0-rc.1` recusa `1.0.0-rc.2`), e `^0.x` é recusada. Uma RC de outra MINOR também deixa de satisfazer (`^1.2` recusa `1.3.0-rc.1`).
- **Nomes provisórios:** "lastro-qa", "qa-kit" e o grupo Maven ficam numa tabela só ([perfis-e-packs](docs/referencia/perfis-e-packs.md#nomes-provisórios)), para a revisão antes da 1.0.0 oficial.

### Componente existente ([ADR-0020](docs/adr/0020-redistribuicao-de-testes-entre-camadas.md))

- **Skill nova `qa-componente-existente`:** diagnostica um escopo de um componente existente e do seu projeto de uat (`<componente>-api-test`), mede a cobertura por camada, decide a camada de cada teste de uat (descer, dividir, manter, E2E, remover duplicado, a confirmar) e grava o diagnóstico em `qa/diagnosticos/` para aprovação, em lotes.
- **`QaInventario`** em `.qa/bin`: inventário dos testes por camada que a skill usa. O `QaSync` passa a instalar todo `.java` de `comum/bin`.
- **RV-06** no checklist de revisão: os testes seguem o plano ou o diagnóstico aprovado, e o teste de uat só sai depois de o substituto estar na branch principal.
- `qa-automacao` e `qa-refatoracao-testes` aceitam um lote de diagnóstico aprovado como plano.
- **Núcleo:** coluna "Modelo" na tabela das etapas (nível de modelo recomendado por skill).
- **qa-bench:** gabarito do tipo `componente-existente`; no cenário, `sem_ia` (ferramenta sem IA rodada na cópia antes do agente) e `entradas` por etapa (arquivos que só entram na cópia antes daquela etapa).

### Aprovação do plano na conversa ([ADR-0022](docs/adr/0022-aprovacao-local-do-plano.md))

- **N-01:** o desenvolvedor aprova o plano na conversa, e o agente grava o bloco `aprovacao` no plano (`modo`, `por`, `data`, `versao`). O MR só do plano deixa de ser obrigatório; quem preferir mantém o modo `mr`.
- **Gate do plano** (`qa:plano-aprovado`): lê o plano (ou o diagnóstico aprovado) na branch do próprio MR e exige `status: aprovado`; com o bloco `aprovacao`, exige também `por`, `data` e `versao` igual à do plano (plano alterado depois de aprovado falha). Plano sem o bloco passa só com o `status`. Com `QA_PLANO_NA_BRANCH_DE_DESTINO=sim`, lê na branch de destino, para o time que mantém o MR de plano.


### Framework independente do kit ([ADR-0021](docs/adr/0021-kit-de-qualidade-separado.md), etapa 1)

- **Núcleo, skills, exemplos e packs de tecnologia descrevem capacidades**, não a API do kit: infra compartilhada por JVM numa configuração comum, pulo visível sem Docker, leitor de eventos do projeto, prova de ausência com janela. As regras têm a mesma força.
- **Pack opcional `qa-kit`** (`padroes.md`, `diagnostico.md`): a forma de cada capacidade com o kit (`@UsesInfra`, `EventStreamTestSupport`, `FalhaDeRede`, `mutacaoAlterada`) e o diagnóstico das falhas dele. Instale-o só se o build do projeto usa o kit.
- **`qa-automacao`** passa a anotar, em `qa/contexto.md`, a linha "Suporte de teste", tirada do arquivo de build, e segue o pack desse suporte. O `kit/README.md` saiu das referências dela.
- **`QaBuild`** falha se a API do kit aparecer fora do pack `qa-kit` (regra D2).
- **qa-bench:** o campo `packs_adicionais` do cenário instala packs além dos do manifesto da referência. Há três cenários novos, `automacao-PAG-102*.yaml`, com os braços da validação.
- O kit, o `build-logic`, os perfis e o `--sem-kit` continuam nesta versão. A remoção fica para a RC seguinte (etapa 3).
