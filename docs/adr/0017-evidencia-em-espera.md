# 0017 – Evidência e relatório em espera

- **Status:** Aceito em 05/12/2026 (pedido do mantenedor depois do primeiro uso).
- **Data:** 2026-12-05
- **Origem:** briefing 6.8 e D3; feedback do primeiro uso num componente real (05/12/2026). Revoga, enquanto vigorar, a parte do [ADR-0011](0011-modelo-de-evidencia.md) que manda registrar evidência pela porta `EvidenceRecorder`. O [ADR-0013](0013-envio-de-evidencias-ao-zephyr.md) continua adiado.

## Contexto

No primeiro uso, a evidência gerada ficou boa, mas o **código de teste ficou poluído**:

- `@QaEvidence` com 3 a 4 linhas de regras, riscos e técnica em cada teste;
- o `EvidenceRecorder` passado como parâmetro para todo helper (`semearCache(evidencia, …)`, `consultar(evidencia, passo, …)`);
- `evidencia.input(...)`, `evidencia.verified(...)` e `estadoFinalDoCache(evidencia, …)` repetidos, às vezes duas vezes no mesmo teste.

Num teste funcional de cerca de 65 linhas, umas 10 eram só de evidência. O mantenedor decidiu levar a evidência e o relatório para **uma biblioteca própria**, fora do qa-framework, a ser construída depois.

## Opções

1. **Manter como está.** O custo de legibilidade continua em todo teste.
2. **Enxugar a API** (anotação menor, sem passar o gravador). Melhora, mas mantém no framework uma parte que vai ser substituída.
3. **Pôr em espera:** tirar da distribuição, guardar o código e voltar com a biblioteca nova.

## Decisão

**Opção 3.**

- **Fora da distribuição**, guardados em `framework/em-espera/`: a skill `qa-evidencias`, os módulos `kit-evidence` e `kit-evidence-tck`, o princípio `evidencias.md`, o schema `evidence.schema.json` e a skill `qa-relatorio` (ela montava o relatório a partir dos `evidence.json`).
- **Regra T-20 nova:** se o projeto **já usa** uma ferramenta de evidência ou de relatório, o agente a identifica e segue o padrão dela. Se não usa, **não escreve código de evidência**.
- **Rastreabilidade sem código extra (T-19):** `@Tag("<CHAVE-DA-HISTÓRIA>")` e os IDs dos CAs no começo do `@DisplayName`. Regras, riscos e técnica ficam no plano da história.
- **CI:** o job `qa:evidencias` saiu do template. O gate `qa:plano-aprovado` passou a reconhecer `@Tag("<CHAVE>")`, além de `@QaEvidence(historia = …)`.
- `tools/evidence` continua no repositório (o `check` e a `matrix` voltam com a biblioteca). O `gate-plano` continua ativo.

## Consequências

- O código de teste perde as linhas de evidência e o parâmetro extra.
- **Desvio sinalizado (regra 9):** o briefing 6.8 diz que a evidência é exigência de auditoria. Até a biblioteca nova existir, a prova de execução é o relatório do JUnit (artefato do `qa:testes`) com os nomes e descrições de negócio dos testes. Quem precisar do HTML antigo para auditoria usa a ferramenta interna que o projeto já tenha.
- O relatório por público (negócio, técnico, auditoria) também fica em espera.
- Para reativar: ver `framework/em-espera/README.md`.
