# Testes ruins (de propósito)

Esta pasta tem testes **com problemas intencionais**, para exercitar os workflows `qa-revisao-suite` e `qa-refatoracao-testes` (briefing, seção 10).

- Eles **compilam e passam**. Esse é o ponto: testes que dão falsa confiança.
- Os problemas **não** estão descritos aqui. O gabarito fica em `benchmark/gabarito/`, fora do workspace avaliado.
- **Não use estes testes como exemplo.** Os exemplos bons estão em `framework/conhecimento/exemplos/` e, a partir da Fase 4, nos testes aprovados de cada componente.

```bash
./gradlew :testes-ruins:test
```
