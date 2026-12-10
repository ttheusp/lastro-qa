# Pack mongodb: padrões de teste com MongoDB

- **MongoDB real nos testes integrados** (Testcontainers ou flapdoodle, pelo suporte de teste do projeto). Mocks do `MongoTemplate` não testam o mapeamento.
- **Mapeamento:**
  - ida e volta do documento (comparação recursiva);
  - **`BigDecimal`**: verifique como é gravado (`Decimal128` × string), porque isso muda a ordenação e as consultas;
  - datas em UTC.
- **Índices (PF-01):**
  - `@Indexed`/`@CompoundIndex` ou a criação explícita. Garanta que a criação automática de índices está ligada no teste **igual** à produção; se ela for desligada em produção, crie-os do mesmo jeito que a produção cria;
  - teste a violação de índice único (`DuplicateKeyException`).
- **Concorrência (RS-02):**
  - `@Version` (lock otimista) ou `findAndModify` condicional (`status` no filtro);
  - teste as duas escritas concorrentes e o resultado das operações condicionais (`modifiedCount = 0`).
- **Transações multidocumento** exigem replica set. No modo embedded, isso precisa de configuração explícita (veja as divergências). Testes que dependem disso e não rodarem no embedded só rodam com Docker: sem ele, é pulado com aviso visível (`@Testcontainers(disabledWithoutDocker = true)` ou o equivalente do suporte do projeto).
- **Consultas com dados discriminantes:** o documento que deveria aparecer **e** o que não deveria.
