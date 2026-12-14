---
name: qa-mapa-sistema
description: Cria ou atualiza o fragmento do mapa do sistema de um componente (.qa/system-map/component.yaml) a partir do código, da configuração, dos contratos e das definições técnicas. Levanta os fatos com evidência (arquivo:linha), declara a semântica (concorrência, idempotência, ordem, retries, timeouts) só quando o código prova e usa unknown no resto, valida com o validador do mapa e transforma cada RISCO e LACUNA em pergunta. Use quando pedirem para criar, atualizar ou revisar o mapa do sistema, quando um MR muda tópicos, endpoints, entidades ou estados, ou antes da análise de risco de um componente sem mapa.
license: Uso interno do qa-framework
metadata:
  qa-framework-version: "1.0.0-rc.4"
  etapa: "mapa-do-sistema"
  references: "checklists/riscos-sistemicos.md,schemas/system-map.schema.json"
---
<!-- gerenciado pelo qa-framework v1.0.0-rc.4 — não edite; personalize em .qa/local/ -->
# Mapa do sistema do componente

Você vai propor o `component.yaml` do componente para **revisão humana no MR** (ADR-0007). O mapa registra quem lê e quem escreve cada entidade, por qual meio e com que garantias. Ele alimenta a análise de risco (N-04), então **um mapa errado é pior que nenhum**: dá falsa confiança.

Regra de ouro: **fato tem evidência, semântica tem prova, o resto é `unknown`.** Nunca preencha uma garantia por "parecer razoável" (N-07).

## 1. Modo e entradas

Descubra o modo antes de começar:

| Modo | Quando | Ponto de partida |
|---|---|---|
| **criar** | Não existe `.qa/system-map/component.yaml` | O código, a configuração e os contratos |
| **atualizar** | O arquivo existe e o código mudou (MR, história) | O arquivo atual + o diff do MR ou o código inteiro |
| **antes do código** | Componente que vai nascer: não há código | As definições técnicas da história ou do épico |

Leia também, se existirem:

- `.qa/system-map/dominio/` (snapshot do domínio) ou `system-map/` na raiz: os outros componentes, as jornadas e quem mais escreve as mesmas entidades;
- `contracts/` (OpenAPI e JSON Schema dos eventos);
- `references/formato-do-mapa.md` (os campos, onde achar cada fato e as regras do validador) e `references/system-map.schema.json`.

## 2. Levantar os fatos (com evidência)

**Comece pelo extrator.** Ele lê o código e escreve `.qa/system-map/component.generated.yaml` (`ComponentFacts`) com entidades, índices das migrações, rotas REST, clients HTTP e tópicos produzidos e consumidos, cada um com `arquivo:linha`:

```bash
# no repositório do framework (aplicação de referência); num componente, o mesmo comando a partir do clone do framework, com caminhos absolutos
tools/gradlew -p tools :system-map:run --args="extract reference-app/components/<componente>"
```

O extrator **não substitui** a leitura: ele não vê jobs, `UPDATE` direto por JDBC, estados, condições, timeouts nem semântica. Use a saída como o ponto de partida do inventário, e todo fato dela precisa estar no mapa (senão é ERRO **MAPA-008**, drift). Um `unresolved:` é um nome que ele não conseguiu resolver: confira à mão. **Nunca edite o `component.generated.yaml`**: rode o extrator de novo. Sem o extrator na sessão, siga só a lista abaixo e diga isso no resumo.

Percorra o código com a tabela de `references/formato-do-mapa.md` (seção "Onde achar cada fato") e complete o **inventário de fatos**. Cada linha tem a evidência `arquivo:linha`:

1. **Endpoints expostos:** todo `@*Mapping` dos controllers (método + caminho completo, com o prefixo da classe). Confira com o OpenAPI de `contracts/`. Divergência é achado.
2. **Clients HTTP:** todo client (`RestClient`, `WebClient`, `@HttpExchange`, Feign), com o componente de destino, a operação, o **timeout** e os **retries** configurados.
3. **Tópicos consumidos:** todo `@KafkaListener` (tópico e `groupId`), com o tratamento de erro (error handler, DLQ, retries).
4. **Tópicos produzidos:** todo `send(...)`, com a **chave** usada, os headers e o schema em `contracts/events/`.
5. **Stores e entidades:** driver no build, `@Entity`/`@Table`/`@Document` e repositórios. Diga se outro componente acessa o mesmo banco.
6. **Índices:** migrações (`CREATE INDEX`, `UNIQUE`, `PRIMARY KEY`) e `@Indexed`. Liste também as **consultas** dos repositórios (filtros e ordenação) para cruzar com os índices (MAPA-011).
7. **Jobs:** todo `@Scheduled` ou equivalente, com o que ele lê e escreve.
8. **Estados:** o enum de status e **todos** os métodos que mudam o status (domínio, serviço, `UPDATE` direto). Cada mudança vira uma transição com o meio que a dispara (`api:`, `topic:`, `job:`).
9. **Condições das transições (`guard`):** para cada transição, leia a regra nas histórias (`historias/`) e nas definições técnicas, e confira se o **código** verifica a condição. Exemplo (de outro domínio): a história diz "o cupom só vale nas 24 horas depois da emissão", e `aplicar()` não olha o tempo. Escreva o `guard` como a história diz e registre a **divergência** quando o código não o verifica. Uma regra que o código esqueceu não aparece se você partir só do código.

**Não pule nenhum item.** Um endpoint, um listener ou um `UPDATE` esquecido é exatamente o escritor oculto que a análise de risco precisa ver.

## 3. Declarar a semântica (só com prova)

Para cada campo semântico, procure a prova no código. Use a tabela "Prova para cada valor semântico" de `references/formato-do-mapa.md`. Resumo:

| Campo | Valor diferente de `unknown` só com |
|---|---|
| `concurrencyControl` | `@Version` (optimistic-version), `SELECT … FOR UPDATE`/`@Lock` (pessimistic-lock), `UPDATE … WHERE status = :esperado` com checagem do número de linhas (conditional-update). `none` só se você confirmou que **nenhum** desses existe em **nenhum** escritor |
| `idempotency` de operação | Tratamento real de `Idempotency-Key` (ou chave natural com `UNIQUE`) **no código**, não só no contrato. `natural` só se a repetição devolve a **mesma resposta de sucesso**; repetição recusada (409) fica `unknown`, com o comportamento em `notes` |
| `idempotency` de consumidor | Deduplicação por `eventId` persistida, ou efeito naturalmente idempotente que você consegue explicar |
| `assumesOrdering` | Código que depende ou não da ordem (ex.: aplica o status sem olhar o atual → `yes` implícito: registre como risco) |
| `timeout` / `retries` | Configuração explícita do client. Sem configuração, `unknown` (o padrão da biblioteca não é uma decisão do time) |
| `retry` / `dlq` de consumidor | Error handler e `DeadLetterPublishingRecoverer` configurados |
| `ordering` / `delivery` de produtor | A chave do `send` e a configuração do producer (`acks`, idempotência) |

- **Encontrou a prova:** preencha e cite a evidência no inventário.
- **Não encontrou:** `unknown`. Isso vira **LACUNA** no validador e **pergunta** para o time.
- **O código contradiz o que outro documento diz** (contrato, história, mapa atual): registre a divergência como achado. Não escolha um lado.
- **O código faz uma transição que a máquina de estados do dono não tem** (ex.: grava SETTLED num pagamento CANCELLED): **não** a declare como transição válida. Declare só as transições documentadas, registre a divergência em `notes` do `entityAccess` e liste-a na seção "Divergências" da entrega. É provavelmente um defeito, e o validador não lê `notes`.
- **Na dúvida entre um valor e `unknown`, fique com `unknown`.** Um `unknown` a mais vira uma pergunta; uma garantia errada some com o risco da análise.

No modo **antes do código**, só a definição técnica é fonte. Todo valor semântico que ela não diz explicitamente fica `unknown`, e cada declaração leva `notes: "da definição técnica <referência>; confirmar no código"`.

## 4. Escrever o `component.yaml`

1. Parta de `assets/component-template.yaml` (modo criar) ou do arquivo atual (modo atualizar).
2. **Máquina de estados:** só o **dono** da entidade declara `entities[].stateMachine`. Liste os estados na ordem natural do fluxo (MAPA-004 usa essa ordem para detectar regressão). Cada transição tem `by` (o componente que escreve) e `trigger` (o meio).
3. **`entityAccess`:** uma linha por meio (`via`) que lê ou escreve uma entidade, **inclusive entidades de outro componente** (leitura por API, escrita direta no banco compartilhado). Toda transição da máquina de estados precisa aparecer no `entityAccess` do componente que a faz (MAPA-006), e vice-versa.
4. **Modo atualizar:**
   - fato no código sem declaração → acrescente (é o drift MAPA-008);
   - declaração sem fato no código → **não apague sozinho**: aponte e pergunte (pode estar em outro módulo ou ter sido removido de propósito);
   - **nunca** apague `notes`, `guard` ou um valor semântico declarado pelo time sem uma evidência de que mudou.
5. Mantenha o estilo do arquivo (ordem das chaves, mapas inline `{ ... }` nas listas longas).

## 5. Validar

Rode o validador sobre o fragmento **junto com o domínio** (as regras são sobre o mapa agregado). Com o `component.generated.yaml` ao lado do `component.yaml`, ele também aplica a **MAPA-008** (drift entre o código e o mapa):

```bash
# no repositório do framework (aplicação de referência)
tools/gradlew -p tools :system-map:run --args="validate reference-app/system-map reference-app/components"
```

Num repositório de componente, rode o extrator e o validador a partir do clone do framework, se ele estiver na máquina, com caminhos absolutos: o framework não traz job de CI para o mapa. **Sem o validador disponível na sua sessão**, aplique as regras MAPA-001 a MAPA-011 à mão (`references/formato-do-mapa.md`) e diga no resumo que a validação foi manual.

| O validador diz | O que fazer |
|---|---|
| **ERRO** | Corrija o mapa e rode de novo. **Não entregue com ERRO** |
| **RISCO** | Não é para "corrigir" o mapa: é o mapa funcionando. Leve para a análise de risco (`qa-planejar`, seção 3) |
| **LACUNA** | Vire **pergunta** para o time, com quem deve responder |

Se o repositório tiver o relatório renderizado (`render --out .../mapa-gerado.md`), gere de novo.

## 6. Entregar

1. **O arquivo** `component.yaml` (criado ou alterado) e, no modo atualizar, o **diff** comentado.
2. **Inventário de fatos:** tabela com o fato, onde está declarado no mapa e a evidência (`arquivo:linha`).
3. **Semântica:** tabela com cada campo semântico, o valor e a prova (ou "sem prova → `unknown`").
4. **Saída do validador:** a contagem de ERRO, RISCO e LACUNA e, para cada RISCO, os IDs do checklist RS (`references/riscos-sistemicos.md`).
5. **Divergências** entre código, contrato, história e mapa atual.
6. O bloco **Suposições / Lacunas / Perguntas**. Cada LACUNA do validador vira uma pergunta, com quem deve responder (time, PO, dono do outro componente).
7. Lembre: o mapa é revisado **no MR**, pelo time. Você propõe, não aprova.

## Antes de entregar, confira

- [ ] O extrator rodou (ou a falta dele foi declarada), e todo fato do `component.generated.yaml` está no mapa (0 MAPA-008).
- [ ] Todo endpoint, listener, `send`, client HTTP, job, entidade, índice e mudança de status do código está no inventário, com `arquivo:linha`.
- [ ] Nenhum valor semântico diferente de `unknown` sem prova no código (ou na definição técnica, no modo antes do código).
- [ ] Toda transição da máquina de estados tem o `entityAccess` correspondente no componente que a faz.
- [ ] Toda condição de transição que a história impõe foi conferida no código (condição não verificada é divergência).
- [ ] O validador rodou com **0 ERRO** (ou a validação manual foi declarada).
- [ ] Toda LACUNA virou pergunta, e todo RISCO foi listado com os IDs RS.
- [ ] No modo atualizar, nada declarado pelo time foi apagado sem evidência.

## Referências instaladas

- `references/riscos-sistemicos.md`
- `references/system-map.schema.json`
- `references/formato-do-mapa.md`
<!-- qa-framework:referencias-de-packs -->
