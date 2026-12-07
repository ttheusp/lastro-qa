---
historia: <CHAVE>
componente: <componente>
gerado-em: <AAAA-MM-DD>
plano: qa/historias/<CHAVE>/plano.md   # status do plano: <aprovado | em-aprovacao (provisório) | rascunho>
matriz: qa/historias/<CHAVE>/matriz.md # gerada por tools/evidence; não editar
execucao:
  ambiente: <local | uat>
  modo-infra: <containers | embedded | nao-se-aplica>
  commit: <sha ou "não informado">
  pipeline: <link ou "execução local">
framework: <versão>
---
# Relatório de testes – <CHAVE> <título da história>

> <Aviso, se houver: "Plano NÃO aprovado" ou "Aprovação provisória". Remova se o plano estiver aprovado.>

## 1. Para o negócio

**Situação:** <uma frase: o que foi provado e o que falta, sem jargão.>

| Regra ou critério | O que diz (resumo) | Situação | Observação |
|---|---|---|---|
| REGRA-1 | <frase do plano> | provado / não provado / provado com defeito / pendente | <defeito, pergunta P-n ou motivo> |
| CA-1 | <frase do plano> | | |

**Defeitos encontrados**

| Defeito | Regra afetada | Impacto (conforme a história ou o risco) | Situação |
|---|---|---|---|
| <descrição curta> | <REGRA-n / CA-n> | <impacto com fonte> | <aberto, corrigido no MR, a confirmar> |

**Pendências que dependem do negócio:** <P-n, pergunta, quem responde>.

**Riscos que continuam abertos:** <RISCO-n de impacto alto sem teste que o elimine, e por quê>.

## 2. Técnico

**Execução** (fonte: matriz)

| Módulo | Camada | Testes | Passaram | Falharam | Pulados |
|---|---|---|---|---|---|
| <módulo> | <camada> | | | | |

**Falhas**

| Teste | Passo que falhou | Erro (resumo) | Causa | Próximo passo | Evidência |
|---|---|---|---|---|---|
| `Classe#metodo` | <passo> | <erro> | código / teste / a confirmar | <ação> | `<caminho>/evidence.json` |

**Qualidade das evidências** (`tools/evidence check`): <n> ERRO, <n> AVISO. <Testes com ERRO e o que falta.>

**Mutação:** <score e sobreviventes no código alterado, ou "PIT não executado">.

**Revisão da suíte:** <achados abertos de qa/revisoes/…, ou "sem revisão registrada">.

## 3. Auditoria

**Rastreabilidade** (briefing 6.5)

| Item | Risco | Técnica | Caso Zephyr | Teste | Evidência | Resultado |
|---|---|---|---|---|---|---|
| REGRA-1 | RISCO-1 | transicao-estados | <chave ou "não cadastrado"> | `Classe#metodo` | `<caminho>` | PASSED |

**Itens sem evidência**

| Item | Justificativa (do plano) |
|---|---|
| <REGRA-n / CA-n / RISCO-n> | <motivo ou "sem justificativa"> |

**Aprovações**

| Ponto | Onde | Quem | Quando | Situação |
|---|---|---|---|---|
| A1 + A2 (plano e cenários) | <MR de plano> | <aprovadores> | <data> | <aprovado / provisório / pendente> |
| A3 (revisão humana da suíte) | <MR> | | | |

**Execução:** <data>, ambiente <…>, commit <…>, pipeline <…>.

## Suposições, lacunas e perguntas

```text
Suposições: …
Lacunas: …
Perguntas: …
```
