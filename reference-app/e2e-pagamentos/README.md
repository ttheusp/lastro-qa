# e2e-pagamentos: E2E do domínio de pagamentos

Projeto E2E do domínio (ADR-0012). As jornadas críticas vêm do mapa do sistema (`system-map/payments/domain.yaml`, `journeys`). Cada teste leva a tag `e2eTag` da jornada. Num time, este é um repositório próprio do domínio; aqui ele mora na aplicação de referência para usar o mesmo Gradle.

| Jornada (tag) | Testes | História / cenário |
|---|---|---|
| `jornada-pagamento-consentimento-unico` (JOR-001) | `JornadaPagamentoConsentimentoUnicoE2ETest` | PAG-101 CEN-38 e CEN-39 |
| `jornada-cancelamento-pagamento` (JOR-002) | `JornadaCancelamentoPagamentoE2ETest` | PAG-103 CEN-16 (fora da execução padrão) |

## Rodar no ambiente local (docker compose)

```bash
# na pasta reference-app/; o MESMO atraso do arranjo no compose e no teste
export SIMULATOR_RESULT_DELAY=8s
./gradlew bootJar && docker compose up -d --build
./gradlew :e2e-pagamentos:e2eTest                                       # todas as jornadas
./gradlew :e2e-pagamentos:e2eTest -Pjornadas=jornada-cancelamento-pagamento -PincluirBugsPlantados
docker compose down -v
```

- Fica **fora do `check`**: o `test` padrão está desligado. Só a tarefa `e2eTest` roda as jornadas, e só com o ambiente de pé.
- `-Pe2e.ambiente=uat` lê `ambientes/uat.properties`: as URLs vêm de variáveis do pipeline (`E2E_*`), nunca do repositório. Em uat, o atraso do arranjo não é controlável, e o CEN-16 é **pulado com o motivo**.
- `-Pjornadas=<tags>` roda só as jornadas pedidas. A lista sai do mapa (`tools/system-map jornadas --componente <nome>`). O disparo a partir do pipeline do componente é do time: o framework não traz template de CI ([ADR-0026](../../docs/adr/0026-sem-templates-de-ci.md)).
- Quarentena: `@Tag("quarentena")` com motivo e prazo, fora da execução padrão (`-PincluirQuarentena` inclui). Nunca `@Disabled` silencioso.
- Evidência: em espera (ADR-0017). O resultado fica no relatório do JUnit, com `@Tag` da história e os IDs no `@DisplayName`.
