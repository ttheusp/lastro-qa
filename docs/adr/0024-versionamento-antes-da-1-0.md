# 0024 – Versionamento antes da 1.0: RCs no lastro-qa e no qa-kit

- **Status:** Aceito em 10/12/2026
- **Data:** 2026-12-10
- **Origem:** briefing 8.6 (semver, changelog, owners); [ADR-0004](0004-distribuicao-e-sincronizacao-gitlab.md) (tags e regras de versão); [ADR-0021](0021-kit-de-qualidade-separado.md) §5 a §7 e pendências 1 a 4; decisões do mantenedor em 10/12/2026 (passo 0 da execução das etapas 2 a 5 do ADR-0021).

> **Nota de 13/12/2026:** o mantenedor decidiu não guardar as versões antigas. As tags `v1.0.0`, `v2.0.0` e as `arquivo/*` foram apagadas no GitHub e localmente, e a 1.0.0-rc.1 é tratada como a primeira versão. A documentação de uso não fala mais delas. O texto deste ADR fica como registro histórico.

## Contexto

O lastro-qa publicou as tags `v1.0.0` (02/12/2026) e `v2.0.0` (05/12/2026) no GitHub, e a etapa 1 do ADR-0021 está pronta como 2.1.0 (commit `80fc583`, sem push). O ADR-0021 planeja um **lastro-qa 3.0.0** (remoção do kit), um **qa-kit 1.0.0** com a API atual e um **qa-kit 2.0** com as quebras de API (C4, C7).

Fatos que mudam esse plano:

| Fato | Fonte |
|---|---|
| Ninguém usou o lastro-qa nem o kit até hoje | Mantenedor, 10/12/2026 |
| "lastro-qa", "qa-kit" e o grupo Maven são **provisórios** e vão ser revistos antes do lançamento oficial | Mantenedor, 10/12/2026; pendência 1 do ADR-0021 |
| O piloto com um time real (briefing, Fase 6) ainda não aconteceu | Briefing §12 |
| O `QaSync` lê cada parte da versão com `Integer.parseInt`. O `init` e o `update` aceitam `--versao 1.0.0-rc.1` (comparam a versão como texto), mas o `check` quebra (`NumberFormatException` na busca de tag mais nova) e a faixa `requer-publico` do overlay não aceita pré-release | `tools/qa-sync/QaSync.java` (`semver`, `compare`, `caretAccepts`, `newerVersion`) |
| As tags remotas `v1.0.0` e `v2.0.0` não têm GitHub Release associada | `gh release list`, 10/12/2026 |

Subir para 3.0.0 e depois 4.0.0 em projetos que ninguém usa, com nomes que ainda vão mudar, gasta números de versão sem informar nada a ninguém. Também passa a ideia de um produto estável e já adotado.

### Decisões do mantenedor no passo 0 (10/12/2026)

| # | Pergunta | Decisão |
|---|---|---|
| 1 | Repositório remoto do qa-kit | Repositório git **local**, numa pasta irmã do lastro-qa (`../qa-kit`). O `github.com/ttheusp/qa-kit` é criado quando o mantenedor aprovar o fim da etapa 2 |
| 2 | Destino dos artefatos | **Só `mavenLocal`**. O repositório corporativo continua em aberto (pendência 2 do ADR-0021) |
| 3 | Idioma dos identificadores da API (C7) | **Português.** O ADR-0021 recomendava inglês, e o mantenedor escolheu português |
| 4 | Donos e processo de contribuição do qa-kit | **Em aberto** (pendência 4 do ADR-0021 continua aberta) |
| 5 | Versionamento | **RCs nos dois projetos** até a 1.0.0 oficial. As tags `v1.0.0` e `v2.0.0` vão para o arquivo e saem do GitHub |

## Opções

1. **Semver normal, como o ADR-0021 previa** (lastro-qa 3.0.0, qa-kit 1.0.0 e depois 2.0.0).
   - Prós: nenhuma mudança no `QaSync`; segue o ADR-0004 ao pé da letra.
   - Contras: três MAJORs do lastro-qa em duas semanas, sem nenhum usuário. A versão sugere uma estabilidade que não existe. Quando os nomes mudarem, a próxima versão vai ser mais uma MAJOR.
2. **Faixa 0.y.z** (o semver diz que, antes da 1.0.0, tudo pode mudar).
   - Prós: é a convenção mais conhecida para "instável".
   - Contras: no lastro-qa, voltar para 0.x depois de uma tag `v2.0.0` publicada confunde. O circunflexo do semver tem outra semântica abaixo de 1.0 (`^0.3` aceita só `0.3.x`), e o `QaSync` teria de tratá-la.
3. **Pré-releases da 1.0.0 (`1.0.0-rc.N`) nos dois projetos** (recomendada).
   - Prós: diz exatamente o estado real: os dois projetos são candidatos à 1.0.0, que sai depois do piloto e da revisão dos nomes. Pela precedência do semver, `1.0.0-rc.N < 1.0.0`, então a oficial fica naturalmente acima de qualquer RC. Uma quebra de API entra na RC seguinte, sem precisar de MAJOR.
   - Contras: o `QaSync` precisa aceitar pré-release. A tag `v1.0.0` antiga precisa sair do GitHub para o nome ficar livre para a oficial. Quem baixou a `v1.0.0` antiga continua com ela localmente, porque o `git fetch` não troca uma tag que já existe.

## Decisão

**Opção 3.**

### 1. RCs até a 1.0.0 oficial

- O lastro-qa e o qa-kit saem como `1.0.0-rc.1`, `1.0.0-rc.2` e assim por diante. A **1.0.0 oficial** dos dois sai depois de duas condições: (a) o piloto com um time real e (b) a revisão dos nomes provisórios (seção 4).
- Entre duas RCs, qualquer mudança é permitida, inclusive as que quebram compatibilidade. A disciplina do semver continua no CHANGELOG: cada item diz o que **seria** na versão estável (`quebra`, `novo`, `correção`), e toda quebra tem uma nota de migração, como o ADR-0004 exige de uma MAJOR.
- A regra "o que vai sair numa MAJOR fica depreciado por uma MINOR" (ADR-0004, qa-kit/06) **não vale entre RCs**. A remoção pode ser direta, desde que a lista de quebras tenha sido aprovada pelo mantenedor (etapa 5 do ADR-0021). A 1.0.0 oficial nasce sem formas depreciadas.
- Depois da 1.0.0 oficial, as regras do ADR-0004 (lastro-qa) e de `docs/06-evoluir-e-dar-suporte.md` do qa-kit (qa-kit) voltam a valer integralmente.

### 2. lastro-qa

| O quê | Como |
|---|---|
| Versão atual | O conteúdo de `80fc583` (a "2.1.0") vira **1.0.0-rc.1**: `framework/VERSAO`, skills, packs, kit, catálogo, templates de CI, `docs/uso`, `docs/referencia`, `README.md`, `CHANGELOG.md`, `dist/` regenerado e reference-app ressincronizada |
| Tags antigas | `v1.0.0` → `arquivo/v1.0.0` e `v2.0.0` → `arquivo/v2.0.0` (anotadas, nos mesmos commits). As tags `v1.0.0` e `v2.0.0` saem do GitHub. **Cada exclusão remota depende de um sim explícito do mantenedor**, porque não dá para desfazer em quem já as baixou |
| Tag da RC | `v1.0.0-rc.1`. O push também depende do sim do mantenedor |
| CHANGELOG | A seção da 2.1.0 vira a da **1.0.0-rc.1**. Seção nova **"Antes da 1.0"**, com as entradas antigas 1.0.0 e 2.0.0 como histórico, com os nomes das tags de arquivo |
| Etapa 3 do ADR-0021 | Sai na **RC seguinte** (1.0.0-rc.2 ou posterior), não numa 3.0.0 |

### 3. `QaSync`: pré-release com a precedência do semver

A versão aceita é `MAJOR.MINOR.PATCH` com pré-release opcional (`-rc.1`, `-alpha.beta.2`). Metadado de build (`+...`) e prefixo `v` são recusados com mensagem que diz o formato esperado.

| Função | Regra |
|---|---|
| `compare` | Precedência do [semver 2.0.0, item 11](https://semver.org/spec/v2.0.0.html#spec-item-11). Primeiro MAJOR, MINOR e PATCH, como números. Com o núcleo igual, a versão **sem** pré-release é maior. Entre duas pré-releases, os identificadores separados por `.` são comparados um a um: os numéricos como números, os alfanuméricos em ordem ASCII, e o numérico é menor que o alfanumérico. Se todos os identificadores comparados forem iguais, a lista mais curta é menor. Logo, `1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0-rc.10 < 1.0.0 < 1.0.1` |
| `caretAccepts(^X.Y[.Z][-pre], v)` | Uma versão **estável** satisfaz se tiver a mesma MAJOR e for `>=` ao mínimo. Uma **pré-release** só satisfaz se for **exatamente** o mínimo: entre RCs pode haver quebra (seção 1), então quem declara a faixa confirma cada RC. Exemplos: `^1.0.0-rc.1` aceita `1.0.0-rc.1`, `1.0.0` e `1.4.0` e recusa `1.0.0-rc.2`; `^1.2` recusa `1.2.0-rc.1` e `1.3.0-rc.1`. É mais estrito que o npm (que aceita as pré-releases seguintes do mesmo `X.Y.Z`), porque aqui uma RC não promete compatibilidade com a anterior. O uso é a faixa `requer-publico` do overlay interno |
| `newerVersion` (aviso do `check`) | Lê as tags `vX.Y.Z` e `vX.Y.Z-pre`; as tags `arquivo/*` e as fora do formato não entram. Oferece a maior **estável** acima da atual; se não houver, e só para quem já está numa pré-release, a maior pré-release acima dela. Um time numa versão estável nunca recebe aviso de RC |
| Faixa `^0.x` | **Recusada** com mensagem (o framework não usa 0.x). Antes, era aceita com a regra "mesma MAJOR", o que divergia do semver |
| Validação | A versão do manifesto (e a do overlay) é validada antes de clonar a fonte, então `--versao v1.0.0` falha com a mensagem do formato, e não com um erro do `git` |

### 4. Nomes provisórios num lugar só

O nome definitivo é pergunta do mantenedor. Até lá, a troca precisa ser mecânica:

| Nome provisório | Onde mora (fonte única) | Quem lê |
|---|---|---|
| Grupo Maven do qa-kit: **`qa.kit`** (proposto; hoje o kit do lastro-qa usa `qa.framework.kit`) | `gradle.properties` do qa-kit, propriedade `qaKitGroup` | Build e publicação do qa-kit |
| Prefixo dos artefatos: **`qa-kit`** (`qa-kit-infra-spring`, `qa-kit-bom`…) | `gradle.properties` do qa-kit, propriedade `qaKitArtifactPrefix` | Idem |
| Nome do projeto qa-kit, do catálogo de versões e do pack `qa-kit` do lastro-qa | Tabela "Nomes provisórios" de [docs/referencia/perfis-e-packs.md](../referencia/perfis-e-packs.md) | Quem fizer a troca (lista de arquivos a renomear) |
| Nome lastro-qa | Mesma tabela | Idem |

- O grupo `qa.kit` é curto, não tem a palavra "framework" e coincide com o prefixo de pacote `qa.kit.` que a verificação D2 já proíbe fora do pack. **Pendência de revisão** junto com os nomes.
- **Ao preparar a 1.0.0 oficial, a primeira pergunta ao mantenedor é a revisão dos nomes.** O passo a passo de publicação ([guia 07, seção 6](../uso/07-manter-e-atualizar.md#6-do-lado-do-mantenedor-publicar-uma-versão-nova)) ganha esse item.

### 5. qa-kit

- A primeira versão é **`1.0.0-rc.1`**, com **a mesma API** do kit do lastro-qa 1.0.0-rc.1 (antiga 2.1.0), publicada só no `mavenLocal`.
- As correções C1 a C8 e os módulos novos (etapa 4) entram nas RCs seguintes. A remoção do que for substituído (etapa 5) entra numa RC, com a lista de quebras aprovada pelo mantenedor, e não numa 2.0.
- **C7 em português:** os identificadores novos da API pública ficam em português (por exemplo, `@UsesInfra` → `@UsaInfra`, `@RequiresDocker` → `@RequerDocker`; a lista definitiva vai na proposta de quebras da etapa 5). Os nomes que já estão em português (`FalhaDeRede`) ficam. Quando a API mudar, a lista de símbolos da regra D2 no `QaBuild` passa a ter os nomes novos e os antigos.
- O pack `qa-kit` do lastro-qa declara em `versoes-conhecidas` **cada RC** do qa-kit que o `padroes.md` conhece (`qa-kit 1.0.0-rc.1`), pela mesma regra da seção 3: entre RCs pode haver quebra, então a lista é atualizada a cada RC do qa-kit. A faixa `^1.0` passa a valer depois da 1.0.0 oficial.

### 6. Ajustes no ADR-0021

| Trecho do ADR-0021 | Passa a ler |
|---|---|
| §5: "O lastro-qa 3.0.0 (MAJOR…) tira do `QaSync`…" | "A RC seguinte do lastro-qa (1.0.0-rc.2 ou posterior; [ADR-0024](0024-versionamento-antes-da-1-0.md)) tira do `QaSync`…" |
| §5: "publicado como artefatos Maven no repositório corporativo (pendência 2)" | Igual, e até haver o repositório corporativo, só `mavenLocal` |
| §5: "linha 'quebra a API do kit = MAJOR'" | Igual, valendo a partir da 1.0.0 oficial dos dois projetos |
| §6: "As que mudam a API entram numa MINOR, com a forma antiga depreciada" | "As que mudam a API entram nas RCs; a forma antiga convive ou sai conforme a lista de quebras aprovada" |
| §6: "a remoção fica para a 2.0 do qa-kit" | "a remoção entra numa RC do qa-kit, com a lista de quebras aprovada pelo mantenedor" |
| §7, etapa 2: "publicar a 1.0.0 com a mesma API da 2.0.0" | "publicar a 1.0.0-rc.1 (no `mavenLocal`) com a mesma API do kit atual" |
| §7, etapa 3: "lastro-qa 3.0.0" | "lastro-qa, RC seguinte" |
| §7, etapa 4: "qa-kit 1.x" | "qa-kit, RCs seguintes" |
| §7, etapa 5: "qa-kit 2.0" | "qa-kit, RC com a lista de quebras aprovada" |
| Pendências 2, 3 e 4 | 2: `mavenLocal` por enquanto, repositório corporativo em aberto; 3: **português**; 4: em aberto |

O ADR-0004 ganha uma nota: as regras de versão valem como classificação no CHANGELOG enquanto houver RCs.

## Consequências

**Fica mais fácil:**

- Mudar a API do qa-kit e remover o kit do lastro-qa sem gastar MAJORs num produto que ninguém usa.
- Trocar os nomes antes da 1.0.0 oficial: eles moram num lugar só.
- Ler a situação pela versão: uma RC diz "ainda não é estável".

**Fica mais difícil:**

- O `QaSync` ganha código de precedência de pré-release, coberto por testes no `QaSyncTest`.
- O nome `v1.0.0` volta a ser usado pela 1.0.0 oficial. Quem tiver a tag antiga localmente precisa apagá-la (`git tag -d v1.0.0`) antes de buscar a oficial. Hoje isso não afeta ninguém (ninguém usou), e o CHANGELOG da 1.0.0 oficial deve repetir o aviso.
- Sem a regra da depreciação entre RCs, quem testar uma RC pode encontrar uma quebra na seguinte. É o contrato de uma RC, e o CHANGELOG marca cada quebra.

**O que precisa ser feito (passo 1):**

| Arquivo | Mudança |
|---|---|
| `tools/qa-sync/QaSync.java`, `QaSyncTest.java` | Seção 3 |
| `framework/VERSAO`, `framework/skills/*`, `framework/packs/*/pack.yaml`, `framework/packs/README.md`, `framework/kit/build.gradle.kts`, `framework/perfis/qa.versions.toml`, templates em `framework/ci` | 2.1.0 → 1.0.0-rc.1 |
| `README.md`, `docs/uso/*`, `docs/referencia/*`, `CHANGELOG.md` | Versões, seção "Antes da 1.0", tabela de nomes provisórios |
| `docs/adr/0021-*`, `docs/adr/0004-*` | Notas da seção 6 |
| `dist/`, `reference-app/` | Regenerar e ressincronizar |

## Suposições e pendências

1. **Nomes** (lastro-qa, qa-kit, grupo `qa.kit`, catálogo, pack): revisão do mantenedor antes da 1.0.0 oficial. É a primeira pergunta ao preparar essa versão.
2. **Repositório corporativo de artefatos:** continua em aberto (pendência 2 do ADR-0021). Até lá, só `mavenLocal`, e um consumidor fora desta máquina precisa compilar o qa-kit localmente.
3. **Donos do qa-kit:** em aberto (pendência 4 do ADR-0021).
4. **Critério do piloto** para a 1.0.0 oficial (quantas histórias e com que resultado): a definir na Fase 6. Este ADR só diz que o piloto vem antes.
5. Suposição: ninguém clonou nem fixou as tags `v1.0.0` e `v2.0.0` (informação do mantenedor). Se aparecer alguém, as tags `arquivo/*` apontam para os mesmos commits.
