# Pack postgresql: padrões de teste com banco relacional

- **Banco real nos testes integrados** (Testcontainers ou zonky embedded, pelo suporte de teste do projeto). **Nunca H2**, porque o dialeto, os tipos (`jsonb`, `timestamptz`, `numeric`) e os locks são diferentes (ADR-0010).
- **As migrações rodam no teste.** O schema do teste é o das migrações (Flyway/Liquibase) que vão para produção, nunca `ddl-auto=create`.
- **O que testar no integrado:**
  - mapeamento ida e volta da entidade (comparação recursiva, T-06);
  - consultas novas ou alteradas, com dados que discriminam (o registro que deveria aparecer **e** o que não deveria);
  - constraints (unicidade, FK, `not null`) violadas, com a exceção esperada;
  - **`numeric` com escala:** `150.00` volta como `150.00`. Compare com `compareTo` e verifique a escala quando ela fizer parte do contrato;
  - **`timestamptz`:** gravado e lido em UTC, sem deslocamento.
- **Concorrência (RS-02):**
  - **Lock otimista** (`@Version`): duas transações leem a mesma versão e as duas escrevem. A segunda recebe `OptimisticLockingFailureException`, e o teste verifica o tratamento (retry ou erro definido).
  - **Update condicional** (`UPDATE … WHERE status = 'PENDING_SETTLEMENT'`): verifique as linhas afetadas = 0 quando o estado já mudou.
  - **Sem** `@Transactional` no teste de concorrência (pack `java-spring`).
- **Índices (PF-01):**
  - toda consulta nova tem um índice correspondente na migração. A revisão cruza o método de repositório com a migração;
  - para uma consulta crítica, um teste integrado opcional com `EXPLAIN` verifica o uso do índice. É útil quando o risco de performance é alto, mas é frágil, então use com moderação.
- **Falha de rede (RS-09, PF-02):** Toxiproxy entre o componente e o banco (módulo `toxiproxy` do Testcontainers), com o timeout do pool curto no teste. O proxy é compartilhado: restaure-o no `@AfterEach` (T-12). Só com Docker.
- **Isolamento:** IDs únicos (T-11) e consultas filtradas pelo ID do teste (T-13). Sem `TRUNCATE` global entre testes paralelos.
