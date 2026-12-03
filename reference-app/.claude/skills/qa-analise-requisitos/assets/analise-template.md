---
historia: <CHAVE>
componente: <componente>
etapa: analise-de-requisitos
gerado-em: <AAAA-MM-DD>
framework: 1.0.0
---
# Análise de requisitos – <CHAVE> <título>

## 1. Itens da história

| ID | Texto original (resumido se for longo) |
|---|---|
| REGRA-1 | … |
| CA-1 | `Cenário: …` |
| DT-1 | … |

Seções ausentes na história: <nenhuma | quais>

## 2. Ambiguidades

| ID | Origem | O que está ambíguo | Leituras possíveis | Impacto no teste |
|---|---|---|---|---|
| AMB-1 | REGRA-2 | "no máximo" não diz se o valor igual ao limite é aceito | (a) igual é aceito; (b) igual é recusado | Define o resultado do teste de valor limite |

## 3. Lacunas (o que a história não diz)

| ID | Origem | Lacuna | Por que importa |
|---|---|---|---|
| LAC-1 | DT-2 | Não diz o que acontece se o consent-service estiver fora do ar | Define o erro devolvido e se algo fica gravado (RS-09/RS-10) |

## 4. Requisitos não funcionais a esclarecer

| ID | Tema | Situação na história | Pergunta |
|---|---|---|---|
| RNF-1 | Idempotência | Regra 5 cita reenvio, mas não o comportamento | P-3 |

## 5. Pontos sistêmicos para a análise de risco

- <entidade/tópico>: também lido ou escrito por <componente> (<meio>), conforme o mapa do sistema.
- Mapa do sistema: <encontrado em … | não encontrado>

## 6. Perguntas para o refinamento

| ID | Origem | Para quem | Pergunta | Por que importa | Sugestão de resposta |
|---|---|---|---|---|---|
| P-1 | REGRA-2 | PO | O pagamento com valor **igual** ao limite é aceito? | Define o teste de valor limite e o comportamento em produção | Sim (leitura literal de "exceder") |

## 7. Suposições, lacunas e perguntas

- **Suposições:** …
- **Lacunas:** …
- **Perguntas:** ver a seção 6.
