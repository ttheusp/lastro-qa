---
componente: <componente>
atualizado-em: <AAAA-MM-DD>
---
# Contexto de QA – <componente>

Memória do componente para as próximas sessões de QA. **Curto e atual:** atualize linhas, não acrescente histórico. A estrutura (APIs, tópicos, entidades, quem lê e escreve) fica no mapa do sistema (`.qa/system-map/`); aqui fica o que o mapa não diz.

## Regras de negócio confirmadas

| Regra | Origem | Onde no código |
|---|---|---|
| Frete grátis a partir de R$ 199,90, inclusive | LOJ-12, P-1 respondida pelo PO | `PoliticaDeFrete.java:31` |

## Estados e transições

- Pedido: ABERTO → PAGO → FATURADO → ENTREGUE; ABERTO/PAGO → CANCELADO. FATURADO não volta.

## Dados, consultas e índices

- `pedido (cliente_id, criado_em desc)`: índice da listagem por cliente (LOJ-15).

## Dependências externas

| Dependência | Meio | Comportamento a lembrar |
|---|---|---|
| Transportadora | HTTP | Timeout 2 s; 503 em manutenção noturna |

## Convenções de teste do projeto

- Base funcional: `FuncionalBase` (RestAssured na porta aleatória, matcher `agora`).
- Esperados: `Esperados.*`; dependências HTTP: `Dependencias` (WireMock).
- Evidência e relatório: <ferramenta do projeto | nenhuma>.
- Suporte de teste: <qa-kit (infra, eventos) | Testcontainers direto | <lib-interna> | nenhum> (lido no arquivo de build).

## Riscos recorrentes

- Dois fluxos escrevem o status do pedido (API de cancelamento e consumidor do faturamento): todo plano que mexe em status avalia RS-01/RS-02.

## Decisões

| Data | Origem | Decisão |
|---|---|---|
| 2026-12-05 | LOJ-12 | Valor monetário como string com 2 casas no contrato |
