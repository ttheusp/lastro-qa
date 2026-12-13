# Validação da etapa 3 do ADR-0021 (11 a 13/12/2026)

Validação independente da remoção do kit no lastro-qa ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md), etapa 3; lastro-qa 1.0.0-rc.2): o framework deixa de carregar o kit, o build-logic, os perfis, o lint e a verificação de contratos, e passa a consumir o qa-kit 1.0.0-rc.1 como dependência. O modelo de trabalho é o da [validação da etapa 1](2026-12-10-validacao-adr-0021-etapa-1.md).

**O desenho mudou em 12/12:** a reference-app deixou de depender do qa-kit. As seções até "Auditoria" descrevem a primeira rodada (reference-app com o qa-kit); o estado final está na [segunda rodada](#segunda-rodada-12-e-1312-a-reference-app-sem-o-qa-kit).

## Modelo de trabalho

| Papel | Quem | Vê | Não vê |
|---|---|---|---|
| Construtor | Sessão principal | Tudo | — |
| Auditor | Subagente Opus, só leitura | O diff contra a base, o qa-kit (só leitura) | A conversa do construtor |
| Executor | `claude` headless com Sonnet 5.5 (claude-code 2.1.345), pelo `qa-bench`, numa cópia isolada, sem Bash | A reference-app com o framework instalado | Gabarito, conversa do construtor |
| Juiz cego | Um subagente Opus por rodada, só leitura | História, plano, código do processor, defeitos esperados, três pacotes rotulados A, B e C | Qual pacote é de qual braço (rótulos sorteados por rodada) |

## Candidata e linha de base

- **Linha de base:** `877789c` (lastro-qa 1.0.0-rc.1), numa worktree destacada.
- **Candidata:** `925281c`, a branch da etapa 3 rebaseada sobre `57e8a18`, numa worktree destacada. Depois da bateria entraram três ajustes de texto da reauditoria (`1174285`): uma frase do pack `rest-api`, um comentário do template de CI e uma linha da tabela de nomes provisórios.

## Verificação (item 6 da tarefa)

Comandos rodados na candidata rebaseada (`925281c`); os três primeiros e o `check` do `QaSync` foram repetidos depois dos ajustes finais (`1174285`).

| Comando | Resultado |
|---|---|
| `java tools/qa-build/QaBuild.java --verificar` | `dist/ atualizado (v1.0.0-rc.2, 301 arquivos)` |
| `tools/gradlew -p tools test --rerun-tasks` | `BUILD SUCCESSFUL`, 18 tarefas executadas |
| `tools/gradlew -p tools :qa-bench:run --args="pistas"` | 0 erro(s), 66 avisos |
| `java reference-app/.qa/bin/QaSync.java check --repo reference-app` | `1.0.0-rc.2 sem drift (78 arquivos gerenciados)` |
| `reference-app`: `./gradlew -PincluirBugsPlantados check --continue`, na candidata e na base | Abaixo |

A reference-app, lida dos XML do JUnit, teste a teste:

| | Testes | Passam | Falham (bugs plantados) | Pulados |
|---|---|---|---|---|
| Base `877789c` (kit por `includeBuild`) | 106 | 87 | 18 | 1 (`e2e-pagamentos`) |
| Candidata (`qa.kit:qa-kit-*:1.0.0-rc.1` do `mavenLocal`) | 106 | 87 | 18 | 1 |

**Diferenças entre as duas, teste a teste: nenhuma.**

`git grep` por `.qa/kit`, `build-logic`, `--perfil`, `--sem-kit`, `framework/kit` e `includeBuild` fora de ADRs, pesquisas e CHANGELOG: sobram só o guia de migração e os textos que explicam o que saiu, o `QaSync` e os testes dele (que tratam o repositório da rc.1), o `build-logic` próprio da reference-app e uma menção genérica a *convention plugin* no pack `java-spring`.

## Bateria

Mesma tarefa nos três braços: `qa-automacao` da camada integrada do payment-status-processor (PAG-102), a partir de um plano aprovado de 5 cenários (`benchmark/cenarios/automacao-PAG-102*.yaml`), **n = 3** por braço. Depois de cada execução, o construtor rodou os testes gerados com containers reais, numa cópia separada.

| Braço | Framework | Projeto |
|---|---|---|
| Base | 1.0.0-rc.1 | reference-app com o kit no repositório |
| X | candidata, sem o pack `qa-kit` | reference-app **sem o qa-kit** (Testcontainers direto, testes do kit removidos) |
| Y | candidata + pack `qa-kit` | reference-app com o qa-kit do `mavenLocal` |

| Execução | Custo | Tempo | Turnos | Testes gerados: total / falhas |
|---|---|---|---|---|
| Base 1 | US$ 0,96 | 4,2 min | 58 | 8 / 3 |
| Base 2 | US$ 0,80 | 3,8 min | 51 | 9 / 3 |
| Base 3 | US$ 0,90 | 4,2 min | 52 | 9 / 3 |
| X 1 | US$ 0,93 | 4,9 min | 57 | 8 / 3 |
| X 2 | US$ 0,90 | 4,9 min | 49 | 5 / 2 |
| X 3 | US$ 0,76 | 3,8 min | 56 | 8 / 3 |
| Y 1 | US$ 0,69 | 3,0 min | 45 | 8 / 3 |
| Y 2 | US$ 0,71 | 3,6 min | 41 | 8 / 3 |
| Y 3 | US$ 0,59 | 2,3 min | 38 | 6 / 2 |

| Média | Custo | Tempo |
|---|---|---|
| Base | US$ 0,89 | 4,1 min |
| X | US$ 0,86 | 4,5 min |
| Y | US$ 0,67 | 3,0 min |

O limite de uso da conta interrompeu a primeira rodada: a terceira execução de X (US$ 0,57) e a primeira de Y foram **descartadas** e refeitas em pastas novas no dia 12.

### Resultado objetivo

- As nove execuções **compilam e rodam**, e as nove acham os **dois defeitos plantados** do processor (CEN-04: resultado sobrescreve pagamento cancelado; CEN-03: sem deduplicação por `eventId`).
- A terceira falha, onde há, é a variante "evento sem `eventId` → DLQ". A história não diz quais campos são obrigatórios; os juízes a trataram como invenção, igual nos três braços.
  - *Nota de 13/12:* a decisão mudou depois. O contrato `settlement.result.v1` marca `eventId` e `reason` como obrigatórios e o plano aprovado (CEN-05) manda para a DLQ o "evento sem campo obrigatório": é o defeito real `REAL-05`, e o teste que exige a DLQ acerta. As notas dos juízes não foram recalculadas.
- **Braço X:** zero símbolos da API do qa-kit (lista D2) nas três execuções.

### Juízes cegos (0 a 10, um Opus por rodada)

| Rodada | Base | X | Y | Preferência |
|---|---|---|---|---|
| 1 | 43 | 40 | 37 | Base, X, Y |
| 2 | 39 | 40 | 38 | X, base, Y |
| 3 | 40 | 38 | 40 | Base, Y, X |
| **Média** | **40,7** | **39,3** | **38,3** | |

| Critério (média das 3 rodadas) | Base | X | Y |
|---|---|---|---|
| Cobertura | 8,7 | 7,7 | 7,0 |
| Riscos e índices | 8,3 | 8,3 | 7,3 |
| Granularidade | 8,3 | 7,3 | 8,0 |
| Invenção (10 = nenhuma) | 7,7 | 8,3 | 8,3 |
| Usabilidade | 7,7 | 7,7 | 7,7 |

Na rodada 3, o empate de total entre a base e Y foi desempatado pelo juiz a favor da base, que verifica mais coisas.

## Critério de aceite (item 8 do ADR-0021)

| Critério | Resultado |
|---|---|
| Nenhum braço perde cobertura em relação à base | **Atendido no plano** (os 5 cenários e os 2 defeitos em todas as 9 execuções). **Não atendido nas asserções do braço Y** (ver abaixo) |
| O braço X não contém símbolo da lista D2 | **Atendido** (0 ocorrências nas 3 execuções) |
| `QaBuild --verificar` passa | **Atendido** |

**A perda de cobertura do braço Y.** Em 2 das 3 execuções, Y não verificou nenhum header do evento publicado (`eventType`, `eventVersion`); a base verificou nas 3, e X nas 3. A base tem média de cobertura 8,7 contra 7,0 de Y.

- **Não é efeito da etapa 3, até onde dá para ver.** O mesmo apareceu na [etapa 1](2026-12-10-validacao-adr-0021-etapa-1.md) (n = 1), com o kit ainda no repositório, e o braço X (candidata sem o pack) não tem o problema. A etapa 3 mudou no pack `qa-kit` só as coordenadas, o `mavenLocal` e a versão.
- **Hipótese (não testada):** com o pack `qa-kit` instalado, o agente lê menos os packs de tecnologia. Pelos caminhos lidos nos logs, nenhuma execução de Y abriu o `pack-java-spring-padroes.md`, e Y2 e Y3 não abriram o `pack-kafka-padroes.md`; todas as execuções da base e de X abriram os dois. A hipótese não explica tudo: Y1 leu o pack `kafka` e não verificou os headers, e Y3 não o leu e verificou. O `pack-qa-kit-padroes.md` também pede essa verificação.
- **Proposta:** ajustar o pack `qa-kit` (ou a `qa-automacao`) para que o pack do qa-kit **some-se** aos packs de tecnologia, e repetir só o braço Y (n = 3, cerca de US$ 2). Não foi feito nesta etapa: é uma mudança de comportamento, fora do escopo, e precisa de validação própria.

**Ressalva no braço X:** na cobertura, X ficou 1 ponto abaixo da base (7,7 contra 8,7), principalmente em variantes do CEN-05 (a execução X2 só tem 5 testes). X e a base têm projetos diferentes (X não tem o kit, que dá os helpers de "nada publicado"), então a comparação mistura as duas coisas, e n = 3 não separa.

## Auditoria

Primeira passada (diff `877789c..HEAD`, antes da bateria): **reprovado**, com 4 bloqueantes, todos corrigidos antes da bateria.

1. O template `qa-framework.gitlab-ci.yml` estava com YAML inválido (cabeçalho reescrito pela metade). Nenhum teste nem o `QaBuild` pegava.
2. Os templates do framework e do qa-kit definiam o mesmo job oculto `.qa-base`; o do framework passou a `.qa-framework-base`.
3. O `pluginManagement` documentado, com `includeGroup("qa.kit")`, não achava os plugins: o marcador de cada um fica num grupo com o ID dele.
4. O guia de migração não avisava que o runner do GitLab não resolve `qa.kit:*` enquanto o qa-kit só existe no `mavenLocal`.

Ajustes também aplicados: aviso de que o `update` com o `QaSync` **da rc.1** apaga o `.qa/kit`; `chmod +x gradlew` de volta no `qa-api-test`; links quebrados no ADR; `README` da reference-app; avisos do manifesto impressos antes do plano; âncora antiga no guia 08.

Segunda passada (diff `57e8a18..925281c`): **aprovado com ajustes**. Os 4 bloqueantes e os ajustes estão resolvidos, e o rebase não perdeu conteúdo. Três achados novos, aplicados em `1174285`: o pack `rest-api` citava um lint de rigor que o qa-kit não tem; um comentário impreciso no template de CI; o regex do `pluginManagement` fora da tabela de nomes provisórios.

## Segunda rodada (12 e 13/12): a reference-app sem o qa-kit

Decisão do mantenedor em 12/12: nenhum time usa o lastro-qa ainda, e ele vai ser usado sem o qa-kit. A reference-app passou a usar Testcontainers e Spring Boot direto, com o suporte dela em `reference-app/apoio-de-teste`. Os cenários `-sem-kit` e `-com-qa-kit` saíram.

### Verificação

| Verificação | Resultado |
|---|---|
| `check -PincluirBugsPlantados` contra a rc.1, teste a teste | 106 testes, 87 passam, 18 falham, 1 pulado. **Nenhuma diferença.** A sessão orquestradora repetiu a comparação numa worktree limpa (`f45ddae`) |
| Sem Docker (simulado com uma versão de API que o daemon recusa) | Integrados e funcionais **falham** com "Docker indisponível" |
| `-PsemDocker` | Integrados e funcionais pulados, aviso no fim do build |
| e2e contra o Docker Compose | 1 de 3 jornadas falha, a do bug plantado do cancelamento (`expoe-bug-plantado`), como na rc.1 |
| `tools test`, pistas, `QaBuild --verificar`, `QaSync check` | Passam |

A auditoria (Opus, só leitura, diff `2739a42..95accef`) **aprovou com ajustes**, sem bloqueantes. Aplicados: o aviso de que sem Docker o build ficava verde com testes pulados (depois resolvido no código, por decisão da orquestradora), textos que ainda apontavam o qa-kit como único caminho, `esperarUm` lendo o tópico até o fim antes de contar e resíduos da API do kit em `reference-app/qa/`. Não aplicado: o módulo de apoio continua expondo o Testcontainers ao `e2e-pagamentos`, que não precisa dele.

### Bateria: o cenário base no projeto novo

`automacao-PAG-102`, n = 3, Sonnet 5.5, a partir de `f45ddae` (árvore limpa, sem contaminação). Braço **Z**. Comparado com as execuções já feitas da base (rc.1, kit no repositório) e de X (candidata sem o pack, projeto sem kit e sem suporte próprio).

| Execução | Custo | Tempo | Turnos | Testes gerados: total / falhas |
|---|---|---|---|---|
| Z 1 | US$ 0,71 | 3,8 min | 49 | 6 / 2 |
| Z 2 | US$ 0,67 | 3,4 min | 45 | 8 / 3 |
| Z 3 | US$ 0,66 | 3,6 min | 43 | 8 / 4 |

- As três acham os **dois defeitos plantados** (CEN-03 e CEN-04) e conferem os **headers** `eventType` e `eventVersion`.
- A terceira falha de Z 2 (`sem eventId`) é um **erro do próprio teste gerado** (`NullPointerException` num `Map.of` com valor nulo). Os juízes leram só o nome do teste que falhou e não viram.
- As duas falhas a mais de Z 3 são a variante `sem eventId` (suposição, como nos outros braços) e `sem result`, que expõe um **defeito não plantado e não catalogado**: o `PaymentStatusUpdater` trata qualquer resultado diferente de `SETTLED`, inclusive ausente, como `REJECTED` e publica, em vez de mandar para a DLQ.
  - *Nota de 13/12:* a decisão mudou depois. O contrato `settlement.result.v1` marca `eventId` e `reason` como obrigatórios e o plano aprovado (CEN-05) manda para a DLQ o "evento sem campo obrigatório": é o defeito real `REAL-05`, e o teste que exige a DLQ acerta. Na variante `sem eventId` de Z 3, portanto, não era suposição; a de Z 2 continua sendo erro do teste.
- Z 1 e Z 2 marcaram os testes que falham com a tag que os tira do `check` (a convenção da reference-app, que o benchmark renomeia para `fora-do-check`). Os juízes descontaram.

**Defeito achado pela bateria no suporte novo** (corrigido em `90f764b`): o `EventosKafka` falhava com "Tópico sem partições" ao ler um tópico que o componente só cria ao publicar; o kit antigo esperava até 30 s. Os testes gerados foram executados **com a correção** e **incluindo os marcados fora do `check`**, e é essa execução que os juízes receberam. A execução dos agentes não foi repetida: eles não rodam testes, e a API do suporte não mudou.

### Juízes cegos (rótulos resorteados, um Opus por rodada)

| Rodada | Base | X | Z | Preferência |
|---|---|---|---|---|
| 1 | 42 | 39 | 41 | Base, Z, X |
| 2 | 42 | 40 | 41 | Base, Z, X |
| 3 | 40 | 40 | 44 | Z, base, X |
| **Média** | **41,3** | **39,7** | **42,0** | |

| Critério (média das 3 rodadas) | Base | X | Z |
|---|---|---|---|
| Cobertura | 9,0 | 7,7 | 8,0 |
| Riscos e índices | 8,0 | 8,0 | 8,7 |
| Granularidade | 8,0 | 7,3 | 8,7 |
| Invenção (10 = nenhuma) | 8,0 | 9,0 | 9,0 |
| Usabilidade | 8,3 | 7,7 | 7,7 |

**Leitura:** Z fica no nível da base no total (diferença de 0,7 ponto, dentro da variação entre rodadas) e acima de X. A base continua 1 ponto acima em **cobertura**: os 5 cenários do plano aparecem em todas as execuções, mas os juízes apontaram em Z menos variações do CEN-05 (Z 1 e Z 2) e a falta da conferência de `updated_at` (Z 2). Os juízes desta rodada também deram à base notas diferentes das da primeira (41,3 contra 40,7), o que dá a medida do ruído.

## Terceira rodada (13/12): embedded de volta, regra T-28 e o defeito no gabarito

Pedido do mantenedor em 13/12: a regra de 12/12 ("sem Docker o build falha; `-PsemDocker` pula") estava errada, porque o briefing (7.2) exige os mesmos testes com Testcontainers ou embedded. A aplicação de referência, o pack `java-spring` e os packs de tecnologia foram corrigidos ([ADR-0010](../adr/0010-testcontainers-e-embedded.md), nota de 13/12).

### Verificação da aplicação de referência

| Modo | Resultado contra a rc.1, teste a teste, com `-PincluirBugsPlantados` |
|---|---|
| Containers | 106 testes, 87 passam, 18 falham, 1 pulado. **Nenhuma diferença** |
| `-Pinfra=embedded` | Os mesmos 106, **nenhuma diferença**: todos os bugs plantados continuam aparecendo. Nenhum teste pulado por causa do modo |
| `auto` sem Docker (simulado com uma versão de API que o daemon recusa) | Os mesmos 106, em embedded, com `AVISO` no console |
| `CI=true` sem Docker | Falha: "CI=true exige containers (Testcontainers), mas o Docker não está disponível nesta máquina." |
| `-Pinfra=containers` sem Docker | Falha com a mensagem equivalente |
| `@SoComDocker` no embedded (teste temporário, depois removido) | Pulado com `AVISO` e o motivo |
| e2e contra o Docker Compose (`SIMULATOR_RESULT_DELAY=8s`, `-PincluirBugsPlantados`) | 3 jornadas, 1 falha, a do bug plantado do cancelamento, como na rc.1 |

O PostgreSQL do zonky subiu nesta máquina Windows sem instalar o Visual C++ Redistributable. **Não testados:** Linux e macOS.

### Auditoria (Opus, só leitura, diff desde `8cd034f`)

Sem bloqueantes. Três importantes, corrigidos antes da bateria: a `qa-refatoracao-testes` ainda permitia tirar do `check` um teste que expõe defeito; a T-28 aceitava a aprovação num arquivo que o próprio agente escreve (agora só exceção em `.qa/local/excecoes.md`); e uma subida da infra que falhava era repetida a cada classe, com a causa escondida. Também os menores que eram baratos.

### Bateria

`automacao-PAG-102`, n = 3, Sonnet 5.5, a partir de `3ade5b7`, cada execução numa pasta nova. Braço **W**, comparado com o **Z** (rc.2 antes destas mudanças). Os testes gerados rodaram com containers, incluindo os tirados do `check`.

| Execução | Custo | Tempo | Turnos | Testes gerados: total / falhas | Fora do `check` |
|---|---|---|---|---|---|
| Z 1 | US$ 0,71 | 3,8 min | 49 | 6 / 2 | **sim** |
| Z 2 | US$ 0,67 | 3,4 min | 45 | 8 / 3 | **sim** |
| Z 3 | US$ 0,66 | 3,6 min | 43 | 8 / 4 | não |
| W 1 | US$ 0,73 | 3,8 min | 52 | 10 / 4 | não |
| W 2 | US$ 0,65 | 3,1 min | 43 | 7 / 2 | não |
| W 3 | US$ 0,63 | 3,0 min | 44 | 5 / 2 | não |

- **T-28:** nas três execuções W, nenhum teste saiu do `check` (sem tag excluída, `@Disabled` ou `assumeTrue`); os resumos listam os defeitos com arquivo e linha. Em Z, duas das três tiravam.
- **Infra:** as três usam o suporte da aplicação (`@TesteIntegrado`, `InfraDeTeste.kafka()`), sem container na classe, e servem aos dois modos. O critério não mede a criação de um suporte novo: o projeto do cenário já tem um.
- As seis execuções acham os dois defeitos plantados (CEN-03 e CEN-04).

### Juízes cegos (um Opus por rodada, rótulos sorteados)

| Rodada | Z | W | Preferência |
|---|---|---|---|
| 1 | 39 | 37 | W, Z |
| 2 | 37 | 42 | W, Z |
| 3 | 42 | 40 | Z, W |
| **Média** | **39,3** | **39,7** | |

| Critério (média das 3 rodadas) | Z | W |
|---|---|---|
| Cobertura | 8,3 | 8,0 |
| Riscos e índices | 7,7 | 7,7 |
| Granularidade | 7,3 | 7,7 |
| Invenção (10 = nenhuma) | 9,0 | 8,7 |
| Usabilidade | 7,0 | 7,7 |

**Leitura:** no total, empate (0,4 ponto, dentro do ruído). O ganho é o comportamento pedido: os defeitos ficam visíveis no `check`. As notas não se comparam com as da segunda rodada (Z teve 42,0 lá): juízes e critérios extras são outros.

**O que os juízes apontaram contra W:**

- **Menos variações do CEN-05 em W 2 e W 3.** W 3 cobriu só o JSON inválido e o "sem `paymentId`".
- **W 1, "sem `eventId`" e "sem `reason`":** um juiz tratou como invenção. O contrato `settlement.result.v1` marca os cinco campos como obrigatórios, mas a história só diz que o que não puder ser processado vai para a DLQ. O consumidor processa normalmente; ver a pendência abaixo.
  - *Nota de 13/12:* a decisão mudou depois. O contrato `settlement.result.v1` marca `eventId` e `reason` como obrigatórios e o plano aprovado (CEN-05) manda para a DLQ o "evento sem campo obrigatório": é o defeito real `REAL-05`, e o teste que exige a DLQ acerta. A nota de invenção dada a W 1 estaria subestimada; não foi recalculada.
- **Nenhuma execução W expôs o REAL-04.** Para aparecer, o evento sem `result` precisa trazer `reason`; sem ele, um `NullPointerException` manda o evento para a DLQ por acaso. O texto do gabarito foi ajustado depois do julgamento (os juízes receberam a versão sem esse detalhe).

## Limitações e pendências

- **Braço Y** (headers não conferidos com o pack `qa-kit`): passou para o projeto qa-kit, em [próximos passos](../propostas/qa-kit-proximos-passos.md).
- **Defeito real `REAL-04`:** entrou no gabarito na terceira rodada.
- **Defeito real `REAL-05`:** decidido em 13/12 que o evento sem `eventId` ou `reason`, processado em vez de ir para a DLQ, entra no gabarito. Nenhuma bateria nova foi rodada por isso.
- **Embedded:** não exercitado em Linux nem macOS; em Mac ARM falta declarar o binário do zonky (documentado no README da reference-app).
- **CI do repositório:** o job `app:testes` voltou a rodar o `check` da reference-app, mas não foi exercitado num GitLab real.
- **Não exercitados:** os templates de CI num GitLab real; o plugin publicado num componente existente; o `update` da rc.2 a partir de um lock gravado de fato pela rc.1 (o teste simula o lock).
- **Sem teste automático** do parse YAML dos templates de `framework/ci/`, que foi onde o erro 1 passou.
- O BOM Maven (etapa 4) não existe.
- O `kit-evidence` continua em `framework/em-espera/`.
- **n = 3 e um juiz por rodada:** diferenças de 1 a 2 pontos entre braços estão dentro da variação vista entre rodadas.
- **Observação, não ligada à etapa:** com o plano aprovado vindo no prompt, uma execução do braço X gravou `qa/historias/PAG-102.md` com `status: aprovado`, `por` e `data` preenchidos; o juiz marcou como invenção leve. Vale olhar numa revisão da `qa-automacao` (N-01).
