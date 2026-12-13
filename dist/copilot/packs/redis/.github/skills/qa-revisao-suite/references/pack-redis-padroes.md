# Pack redis: padrões de teste com Redis

- **Redis de verdade nos testes integrados** (Testcontainers ou embedded, pelo suporte de teste do projeto, com os mesmos testes nos dois modos; pack `java-spring`). Ver `divergencias-embedded.md`.
- **Cache (PF-07):** teste os quatro comportamentos:
  - *miss* → busca na origem e grava;
  - *hit* → não busca na origem (verifique pelo efeito, ex.: o WireMock não recebeu a chamada);
  - **invalidação na escrita** → a leitura seguinte vê o dado novo;
  - **TTL** → a chave tem expiração (verifique o TTL com `getExpire`, não esperando o tempo passar).
- **Dado velho:** cenário em que a origem muda e o cache não é invalidado. Isso é aceitável pela regra? Se a regra não disser, é uma lacuna.
- **Lock distribuído e idempotência** (ex.: `SET NX` para deduplicar eventos, RS-04): teste duas tentativas concorrentes → um vencedor, e a expiração do lock.
- **Chaves únicas por teste** (prefixo com o ID do teste) e sem `FLUSHALL` entre testes paralelos.
- **Indisponibilidade (RS-09):** o componente segue sem o cache? Teste com o Redis fora (só com Docker), conforme a regra definida.
