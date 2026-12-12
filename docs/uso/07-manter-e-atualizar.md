# 07. Manter, personalizar e atualizar

## 1. Os três comandos do dia a dia

Rode da raiz do repositório do time. A CLI já está lá, em `.qa/bin/`.

| Comando | O que faz | Grava? |
|---|---|---|
| `java .qa/bin/QaSync.java check` | Confere se os arquivos do framework estão iguais ao lock e na versão do manifesto. Avisa quando há versão mais nova. **É o que o `qa-framework:check` roda no CI** | Não |
| `java .qa/bin/QaSync.java diff --para 1.1.0` | Mostra o que mudaria na versão nova | Não |
| `java .qa/bin/QaSync.java update --para 1.1.0` | Aplica a versão nova e lista o que mudou | Sim |

## 2. Atualizar para uma versão nova do framework

1. Leia o `CHANGELOG.md` do framework na versão nova. Ele diz o que muda para os times.
2. Numa branch nova:

```powershell
java .qa/bin/QaSync.java diff --para 1.1.0
```

```powershell
java .qa/bin/QaSync.java update --para 1.1.0
```

3. Rode os testes e abra o MR **"Atualiza qa-framework para 1.1.0"**, com o que o `update` listou.
4. **No mesmo MR**, troque a `ref` e o `QA_FRAMEWORK_REF` do `include` no `.gitlab-ci.yml` para `v1.1.0`. Senão, o CI roda os gates de uma versão e o repositório tem os arquivos de outra.

**O `update` recusou e listou conflitos?** Alguém editou um arquivo do framework à mão. Escolha:

- **A edição era uma convenção do time:** mova o conteúdo para `.qa/local/regras.md` (item 3) e rode `update --forcar`. A versão do framework volta para o arquivo.
- **A edição corrigia um erro do framework:** registre no piloto ([abaixo](#registrar-o-que-acontece-no-piloto)), para a correção entrar numa versão. Até lá, mantenha a edição e não rode `update --forcar`.

**O que o `update` nunca toca:** `.qa/local/`, o texto fora dos marcadores `qa-framework:begin`/`end` do `AGENTS.md`, o build do componente (`build.gradle.kts`, `settings.gradle.kts`, `src/`), o `.qa/system-map/`, o `qa/historias/` e o `qa/contexto.md`.

**O que o `update` apaga:** arquivo gerenciado que saiu da versão nova (por exemplo, uma skill removida), se ele estiver igual ao lock. Se alguém o editou, vira conflito.

### Vindo de antes da 1.0

Antes da 1.0, o framework publicou as versões 1.0.0 e 2.0.0, e a 2.1.0 ficou pronta sem ser publicada. Elas foram renumeradas ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)): a 2.1.0 virou a **1.0.0-rc.1**, e as tags `v1.0.0` e `v2.0.0` viraram `arquivo/v1.0.0` e `arquivo/v2.0.0`. Se o repositório do time está numa delas:

1. Copie o `tools/qa-sync/QaSync.java` da 1.0.0-rc.2 para `.qa/bin/`. O `check` do `QaSync` das versões arquivadas quebra com uma versão `1.0.0-rc.N` no manifesto.
2. `java .qa/bin/QaSync.java diff --para 1.0.0-rc.2` e depois `update --para 1.0.0-rc.2`.
3. **No mesmo MR**, troque `ref` e `QA_FRAMEWORK_REF` para `v1.0.0-rc.2` no `.gitlab-ci.yml`.
4. Siga os passos abaixo conforme a versão de origem. Quem vem da `arquivo/v1.0.0` faz os dois blocos, e **depois** a [migração da rc.1 para a rc.2](#migrar-da-100-rc1-para-a-100-rc2): o kit e o build-logic que esses repositórios têm em `.qa/` saíram do framework.

#### Vindo da `arquivo/v1.0.0`

Saem as skills `qa-analise-requisitos`, `qa-analise-risco`, `qa-estrategia-testes`, `qa-design-casos`, `qa-evidencias` e `qa-relatorio`, e chega a `qa-planejar`. O kit perdeu o `kit-evidence` e o `kit-evidence-tck` ([CHANGELOG](../../CHANGELOG.md), seção "Antes da 1.0"); o qa-kit também não os tem.

1. Apague qualquer sobrescrita do job `qa:evidencias` no `.gitlab-ci.yml`: ele saiu dos templates de CI.
2. **Testes com `@QaEvidence`/`EvidenceRecorder`** deixam de compilar. Troque `@QaEvidence(historia = "X", ...)` por `@Tag("X")`, com os IDs dos CAs no começo do `@DisplayName`, e remova as chamadas ao gravador e o parâmetro `EvidenceRecorder`. Apague `testImplementation(qa.kit.evidence)` do build. Peça ao agente: "migre estes testes de `@QaEvidence` para `@Tag` e `@DisplayName` (T-19), sem mudar o que eles verificam".
3. **Planos antigos** (`qa/historias/<CHAVE>/plano.md`) continuam valendo no gate e na `qa-automacao`. Não precisa converter. Histórias novas usam o arquivo único `qa/historias/<CHAVE>.md`.
4. **Ainda precisa do `kit-evidence`?** Ele está guardado em [framework/em-espera/](../../framework/em-espera/README.md), com o passo a passo para reativar.

#### Vindo da `arquivo/v2.0.0`

Chegam a skill `qa-componente-existente` e o `QaInventario.java` em `.qa/bin`. A `kit-readme.md` sai das referências da `qa-automacao`.

1. **Se o build do projeto usa o qa-kit** (`qa.kit.*` ou `.qa/kit`), acrescente o pack `qa-kit` ao manifesto (`packs=...,qa-kit`) e rode o `update` de novo. Sem ele, as skills escrevem os testes com o suporte que o build tem e seguem os testes existentes.
2. **Aprovação do plano:** o desenvolvedor passa a aprovar na conversa, e o plano ganha o bloco `aprovacao`. Planos antigos continuam passando no gate só com o `status`. O time que quer manter o MR de plano define `QA_PLANO_NA_BRANCH_DE_DESTINO=sim` no CI ([ci](../referencia/ci.md)).

### Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2

Só interessa a um repositório que tinha o kit ou o perfil da rc.1. Na rc.2 o framework não instala mais `.qa/kit/`, `.qa/build-logic/` nem `.qa/qa.versions.toml`, não tem os jobs de lint, contratos, testes e mutação, e recusa `--perfil`, `--sem-kit`, `--componente` e `--pacote`. Copie o `QaSync.java` da rc.2 para `.qa/bin/` **antes** do `update` (o da rc.1 apagaria `.qa/kit/`; se acontecer, `git checkout -- .qa/kit` recupera). O `update` da rc.2 não apaga essas pastas: tira-as do lock e avisa. Elas passam a ser do time, que mantém como está ou troca pelo **qa-kit** (projeto à parte, ver o `README.md` dele) ou por suporte próprio, como o da [aplicação de referência](../../reference-app/apoio-de-teste/src/main/java/com/example/payments/apoio). Quem contava com os jobs que saíram precisa criar os seus no pipeline, ou eles somem sem nenhum erro.

**Mudar alvos ou packs:** edite `alvos=` ou `packs=` no `.qa/qa-framework.properties` e rode `java .qa/bin/QaSync.java update`. Por exemplo, o time começou a usar Kafka: acrescente `kafka` aos packs.

## 3. Regras do time: `.qa/local/regras.md`

É a camada do **repositório**: convenções que valem só aqui. Elas vencem os packs, mas não os inegociáveis do núcleo. O agente lê esse arquivo sempre.

O que costuma entrar:

- como o time obtém configuração e credenciais nos ambientes (Consul, Vault), sem pôr nenhum valor;
- a lib interna que o time já usa para eventos, evidência ou relatório, e quando usá-la (o agente segue a ferramenta que o projeto já tem, T-20);
- nomes de módulos, pacotes e onde fica cada tipo de teste, quando fogem do padrão;
- massa de teste do ambiente integrado que o time não pode criar e precisa reaproveitar, com o motivo.

Escreva como regra, curta e verificável. Exemplo, de um domínio qualquer:

```markdown
## Configuração nos ambientes

- R-01: os testes do `-api-test` leem a URL e as credenciais do Vault pelo `VaultTemplate` do módulo `infra-testes`. Nunca escreva credencial em `application-*.yml`.

## Eventos

- R-02: para publicar e consumir eventos nos testes do ambiente integrado, use a lib `eventos-teste` do time, e não o `EventStreamTestSupport` do kit.
```

**Quando a mesma regra aparece em dois ou mais repositórios**, ela vira candidata a pack interno (o complemento interno, [00, lacunas](00-levar-para-a-empresa.md#o-que-ainda-não-existe-lacunas-conhecidas)). Anote no registro do piloto.

## 4. Exceções aos inegociáveis: `.qa/local/excecoes.md`

Os itens **[INEGOCIÁVEL]** do núcleo não se relaxam por regra do time nem por pedido na conversa. A única saída é uma exceção registrada, com aprovador e validade:

```markdown
| ID | Regra | Motivo | Escopo | Aprovador | Validade |
|---|---|---|---|---|---|
| EXC-1 | Sem espera fixa (T-14) | O simulador do parceiro não expõe o estado do processamento; até ele expor, o teste espera 2 s antes de consultar | `ConciliacaoParceiroTest` | Tech lead | 31/03/2027 |
```

No código, marque a linha do achado (ou a anterior) com o ID:

```java
Thread.sleep(2_000); // qa-excecao: EXC-1
```

- O `qa:lint-testes` aceita a ocorrência **só** se o ID existir na tabela. ID inventado continua ERRO.
- O agente cita a exceção pelo ID e não a estende para outros casos.
- **Exceção vence.** Revise a tabela a cada sprint e remova o que já não vale.

## 5. O mapa do sistema acompanha o código

Mudou endpoint, tópico, entidade ou estado? O `.qa/system-map/component.yaml` muda **no mesmo MR**. Peça ao agente (`/qa-mapa-sistema`) para atualizar a partir do diff. O job `qa:mapa-sistema` acusa quando o código muda e o mapa não (MAPA-008).

## Registrar o que acontece no piloto

O piloto existe para calibrar o framework. Cada time anota, num lugar só (uma página do Confluence ou um arquivo `piloto.md` no repositório do framework), o que aconteceu. Uma linha por ocorrência:

| Data | Repositório | Etapa ou gate | O que aconteceu | Esperado | Gravidade |
|---|---|---|---|---|---|
| | | `qa-planejar` | O agente não viu o outro componente que escreve na mesma tabela | Risco de concorrência apontado | Alta |

O que mais vale registrar:

- **O agente desobedeceu ao framework:** escreveu teste sem plano aprovado, usou espera fixa, fez asserção parcial, inventou ID de regra. Guarde o pedido e a resposta.
- **A skill não apareceu ou não rodou** no Copilot (versão do plugin, política da organização).
- **Gate que travou sem motivo** (falso positivo do lint, do `qa:plano-aprovado`, do `qa:mapa-sistema`) **ou que deixou passar** o que devia travar.
- **Custo:** quantos créditos cada etapa gastou, com qual modelo, e se a etapa foi feita numa conversa nova ([guia rápido](00-guia-rapido.md#gastar-menos-créditos-no-copilot)).
- **Lacuna de pack:** a convenção interna que precisou ir para `.qa/local/regras.md`.
- **Rede e infra:** imagem, Maven ou Gradle bloqueados, e a saída que funcionou.
- **Tempo:** quanto levou cada etapa do ciclo, para comparar com o antes.
- **Mutação:** o score das histórias, para calibrar o limite do `qa:mutacao` (hoje ele só avisa).

Essas anotações alimentam as métricas do piloto (briefing, seção 14: defeitos escapados, histórias entregues com testes, distribuição por camada, flakiness no ambiente integrado) e a próxima versão do framework.

## 6. Do lado do mantenedor: publicar uma versão nova

No repositório do framework:

1. Mude a fonte em `framework/` ou `adapters/`, nunca em `dist/`.
2. Gere o `dist/`: `java tools/qa-build/QaBuild.java`. O CI do framework roda `--verificar` e falha se o `dist/` ficar desatualizado.
3. Suba `framework/VERSAO` e as referências de versão (os `metadata` das skills e dos packs, o `versoes-conhecidas` do pack `qa-kit` quando o qa-kit mudar, e o `QA_FRAMEWORK_REF` e o cabeçalho dos três templates em `framework/ci/`), e escreva a seção nova do `CHANGELOG.md`. O catálogo de versões e a `version` dos plugins são do qa-kit, e sobem lá.
4. MR, pipeline verde, merge e a tag `vX.Y.Z`. As tags são protegidas: só mantenedores criam.
5. Avise os times. O `qa-framework:check` de cada um passa a avisar que há versão nova.

**Antes da 1.0.0 oficial**, o primeiro passo é outro: revisar com o mantenedor os nomes provisórios (lastro-qa, qa-kit, grupo Maven `qa.kit`, catálogo e pack; tabela em [perfis-e-packs](../referencia/perfis-e-packs.md#nomes-provisórios)) e confirmar que o piloto com um time real terminou ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

Qual número subir ([ADR-0004](../adr/0004-distribuicao-e-sincronizacao-gitlab.md)). **Até a 1.0.0 oficial, toda versão é uma RC** (`1.0.0-rc.N`, tag `v1.0.0-rc.N`): a tabela vale como classificação de cada item do CHANGELOG, e uma quebra entra na RC seguinte com nota de migração ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

| Mudança | Versão |
|---|---|
| Muda um inegociável, remove ou renomeia uma skill ou um caminho, ou quebra o que o QaSync grava no repositório do time | **Major** (`2.0.0`), com nota de migração |
| Nova skill, pack ou regra, sem quebrar nada | **Minor** (`1.1.0`) |
| Correção de texto, exemplo ou bug | **Patch** (`1.0.1`) |
