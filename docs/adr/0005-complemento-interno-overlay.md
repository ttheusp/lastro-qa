# 0005 – Complemento interno: overlay, portas, TCK e workflow no Copilot

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 7.3 (usar `<lib-kafka-interna>` nos exemplos), regra 2.8 (nada interno) e pedido do mantenedor (30/11/2026): *recomendar como usar o GitHub Copilot, com acesso ao repositório interno, para complementar o framework iniciado aqui.*

## Contexto

- Este repositório é construído **sem acesso** ao repositório interno e não pode conter código, nomes de sistemas ou dados internos.
- Os times usam bibliotecas internas: `<lib-kafka-interna>`, uma lib de integração com o Zephyr, uma lib de relatório baseada no Extent Report e, em breve, a nova lib de evidências do mantenedor. Também usam o `<plataforma-interna>` e têm o mapa real dos seus domínios.
- **Não conheço a API dessas bibliotecas.** Qualquer exemplo que as usasse seria inventado (regra 6).
- O mantenedor tem acesso interno e o GitHub Copilot em modo agente no IntelliJ.

## Opções

1. **Fork interno do framework:** diverge com o tempo, a cada versão é preciso fazer merge do público, e o conteúdo interno fica misturado ao corporativo.
2. **Cada time integra as libs internas por conta própria:** volta a falta de padrão (dor 4).
3. **Overlay interno em repositório separado, que só *adiciona*, ligado por portas estáveis e verificado por TCK.**

## Decisão

**Opção 3.** Ela tem quatro peças.

### 1. Portas no kit (público)

São interfaces Java pequenas, desenhadas a partir **da necessidade do teste**, e não da API de uma lib:

| Porta | Para quê | Implementação pública |
|---|---|---|
| `EventStreamTestSupport` | Publicar eventos e aguardar ou capturar eventos por tópico, chave e predicado ([ADR-0009](0009-kafka-em-testes.md)) | `kafka-clients` + Awaitility |
| `EvidenceRecorder` | Registrar passos, entradas, estados intermediários e resultado ([ADR-0011](0011-modelo-de-evidencia.md)) | JSON + HTML simples |
| `TestManagementExporter` (futura, [ADR-0013](0013-envio-de-evidencias-ao-zephyr.md)) | Exportar resultados e evidências para a gestão de testes | — |

### 2. TCK (suíte de conformidade) por porta

Cada porta tem uma classe de teste abstrata JUnit 5, por exemplo `EventStreamTestSupportContract`, com o comportamento esperado: timeout, ordem por chave, duplicados, isolamento entre testes. **Qualquer adaptador, inclusive o interno, precisa passar no TCK.** É isso que garante que trocar a implementação pública pela `<lib-kafka-interna>` não muda o comportamento dos testes.

### 3. Overlay interno (GitLab corporativo)

- É um repositório próprio, com nome a definir (ex.: `framework-qa-interno`), com a **mesma estrutura** de `framework/`.
- Ele contém: packs das libs internas (`pack-kafka-interna`, `pack-evidencias-interna`, `pack-plataforma-interna`…), adaptadores das portas mais os testes TCK, e os mapas reais dos domínios.
- O manifesto do componente declara as duas fontes (`fonte.publico`, `fonte.interno`). O sync compõe as duas.
- O overlay declara a faixa compatível do framework público (`requer-publico=^1.2`).
- **Limites:**
  - o overlay **adiciona** packs, adaptadores e mapas;
  - pode especializar N2;
  - **não altera os inegociáveis de N1** (ADR-0002);
  - o conteúdo flui só do público para o interno, **nunca de volta**.

### 4. Workflow de complemento com o Copilot (dentro da rede)

A skill de mantenedor `maintainer/skills/qa-complementar-framework/` não é distribuída aos times e segue o mesmo formato das outras skills. Ela é usada assim:

1. **Preparar o workspace no IntelliJ:**
   - abrir o repositório do overlay;
   - ter o framework público no mesmo workspace (módulo anexado ou clone ao lado);
   - ter a lib interna com fontes, como dependência com *sources* baixadas ou com o repositório da lib clonado.
2. **Invocar** no chat do Copilot em modo agente: `/qa-complementar-framework porta=EventStreamTestSupport lib=<lib-kafka-interna>`. Sem suporte a skills, colar o conteúdo do SKILL.md como prompt.
3. **O agente executa os passos da skill:**
   1. lê a API **pública** da lib (fontes, README, javadoc) e lista o que encontrou, com arquivo e linha;
   2. monta a tabela "operação da porta → chamada da lib" e marca o que não tem equivalente;
   3. implementa o adaptador no overlay;
   4. roda o TCK e corrige até passar, sem alterar o TCK (proibição 6.9: não mudar o teste para fazê-lo passar);
   5. preenche o template `templates/pack-interno.md`: o que é, quando usar, exemplos bons e ruins, armadilhas e divergências do comportamento público;
   6. lista as lacunas e as perguntas (ex.: "a lib não expõe headers; a porta exige");
   7. abre o MR no overlay.
4. **Revisão humana obrigatória** no MR. Se a porta precisar mudar, a mudança é proposta **no framework público**, em termos neutros e sem nomes internos, e entra numa MINOR.

O mesmo workflow serve para: o adaptador da nova lib de evidências do mantenedor, o da lib de relatório Extent, o pack do `<plataforma-interna>` ("como achar tópicos, bancos e rotas de um componente") e o mapa real do Open Finance.

## Consequências

- Este repositório continua limpo (regra 2.8) e pode ser desenvolvido fora da rede.
- Os times continuam usando `<lib-kafka-interna>` e as outras libs, só que atrás de portas comuns, com o comportamento garantido pelo TCK.
- O trabalho de conhecer as libs internas fica num workflow repetível e revisado, não na memória de quem fez.
- Há duas fontes para versionar e compor. O sync e o `requer-publico` cuidam disso.
- **Risco:** o Copilot com acesso interno pode copiar trechos internos para um MR do repositório público. Mitigação: o passo 4 exige revisão humana, e o MR público só recebe mudanças de porta em termos neutros.

## Suposições e pendências

- O nome e a localização do overlay serão decididos pelo mantenedor.
- O desenho final das portas sai na Fase 3, junto com a aplicação de referência. A primeira execução real do workflow interno pode revelar lacunas na porta Kafka. Isso é esperado e tratado como MINOR.
