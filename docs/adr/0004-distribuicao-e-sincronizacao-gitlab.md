# 0004 – Distribuição e sincronização pelo GitLab

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 8.5, 8.6 e D4

## Contexto

- O repositório do framework fica no GitLab corporativo. As customizações gerenciadas pela organização no GitHub.com não se aplicam (8.5).
- **Restrição confirmada pelo mantenedor:** não há publicação de artefatos (Nexus, Artifactory, Package Registry). Tudo chega como **arquivo no repositório**.
- Os devs usam IntelliJ (maioria) e VS Code, muitos sem admin. Todos têm JDK e git. Node e Python não são garantidos.
- Os arquivos precisam cair em caminhos fixos (`AGENTS.md`, `.github/…`, `.claude/…`), e alguns são compartilhados com o time (ADR-0002).

## Opções

1. **Template de projeto do GitLab:** só ajuda na criação. Não atualiza os repositórios existentes.
2. **Submódulo ou subtree:** o submódulo não põe arquivos em `AGENTS.md` nem em `.github/` sem symlinks, que são frágeis no Windows. O subtree polui o histórico. Os dois são pouco familiares para os devs.
3. **Pacote ou artefato:** descartado pela restrição.
4. **Marketplaces de plugins dos agentes:** existem no Claude Code (qualquer URL git), no VS Code (preview) e no Codex. Mas o suporte no JetBrains não foi confirmado, a autenticação no GitLab privado não está documentada no VS Code e eles não carregam o kit nem o template de CI.
5. **CLI de sincronização versionada + check no CI.**

## Decisão

**Opção 5.**

**Versionamento do framework:** tags `vX.Y.Z` no repositório do framework.

| Mudança | Versão |
|---|---|
| Muda um inegociável, remove ou renomeia uma skill ou um caminho, ou quebra a API do kit | **MAJOR** |
| Nova skill, pack, regra ou porta do kit, retrocompatível | **MINOR** |
| Correção de texto, exemplo ou bug | **PATCH** |

Toda versão tem entrada no `CHANGELOG.md`. Uma MAJOR também tem uma nota de migração.

> **Nota de 10/12/2026 ([ADR-0024](0024-versionamento-antes-da-1-0.md)):** até a 1.0.0 oficial, as versões são RCs (`1.0.0-rc.N`, tag `v1.0.0-rc.N`). A tabela acima vale como classificação de cada item no CHANGELOG, e uma quebra entra na RC seguinte com nota de migração. As tags `v1.0.0` e `v2.0.0` publicadas antes viraram `arquivo/v1.0.0` e `arquivo/v2.0.0`. **Nota de 13/12/2026:** o mantenedor decidiu não guardar essas versões; as tags `v1.0.0`, `v2.0.0` e `arquivo/*` foram apagadas, e a 1.0.0-rc.1 é a primeira versão ([ADR-0024](0024-versionamento-antes-da-1-0.md)).

**No componente:** os arquivos `.qa/qa-framework.properties` (manifesto) e `.qa/qa-framework.lock` (versão aplicada + sha256 de cada arquivo gerenciado), mais a CLI em `.qa/bin/QaSync.java`.

```text
java .qa/bin/QaSync.java init   --versao 1.0.0 --alvos copilot --packs java-spring,kafka
java .qa/bin/QaSync.java update [--para 1.1.0]   # aplica a versão e mostra o diff
java .qa/bin/QaSync.java check                   # usado no CI: drift e versão desatualizada
java .qa/bin/QaSync.java diff                    # o que mudaria, sem gravar
```

- **Implementação:** um único arquivo Java 21 (*single-file source launch*), sem dependências. O manifesto é `.properties`, que o JDK lê nativamente. Funciona em Windows, Linux e macOS.
- **Obtenção:** `git clone --depth 1 --branch vX.Y.Z` de cada fonte (o framework e o overlay interno opcional, [ADR-0005](0005-complemento-interno-overlay.md)), usando as credenciais GitLab que o dev já tem. Depois copia `dist/<alvo>/`, compondo as fontes na ordem do manifesto.
- **Proteções:**
  - o sync nunca toca em N3;
  - em arquivos compartilhados, só reescreve o bloco entre marcadores;
  - recusa sobrescrever um arquivo gerenciado alterado à mão e lista o diff (`--forcar` para aceitar).
- **CI:** o template entra via `include: { project: …/framework-qa, ref: vX.Y.Z, file: framework/ci/qa-framework.gitlab-ci.yml }`. Em todo MR, o job `qa-framework:check` falha com drift e avisa quando a versão está desatualizada. Os quality gates entram no mesmo template nas fases 3 e 4.
  - **Nota de 14/12/2026 ([ADR-0026](0026-sem-templates-de-ci.md)):** o framework não distribui mais templates de CI. O `QaSync check` roda na máquina; o restante desta decisão segue valendo, e o `--fonte` também aceita uma pasta local.
- **Atualização:** o dev roda `update` e abre o MR. Um job agendado opcional, que roda `update` e abre o MR sozinho, fica a critério de cada time, porque exige um token de projeto.
- **Depreciação:** o que vai sair numa MAJOR fica marcado como deprecated por pelo menos uma MINOR antes.

## Implementação (Fase 5, 02/12/2026)

- `tools/qa-sync/QaSync.java` (single-file, sem dependências) implementa `init`, `update`, `check` e `diff`. Ele lê o `dist/` gerado pelo `tools/qa-build/QaBuild.java` ([ADR-0001](0001-fonte-unica-e-adaptadores.md)). A fonte pode ser uma URL git (clone raso da tag `v<versão>`) ou uma pasta local.
- O lock guarda o sha256 de cada arquivo gerenciado e, nos arquivos compartilhados (`AGENTS.md`, `CLAUDE.md`, `.github/copilot-instructions.md`), só o do bloco (`AGENTS.md#bloco`).
- Conflito (arquivo gerenciado editado à mão, ou arquivo do time no caminho de um gerenciado) interrompe a gravação **inteira**: nada é gravado pela metade. `--forcar` aceita a versão do framework.
- Pack sem as dependências (`requer`) no manifesto é erro, e não instalação automática: o time vê o que entra.
- O `check` avisa de versão mais nova só com fonte git (`git ls-remote --tags`).
- A aplicação de referência foi migrada do instalador provisório para o `QaSync` com `kit=nao`, porque ela usa o kit direto da fonte (`includeBuild("../framework/kit")`).
- **Perfis do `init` (F5.3):** `--perfil api|projeto-de-teste --componente <nome> --pacote <pacote Java>`.
  - Com perfil, o `.qa/build-logic/` (plugins `qa.java-conventions` e `qa.spring-service`) e o catálogo `.qa/qa.versions.toml` passam a ser **gerenciados**, como o kit. O perfil exige o kit.
  - O **esqueleto** (`settings.gradle.kts`, `build.gradle.kts`, wrapper, classe inicial, `.gitignore`) é criado **só no `init`** e não entra no lock: depois é do time, e o `update` não mexe nele.
  - Repositório que já tem build (Gradle ou Maven) não ganha esqueleto nenhum: o `init` avisa e nada do build muda.
- 22 testes em `tools/qa-sync`, contra o `dist/` real. **Ainda não testado contra um GitLab real** (clone com as credenciais do dev).

## Consequências

- Não exige artefatos, admin nem runtime novo.
- A versão é explícita por repositório, o que permite um piloto gradual (o time piloto antes da vertical).
- O drift é visível no CI.
- Existe um custo de manter a CLI. Ela fica pequena porque o `dist/` já vem pronto (ADR-0001).
- Os times precisam rodar `update`. A Fase 6 mede a defasagem de versão como métrica de adoção.
- Se o JetBrains passar a suportar plugins e a autenticação no GitLab for resolvida, os marketplaces podem virar um **canal adicional**. O canal é decidido em ADR próprio.

> **Nota de 11/12/2026 (etapa 3 do [ADR-0021](0021-kit-de-qualidade-separado.md), lastro-qa 1.0.0-rc.2):** o `QaSync` **não distribui mais o kit** de teste, o build-logic nem o catálogo de versões (`.qa/kit`, `.qa/build-logic`, `.qa/qa.versions.toml`), e saíram as opções `--sem-kit`, `--perfil`, `--componente` e `--pacote`. O restante desta decisão (distribuição pelo GitLab, lock, manifesto, `update` sem apagar o que é do time) segue valendo. Num repositório da rc.1, o `update` não apaga essas pastas: tira-as do lock e avisa (guia de migração em [docs/uso/07](../uso/07-manter-e-atualizar.md#migrar-da-100-rc1-para-a-100-rc2)).

## Suposições e pendências

- O GitLab da empresa aceita `include: project` entre grupos. É uma funcionalidade padrão, mas as permissões entre grupos precisam ser verificadas no piloto.
- O nome e o caminho real do repositório no GitLab corporativo serão definidos pelo mantenedor. Os exemplos usam `gitlab.example.com`.
