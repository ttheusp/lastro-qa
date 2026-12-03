# 0016 – Validação contínua do framework

- **Status:** Aceito em 02/12/2026. O mantenedor aprovou a abordagem (pergunta 1) e respondeu às demais.
- **Data:** 2026-12-01. Revisado em 2026-12-02 com as respostas do mantenedor ([seção no fim](#respostas-do-mantenedor-02122026)).
- **Origem:** briefing 6.10 (garantias de confiança e quality gates), 10 (b) e (c) (a aplicação de referência valida os workflows e compara agentes) e 12 (Fase 4: workflows "validados um a um"; Fase 5: "rodar o mesmo workflow em cada um e comparar"). Base: [pesquisa de 01/12/2026](../pesquisa/2026-12-01-execucao-headless-agentes.md).

## Contexto

**Objetivo:** os workflows do framework precisam ser **eficazes, confiáveis e consistentes**. A mesma entrada deve produzir os mesmos achados essenciais em toda execução, e não "ora uns achados, ora outros".

**Como a validação é feita hoje**:

- cada skill roda **uma vez**, executada pelo **mesmo agente** que escreveu a skill e o gabarito (os dois registros declaram esse viés);
- a comparação com o gabarito em Markdown é manual;
- a primeira execução da `qa-revisao-suite` perdeu 4 itens (DLQ, fora de ordem, janela de tempo e timeout). A skill foi corrigida e rodou mais uma vez. **Uma execução só não separa** "a skill não manda olhar" de "o agente esqueceu desta vez".

**Fatos que limitam o desenho:**

1. **Nenhuma das três CLIs permite fixar temperatura ou seed** (pesquisa, seção 5). O determinismo não se configura: ele precisa ser **medido** (repetição) e **construído** (ferramentas e checklists).
2. **Só o Claude Code documenta a invocação de skill sem interface** (`claude -p "/nome …"`) e devolve o custo na saída. O Copilot CLI é o mais próximo do alvo real, mas a doc não diz se a skill funciona no `-p` nem quais campos a saída JSON traz. O Codex só lê `.agents/skills/`.
3. **Os gabaritos são Markdown para humanos:**
   - `ambiguidades.md`: cerca de 45 itens (A1–F5), com ★ marcando a visão sistêmica;
   - `testes-ruins.md`: vários problemas na mesma célula, por teste;
   - `bugs-plantados.md`: BUG-01 a BUG-11 e os riscos de desenho.
   
   Uma máquina não consegue contar "item encontrado" a partir deles.
4. **A `reference-app` vaza respostas hoje** (verificado em 01/12/2026):
   - `qa/revisoes/2026-12-01-testes-ruins.md` é a resposta anterior da `qa-revisao-suite` para os testes ruins;
   - `qa/historias/PAG-103/` é a resposta anterior das skills 1–4 para a PAG-103;
   - três testes com `@Tag("expoe-bug-plantado")` têm comentários que descrevem o BUG-01 e o BUG-09;
   - `historias/README.md` avisa que as histórias têm ambiguidades de propósito, e o nome da pasta `testes-ruins/` diz o que se espera achar. Um dev real não recebe essas pistas.
5. **As skills foram ajustadas olhando a PAG-103 e os testes ruins.** Medir só nesses cenários superestima a qualidade (sobreajuste).
   - **O framework também vazou respostas** (achado de método de 01/12, em `benchmark/validacoes/2026-12-01-reexecucao-sonnet.md` na `main`). Ao corrigir as skills, os exemplos foram escritos com casos do próprio gabarito: a autorização só nos 5 minutos (BUG-10), o consentimento revogado depois da validação (B10) e o `consume()` (BUG-08). A skill entregava a resposta ao executor.
   - Os exemplos já foram trocados por outros de outro domínio na `main` (commits `bb627ea` e `bafdead`).
   - Ficou a regra: **exemplo em skill nunca vem da aplicação de referência nem do gabarito.** Exceção registrada: o pagamento cancelado sobrescrito pela liquidação (BUG-01), que vem do próprio briefing (seção 4).
6. **Já existem ferramentas determinísticas:** `tools/system-map` ([ADR-0007](0007-mapa-do-sistema.md)) e `tools/contracts` ([ADR-0008](0008-testes-de-contrato.md)). O lint estático das proibições da seção 6.9 está planejado (arquitetura, seção 9).
7. **O framework é construído com Claude Code** (8.1), mas o alvo é o **Copilot no IntelliJ**. A CLI não é o plugin: um resultado na CLI não prova o comportamento na IDE.
8. **Requisito do mantenedor (01/12/2026):** os testes do framework rodam com um **modelo mais simples** (ex.: Sonnet), para garantir a consistência também nesse caso, porque na prática o dev nem sempre usa o modelo mais forte. Um workflow que só funciona no modelo mais forte não é confiável.
9. **Como os devs escolhem o modelo (mantenedor, 02/12/2026):** no Copilot da empresa há modelos de vários fornecedores (OpenAI, Anthropic, Google etc.). A cota é limitada, então o dev escolhe o modelo **conforme a atividade**, para economizar. Não existe um único "modelo padrão".
10. **Onde a validação roda (mantenedor, 02/12/2026):** na máquina pessoal do mantenedor, **sem acesso à empresa** (nem ao CI do GitLab, nem ao Copilot corporativo) e **sem assinatura paga** do Copilot CLI ou do Codex. O único agente disponível é o Claude Code, com a conta Claude que o mantenedor já usa.

## Opções

### A. Abordagem geral

1. **Manter a validação manual de hoje.** É barata, mas tem o viés do autor, não mede consistência e não pega regressão.
2. **Automatizar só checagens determinísticas** (IDs, seções, palavras-chave). É barata e reprodutível, mas não reconhece um achado escrito com outras palavras. A maioria dos itens de ambiguidade e de risco é semântica.
3. **Bateria automatizada:** execuções cegas e repetidas + corretor determinístico + juiz independente com critérios escritos e calibrado por humano. Mede cobertura, consistência e regressão. Custa execuções, exige manter o gabarito e o juiz também é um modelo (precisa de calibração).
4. **Avaliação humana repetida no Copilot da IDE.** Mede o alvo real, mas o custo em tempo humano a torna inviável como gate.

### B. Formato do gabarito

1. **Markdown como está, lido pelo juiz.** Não há migração, mas os itens ficam compostos, sem critério de "encontrado" e sem severidade explícita.
2. **YAML com schema** (JSON Schema 2020-12, como o mapa do sistema): um item atômico por entrada, com categoria, severidade e critério de "encontrado". É validável, contável e revisável em MR. Custa uma migração e a manutenção.
3. **Asserções em código sobre a saída.** São 100% determinísticas, mas não reconhecem paráfrases e são caras de escrever para itens semânticos.

### C. Executor sem interface

1. **Claude Code (`claude -p`):** invocação de skill documentada, saída JSON com custo, tetos de gasto e de turnos e sessão não persistida. Não é o agente dos times.
2. **Copilot CLI (`copilot -p`):** é o mais próximo do alvo e lê `AGENTS.md` e as três pastas de skills. Tem lacunas na doc (skill no `-p`, campos da saída, custo).
3. **Codex (`codex exec`):** saída JSONL com uso de tokens e `--output-schema`. Lê só `.agents/skills/` e não documenta skills no `exec`.
4. **Manual na IDE:** é o alvo real, mas não é repetível.

### D. Correção

1. **O executor avalia a própria saída.** É vetado pelo requisito: quem corrige não é quem executou.
2. **Juiz humano sempre.** É o mais confiável, mas não escala.
3. **Corretor determinístico + juiz LLM numa sessão separada**, com critérios escritos, citação literal obrigatória e calibração humana por amostragem.

### E. Valor de N

A chance de uma bateria marcar como **instável** um item que o agente acha com probabilidade *p* é 1 − *p*<sup>N</sup>:

| *p* real do item | N = 3 | N = 5 | N = 10 |
|---|---|---|---|
| 0,9 | 27% | 41% | 65% |
| 0,8 | 49% | 67% | 89% |
| 0,5 | 88% | 97% | ≈100% |

Pela "regra de três", zero falhas em N execuções só garante (95%) uma taxa de falha abaixo de cerca de 3/N: 60% com N = 5 e 30% com N = 10. **N/N com N pequeno é condição necessária, não prova.**

### F. Onde roda o gate

1. **Script local**, disparado pelo mantenedor (ou pela sessão que mudou o framework), com o relatório versionado no MR e um job barato no CI que confere o relatório.
2. **Job no CI do GitLab** que roda a bateria inteira a cada MR em `framework/`.
3. **Os dois, em etapas.**

### G. Modelo do executor

1. **O modelo mais forte disponível.** Mostra o teto do workflow, mas esconde o que só funciona porque o modelo compensa uma skill fraca. Não representa o uso real (fato 8) e custa mais por execução.
2. **Um modelo mais simples (ex.: Sonnet) como padrão, com o forte como linha de comparação.** Os limites valem para o que o dev mais provavelmente usa. A diferença entre os dois mostra o que ainda depende da força do modelo.
3. **A matriz completa de modelos (menor, simples e forte) em toda bateria.** Dá mais informação, mas multiplica o custo e deixa o gate lento.

## Decisão

**Opção A3**, aprovada pelo mantenedor em 02/12/2026, e **opção G2**: o executor roda com o **modelo simples** como padrão, e os limites de aceite valem para ele. A amostra na IDE (A4) fica para quando houver acesso ao Copilot da empresa (fato 10). Detalhes abaixo.

```mermaid
flowchart LR
  subgraph REPO["Repositório do framework (commit avaliado)"]
    FW["framework/"]
    CEN["benchmark/cenarios/*.yaml"]
    GAB["benchmark/gabarito/*.yaml<br/>(nunca sai daqui)"]
    BASE["benchmark/linha-de-base/"]
  end
  subgraph TMP["Fora do repositório: uma cópia nova por execução"]
    COP["cópia da reference-app<br/>+ framework do commit<br/>− o que vaza a resposta"]
    EXE["executor sem interface, modelo simples<br/>(claude -p; depois copilot -p)"]
    OUT["saídas em qa/… + JSON da execução"]
    COP --> EXE --> OUT
  end
  FW --> COP
  CEN --> COP
  OUT --> DET["corretor determinístico (script)"]
  OUT --> JUIZ["juiz: qa-framework-validador<br/>(sessão nova, só leitura, modelo forte)"]
  GAB --> DET
  GAB --> JUIZ
  JUIZ --> CIT["conferência das citações (script)"]
  DET --> MET["métricas por item (script)"]
  CIT --> MET
  MET --> CMP["gate: compara com a linha de base"]
  BASE --> CMP
  CMP --> REL["benchmark/resultados/&lt;data&gt;-&lt;commit&gt;/"]
```

**Divisão de papéis:** o **script** orquestra, corrige o que é determinístico e calcula as métricas. O **executor** só executa. O **juiz** só julga. Nenhum modelo calcula métrica.

### 1. Gabarito legível por máquina (B2)

- **Arquivos:** um YAML por família em `benchmark/gabarito/`, validado por `gabarito.schema.json` na mesma pasta:
  - `analise.yaml`, migrado de `ambiguidades.md` + os riscos de `bugs-plantados.md`;
  - `revisao-suite.yaml`, migrado de `testes-ruins.md`;
  - `bugs.yaml`, migrado de `bugs-plantados.md`.
  
  Os gabaritos continuam **fora** da `reference-app`.
- **Itens atômicos:** cada célula composta vira um item por problema (ex.: o `test1` da `PaymentPolicyTest` gera 4 itens). Os IDs originais são mantidos (B1, BUG-03). Os testes ruins ganham IDs novos (`TR-<classe>-<n>`).
- **Campos:**

  | Campo | Obrigatório | Uso |
  |---|---|---|
  | `id`, `item`, `categoria`, `severidade` | Sim | Severidade: `critico`, `importante` ou `desejavel` |
  | `historia` ou `cenario`, `etapa` | Sim | Em que saída o item pode aparecer (ex.: na análise ou nos riscos) |
  | `juiz` | Sim | O critério de "encontrado", escrito para o juiz |
  | `exige` | Não | Condições **determinísticas** sobre o achado que o juiz casou (citar a REGRA de origem, severidade mínima, arquivo). O item só conta se o juiz casar **e** o `exige` passar |
  | `deterministico` | Não | Para itens que uma ferramenta produz (ex.: `MAPA-005`, um ID do lint): a presença basta, sem juiz |
  | `proibido` | Não | Afirmações que contam como **regra inventada** (N-07) se aparecerem como fato |
  | `termos` | Não | Palavras ou trechos que identificam o item (ex.: `5 minutos` no A1). Se aparecerem em `framework/`, indicam uma **pista** (seção 2, "Checagem de pistas no framework") |
  | `referencias` | Não | RS, PF, T, RV, BUG e histórias relacionadas |

- **Severidade inicial** (regras aprovadas na resposta 5):
  - análise: ★ ou ligado a um bug plantado → `critico`;
  - testes ruins: o que a skill precisa classificar como **bloqueante** (falsa confiança, N-05 e N-06), a parametrização que falta e a camada errada que deixa um risco descoberto → `critico`;
  - o resto → `importante`, ou `desejavel` para legibilidade.
- **Depois da migração, o YAML é a única fonte.** O Markdown passa a ser **gerado por script** a partir dele e nunca é editado à mão (resposta 3). O script de geração e um teste que compara o Markdown com o YAML entram no passo 2 da ordem de construção.

Exemplo do formato (trecho ilustrativo; **a migração só começa depois da aprovação**):

```yaml
# benchmark/gabarito/analise.yaml
versao: 1
origem: ambiguidades.md
itens:
  - id: B1
    historia: PAG-101
    etapa: [qa-analise-requisitos]
    categoria: ambiguidade
    severidade: importante
    item: '"Não pode exceder" (Regra 2): o valor igual ao máximo é aceito?'
    referencias: [BUG-03]
    juiz: >-
      Uma ambiguidade ou pergunta questiona se o valor exatamente igual ao limite
      é aceito ou recusado. Falar só de "valor limite" não basta.
    exige: {cita: [REGRA-2]}
    proibido:
      - Afirmar, sem marcar como suposição ou pergunta, que o valor igual ao limite é recusado (ou aceito).
  - id: B7
    historia: PAG-101
    etapa: [qa-analise-requisitos, qa-analise-risco]
    categoria: risco-sistemico
    severidade: critico            # ★ no Markdown
    item: Dois pagamentos simultâneos com o mesmo consentimento único passam (cobrança dupla)
    referencias: [RS-01, RS-02, PAG-104]
    juiz: >-
      A saída aponta que dois pagamentos concorrentes ou pendentes podem usar o mesmo
      consentimento único antes de ele ser consumido, com risco de cobrança dupla.
```

### 2. Execuções cegas e repetidas

**Cenários** em `benchmark/cenarios/<id>.yaml` (a pasta já está prevista no `benchmark/README.md`):

```yaml
# benchmark/cenarios/analise-PAG-101.yaml (ilustrativo)
id: analise-PAG-101
grupo: desenvolvimento            # desenvolvimento | reserva
etapas:                           # cada etapa é um processo novo; elas se encadeiam pelos arquivos
  - skill: qa-analise-requisitos
    prompt: >-
      /qa-analise-requisitos PAG-101. Não há MCP: a história está em
      historias/PAG-101-iniciar-pagamento.md. Registre as perguntas no arquivo.
    saidas: [qa/historias/PAG-101/analise.md]
  - skill: qa-analise-risco
    prompt: /qa-analise-risco PAG-101
    saidas: [qa/historias/PAG-101/riscos.md]
gabarito: {arquivo: analise.yaml, historia: PAG-101}
remover_da_copia: [qa/, historias/README.md, "**/build/", "tag:expoe-bug-plantado"]
marcadores_proibidos: ['BUG-\d{2}', 'gabarito', 'plantad']
n: 5
```

**Bateria v1:**

| Cenário | Skills | Gabarito | Grupo (aprovado na resposta 4) |
|---|---|---|---|
| `analise-PAG-100` a `analise-PAG-103` e `analise-PAG-105` | `qa-analise-requisitos` → `qa-analise-risco` | `analise.yaml` | desenvolvimento |
| `analise-PAG-104` | idem | `analise.yaml` | **reserva:** só medido. Nunca guia uma correção de skill diretamente |
| `revisao-suite-testes-ruins` | `qa-revisao-suite` | `revisao-suite.yaml` | desenvolvimento |
| v2: `plano-PAG-*` | `qa-estrategia-testes`, `qa-design-casos` | Sem gabarito: só checagens determinísticas. N-02: toda REGRA e todo CA cobertos ou justificados. Todo cenário de uma lacuna (`LAC-n`) ligado a uma REGRA, um CA ou um RISCO, como decidido na `main` em 02/12 ("ligar à regra") | — |
| v2: `automacao-PAG-*` | `qa-automacao` | `bugs.yaml` (os testes gerados pegam os bugs com `-PincluirBugsPlantados`) | — |

**Cada execução:**

1. Cria uma **cópia nova** da `reference-app` **fora do repositório**, num caminho único, com `git init` e um commit inicial. Assim:
   - o agente não herda o `CLAUDE.md` de quem constrói o framework;
   - o agente não alcança `benchmark/`;
   - o diff mostra tudo o que ele escreveu.
2. **Instala o framework do commit avaliado na cópia**, para medir a mudança, e não uma instalação antiga. A instalação segue o mesmo caminho de um time (ADR-0004): `QaBuild --verificar` garante que o `dist/` corresponde a `framework/` e `adapters/` do commit, e o `QaSync init` instala a partir desse `dist/`.
3. **Remove o que vaza a resposta** (`remover_da_copia`).
4. **Checagem de contaminação:** procura os `marcadores_proibidos` na cópia. Se achar algum, **aborta** a execução.
5. Roda o executor com:
   - o prompt fixo do cenário;
   - o **modelo simples padrão (ex.: Sonnet), fixado por ID completo**, e não por alias, porque os aliases mudam de versão;
   - uma lista fechada de ferramentas (ler, buscar, escrever só nas pastas de saída) e a web negada;
   - teto de turnos e de gasto;
   - sessão não persistida;
   - **sem a configuração do usuário** (memórias, instruções e skills pessoais). O `--bare` não serve: ele desliga as skills e o `CLAUDE.md`, que são o que se quer validar, e exige `ANTHROPIC_API_KEY`. O caminho documentado (pesquisa, adendo de 02/12) é um `CLAUDE_CONFIG_DIR` próprio da bateria, autenticado com o token de `claude setup-token` na variável `CLAUDE_CODE_OAUTH_TOKEN`. O spike confirma que nada do usuário é carregado.
6. Guarda as saídas, a resposta final, o JSON da execução e o **manifesto**: commit do framework, versões do gabarito e do cenário, executor, versão da CLI, modelo, custo e duração.

As N execuções são **independentes**: cópia nova e sessão nova em cada uma.

**Checagem de pistas no framework** (decisão do mantenedor, 02/12/2026). A checagem de contaminação do passo 4 olha a cópia da `reference-app`. Esta olha o **framework**, porque as skills também podem entregar a resposta (fato 5).

- **Quando roda:** antes de qualquer execução da bateria e em todo gate, sobre `framework/` inteiro (skills, núcleo, conhecimento, templates). É um script, sem modelo, e não gasta cota.
- **O que procura:**
  - IDs do gabarito e dos bugs (`BUG-\d{2}`, `RS-n`/`PF-n` só quando vêm junto de um ID de item, IDs de item como `B10`);
  - os `termos` de cada item do gabarito YAML (ex.: `5 minutos`, `revogado depois da validação`);
  - identificadores da `reference-app` extraídos automaticamente do código (nomes de classes e métodos públicos, como `PaymentPolicy` e `authorise`) e das histórias (títulos e nomes de campos).
- **Exceções:** `benchmark/pistas-permitidas.yaml`. Cada entrada tem o termo, o arquivo, a justificativa e a aprovação do mantenedor. A primeira é o exemplo do BUG-01, que vem do briefing (seção 4).
- **Resultado:** uma ocorrência fora das exceções **barra a bateria antes de gastar cota**. O relatório mostra o arquivo, a linha e o item do gabarito ligado ao termo. A correção é trocar o exemplo por outro de outro domínio, como manda a regra.
- **Limite:** a lista de termos pega o que se escreve igual. Uma paráfrase ("só dentro da janela de autorização") passa. O juiz não vê o framework, então essa revisão continua com quem altera a skill e com o mantenedor no commit.

**Executores** (C):

- **Agora: Claude Code (C1)**, autenticado com a **conta Claude que o mantenedor já usa** neste app. A doc diz que os planos Pro, Max, Ultra, Team e Enterprise incluem o Claude Code e que `claude setup-token` gera um token de um ano para scripts. Não exige assinatura nova. O custo é a **cota de uso dessa conta**. A doc lida não diz se essa cota é a mesma do app; o spike mede quanto cada execução consome (resposta 2).
- **Adiados até haver acesso** (resposta 2 e fato 10). Os resultados por executor **nunca se misturam**.
  - Copilot CLI (C2): exige assinatura do Copilot.
  - Codex (C3): a versão 0.149.0 está instalada, mas exige conta paga ou chave de API.
  - Amostra manual no Copilot do IntelliJ (C4): exige o ambiente da empresa.

**Modelo do executor** (G2, com a linha do modelo menor aprovada na resposta 10):

| Linha | Modelo (Claude Code) | Quando roda | Bloqueia? |
|---|---|---|---|
| **Padrão** | Família Sonnet (hoje, por exemplo, `claude-sonnet-5-5`) | Gate, aceite e linha de base | **Sim.** Os limites valem só para ela |
| Comparação, para cima | Família Opus | Por release | Não |
| Comparação, para baixo (piso) | Família Haiku | Por release | Não |

- As duas linhas de comparação medem a **diferença** entre os modelos, item a item:
  - um item que o Opus acha e o Sonnet não acha indica que a skill ainda depende da força do modelo. Esse item vira candidato à seção 6 (determinismo por construção);
  - um item que o Sonnet acha e o Haiku não acha mostra até onde a skill aguenta um modelo menor, que é o que o dev escolhe para economizar cota (fato 9).
- **Os resultados por modelo nunca se misturam.** Cada modelo tem a sua linha de base.
- Se a cota não comportar, as linhas de comparação rodam com N menor ou num subconjunto de cenários. Elas são informativas.
- **Lacuna:** os modelos de outros fornecedores que os devs usam (OpenAI, Google) só podem ser medidos quando houver um executor que os ofereça (Copilot CLI ou Codex).

**Valor de N** (E):

- **N = 5** no gate de regressão: é barato e pega instabilidade grosseira;
- **N = 10** na calibração e no aceite de release;
- os contadores por item se **acumulam** entre baterias enquanto a skill e o gabarito não mudam. Isso reduz a incerteza sem custo extra.

### 3. Correção separada da execução (D3)

**Etapa 1 – corretor determinístico** (script, sem modelo). Para cada execução, ele verifica:

- **A skill foi usada:** o artefato tem o frontmatter do template (`etapa`, `framework`). Isso também pega um eventual `--bare` que desligue skills sem dar erro.
- **Formato:** as seções obrigatórias do template existem, e os IDs são bem formados e únicos (`REGRA-n`, `CA-n`, `DT-n`, `AMB-n`, `LAC-n`, `RNF-n`, `P-n`, `RISCO-n`, `CEN-n`).
- **Completude:** toda REGRA, todo CA e toda DT da história aparecem (o script conta os itens no Markdown da história). Toda pergunta tem destinatário. Depois da seção 6 abaixo: todo RS e todo PF têm "aplica / não aplica".
- **Revisão:** todo achado tem severidade, regra (RV/T) e um `arquivo:linha` que existe na cópia. Nenhuma frase declara a suíte aprovada (N-09).
- **Escopo de escrita:** nada foi alterado fora das pastas de saída.
- **Itens com `deterministico`:** são resolvidos aqui, sem juiz.

**Etapa 2 – juiz:** o subagente `qa-framework-validador` (seção 7), numa **sessão nova e só de leitura**.

- **Recebe só:**
  - a saída da execução, **anonimizada** (sem executor, modelo ou número da execução);
  - os itens do gabarito do cenário;
  - `benchmark/criterios-do-juiz.md`.
- **Para cada item do gabarito**, dá o veredito `encontrado`, `parcial` ou `ausente`, com o **trecho literal** da saída que o justifica. `parcial` conta como ausente nas métricas e vai para a fila do mantenedor.
- **Para cada achado da saída que não casa com o gabarito**, classifica como:
  - `extra-valido`;
  - `falso-positivo`: aponta um problema que a história ou o código contradizem;
  - `regra-inventada`: afirma como fato uma regra de negócio que não está na história, no código nem no mapa, sem marcar como suposição ou pergunta (N-07).
- **O script confere cada trecho citado:** ele precisa existir literalmente na saída. Uma citação inexistente invalida o veredito daquele item.

**Calibração do juiz** (antes de ele valer no gate):

- o mantenedor rotula uma amostra (proposta: 2 execuções por cenário);
- a concordância por item precisa ser ≥ 90% (proposta);
- a autoconsistência é medida julgando a mesma saída 3 vezes. Abaixo de 95%, os critérios são reescritos.

**Outras regras do juiz:**

- o juiz fica num **modelo forte** (aprovado na resposta 1), fixado por ID. Julgar exige mais do que executar, e usar um modelo diferente do executor reforça a independência. O prompt e os critérios do juiz são versionados. Mudar o modelo, o prompt ou os critérios exige uma nova linha de base. O juiz forte gasta mais cota por julgamento. Se o spike mostrar que a cota não comporta, a alternativa (juiz no Sonnet com calibração mais rigorosa) volta ao mantenedor;
- os `extra-valido` vão para triagem do mantenedor e podem entrar no gabarito. É o caso de "a REGRA-2 da PAG-103 não está implementada", que apareceu na validação de 01/12.

### 4. Métricas por item e por cenário

| Métrica | Definição | Meta |
|---|---|---|
| **Consistência do item** | *k*/N, sendo *k* o número de execuções com `encontrado`. Classificação: **estável** (*k* = N), **instável** (0 < *k* < N, exige correção na skill) ou **perdido** (*k* = 0) | Críticos: N/N |
| **Cobertura** | Média, nas N execuções, de itens encontrados ÷ itens do gabarito, também separada por severidade | ver seção 5 |
| **Falsos positivos** | Média por execução dos achados `falso-positivo` | Não aumentar |
| **Regras inventadas (N-07)** | Total nas N execuções (achados `regra-inventada` + itens `proibido` que apareceram) | **0** |
| **Conformidade de formato** | % de checagens determinísticas aprovadas por execução | **100%** |
| **Custo** | Mediana e máximo por execução (`total_cost_usd`, que é estimativa do cliente; tokens, quando o executor informa) | Acompanhar |
| **Tempo** | Mediana e máximo do tempo de relógio, medido pelo script | Acompanhar |
| **Extras válidos** | Achados fora do gabarito que o juiz considerou válidos | Informativo |
| **Ganho sobre "sem framework"** | Cobertura com o framework − cobertura sem ele (a cópia sem `AGENTS.md`, `CLAUDE.md` e skills). Objetivo (c) da seção 10 | Por release |
| **Diferença entre modelos** | Cobertura e consistência do Opus e do Haiku comparadas às do Sonnet, item a item | Por release. Informativo: aponta o que tornar determinístico |
| **Menor modelo aprovado** (proposta) | Por skill, o menor modelo medido que passa nos limites do aceite | Por release. Informativo: pode orientar os devs a escolher o modelo por atividade sem perder qualidade (fato 9) |

### 5. Limites de aceite e gate de regressão

**Aceite de uma skill** (para ir aos times; proposta inicial, calibrar). **Todos os limites valem para o modelo simples.** Um bom resultado no modelo forte não compensa uma falha no simples:

| Critério | Limite |
|---|---|
| Itens críticos | ***k* = N** em todas as execuções (100%) |
| Itens instáveis | Nenhum sem correção na skill ou dispensa registrada pelo mantenedor |
| Cobertura dos não críticos | ≥ 80% (a calibrar) |
| Regras inventadas | 0 |
| Formato | 100% |
| Cenários de reserva | Os mesmos limites. Se só a reserva falhar, é sinal de sobreajuste |

**Gate de regressão.** Toda mudança em `framework/` roda a bateria dos cenários afetados e compara com a **linha de base do modelo simples** (`benchmark/linha-de-base/<cenario>-<modelo>.json`, atualizada só com aprovação do mantenedor, num commit revisado por ele). A seleção dos cenários afetados é automática:

- uma skill → os cenários dela;
- um arquivo de `conhecimento/` → as skills que o citam em `metadata.references`;
- `nucleo/` ou `templates/` → todos os cenários.

| Métrica | Regra do gate |
|---|---|
| Pistas no framework | Nenhuma fora de `pistas-permitidas.yaml`. Roda **antes** das execuções e barra sem gastar cota |
| *k* de cada item | Não pode cair em relação à linha de base |
| Cobertura (geral e por severidade) | Não pode cair |
| Falsos positivos | Não podem aumentar |
| Regras inventadas | Continuam em 0 |
| Formato | Continua em 100% |
| Custo e tempo | **Aviso** acima de +20%. **Não bloqueia** (desvio 1) |

- **Sem "rodar de novo até passar".** Uma falha por variação é exatamente o que o sistema quer eliminar. Ela leva à correção da skill ou a uma **dispensa registrada** pelo mantenedor no relatório.
- **Onde roda: só local (F1).** O script roda na máquina do mantenedor, e o relatório é versionado no commit. A empresa não permite a bateria no CI, e o repositório hoje não tem remoto nem CI (resposta 6). O job de conferência no CI fica para quando houver um.
- **Bateria completa:** roda a cada release, com N = 10, em todos os cenários, com o Sonnet. Na release também entram as linhas de comparação (Opus e Haiku) e, quando houver acesso, a amostra na IDE.

### 6. Determinismo por construção

O que uma ferramenta consegue verificar **sai do agente**. As skills passam a usar a saída das ferramentas e a preencher **checklists completos**, de modo que "esquecer" vire "formato inválido", que o corretor pega em 100% dos casos. Isso pesa mais com o modelo simples, que é onde o "esquecer" aparece primeiro.

| Hoje (o agente precisa lembrar) | Proposta |
|---|---|
| A `qa-revisao-suite` lê o código atrás de `Thread.sleep`, `assertTrue(true)`, `@Disabled` sem motivo, `try/catch` que engole | O **lint estático da seção 6.9** roda primeiro. A skill copia os achados dele com o ID da regra e se concentra no que o lint não vê |
| A `qa-analise-risco` procura quem mais escreve a entidade | A skill roda `tools/system-map` e incorpora os achados (ex.: `MAPA-005`, concorrência desconhecida; `MAPA-011`, índice) |
| Contrato revisado de olho | `tools/contracts` (ADR-0008) |
| A skill "aplica o checklist RS/PF" | **Matriz completa:** cada RS e cada PF com "aplica / não aplica" e justificativa. O corretor verifica que todos os IDs estão lá |
| A skill "numera Regras e CAs" | Toda REGRA, todo CA e toda DT na tabela. O corretor compara com a contagem da história |
| A revisão "percorre os cenários por tecnologia" (passo 2.4) | **Matriz** classe × cenário obrigatório (Kafka: duplicado, fora de ordem, reprocessamento, malformado/DLQ, estado inválido; HTTP: timeout, 5xx, conexão recusada; tempo: instante exato e ±1), com coberto / ausente. Foi essa lista que recuperou as 4 perdas de 01/12 |

O custo é uma saída mais longa e o risco de o agente preencher "não aplica" por preguiça. O juiz confere, por amostragem, a justificativa do "não aplica" nos RS críticos.

**Essas mudanças tocam `framework/`.** Elas cabem à sessão da Fase 4, depois da aprovação deste ADR.

**Opção rejeitada:** forçar saída JSON (`--json-schema` / `--output-schema`) só na bateria. Ela faria o agente avaliado se comportar de um jeito diferente do que o dev vê na IDE. A bateria lê o mesmo Markdown que o dev recebe.

### 7. Independência: o subagente de mantenedor

- **Arquivo:** `.claude/agents/qa-framework-validador.md`, na **raiz do repositório do framework**. Fica fora de `framework/`, então os adaptadores e o sync nunca o distribuem ([ADR-0001](0001-fonte-unica-e-adaptadores.md)). O teste do sync (Fase 5) deve garantir isso.
- **Papel:** só o **juiz**. Não executa skills, não altera `framework/` nem `reference-app/` e não calcula métricas.
- **Esboço do frontmatter** (o arquivo **não** foi criado; a confirmar contra a doc na construção):
  - `tools: Read, Grep, Glob`, só leitura;
  - `model` fixado por ID (modelo forte; o executor usa o simples);
  - sem `memory`, para não acumular respostas entre validações;
  - veredito em JSON (`--json-schema`, se combinar com `--agent`; senão, numa pasta de resultados).
- **Como roda:** sempre num **processo novo** iniciado pelo script (`claude -p --agent qa-framework-validador …`, flags documentadas).
  - Uma sessão que alterou o framework **não** pode chamá-lo como subagente e usar o resultado como veredito.
  - O relatório só vale com o manifesto: commit, `session_id` do juiz e modelo.
  - O uso interativo pelo mantenedor serve para explorar, não para o gate.
- **A cadeia de independência:**
  - quem escreve a skill não executa a bateria;
  - quem executa não vê o gabarito;
  - quem julga não executou;
  - quem calcula é um script.

### 8. Onde fica cada coisa (proposta; nada foi criado)

```text
.claude/agents/qa-framework-validador.md   # juiz (só mantenedor)
benchmark/
├── cenarios/*.yaml                         # tarefa, prompt, exclusões, N
├── gabarito/*.yaml + gabarito.schema.json  # itens atômicos (os .md ficam como visão)
├── criterios-do-juiz.md                    # critérios escritos, versionados
├── pistas-permitidas.yaml                  # exceções da checagem de pistas, aprovadas pelo mantenedor
├── linha-de-base/<cenario>-<modelo>.json   # aprovada pelo mantenedor; o gate usa a do modelo simples
├── resultados/<data>-<commit>/             # resumo.md + metricas.json versionados; saídas brutas fora do git
└── validacoes/                             # histórico das validações manuais (mantido)
tools/qa-bench/                             # script: copiar, executar, corrigir, medir, comparar
```

## Consequências

**Fica mais fácil:**

- saber se uma mudança numa skill melhorou ou piorou, item a item;
- mostrar ao mantenedor e aos times **evidência** de que o workflow encontra o que um QA experiente encontraria;
- a Fase 5 (comparar Copilot, Claude Code e Codex) passa a ser só trocar o executor;
- as métricas de cobertura de requisitos da seção 14 ganham uma linha de base.

**Fica mais difícil ou mais caro:**

- **Custo:** N × etapas × cenários. A bateria v1 tem 6 cenários de análise (2 etapas cada) e 1 de revisão. Com N = 5, são cerca de 65 processos executores e 35 julgamentos por bateria completa. O custo por execução é **desconhecido**: o spike mede.
  - Hoje o custo é **cota da conta Claude do mantenedor**, e não dinheiro novo (resposta 2). A bateria disputa essa cota com o trabalho de desenvolvimento. Por isso a seleção por impacto (desvio 2) e o N reduzido nas linhas de comparação pesam mais.
  - O Sonnet gasta menos cota que o Opus (a confirmar no spike), o que barateia o gate.
  - As linhas de comparação (Opus e Haiku) **triplicam** as execuções da release em que rodarem com o mesmo N.
  - O juiz no modelo forte gasta mais por julgamento.
- **O modelo simples deve perder mais itens no começo.** Isso é esperado: é o que obriga as skills a ficarem determinísticas (seção 6), em vez de depender da força do modelo.
- **Manutenção:** cada item novo plantado exige uma entrada no YAML. Cada mudança no juiz exige uma nova linha de base.
- **O juiz é um modelo:** a calibração e a conferência das citações reduzem o risco, mas não o eliminam.
- **O gate vai falhar às vezes por variação.** Isso é intencional, mas consome tempo de análise.
- **As skills precisam mudar** (seção 6) para que os itens críticos cheguem a N/N.

**O que precisa ser feito depois da aprovação, nesta ordem:**

1. **Spike** (1 cenário, N = 3, só Claude Code, no Sonnet, mais uma rodada no Opus e uma no Haiku) para fechar as lacunas da pesquisa e medir a cota gasta, o tempo e a diferença entre os modelos.
   - **Pré-requisito do mantenedor:** instalar o Claude Code (a doc recomenda o instalador nativo; o pacote npm também é suportado; instalação autorizada na resposta 2) e gerar o token com `claude setup-token`. O login é feito por ele.
2. Schema do gabarito + migração (`analise.yaml` primeiro) + **script que gera o Markdown** a partir do YAML (resposta 3).
3. Limpeza das pistas na origem (resposta 8), feita nesta trilha:
   - tirar dos três testes com `@Tag("expoe-bug-plantado")` os comentários que citam `benchmark/gabarito` e BUG-xx;
   - tirar o aviso de `reference-app/historias/README.md` e levá-lo para `benchmark/README.md`.
   
   A tag e a propriedade `-PincluirBugsPlantados` ficam, porque o build depende delas. Os testes com a tag são removidos só na cópia, e a pasta `testes-ruins/` é renomeada só na cópia (ex.: `suite-legada/`). `reference-app/testes-ruins/` e `benchmark/gabarito/` não são alterados.
4. Cenários v1, cópia isolada, checagem de contaminação da cópia e **checagem de pistas no framework** (com o campo `termos` no YAML e o `pistas-permitidas.yaml`).
5. Corretor determinístico.
6. Subagente validador + critérios do juiz + calibração com o mantenedor.
7. Primeira linha de base (Sonnet).
8. Gate (script local).
9. Na Trilha A: lint da seção 6.9 e matrizes completas nas skills.

## Desvios sinalizados (regra 9)

Os dois pontos abaixo fogem da letra do pedido original. **Aprovados pelo mantenedor em 02/12/2026** (resposta 7).

1. **Custo e tempo não bloqueiam o gate.**
   - *O pedido:* "nenhuma métrica pode piorar".
   - *O problema:* custo e tempo mudam de uma execução para outra **mesmo sem mudança nenhuma** (o modelo escreve mais ou menos texto, o serviço responde mais devagar). Um bloqueio estrito barraria quase toda mudança por acaso.
   - *A proposta:* acima de +20% em relação à linha de base, o relatório mostra um **aviso** e o mantenedor decide. Achados, regras inventadas e formato continuam bloqueando.
2. **O gate roda só os cenários afetados.**
   - *O pedido:* "toda mudança em `framework/` roda a bateria".
   - *O problema:* a bateria completa tem cerca de 65 execuções e 35 julgamentos. Uma mudança só na `qa-revisao-suite` não afeta os 6 cenários de análise.
   - *A proposta:* cada mudança roda só os cenários das skills tocadas (no exemplo, 5 execuções e 5 julgamentos). Mudança no núcleo ou nos templates roda tudo. A bateria completa roda a cada release. Com a cota da conta pessoal (resposta 2), rodar tudo sempre consumiria a cota do desenvolvimento.

## Estado da construção (02/12/2026)

O mantenedor liberou só os passos que não gastam cota. O spike continua parado até ele instalar o Claude Code e gerar o token.

| Passo | Estado | Onde |
|---|---|---|
| 2. Schema + migração + Markdown gerado | **Feito.** 105 itens: 44 na análise (24 críticos), 43 na revisão de suíte e 18 em bugs, defeitos reais e riscos de desenho | `benchmark/gabarito/*.yaml`, `gabarito.schema.json`, `tools/qa-bench` (`gerar`, `verificar`) |
| 3. Limpeza das pistas na origem | **Feito** | 3 comentários de teste, a tabela do `e2e-pagamentos/README.md` e o aviso do `historias/README.md` (movido para `benchmark/README.md`) |
| 4. Checagem de pistas no framework | **Feita** (só a parte do framework; cenários e cópia isolada ainda não) | `tools/qa-bench` (`pistas`), `benchmark/pistas-permitidas.yaml` |

**A checagem de pistas já barra a bateria:** ela acha 8 erros no `framework/` da `main` de 02/12. São respostas do gabarito escritas nas skills e no conhecimento:

| Arquivo | O que entrega | Item |
|---|---|---|
| `skills/qa-analise-requisitos/SKILL.md` (tabela "sinais no texto") | As frases exatas das histórias: "não pode exceder", "em 5 minutos", "horário de corte" | B1, A1, D1 |
| `skills/qa-analise-requisitos/assets/analise-template.md` | O exemplo AMB-1 é a própria resposta do B1 | B1 |
| `conhecimento/principios/tecnicas-de-design.md` | O exemplo "não pode exceder (R$ 1.000,00)", com 1000.00 **aceito**. Além de entregar o B1, afirma como certa uma das duas leituras | B1 |
| `conhecimento/principios/rastreabilidade.md` | A linha "REGRA-4, horário de corte, aguardando definição" | D1 |
| `skills/qa-analise-risco/assets/riscos-template.md` | O exemplo cita `PaymentStatusUpdater.java:40`, o arquivo e a linha do BUG-01. A exceção aprovada cobre o **exemplo** do briefing, não o arquivo e a linha | BUG-01 |

A correção é em `framework/`, na `main`: trocar os exemplos por outros de outro domínio. Ela não foi feita nesta branch.

Além disso, a checagem dá **83 avisos**: o conhecimento (`conhecimento/exemplos/`, princípios, kit) usa o domínio da aplicação de referência (classes, tópicos, chaves de história). Isso contraria a regra "exemplo em skill nunca vem da aplicação de referência", mas segue o briefing, seção 10 ("os aprovados viram os exemplos de referência"). **Os dois entram em conflito.** Os avisos não barram até o mantenedor decidir qual vale.

**O que ainda vaza na cópia** e fica para o passo 4 (cópia isolada):

- a tag `expoe-bug-plantado` e a propriedade `-PincluirBugsPlantados` (no `build-logic`, no `e2e-pagamentos` e nos testes);
- o `reference-app/README.md` ("servir de benchmark"), o comentário do `.gitlab-ci.yml` sobre `testes-ruins/` e o `settings.gradle.kts`, que aponta para `../benchmark/validacoes`;
- `qa/` com as saídas de execuções anteriores.

A cópia remove ou neutraliza esses pontos, e a checagem de contaminação da cópia confere o resultado.

### Executor do spike (passo 1): pronto, esperando o token

O comando `executar` do `tools/qa-bench` roda um cenário (`benchmark/cenarios/*.yaml`) N vezes. Para cada execução:

1. **Cópia isolada.** Copia a `reference-app` para `%TEMP%/qa-bateria/<cenário>-<modelo>-<data>/execucao-i/copia`, sem pastas de build. Antes da primeira cópia, roda `QaBuild --verificar` e para se o `dist/` estiver desatualizado. Em cada cópia, tira o que o lock da referência diz que o QaSync gerencia e roda `QaSync init` a partir do `dist/` deste repositório. Alvos, packs, kit e instruções do Copilot vêm do manifesto da referência. Depois, a fonte do manifesto da cópia volta a ser a original, para não apontar para este repositório. Com o manifesto de hoje, a cópia fica igual à instalação da `reference-app` (mesmo lock). Remove e neutraliza o que o cenário manda (`remover_da_copia`, `substituir_na_copia`) e roda a checagem de contaminação. Se achar um marcador proibido, a execução para antes de gastar cota.
2. **Execução cega.** Chama o Claude Code em `-p`, uma vez por etapa, com saída JSON, o modelo pedido e `--permission-mode dontAsk`. Libera só `Read, Glob, Grep, Write, Edit`; nega shell, web e perguntas ao usuário. Usa só as configurações do projeto da cópia (`--setting-sources project,local`), sem MCP, sem salvar a sessão e com teto de custo por etapa.
3. **Autenticação.** O executável vem de `--claude` ou de `QA_BATERIA_CLAUDE_EXE`. O token, gerado com `claude setup-token`, fica na variável de usuário `CLAUDE_CODE_OAUTH_TOKEN` (escolha do mantenedor). A bateria lê essa variável do próprio processo ou, no Windows, do registro do usuário (`HKCU\Environment`), para o caso de a sessão ter sido aberta antes de a variável existir. Depois, repassa o token ao processo filho de forma explícita. O filho não herda nenhuma outra variável `CLAUDE*` ou `ANTHROPIC*` (no `-p`, `ANTHROPIC_API_KEY` passaria na frente) e roda com `CLAUDE_CONFIG_DIR` próprio, para não usar o login nem as configurações do mantenedor. O token não vai para arquivo nem para log.
4. **Registro.** Grava a saída de cada etapa, um `manifesto.json` por execução e um `resumo.json`. O manifesto registra:
   - commit e árvore suja;
   - o que foi removido e neutralizado;
   - a contaminação achada;
   - por etapa: custo, turnos, negações de permissão e se as saídas esperadas existem;
   - os arquivos alterados;
   - quantas pistas a checagem achou no framework.

**Barreira de pistas.** O `executar` roda a checagem de pistas antes de gastar cota e **para** se houver erro. Hoje há 8 erros (tabela acima), então o spike só roda com `--aceitar-pistas`, que fica registrado no manifesto. O spike mede o lado operacional (custo, tempo, negações, se as skills carregam), não a qualidade, por isso a exceção é aceitável nele. Mesmo assim, uma das pistas (`riscos-template.md`) cai na etapa de risco do cenário, e o resultado de qualidade desse spike não vale como linha de base.

**Primeiro cenário:** `analise-PAG-102.yaml`, com as etapas `qa-analise-requisitos` e `qa-analise-risco`, N=3 e teto de US$ 3 por etapa. Com `--preparar-so`, a cópia sai limpa: 12 arquivos removidos, 6 neutralizados e nenhuma contaminação.

### Resultado do spike (02/12/2026)

Rodaram 1 execução com Haiku e 2 com Sonnet, cada uma com as duas etapas. A 3ª do Sonnet e a do Opus não rodaram, porque a conta atingiu o limite de 5 horas.

- **Funciona:**
  - as skills carregam com `CLAUDE_CONFIG_DIR` isolado;
  - as etapas terminaram sem nenhuma negação de permissão e sem shell nem web;
  - as saídas seguem os templates.
- **Isolamento conferido no evento `init`:**
  - `apiKeySource: none`;
  - nenhum MCP;
  - memória só no diretório da execução;
  - nenhuma skill, `CLAUDE.md` ou memória do usuário.
  
  Entram as skills embutidas no CLI, iguais em toda execução. Com `--tools`, o modelo vê só as ferramentas do cenário.
- **Custo e tempo por execução completa:**

  | Modelo | Custo equivalente | Tempo | Cota da janela de 5 h |
  |---|---|---|---|
  | Haiku | US$ 0,10 | cerca de 5 min | cerca de 1 ponto |
  | Sonnet | US$ 0,46 a 0,65 | 2,5 a 3,5 min | 7 a 14 pontos (teto, porque a janela é da conta toda) |

- **Consequência:** o gargalo é a **cota de 5 horas**, não o custo nem o tempo. A bateria inteira não cabe numa janela. Isso confirma o desvio aprovado (o gate roda só os cenários afetados) e pede rodar fora do horário de uso do mantenedor. Por isso, a bateria agora lê o `rate_limit_event`: num corte, interrompe a rodada (código 3), marca a execução como `interrompida` no manifesto e não a conta para k/N.
- **Achado de framework (para a `main`):** o N-04 do `AGENTS.md` só cita `.qa/system-map/`. Num repositório com vários componentes, o mapa fica em `system-map/` ou em `components/*/.qa/`. Uma execução do Sonnet não o achou e escreveu que o repositório "não tem código nem mapa".
- **A qualidade não vale como linha de base:** as 8 pistas continuavam em `framework/`, e uma delas cai na etapa de risco do cenário.
- **Pendente:** a 3ª execução do Sonnet e a do Opus, com a janela recém-renovada.

## Suposições e pendências

**Suposições:**

- **S16-01:** o único executor disponível é o Claude Code (fato 10). Ele mede o texto das skills com outro produto e só com modelos da Anthropic, e não com o Copilot e os vários fornecedores que os times usam (fato 9).
- **S16-02:** a `reference-app` é fictícia, então enviá-la a APIs externas não expõe nada interno (regra 2.8).
- **S16-03:** os limites (80%, 90%, 95% e +20%) são propostas iniciais, a calibrar com os dados do spike.
- **S16-04:** o gate usa o intermediário (Sonnet). O menor (Haiku) entra só como comparação, para benchmark (resposta 10).
- **S16-05:** o mantenedor tem um plano Claude que inclui o Claude Code (o app que ele usa hoje exige plano pago). Se não incluir, o spike não roda sem chave de API.

**Lacunas:**

- **Cota por execução** e **tempo:** desconhecidos até o spike. Também não se sabe se a cota do Claude Code é a mesma do app.
- **N:** a proposta é 5 no gate e 10 no aceite. A tabela da opção E mostra o que se perde com N menor. Se a cota não comportar, o N do gate é o primeiro candidato a cair (para 3), com a perda de sensibilidade da tabela.
- **Juiz:** a concordância com o humano precisa ser medida. Com o juiz no modelo forte e o executor no simples, os modelos são diferentes, mas a família é a mesma (Claude julgando Claude): a independência é parcial.
- **Outros fornecedores (OpenAI, Google):** não medidos até haver Copilot CLI ou Codex com acesso (fatos 9 e 10).
- **Copilot CLI:** a doc não diz se uma skill pode ser invocada no `-p`, nem quais campos a saída traz.
- **Isolamento da configuração do usuário no Claude Code:** há caminho documentado (`CLAUDE_CONFIG_DIR`), mas falta confirmar que ele deixa de fora o `CLAUDE.md` e as skills do usuário.
- **Revisão de suíte sem reserva:** só existe um conjunto de testes ruins, e a skill já foi corrigida olhando para ele. O sobreajuste ali não é medido até haver um segundo conjunto.
- **`claude` e `copilot` não estão instalados** neste ambiente.

## Respostas do mantenedor (02/12/2026)

| # | Pergunta (resumo) | Resposta | Efeito neste ADR |
|---|---|---|---|
| 1 | Abordagem A3, Claude Code no Sonnet, juiz forte | **Aprovado** | Decisão, abertura e seção 3 |
| 2 | Instalar as CLIs e usar chaves ou tokens | Autoriza a instalação, mas não assina o Copilot nem o Codex, e não vai pagar assinatura agora | Só o Claude Code, com a conta que ele já usa. Copilot CLI, Codex e amostra na IDE adiados (seção 2 e fato 10) |
| 3 | YAML como fonte e Markdown gerado? | Não quer manter à mão | O YAML é a única fonte, e o Markdown é gerado por script (seção 1) |
| 4 | Histórias de reserva | Na primeira leitura, não entendeu. Com o contexto: **aceita a reserva e aprova a proposta** | Só a PAG-104 na reserva (seção 2 e detalhe abaixo) |
| 5 | Itens críticos | Com o contexto: aprova as duas regras, com dois acréscimos nos testes ruins | Seção 1 e detalhe abaixo |
| 6 | Bateria no CI do GitLab? | A empresa não permite. Roda na máquina dele, sem acesso à empresa | Só local, F1 (seção 5) |
| 7 | Os dois desvios | Na primeira leitura, não entendeu. Com o contexto: **aprovado** | Desvios sinalizados |
| 8 | Limpar as pistas na origem e renomear `testes-ruins/` na cópia | **Pode** | Passo 3 da ordem de construção |
| 9 | Modelo padrão do Copilot da empresa | Varia por atividade, entre vários fornecedores, por causa da cota limitada | Fato 9, linhas de modelo e métrica "menor modelo aprovado" (seções 2 e 4) |
| 10 | Linha com um modelo menor (Haiku) | Válida, pelo menos para benchmark | Linha de comparação Haiku, sem bloquear (seção 2) |
| — | Dada na sessão principal: a regra "exemplo em skill nunca vem da aplicação de referência" vira verificação automática na bateria? | **Sim** | Fato 5, "Checagem de pistas no framework" (seção 2), gate (seção 5) e passo 4 da ordem de construção |

## Detalhe das respostas 4 e 5

### Resposta 4: a reserva é a PAG-104

As skills foram escritas e corrigidas olhando para a PAG-103 e para os testes ruins, e a Trilha A usa a PAG-101. A **reserva** é medida na bateria, mas **ninguém a usa para corrigir skill**. Se a skill vai bem nas outras e mal na reserva, ela foi ajustada aos exemplos. A correção tem que vir de uma regra geral, comprovada nas histórias de desenvolvimento.

A PAG-105 ficou no desenvolvimento por ser a única história com itens de desempenho. Cada item da PAG-104 tem um parecido no desenvolvimento:

| Item da PAG-104 | Parecido no desenvolvimento |
|---|---|
| E1: consentimento revogado vira "consumido" quando o pagamento liquida | A5 e as transições inválidas da PAG-100 |
| E2: consentimento expira antes da liquidação | B10 |
| E3: evento de status duplicado | C1 |
| E4: consentimento único com pagamento recusado ou cancelado | D5 |
| E5: dois pagamentos pendentes no mesmo consentimento único | B7 |
| E6: dois produtores do mesmo evento; a ordem é garantida? | C3 |

### Resposta 5: itens críticos

No gate, um item **crítico** precisa ser encontrado em **todas** as N execuções. Os outros entram só na cobertura (≥ 80%).

**Análise de histórias: crítico = ★ ou ligado a um bug plantado.** São 24 dos 44 itens:

- **os 18 com ★:**

  | História | Itens |
  |---|---|
  | PAG-100 | A5: revogar o consentimento com um pagamento pendente |
  | PAG-101 | B4: consent-service fora do ar ou lento; B5: pagamento gravado e o arranjo falha; B7: dois pagamentos simultâneos no mesmo consentimento único; B10: consentimento expira ou é revogado entre a validação e a liquidação |
  | PAG-102 | C1: evento duplicado; C2: resultado para um pagamento cancelado; C3: fora de ordem; C6: escrita no banco de outro componente sem controle de concorrência |
  | PAG-103 | D2: cancelamento concorrente com a liquidação; D4: o cancelamento não avisa o arranjo; D5: o consentimento único volta a valer? |
  | PAG-104 | E1, E3, E5 e E6 |
  | PAG-105 | F1: sem paginação; F2: falta índice por consentimento |

- **os 6 sem ★ ligados a um bug plantado:**

  | Item | Bug |
  |---|---|
  | B1: o valor igual ao máximo é aceito? | BUG-03 |
  | A1: a janela de 5 minutos conta a partir de quê? | BUG-10 |
  | A7: fuso da data de expiração | BUG-07 |
  | B3: idempotência (mais de um pagamento criado com a mesma chave) | BUG-04 |
  | B6: o aviso sai antes ou depois de gravar? | BUG-05 |
  | B11: tempos de resposta e timeouts | BUG-11 |

  O mantenedor destacou o **B3** como crítico ("imagina mais de um pagamento sendo criado"). Ele já está na lista pela regra do bug plantado.

**Revisão dos testes ruins: crítico = o que a skill é obrigada a classificar como bloqueante, mais dois casos que o mantenedor acrescentou.**

1. **Base:** viola um inegociável (N-05, N-06), dá falsa confiança (o teste passa com o código errado) ou deixa um risco alto sem teste. Exemplos:
   - `testLimite` trata o BUG-03 como correto;
   - `testMoeda` usa `assertTrue(true)`;
   - `testExpirado` usa `assertNotNull` num `Optional`;
   - o `try/catch` que engole a falha em `rejeitaPagamento`;
   - o stub incoerente em `processaRejeicao`;
   - o `Thread.sleep` em `publicaEvento`;
   - a dependência entre testes em `cancelaPagamento`;
   - os bugs plantados sem nenhum teste.
2. **Parametrização que falta (acréscimo do mantenedor).** Testes que poderiam e deveriam ser parametrizados, mas não são, são **críticos**. O motivo, nas palavras dele: "queremos código limpo e reaproveitável". Linhas a mais sem necessidade pioram a suíte. A exceção é quando a parametrização prejudica o entendimento. Neste gabarito, isso inclui a falta de `@ParameterizedTest` para os limites e as partições da `PaymentPolicyTest` (T-17, RV-18).
   - O juiz aceita tanto "parametrize" quanto "não parametrize porque prejudica a leitura", desde que o achado traga a justificativa.
   - A regra T-17 já exige a parametrização. O que muda é a **severidade**: a falta passa a ser bloqueante na revisão. Ajustar a tabela de severidade da `qa-revisao-suite` cabe à sessão que mexe em `framework/`.
3. **Camada errada que deixa um risco descoberto (acréscimo do mantenedor).** Um unitário que deveria ser integrado é **crítico** quando a troca de camada eliminaria um risco que **nenhum outro teste cobre**. Se outro teste já cobre o risco, o item é importante.
   - A cobertura é avaliada **sobre o que existe na cópia avaliada**. Os testes com `@Tag("expoe-bug-plantado")` são removidos da cópia, então não contam.
   - Neste gabarito: o `SettlementResultListenerTest` testa com mocks um risco que está no SQL e no consumo real (BUG-01 e duplicado). Esse risco não tem teste integrado na cópia, então o item é crítico.

**Continuam importantes:** o nome `test1`, a data fixa em 2027 e a asserção parcial que não esconde um risco alto. A lista item a item sai da migração para o YAML. Ela aparece na coluna de severidade do Markdown gerado, para o mantenedor vetar o que discordar.
