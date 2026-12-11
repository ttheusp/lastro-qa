---
id: evidencias
camada: nucleo
descricao: O que uma evidência de teste deve conter e como registrá-la pela porta EvidenceRecorder.
---
# Evidências

> Base: ADR-0011. **Suposição a revisar:** ocultar só credenciais e segredos (headers `Authorization`, tokens, senhas). Os dados de negócio não são mascarados.

## Princípio

A evidência é exigência de **auditoria**, e o público é técnico **e** de negócio. Ela **conta a história de negócio** do teste, de modo que alguém que não leu o código entenda:

1. **Por que** o teste existe (história, regra, CA, risco).
2. **Com que dados** ele rodou.
3. **O que aconteceu em cada passo**, inclusive os **estados intermediários**.
4. **Qual foi o resultado** e o que foi verificado.

## Conteúdo obrigatório

| Grupo | O que registrar |
|---|---|
| Rastreabilidade | História, regras, CAs, riscos, técnica, caso do Zephyr, `Classe#metodo`, camada |
| Execução | Ambiente, modo de infra (containers/embedded), commit, pipeline, início/fim, resultado |
| Narrativa | Título e objetivo em linguagem de negócio |
| Entradas | Massa criada e requisição enviada |
| Passos | Para cada passo: descrição Dado/Quando/Então, ação (requisição/resposta, evento), **estados** (registro no banco, evento publicado ou consumido) e verificações feitas |
| Resultado final | Estado final das entidades e efeitos externos |

## Como registrar (porta `EvidenceRecorder`)

```java
@QaEvidence(historia = "PAG-104", criterios = {"CA-2"}, riscos = {"RISCO-2"}, tecnica = "transicao-estados")
@Test
void deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento() {
    var pagamento = fixtures.pagamentoPendente();
    evidence.input("pagamento pendente", pagamento.asJson());

    evidence.step("Quando o cliente cancela o pagamento", () -> api.cancelar(pagamento.id()))
            .state("payments-db: payment", db.paymentAsJson(pagamento.id()));

    evidence.step("E o arranjo informa a liquidação depois", () -> events.publish(LIQUIDACAO, liquidado(pagamento.id())))
            .state("payments-db: payment", db.paymentAsJson(pagamento.id()));

    await().untilAsserted(() -> assertThat(db.status(pagamento.id())).isEqualTo(CANCELLED));
    evidence.verified("status permanece CANCELLED (sem regressão)");
}
```

A API final estava no kit (módulo `kit-evidence`, guardado em `framework/em-espera/kit/`; o qa-kit ainda não o recebeu). As regras de qualidade de uma evidência (EV-01 a EV-10) são verificadas por `tools/evidence` e descritas na skill `qa-evidencias`.

## Ruim × bom

- **Ruim:** a evidência é só "PASSED" com o stack do JUnit, ou um print do JSON final, ou um log técnico de 3.000 linhas.
- **Bom:** uma página com a narrativa, as entradas, três passos com o registro no banco depois de cada um, o evento publicado e as verificações feitas. Qualquer analista de negócio entende o que foi provado.

## Regras

- Registre **pela porta**, nunca pela API de uma biblioteca específica. A biblioteca muda e as regras ficam.
- Os **estados intermediários** são obrigatórios nos testes funcionais, de integração e E2E. No unitário, a evidência é opcional.
- **Payloads grandes** vão como anexo referenciado, não inline.
- A evidência é gerada pelo próprio teste, como artefato da pipeline. Nunca é montada à mão depois.
