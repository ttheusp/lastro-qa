---
historia: <CHAVE>
componente: <componente>
etapa: design-de-casos
status: em-aprovacao        # aprovado junto com o plano (MR de plano, ADR-0015)
gerado-em: <AAAA-MM-DD>
framework: 1.0.0
---
# Casos de teste (Zephyr) – <CHAVE> <título>

Resumo: <n> casos, <n> steps · <n> candidato · <n> manual

## Caso 1

| Campo | Valor |
|---|---|
| Título | `[<componente>] POST /recurso - <resultado esperado>` |
| Crítico | sim |
| Regressivo | sim |
| Status (pós-aprovação) | candidato |
| Stack | API |
| Tipo de teste | funcional |
| Funcionalidade | <funcionalidade> |
| Cenários do plano | CEN-03, CEN-04 |

```gherkin
# language: pt
# Rastreabilidade: História <CHAVE> | CA-1 | REGRA-2 | RISCO-1 | Técnica: valor-limite
# Automação prevista: <Classe>#<metodo>
Funcionalidade: <funcionalidade>

  Cenário: <descrição>
    Dado …
    Quando …
    Então …

    Exemplos:
      | valor |
      | …     |
```

## Cenários do plano que não viraram caso

| Cenário | Camada | Motivo |
|---|---|---|
| CEN-01 | unitário | Unitários não são cadastrados |

## Suposições, lacunas e perguntas

- …
