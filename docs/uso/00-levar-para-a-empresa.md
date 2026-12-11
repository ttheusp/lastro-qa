# 00. Levar o framework para a empresa

O framework precisa morar num projeto do **GitLab da empresa**. De lá:

- o `QaSync` instala e atualiza os repositórios dos times, clonando a tag da versão;
- os templates de CI são incluídos pelos pipelines;
- os jobs clonam as ferramentas (`tools/`).

Este guia mostra o que levar, como chegar lá e o que conferir na rede antes do primeiro time.

## 1. O que levar

**O repositório inteiro, na tag `v1.0.0-rc.2`** (como referência, a `arquivo/v1.0.0` tinha cerca de 1.100 arquivos e 6,6 MB descompactados; o histórico inteiro, num `git bundle`, 1,3 MB. A `arquivo/v2.0.0` tem menos arquivos, porque quatro skills viraram uma e a evidência saiu do `dist/`). Não monte um pacote só com uma parte, porque cada peça é usada por alguém:

| Pasta | Quem usa |
|---|---|
| `dist/` | O `QaSync` dos times, que lê daqui o que instala |
| `tools/` | Os jobs de CI dos times: mapa do sistema e gate do plano (o lint e os contratos são do qa-kit) |
| `framework/ci/` | O `include:` dos pipelines dos times |
| `framework/`, `adapters/` | A fonte, se o framework for mantido dentro da empresa depois do piloto |
| `reference-app/`, `benchmark/`, `docs/` | Exemplo canônico, validação das skills e documentação. O pipeline do próprio framework usa a `reference-app` |

**O qa-kit é outro repositório** ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md)): ele não está nesta tag e se hospeda do mesmo jeito, num projeto à parte (por exemplo `<grupo>/qa-kit`). O framework funciona sem ele; os times que o adotam precisam dele e dos artefatos `qa.kit:qa-kit-*` num repositório que o build deles alcance. Até a empresa definir o repositório de artefatos, o artefato só existe no `mavenLocal` de quem o publica ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).

**Cuidados antes de hospedar em qualquer lugar fora da empresa:**

- **Contexto interno:** este repositório não tem nada interno (regra 2.8 do briefing). Convenções e libs da empresa entram pelo complemento interno ou por `.qa/local/`, nunca aqui.
- **Política de segurança:** confirme com a segurança da informação qual caminho de entrada de código externo é permitido. O framework não decide isso.

## 2. Onde hospedar e como fazer chegar

**Destino:** um projeto no GitLab da empresa, por exemplo `<grupo>/qa-framework`, com visibilidade **interna**. Todos da empresa leem, e só os mantenedores escrevem.

**Origem:** o repositório público do framework no GitHub (`https://github.com/ttheusp/lastro-qa.git`). Ninguém precisa de login no GitHub: o código é aberto.

**Como o conteúdo chega lá:**

| Opção | Como | A favor | Contra |
|---|---|---|---|
| **A. Importação pelo GitLab (recomendada)** | No GitLab da empresa, *New project > Import project > Repository by URL*, com a URL pública | Vai **de servidor para servidor**: a máquina do dev não precisa alcançar o GitHub. Leva histórico e tags. Sem token | Depende de o GitLab da empresa alcançar o github.com e de a importação por URL estar habilitada pelos admins |
| B. Clone e push | Numa máquina que alcança o GitHub e o GitLab: `git clone` do público e `git push` para o GitLab | Simples, e serve também para as atualizações | Exige acesso ao github.com a partir da máquina |
| C. Arquivo `git bundle` | Numa máquina fora da empresa: `git clone` do público e `git bundle create qa-framework.bundle --all`. O arquivo vai por um canal de arquivos permitido pela empresa. Lá: `git clone qa-framework.bundle` e `git push` | Não depende de acesso à internet a partir da empresa | Depende de um canal de arquivos permitido |

**Recomendação: A.** Se a importação por URL estiver desligada, peça aos admins do GitLab ou use C.

### Passo a passo da opção A

1. No GitLab da empresa, *New project > Import project > Repository by URL*:
   - **URL:** `https://github.com/ttheusp/lastro-qa.git`;
   - **Username** e **Password:** em branco (o repositório é público);
   - **Projeto:** `<grupo>/qa-framework`, com visibilidade **Internal**.
2. Confira em *Code > Tags* que a `v1.0.0-rc.2` chegou.

### Versões novas

A importação é única. Para as próximas versões, escolha uma destas:

- **Espelhamento:** o *pull mirroring* do GitLab traz as atualizações do GitHub sozinho. Ele depende do plano da instância (é recurso pago), então confirme com os admins.
- **Repetir o caminho B ou C** para cada versão: `git fetch` do público com as tags e `git push --tags` para o GitLab.

**Espelho criado antes da 1.0.0-rc.1:** o `git push --tags` não apaga tags. Se o GitLab da empresa ainda tem `v1.0.0` e `v2.0.0`, apague-as lá (*Code > Tags*), senão o `check` dos times na 1.0.0-rc.1 avisa de uma "versão 2.0.0" que foi arquivada ([ADR-0024](../adr/0024-versionamento-antes-da-1-0.md)).
- **Manter dentro da empresa:** o projeto do GitLab passa a ser a fonte, e as melhorias do time voltam para o público por contribuição, quando não tiverem nada interno.

## 3. Configurar o projeto no GitLab

| O quê | Onde | Por quê |
|---|---|---|
| Visibilidade **Internal** | *Settings > General > Visibility* | Os devs e os pipelines dos times leem o projeto |
| **Liberar o token de CI** dos projetos do piloto | *Settings > CI/CD > Job token permissions*: adicione o grupo (ou os projetos) dos componentes do piloto | Os jobs `qa-framework:check`, `qa:mapa-sistema` e `qa:plano-aprovado` clonam o framework com o `CI_JOB_TOKEN` do pipeline do componente. Sem essa liberação, o clone falha com 403/404 |
| **Proteger as tags `v*`** | *Settings > Repository > Protected tags* | Só os mantenedores criam versão. Os times instalam por tag |
| Variáveis do repositório Maven (se a rede pedir, veja o item 4) | *Settings > CI/CD > Variables* **do grupo** dos componentes: `ORG_GRADLE_PROJECT_qaMavenUrl` e, se houver login, `ORG_GRADLE_PROJECT_qaMavenUsuario` e `ORG_GRADLE_PROJECT_qaMavenSenha` (mascarada) | Os builds das ferramentas do framework (e o do qa-kit, se a empresa o usa) usam esse repositório no lugar do Maven Central, sem editar arquivo nenhum |

O primeiro push dispara o pipeline do próprio framework (`.gitlab-ci.yml` da raiz):

- testes das ferramentas;
- `dist/` atualizado;
- pipeline de exemplo da `reference-app` (só os gates do framework: o CI do qa-kit, num projeto à parte, roda o kit com Docker).

Se ele falhar por rede (imagem, Maven, Gradle), o problema aparece aqui antes de chegar aos times. Use-o como teste da rede do CI.

## 4. Conferir a rede da empresa

O framework baixa dependências de três lugares: o Maven Central, a distribuição do Gradle e imagens Docker. Nada vem do Gradle Plugin Portal. Se algum deles estiver bloqueado, cada um tem uma saída que **não exige editar arquivos gerenciados**:

| O que baixa | Quem usa | Se a empresa bloquear |
|---|---|---|
| **Maven Central** (`repo.maven.apache.org`) | As ferramentas do framework e, no projeto do time, as dependências do qa-kit | Aponte para o repositório da empresa (Nexus, Artifactory): `qaMavenUrl` no `~/.gradle/gradle.properties` do dev e `ORG_GRADLE_PROJECT_qaMavenUrl` no CI (exemplo abaixo) |
| **Distribuição do Gradle** (`services.gradle.org`) | O `./gradlew` do componente, das ferramentas e do qa-kit | Troque `distributionUrl` em `gradle/wrapper/gradle-wrapper.properties`. No componente, esse arquivo é do time. No projeto do framework, ajuste em `tools/gradle/wrapper/` (vale para todos os times) |
| **Imagens Docker**: `postgres:17.12` e `apache/kafka:4.4.0` (Docker Hub), `ghcr.io/shopify/toxiproxy:2.12.0` (só no teste de falha de rede) | Os testes integrados com Testcontainers | Prefixo do registry interno para as imagens do Docker Hub: `hub.image.name.prefix=<registry-interno>/` no `~/.testcontainers.properties`, ou a variável `TESTCONTAINERS_HUB_IMAGE_NAME_PREFIX` no CI. Imagem a imagem: `-Pqa.infra.postgresql.image=...`, `-Pqa.infra.kafka.image=...`, `-Pqa.infra.toxiproxy.image=...` |
| **Imagens do CI**: `eclipse-temurin:21-jdk` e `docker:27-dind` | Os templates de CI | `QA_JDK_IMAGE` aponta para a imagem de JDK 21 da empresa. Se o runner montar o socket do Docker, sobrescreva `DOCKER_HOST` e o `services` do job `qa:testes` (que é do template de CI do qa-kit) |

Exemplo de `~/.gradle/gradle.properties` (na pasta do usuário, **nunca no repositório**):

```properties
qaMavenUrl=https://<repositorio-maven-da-empresa>/<caminho-do-proxy-do-maven-central>/
# Só se o repositório pedir login:
# qaMavenUsuario=<usuario>
# qaMavenSenha=<token>
```

**Teste rápido na máquina da empresa** (prova o Git, o JDK e a CLI do framework, sem Docker):

```powershell
git clone -c core.longpaths=true --depth 1 --branch v1.0.0-rc.2 https://<gitlab-da-empresa>/<grupo>/qa-framework.git qa-framework
```

```powershell
mkdir teste-qa; cd teste-qa
```

```powershell
java ..\qa-framework\tools\qa-sync\QaSync.java init --fonte https://<gitlab-da-empresa>/<grupo>/qa-framework.git --versao 1.0.0-rc.2 --alvos copilot --packs java-spring,rest-api
```

```powershell
java .qa\bin\QaSync.java check
```

Se a empresa adota o **qa-kit** (projeto à parte, com o repositório dele), acrescente o teste do Gradle e do Maven: clone o qa-kit na tag dele e rode `.\gradlew.bat publishToMavenLocal` na raiz (comando do `README.md` do qa-kit; ele baixa a distribuição do Gradle e as dependências, e publica `qa.kit:qa-kit-*` no `mavenLocal`).

`qa-framework ... sem drift` no `check` (e `BUILD SUCCESSFUL` no qa-kit, se for o caso) quer dizer que a máquina está pronta. Apague a pasta `teste-qa` depois.

## 5. Máquina do dev

| Item | Obrigatório? | Observação |
|---|---|---|
| JDK 21 | Sim | Roda o `QaSync` e o build |
| Git com acesso ao GitLab da empresa | Sim | O `QaSync` clona o framework com as credenciais que o dev já usa |
| IntelliJ com o plugin do GitHub Copilot, em **modo agente** | Sim | Confirmado em 02/12/2026: o plugin da empresa lê o `AGENTS.md` e as skills |
| Docker | Não | Sem Docker, os testes integrados usam embedded automaticamente **se o projeto usa o qa-kit**; sem ele, rodam só no CI ([05](05-testes-locais.md)) |
| MCP do Jira (Atlassian Rovo) | Não | Lê a história direto do Jira. Sem ele, o dev cola a história no chat. No IntelliJ, a configuração é de cada usuário, em *Settings > Tools > GitHub Copilot > MCP* (a sua já funciona, confirmada em 02/12/2026) |

## 6. Checklist antes do primeiro time

- [ ] Projeto `<grupo>/qa-framework` no GitLab, interno, com a tag `v1.0.0-rc.2` protegida.
- [ ] Token de CI liberado para o grupo dos componentes do piloto.
- [ ] Pipeline do próprio framework verde, ou com as falhas de rede entendidas.
- [ ] Teste rápido do item 4 verde numa máquina da empresa.
- [ ] Decidido o repositório Maven (Central ou proxy) e, se for proxy, as variáveis no grupo.
- [ ] Decidido o registry das imagens Docker do CI.

## O que ainda não existe (lacunas conhecidas)

- **Complemento interno (overlay, [ADR-0005](../adr/0005-complemento-interno-overlay.md)):**
  - o `QaSync` já sabe compor um segundo repositório com packs internos (`--fonte-interna`);
  - **não existem** ainda o gerador do overlay nem a skill de mantenedor que cria um pack a partir de uma lib interna.

  **Para começar o piloto, não precisa dele.** Registre as convenções internas (Consul, Vault, `<lib-kafka-interna>`, a ferramenta de evidência ou de relatório que o time já usa) em `.qa/local/regras.md` de cada repositório ([07](07-manter-e-atualizar.md)). Quando a mesma regra se repetir em dois ou mais repositórios, ela vira um pack interno.
- **Configuração de MCP pelo `QaSync`** (`mcp=sim` no ADR-0006): não foi implementada. A configuração continua manual.
- **Templates de CI e `QaSync` com fonte git:** escritos e testados localmente, **nunca rodados num GitLab real**. O piloto é o primeiro teste.
