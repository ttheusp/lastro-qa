# 0011 – Modelo de evidência independente de biblioteca

- **Status:** Proposto. A recomendação D3 do briefing está **a confirmar com o mantenedor** na aprovação desta fase.
- **Data:** 2026-11-30
- **Origem:** briefing 6.8 e D3

## Contexto

- A evidência é exigência de auditoria, com público técnico e de negócio. Ela conta a história de negócio: entradas, **cada passo**, **estados intermediários** e resultado. Os dados não são mascarados.
- Hoje a evidência é um HTML gerado por uma lib interna baseada no Extent Report, que vira artefato da pipeline e é anexado à mão no Zephyr.
- O mantenedor está desenvolvendo uma nova lib de evidências. Ela não está disponível aqui ([ADR-0005](0005-complemento-interno-overlay.md)).

## Opções

1. **Os workflows ensinam a usar a lib atual (Extent):** é interna, não pode aparecer aqui e seria trocada logo.
2. **Esperar a nova lib:** bloqueia as fases 3 e 4.
3. **Modelo de dados + porta `EvidenceRecorder`, com uma implementação simples pública e adaptadores para as libs** (a recomendação D3).

## Decisão

**Opção 3.**

**O modelo**, cujo JSON Schema `framework/schemas/evidence.schema.json` sai na Fase 4, tem estes campos obrigatórios:

| Grupo | Campos |
|---|---|
| **Rastreabilidade** | `historia` (chave Jira), `regras[]`, `criterios[]`, `riscos[]`, `tecnica`, `casoZephyr` (chave), `teste` (classe#método e parâmetros), `camada` |
| **Execução** | `ambiente` (local, uat…), `modoInfra` ([ADR-0010](0010-testcontainers-e-embedded.md)), `commit`, `pipeline`, `inicio`, `fim`, `resultado` |
| **Narrativa** | `titulo` e `objetivo` em linguagem de negócio |
| **Entradas** | Dados de entrada relevantes (massa criada, requisição) |
| **Passos[]** | `ordem`, `descricao` (Dado/Quando/Então), `acao` (requisição/resposta, evento publicado), **`estados[]`** (snapshot: registro no banco, evento consumido ou publicado, com a origem), `verificacoes[]` (o que foi comparado e o resultado), `momento` |
| **Resultado final** | Estado final das entidades envolvidas e efeitos externos |
| **Anexos** | Referências a arquivos (payloads grandes, logs) |

**A porta** `EvidenceRecorder` (kit) e uma extensão JUnit 5:

```java
@QaEvidence(historia = "PAG-123", criterios = {"CA-2"}, riscos = {"RISCO-4"}, tecnica = "valor-limite")
@Test void ... {
    evidence.input("pagamento", requestJson);
    evidence.step("Quando o cliente confirma o pagamento", () -> api.confirm(id))
            .state("payments-db: payment", db.findPaymentAsJson(id))
            .state("evento publicado", events.awaitOne(...).payload());
    ...
}
```

A anotação e a API acima são um esboço. A versão final sai na Fase 3 ou 4.

- **Implementação pública simples:** grava `build/qa-evidences/<teste>/evidence.json` e um `index.html` legível, que é publicado como **artefato da pipeline**.
- **Adaptadores** (no overlay, via o workflow do ADR-0005, aprovados no TCK `EvidenceRecorderContract`): a nova lib do mantenedor e, se for útil durante a transição, a lib Extent atual.
- **Os workflows** (`qa-automacao`, `qa-evidencias`) ensinam a registrar **pelo modelo**, nunca pela API de uma lib. Trocar de lib não muda as regras.

### Atualização de 01/12/2026: a lib corporativa de evidências

O mantenedor vai criar uma **lib corporativa dedicada a evidências**. Ficou combinado:

1. **O framework especifica e a lib implementa.** O modelo ([framework/schemas/evidence.schema.json](../../framework/schemas/evidence.schema.json)) e o TCK da porta `EvidenceRecorder` são os **requisitos da lib**:
   - o schema define o que ela grava;
   - o TCK define como ela se comporta.
2. **Toda implementação exporta no formato canônico.** A lib pode guardar e apresentar a evidência do jeito que quiser (HTML próprio, envio ao Zephyr), mas tem que conseguir **exportar cada evidência como JSON válido contra o schema**. Isso é o que o TCK verifica, e é o que garante que relatório, auditoria e um futuro envio ao Zephyr funcionem com qualquer lib.
3. **No repositório público** fica a implementação simples, usada pela aplicação de referência. **No overlay interno** fica o adaptador fino da lib, mais o pack que ensina o agente a usar a anotação e a API da lib.
4. **Uma anotação por ambiente.** Se a lib tiver anotação própria, o pack interno manda usar a dela, e o `@QaEvidence` do kit fica só na aplicação de referência. A lib deve suportar **JUnit 5 e TestNG**.
5. **Nomes:** as chaves do JSON estão em inglês (identificadores). Os atributos da anotação `@QaEvidence` estão em português (`historia`, `criterios`, `riscos`, `tecnica`, `casoZephyr`), como nos documentos.

## Consequências

- As fases 3 e 4 não ficam bloqueadas pela nova lib. Quando ela chegar, entra como adaptador.
- O modelo já carrega a rastreabilidade de 6.5 e a chave do Zephyr, o que prepara o D8 ([ADR-0013](0013-envio-de-evidencias-ao-zephyr.md)).
- A nova lib do mantenedor pode adotar esse modelo como formato nativo, se ele quiser.

## Suposições e pendências

- **Para confirmar com o mantenedor (S-02):** o briefing diz que os dados não são mascarados. Recomendo **ocultar só credenciais e segredos** (headers `Authorization`, tokens, senhas), que não são dados de negócio e não contam a história. A implementação simples faz isso **por configuração** (`qa.evidence.redact-keys`), e a lista do que foi ocultado vai em `redactions` na própria evidência. Se a decisão for não ocultar nada, basta esvaziar a configuração.
- O formato HTML aceito pela auditoria hoje é desconhecido. A implementação simples pode precisar de ajustes de apresentação.

## Atualização de 01/12/2026 (Fase 4, orquestração)

- **Regras de qualidade da evidência (EV-01 a EV-10)**, verificadas por `tools/evidence check`: o schema garante a estrutura, e as regras garantem a história. Exemplos: estado intermediário obrigatório no integrado, no funcional e no E2E (EV-06); rastreabilidade obrigatória fora do unitário (EV-03). Elas ficam na skill `qa-evidencias` e rodam no job `qa:evidencias` do template de CI.
- **Matriz de rastreabilidade** (`tools/evidence matrix`): cruza o plano com as evidências, e é a base factual da skill `qa-relatorio`.
- **Fidelidade dos dados:** a validação achou que a implementação simples gravava `150.00` como `150.0`. O mapper passou a ler os decimais como `BigDecimal`, sem cortar zeros, e o **TCK ganhou o teste `devePreservarDecimaisComoForamRegistrados`**. A lib corporativa também precisa passar nele: numa evidência de auditoria, o valor não pode mudar de forma.
- **Pergunta ao mantenedor (P-EV-1):** os IDs aceitos na rastreabilidade são só `REGRA-n`, `CA-n` e `RISCO-n`. Cenários que nascem de uma **lacuna** da análise (ex.: `LAC-3`, pagamento inexistente) não têm ID aceito. Há duas saídas: o plano liga o cenário a uma regra, ou o schema passa a aceitar `LAC-n` e `AMB-n`.
- **Teste manual:** o template `assets/evidencia-manual-template.md` da `qa-evidencias` usa o mesmo modelo (suposição SO-02).
