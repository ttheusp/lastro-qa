# MongoDB: divergências do embedded (flapdoodle) em relação ao real

| Tema | Testcontainers (`mongo:<versão>`) | flapdoodle `spring4x` | Impacto |
|---|---|---|---|
| Obtenção | Imagem Docker | **Baixa o binário do `mongod` na primeira execução** | Exige acesso via proxy ou um espelho interno. Sem isso, o embedded não sobe |
| Versão | A da imagem fixada | A configurada no flapdoodle (alinhar à produção) | Operadores de versões novas |
| Replica set / transações | Imagem configurável como replica set | Precisa de configuração explícita | Testes de transação multidocumento: `@RequiresDocker` até validar a configuração |
| Windows | Via Docker | Binário nativo | Primeira execução lenta (download) |
