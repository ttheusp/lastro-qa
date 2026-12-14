# 0007 – Formato e ferramental do mapa do sistema

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing seção 9 e D6. Especificação completa em [docs/03-mapa-do-sistema.md](../03-mapa-do-sistema.md)

## Contexto

- O agente só enxerga o repositório em que está. O diferencial do QA é a visão sistêmica: quem lê e escreve cada entidade, e com que garantias.
- Os requisitos são: texto versionado revisável em MR, validável, renderizável em Mermaid, com geração parcial automática e consultado pela análise de risco.
- A manutenção precisa ser barata. Um mapa desatualizado é pior que nenhum, porque dá falsa confiança.

## Opções

1. **Catálogo Backstage (`catalog-info.yaml`):** padrão conhecido para componentes, APIs e recursos. Não modela entidades, máquinas de estados nem "quem escreve qual campo". Sem Backstage na empresa (desconhecido), o ganho é pequeno.
2. **AsyncAPI + OpenAPI como mapa:** ótimos como contrato ([ADR-0008](0008-testes-de-contrato.md)), mas descrevem interfaces, não o estado compartilhado entre componentes.
3. **Structurizr/C4:** bom para diagramas de arquitetura. Tem DSL própria, não gera Mermaid nativamente e também não modela o estado.
4. **YAML próprio com JSON Schema**, com nomes compatíveis com o Backstage, focado no checklist 6.6 e que **referencia** OpenAPI e JSON Schema em vez de duplicá-los.

E, para **onde o mapa vive**:

- **(a)** um arquivo central por domínio, editado por todos;
- **(b)** um fragmento por componente no próprio repositório + agregação central.

## Decisão

**Opção 4 com (b).**

- **Três documentos:**
  - `Component` (declarado pelo time);
  - `ComponentFacts` (gerado pelo extrator, só fatos com evidência);
  - `Domain` (componentes, sistemas externos, jornadas críticas com a tag E2E).
- **O schema** está em [framework/schemas/system-map.schema.json](../../framework/schemas/system-map.schema.json) (JSON Schema 2020-12).
- **`unknown` é um valor de primeira classe.** Lacuna declarada vira risco na análise.
- **O validador (`tools/system-map`)** tem as regras MAPA-001 a MAPA-011. As mais importantes são:
  - **MAPA-005:** múltiplos escritores da mesma entidade ou campo;
  - **MAPA-008:** drift entre código e declaração;
  - **MAPA-010:** jornada crítica sem E2E.
- **O gerador** produz Mermaid: um diagrama do domínio, um de estados por entidade e um de sequência por jornada.
- **O extrator** lê fonte e configuração (`@KafkaListener`, `KafkaTemplate.send`, mappings REST ou OpenAPI, clients HTTP, `@Entity`/`@Document`, migrações com índices) e escreve `component.generated.yaml`. Semântica (ordem, idempotência, concorrência, campos escritos) **não** é extraída: o time declara, com ajuda da skill `qa-mapa-sistema`.
- **Fluxo:**
  1. o fragmento é atualizado no mesmo MR do código;
  2. o CI do componente valida e checa o drift;
  3. um job central agrega os fragmentos, valida as regras entre componentes e publica;
  4. os componentes recebem o snapshot agregado via sync (`.qa/system-map/dominio/`) ou leem a versão mais recente via GitLab MCP.

**Por que (b):** o time que muda o código é o mesmo que atualiza o mapa, no mesmo MR, e o CI detecta o esquecimento. Num arquivo central, a atualização vira um segundo MR em outro repositório e se perde.

## Consequências

- A análise de risco deixa de depender da memória de alguém. O exemplo da seção 4 do briefing (API e consumidor escrevendo o mesmo pagamento) vira o aviso MAPA-005.
- A manutenção tem um custo real para os times, mitigado pelo extrator, pela skill e pelo check no CI.
- A agregação central exige um token só de leitura nos repositórios do domínio. No piloto, ela pode ser manual.
- O formato pode ser exportado para Backstage ou C4 no futuro, se a empresa adotar algum.
- O ferramental (validador, gerador, extrator) é construído na Fase 3 e testado com o mapa da aplicação de referência. Ele roda no CI a partir do código-fonte na tag, sem artefato publicado.

## Suposições e pendências

- Não sei se o `<plataforma-interna>` expõe uma API com tópicos, bancos e rotas por componente. Se expuser, ele vira uma fonte de fatos para o extrator, via overlay interno ([ADR-0005](0005-complemento-interno-overlay.md)).
- O schema é v1. **Atualização (30/11/2026, Fase 3):** o validador e o gerador Mermaid existem em `tools/system-map`, com 7 testes passando. Eles validam o mapa da aplicação de referência com 0 erros e 7 avisos esperados (MAPA-005, MAPA-007, MAPA-011). A regra MAPA-008 (drift) depende do extrator, que ainda não foi construído.
- **Atualização (01/12/2026, Fase 4):** a skill `qa-mapa-sistema` existe e foi validada às cegas no consent-service e no payment-status-processor. Ela teve 0 ERRO no validador e achou 5/5 bugs plantados desses componentes, registrados como divergências (benchmark/validacoes/2026-12-01-mapa-sistema.md). **Limite conhecido:** o validador não lê `notes`. Uma transição que o código faz e o dono não declara (ex.: o processor grava SETTLED num pagamento CANCELLED) só chega à análise pela seção "Divergências" da skill. O extrator (MAPA-008) continua pendente.
- **Atualização (01/12/2026, Fase 4, noite): extrator e MAPA-008.**
  - O que existe:
    - o `tools/system-map extract <pasta>` (JavaParser) escreve o `ComponentFacts` com as entidades (`@Entity`/`@Document`), os índices das migrações, as rotas REST, os clients HTTP, os bancos e os tópicos produzidos e consumidos, cada fato com `arquivo:linha`;
    - nomes de tópico e de grupo saem de literal, de constante de qualquer classe ou de placeholder do `application.yml`;
    - a regra **MAPA-008** (`DriftCheck`) compara os fatos com o `Component` nos dois sentidos e dá ERRO.
  - CI: o job `qa:mapa-sistema` gera os fatos a cada pipeline, sem versioná-los, e valida com eles.
    - **Nota de 14/12/2026 ([ADR-0026](0026-sem-templates-de-ci.md)):** o job `qa:mapa-sistema` saiu com os templates de CI. O dev gera os fatos e valida na máquina (`system-map extract` e `validate`).
  - Prova na aplicação de referência: o único drift apontado foi o índice `(status, created_at)` do `Consent`, que existe na migração e faltava no fragmento (primeiro ponto da SO-01). O fragmento foi corrigido.
  - Limites: o extrator não vê jobs (`@Scheduled`), `UPDATE` por JDBC, estados nem semântica. A skill `qa-mapa-sistema` continua obrigatória para isso e agora começa pelo extrator.
