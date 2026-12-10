# Pack oracle: padrões de teste com Oracle

- **Não há embedded fiel.** Os testes integrados com Oracle usam **só Testcontainers** (imagem Oracle Free, ex.: `gvenzl/oracle-free`, com a versão alinhada à produção, que é desconhecida). Sem Docker, eles são **pulados com aviso visível** (`@Testcontainers(disabledWithoutDocker = true)` ou o equivalente do suporte do projeto), e no CI sempre rodam (ADR-0010).
- **Nunca** use H2 em "modo Oracle" como substituto: a compatibilidade é parcial e dá falsa confiança.
- Os mesmos princípios do pack `postgresql` valem para:
  - migrações no teste;
  - mapeamento ida e volta;
  - `NUMBER` com escala;
  - datas e fuso (`TIMESTAMP WITH TIME ZONE` × `DATE`);
  - constraints;
  - concorrência com `@Version` ou `SELECT … FOR UPDATE`;
  - índices para as consultas novas.
- **Tempo de subida:** o container Oracle é pesado. Reutilize-o por JVM, numa configuração de teste comum (pack `java-spring`). Avalie o *reuse* do Testcontainers localmente.
- Os devs sem Docker não rodam esses testes localmente. A revisão (RV-05) avalia se o risco pode ser coberto numa camada que não dependa do Oracle (ex.: regra no unitário). O que depende do Oracle real fica para o CI.
