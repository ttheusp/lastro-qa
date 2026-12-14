# 07. Manter, personalizar e atualizar

## 1. Os três comandos do dia a dia

Rode da raiz do repositório do time. A CLI já está lá, em `.qa/bin/`.

| Comando | O que faz | Grava? |
|---|---|---|
| `java .qa/bin/QaSync.java check` | Confere se os arquivos do framework estão iguais ao lock e na versão do manifesto. Avisa quando há versão mais nova. Rode antes do push: o framework não traz gate de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)) | Não |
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
4. Se o `.gitlab-ci.yml` ainda inclui o template de CI do framework (versões até a 1.0.0-rc.3), veja [Sair dos templates de CI](#sair-dos-templates-de-ci).

**O `update` recusou e listou conflitos?** Alguém editou um arquivo do framework à mão. Escolha:

- **A edição era uma convenção do time:** mova o conteúdo para `.qa/local/regras.md` (item 3) e rode `update --forcar`. A versão do framework volta para o arquivo.
- **A edição corrigia um erro do framework:** registre no piloto ([abaixo](#registrar-o-que-acontece-no-piloto)), para a correção entrar numa versão. Até lá, mantenha a edição e não rode `update --forcar`.

**O que o `update` nunca toca:** `.qa/local/`, o texto fora dos marcadores `qa-framework:begin`/`end` do `AGENTS.md`, o build do componente (`build.gradle.kts`, `settings.gradle.kts`, `src/`), o `.qa/system-map/`, o `qa/historias/` e o `qa/contexto.md`.

**O que o `update` apaga:** arquivo gerenciado que saiu da versão nova (por exemplo, uma skill removida), se ele estiver igual ao lock. Se alguém o editou, vira conflito.

### Migrar da 1.0.0-rc.1 para a 1.0.0-rc.2

Só interessa a um repositório que tinha o kit ou o perfil da rc.1. Na rc.2 o framework não instala mais `.qa/kit/`, `.qa/build-logic/` nem `.qa/qa.versions.toml`, não tem os jobs de lint, contratos, testes e mutação, e recusa `--perfil`, `--sem-kit`, `--componente` e `--pacote`. Copie o `QaSync.java` da rc.2 para `.qa/bin/` **antes** do `update` (o da rc.1 apagaria `.qa/kit/`; se acontecer, `git checkout -- .qa/kit` recupera). O `update` da rc.2 não apaga essas pastas: tira-as do lock e avisa. Elas passam a ser do time, que mantém como está ou troca pelo **qa-kit** (projeto à parte, ver o `README.md` dele) ou por suporte próprio, como o da [aplicação de referência](../../reference-app/apoio-de-teste/src/main/java/com/example/payments/apoio). Quem contava com os jobs que saíram precisa criar os seus no pipeline, ou eles somem sem nenhum erro.

### Sair dos templates de CI

Os templates de `framework/ci/` saíram do framework ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). Um `include:` que aponta para uma tag nova falha. No mesmo MR do `update`, tire do `.gitlab-ci.yml`:

- a entrada do `include:` com `file: '/framework/ci/...'`;
- as variáveis `QA_FRAMEWORK_REPO`, `QA_FRAMEWORK_REF`, `QA_FRAMEWORK_DIR` e as outras do template (`QA_SYSTEM_MAP_PATHS`, `QA_COMPONENT_DIRS`, `QA_STORIES_DIR`, `QA_PLANO_NA_BRANCH_DE_DESTINO`);
- as sobrescritas dos jobs `qa-framework:check`, `qa:mapa-sistema` e `qa:plano-aprovado` (por exemplo, `allow_failure`);
- os jobs que estendiam `.qa-api-test-disparo`, `.qa-e2e-calcular` ou `.qa-e2e-disparo`. Troque-os por jobs do time ([04, item 4](04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat)).

As mesmas verificações passam a rodar na máquina ([05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)). Os templates do qa-kit, se o time os usa, não mudam.

**Trocar a fonte do framework** (por exemplo, de uma pasta local para a URL do GitLab da empresa): edite `fonte.publico=` no `.qa/qa-framework.properties` e rode `java .qa/bin/QaSync.java check`.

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
- **Tirar do `check` um teste que expõe defeito (T-28)** exige uma linha aqui, aprovada por uma pessoa: [06](06-ciclo-da-historia.md#teste-que-expõe-um-defeito-t-28). O agente propõe a linha, mas só a grava depois do "sim".
- **Exceção vence.** Revise a tabela a cada sprint e remova o que já não vale.

## 5. O mapa do sistema acompanha o código

Mudou endpoint, tópico, entidade ou estado? O `.qa/system-map/component.yaml` muda **no mesmo MR**. Peça ao agente (`/qa-mapa-sistema`) para atualizar a partir do diff. A verificação do mapa na máquina acusa quando o código muda e o mapa não (MAPA-008, [05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional)).

## Registrar o que acontece no piloto

O piloto existe para calibrar o framework. Cada time anota, num lugar só (uma página do Confluence ou um arquivo `piloto.md` no repositório do framework), o que aconteceu. Uma linha por ocorrência:

| Data | Repositório | Etapa ou verificação | O que aconteceu | Esperado | Gravidade |
|---|---|---|---|---|---|
| | | `qa-planejar` | O agente não viu o outro componente que escreve na mesma tabela | Risco de concorrência apontado | Alta |

O que mais vale registrar:

- **O agente desobedeceu ao framework:** escreveu teste sem plano aprovado, usou espera fixa, fez asserção parcial, inventou ID de regra. Guarde o pedido e a resposta.
- **A skill não apareceu ou não rodou** no Copilot (versão do plugin, política da organização).
- **Verificação que travou sem motivo** (falso positivo do lint do qa-kit, do `gate-plano`, do `system-map validate`) **ou que deixou passar** o que devia travar.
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
3. Suba `framework/VERSAO` e as referências de versão (os `metadata` das skills e dos packs, o `versoes-conhecidas` do pack `qa-kit` quando o qa-kit mudar), e escreva a seção nova do `CHANGELOG.md`. O catálogo de versões e a `version` dos plugins são do qa-kit, e sobem lá.
4. MR, pipeline verde, merge e a tag `vX.Y.Z`. As tags são protegidas: só mantenedores criam.
5. Avise os times. O `QaSync check` de cada um passa a avisar que há versão nova.

**Antes da 1.0.0 oficial**, o primeiro passo é outro: revisar com o mantenedor os nomes provisórios (lastro-qa, qa-kit, grupo Maven `qa.kit`, catálogo e pack; tabela em [perfis-e-packs](../referencia/perfis-e-packs.md#nomes-provisórios)) e confirmar que o piloto com um time real terminou ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

Qual número subir ([ADR-0004](../adr/0004-distribuicao-e-sincronizacao-gitlab.md)). **Até a 1.0.0 oficial, toda versão é uma RC** (`1.0.0-rc.N`, tag `v1.0.0-rc.N`): a tabela vale como classificação de cada item do CHANGELOG, e uma quebra entra na RC seguinte com nota de migração ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

| Mudança | Versão |
|---|---|
| Muda um inegociável, remove ou renomeia uma skill ou um caminho, ou quebra o que o QaSync grava no repositório do time | **Major** (`2.0.0`), com nota de migração |
| Nova skill, pack ou regra, sem quebrar nada | **Minor** (`1.1.0`) |
| Correção de texto, exemplo ou bug | **Patch** (`1.0.1`) |
