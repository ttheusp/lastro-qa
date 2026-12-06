---
id: checklist-riscos-sistemicos
camada: nucleo
descricao: Checklist obrigatório de riscos sistêmicos (briefing 6.6), com perguntas, fonte no mapa do sistema e teste típico.
---
# Checklist de riscos sistêmicos

**Uso:** obrigatório em toda análise de história ou de mudança de comportamento (N-04).

- Para cada item, responda **sim / não / não sei**.
- **"Não sei" é lacuna e vira pergunta.**
- Cada "sim" vira um `RISCO-n` com impacto × probabilidade e, se for o caso, um cenário.

A coluna "No mapa" diz onde procurar no mapa do sistema (`.qa/system-map/`, formato em `docs/03-mapa-do-sistema.md`).

| ID | Pergunta | No mapa | Teste típico, se for risco |
|---|---|---|---|
| **RS-01** | Outro componente ou fluxo **lê ou escreve a mesma entidade, ou o mesmo campo**? | `entityAccess` de todos os componentes. Aviso MAPA-005 (múltiplos escritores) | Integrado ou funcional com as duas escritas concorrentes. Verificar o estado final válido |
| **RS-02** | Duas escritas podem acontecer **ao mesmo tempo** (*lost update*, condição de corrida)? Existe lock otimista ou pessimista? | `entities[].concurrencyControl` | Integrado: duas transações em paralelo (ex.: `CountDownLatch` + executor). Verificar quem vence e se nada se perde |
| **RS-03** | A operação é **idempotente**? E se a requisição for repetida (retry do cliente, timeout)? | `apis.provides[].operations[].idempotency` | Funcional ou integrado: a mesma requisição 2× gera 1 efeito, e a resposta da 2ª é definida |
| **RS-04** | O consumidor aguenta **evento duplicado** (reentrega at-least-once)? | `topics.consumes[].idempotency`, `topics.produces[].delivery` | Integrado: publicar o mesmo evento 2× gera 1 efeito |
| **RS-05** | E se os eventos chegarem **fora de ordem**? Qual é a chave de partição, e a ordem é garantida por chave? | `topics.produces[].key`, `ordering`, `topics.consumes[].assumesOrdering` | Integrado: publicar B antes de A. Verificar que não há regressão |
| **RS-06** | **Reprocessamento** (replay do tópico, reset de offset) causa efeito indevido? | `topics.consumes[]` | Integrado: reconsumir um evento antigo depois de um mais novo |
| **RS-07** | Evento **malformado ou inválido** vai para a **DLQ** sem travar o consumidor? | `topics.consumes[].dlq` | Integrado: evento inválido vai para a DLQ, e o seguinte é processado |
| **RS-08** | Existe **regressão de estado** (voltar para um estado anterior) ou **transição inválida** possível? | `stateMachine` (aviso MAPA-004), transições de outros escritores | Unitário (regra) + integrado (fluxo real) para cada transição inválida relevante |
| **RS-09** | **Retries e timeouts:** o que acontece quando a dependência está lenta ou fora? Há retry que duplica efeito? | `apis.consumes[].timeout`, `retries` | Integrado com WireMock (atraso, 5xx, conexão recusada) |
| **RS-10** | **Falha parcial:** um passo grava e o seguinte falha (ex.: grava no banco e falha ao publicar)? Há compensação ou outbox? | Fluxo da jornada, `topics.produces` | Integrado: forçar falha no 2º passo. Verificar a consistência ou a compensação |
| **RS-11** | **Consistência eventual:** quem lê logo depois da escrita pode ver o estado antigo? Isso é aceitável? | Leitores em `entityAccess` | Funcional com Awaitility e janela explícita. Documentar a janela aceitável |
| **RS-12** | **Contrato:** algum campo novo, removido, renomeado ou com tipo alterado? Enum com valor novo? | `topics.produces[].schema`, `apis.provides[].spec` | Contrato (produtor) + diff de compatibilidade com a última versão |
| **RS-13** | **Consumidores downstream** são impactados (quem consome o tópico ou a API alterada)? | Consumidores do tópico ou da API no mapa agregado | Comunicar os times. Teste de contrato. Integração em uat se for crítico |
| **RS-14** | Dependências **upstream** mudam o que entregam (formato, volume, SLA)? | `apis.consumes`, `topics.consumes` | Contrato no consumidor (stubs validados contra o schema do produtor) |
| **RS-15** | **Dados existentes em produção** são compatíveis (migração, registros antigos sem o campo novo)? | `stores`, `entities` | Integrado com massa no formato antigo |
| **RS-16** | Uma **falha intermediária numa funcionalidade não crítica** (notificação, auditoria, cache, enriquecimento, publicação secundária) **interrompe o fluxo principal**? Qual é o comportamento esperado: seguir, registrar, reprocessar depois? | `apis.consumes`, `topics.produces` | Integrado ou funcional com a dependência não crítica falhando (WireMock 5xx/timeout). O fluxo principal conclui e a falha fica registrada |

## Saída esperada (por risco)

```text
RISCO-2 | RS-01, RS-02, RS-08 | Impacto 3 × Probabilidade 2 = 6 (alta)
Cancelamento (API, payment-initiation-service) e liquidação (Kafka, payment-status-processor) escrevem Payment.status
a partir de PENDING_SETTLEMENT. concurrencyControl = unknown. Possível sobrescrita de CANCELLED por SETTLED.
Cenários: CEN-09 (integrado, concorrência), CEN-10 (funcional, liquidação após cancelamento).
Pergunta P-3 (PO): se a liquidação chegar depois do cancelamento, qual é o estado final e o que fazer com o dinheiro?
```

## Quando o mapa não existe ou está incompleto

Diga isso explicitamente e faça as perguntas RS-01, RS-04 e RS-05 ao time. A falta de mapa é, ela mesma, uma lacuna a registrar.
