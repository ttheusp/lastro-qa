# 08. Problemas comuns

Procure pela mensagem ou pelo sintoma. Se não estiver aqui, registre no piloto ([07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto)).

## Instalação (`QaSync`)

| Mensagem ou sintoma | Causa | O que fazer |
|---|---|---|
| `Filename too long` no `git clone` ou no `init` | No Windows, a pasta + o caminho mais fundo do repositório (185 caracteres) passam de 260 | Uma vez na máquina: `git config --global core.longpaths true`. Ou clone numa pasta curta, como `C:
epos` |
| `git clone ... falhou` | Sem acesso ao projeto do framework, ou a tag não existe | Confira que você clona o framework com o Git (`git clone` da URL). Confira a tag em *Code > Tags*. A `--versao 1.0.0-rc.4` busca a tag `v1.0.0-rc.4` |
| `fonte não encontrada` | `--fonte` com uma pasta que não existe | Use a URL do GitLab ([01, item 2](01-primeiro-uso.md#2-instalar)) |
| `a fonte ... está na versão X, e o manifesto pede Y` | `--fonte` aponta para uma pasta local em outra versão | Use a URL do GitLab. Ela clona a tag certa |
| `packs incompletos no manifesto: ...` | Um pack precisa de outro (por exemplo, `kafka` precisa de `rest-api`) | Acrescente o que a mensagem pede ([01, packs](01-primeiro-uso.md#1-escolher-alvos-e-packs)) |
| `pack desconhecido`, `alvo desconhecido`, `extra desconhecido` | Nome digitado errado | A mensagem lista os valores válidos |
| `a opção --perfil saiu na 1.0.0-rc.2` (ou `--sem-kit`, `--componente`, `--pacote`) | O `QaSync` não cria mais o esqueleto de build nem instala o kit | Tire a opção do comando. O build é do time ([03](03-componente-novo.md#1-criar-o-repositório-build-do-time--framework)) |
| `.qa/qa-framework.properties já existe. Use update.` | O framework já está instalado | `java .qa/bin/QaSync.java update` ([07](07-manter-e-atualizar.md)) |
| AVISO `.qa/kit, .qa/build-logic, .qa/qa.versions.toml não são gerenciados` depois do `update` | O repositório veio da 1.0.0-rc.1: o `QaSync` não apaga essas pastas, só as tira do lock | Siga a [migração](07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2). O aviso some quando você apagar as pastas |
| `update` recusa e lista conflitos | Arquivo do framework editado à mão | [07, item 2](07-manter-e-atualizar.md#2-atualizar-para-uma-versão-nova-do-framework) |
| Acentos trocados por símbolos na saída, no Git Bash | Só a exibição do terminal | Nada: os arquivos gravados estão em UTF-8. No PowerShell a saída sai certa |

## Copilot e skills

| Sintoma | O que fazer |
|---|---|
| A pergunta de sanidade não cita o qa-framework | Confira que o chat está em **modo agente** e que o `AGENTS.md` está na raiz do repositório aberto. Se o plugin for antigo, use o modo de compatibilidade ([01, item 3](01-primeiro-uso.md#3-conferir-na-ide)) |
| `/qa-` não lista as skills | No IntelliJ, ligue as Agent Skills nas configurações do plugin; em plano Business ou Enterprise, o administrador precisa liberar os recursos em preview ([guia rápido](00-guia-rapido.md#ligar-as-agent-skills-no-copilot-do-intellij)). Enquanto isso, peça em linguagem natural ("planeje os testes da PROJ-123 seguindo `.github/skills/qa-planejar/SKILL.md`") |
| A conversa ficou lenta, repetitiva ou o agente "esqueceu" o plano | Conversa longa demais: a cada passo o modelo relê todo o histórico | Abra uma conversa nova e aponte o arquivo da história ([guia rápido](00-guia-rapido.md#conversas-uma-por-etapa)) |
| O agente escreveu teste sem plano aprovado, ou com espera fixa | Responda "siga o qa-framework: N-01" (ou a regra). Registre no piloto: é o dado mais importante dele |
| O agente não leu a história do Jira | Sem o MCP do Jira, cole a história na mensagem. Com o MCP, confira a conexão em *Settings > Tools > GitHub Copilot > MCP* |
| Workspace com vários repositórios e o agente usa o `AGENTS.md` errado | Abra o chat a partir de um arquivo do repositório certo, ou diga o repositório na mensagem |

## Build e testes na máquina

| Mensagem ou sintoma | Causa | O que fazer |
|---|---|---|
| `Could not resolve ...` ou timeout em `repo.maven.apache.org` | Maven Central bloqueado | `qaMavenUrl` no `~/.gradle/gradle.properties` ([00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa)) |
| O `gradlew` não baixa o Gradle (`services.gradle.org`) | Distribuição do Gradle bloqueada | Troque `distributionUrl` em `gradle/wrapper/gradle-wrapper.properties` |
| Build vermelho por um teste que expõe um defeito do código | O teste está certo e o código contraria a regra ou o contrato aprovados | **Não tire o teste do `check`** (T-28): nem tag excluída, nem `@Disabled`, nem `assumeTrue`. Reporte o defeito. Se o time decidir adiar a correção, registre uma exceção aprovada por uma pessoa em `.qa/local/excecoes.md` ([06](06-ciclo-da-historia.md#teste-que-expõe-um-defeito-t-28)) |
| Sem Docker na máquina | Não há Docker, ou ele não está rodando | Nada a fazer: o suporte do projeto usa o embedded sozinho (modo `auto`), com aviso no console. O que o embedded não reproduz fica pulado e roda no CI ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)) |
| Testcontainers não acha Docker, ou os testes integrados aparecem pulados | Sem Docker, e o suporte do projeto não tem modo embedded (ou o teste só roda com Docker) | Suba o Docker, ou veja o modo embedded em [05](05-testes-locais.md#2-a-infra-dos-testes-integrados). No CI, falta de Docker tem de ser erro |
| O PostgreSQL embedded não sobe no Windows | Falta o Visual C++ Redistributable | Peça a instalação, ou rode com Docker |
| Falha ao baixar `postgres` ou `apache/kafka` | Docker Hub bloqueado | `hub.image.name.prefix` no `~/.testcontainers.properties` ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)) |
| (qa-kit, opcional) Teste pulado com "requer Docker" | `@RequiresDocker` no modo embedded | Esperado. Ele roda no CI ou com Docker |
| Passa na infra embarcada e falha em containers | Diferença entre a infra embarcada e a real | Vale o resultado dos containers. Veja as divergências do pack |
| `AmbienteConfiguradoTest` falha em uat | Falta a variável do ambiente (`UAT_API_BASE_URL`...) | Defina na sessão ou no CI ([04](04-projeto-de-teste-do-ambiente-integrado.md#2-rodar-na-máquina-ambiente-local)) |
| (qa-kit, opcional) O plugin `qa.java-conventions` falha ao criar `integrationTest` | O módulo já tem esse source set, de outro plugin | [02, item 3](02-componente-existente.md#3-ligar-o-qa-kit-e-as-convenções-opcional-em-níveis) |
| (qa-kit, opcional) `Could not resolve qa.kit:qa-kit-...` ou plugin `qa.java-conventions`/`qa.spring-service` não encontrado | O qa-kit não está publicado na máquina, ou o `mavenLocal` não está no `settings.gradle.kts` | No repositório do qa-kit, `.\gradlew.bat publishToMavenLocal`. Confira o `mavenLocal` no `settings.gradle.kts`: no `dependencyResolutionManagement` restrito ao grupo `qa.kit`; no `pluginManagement`, aos grupos `qa.*` (`includeGroupByRegex("qa\\..*")`), porque o marcador do plugin não fica no grupo `qa.kit` ([02, nível 1](02-componente-existente.md#nível-1-as-dependências-do-qa-kit)) |
| Testes TestNG param de rodar depois do nível 2 | As convenções põem os testes na JUnit Platform | Volte o módulo para o nível 1 |
| `mutacaoAlterada`: `git ... falhou` | A base `origin/main` não existe no clone | `git fetch origin main`, ou `-Pqa.mutacao.base=<branch>` |
| PIT: `did not pass without mutation` | Algum teste está falhando | Rode `.\gradlew.bat check` e corrija. Teste instável vai para a quarentena ([05](05-testes-locais.md#5-quarentena)) |
| `FileSystemException` ou "arquivo em uso" no Windows | O OneDrive (ou o antivírus) travou o arquivo | Repita o comando. Melhor: mantenha os repositórios fora de pastas sincronizadas pelo OneDrive |

## CI e verificações

O framework não traz jobs de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). As linhas `qa:*` abaixo são dos jobs do template do **qa-kit**, para quem o adota.

| Job ou sintoma | Causa | O que fazer |
|---|---|---|
| `include` de `/framework/ci/...` falha depois de atualizar o framework | Os templates de CI saíram do framework ([ADR-0026](../adr/0026-sem-templates-de-ci.md)) | Tire o `include:` do framework e as variáveis `QA_FRAMEWORK_*` do `.gitlab-ci.yml` ([07](07-manter-e-atualizar.md#sair-dos-templates-de-ci)) |
| `QaSync check` acusa drift | Arquivo do framework editado à mão, ou versão do manifesto diferente da do lock | A saída mostra qual arquivo. Rode `update` ou mova a mudança para `.qa/local/` |
| `qa:lint-testes` (job do template do qa-kit, opcional) com ERRO | Proibição da seção 6.9 no teste (`Thread.sleep`, asserção que sempre passa, `@Disabled` sem motivo...) | Corrija. Se for desvio consciente, registre a exceção ([07, item 4](07-manter-e-atualizar.md#4-exceções-aos-inegociáveis-qalocalexcecoesmd)) |
| `qa:lint-testes` acusa `qa-excecao: EXC-n` | O ID não está na tabela de `.qa/local/excecoes.md` | Registre a exceção na tabela, com aprovador e validade |
| `gate-plano` falha | Há teste com `@Tag("<CHAVE>")` e não há `qa/historias/<CHAVE>.md` (nem `qa/historias/<CHAVE>/plano.md`, nem diagnóstico que liste a chave) com `status: aprovado` e a aprovação registrada. A mensagem ainda cita só o caminho antigo `plano.md` | Aprove o plano na conversa com o agente ([06](06-ciclo-da-historia.md#a-aprovação-do-plano-a1-e-a2)) |
| `gate-plano` acusa uma "história" que não é história | Ele trata como história **toda** tag no formato `ABC-123` (letras, hífen, números). Chaves de caso do Zephyr no formato `ABC-T123` são ignoradas | Não use tag nesse formato para outra coisa; se precisar, registre no piloto ([referência](../referencia/ferramentas.md#toolsevidence-gate-plano)) |
| O job de testes do time falha dizendo que exige containers (`CI=true`) | No CI, o suporte força Testcontainers e não cai para o embedded | O runner precisa de Docker: `docker:dind` ou o socket do runner (`DOCKER_HOST`). Não tire o `CI=true` para "passar" ([05](05-testes-locais.md#2-a-infra-dos-testes-integrados)) |
| `qa:testes` (template do qa-kit, opcional): `CI=true exige Testcontainers` | O runner não tem Docker-in-Docker | Peça um runner com `docker:dind`, ou use o socket do Docker do runner (`DOCKER_HOST`) |
| `system-map validate` com MAPA-008 | O código mudou endpoint, tópico ou entidade e o mapa não | Atualize o `component.yaml` no mesmo MR (`/qa-mapa-sistema`) |
| `qa:compat-contratos` (template do qa-kit, opcional) falha | Mudança incompatível no OpenAPI ou no JSON Schema em relação à última tag | Torne a mudança compatível, ou combine uma versão nova do contrato com os consumidores |
| Disparo do `-api-test` falha | Quem dispara não pode rodar pipeline no projeto de teste, ou o nome em `trigger.project` está errado | [04, item 4](04-projeto-de-teste-do-ambiente-integrado.md#4-ci-rodar-depois-do-deploy-em-uat) |
