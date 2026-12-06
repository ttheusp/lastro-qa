# PostgreSQL: divergências do embedded (zonky) em relação ao real

| Tema | Testcontainers (`postgres:<versão>`) | zonky embedded-postgres | Impacto |
|---|---|---|---|
| Versão | A da imagem fixada | A dos binários do BOM (padrão 14; ajustar para a mesma major da produção) | Funções e sintaxe de versões novas |
| Extensões | As da imagem (pode usar uma imagem com extensões) | Só as que vêm nos binários | Testes que dependem de extensão usam `@RequiresDocker` |
| Configuração (`postgresql.conf`, locale, collation) | Controlável via comando da imagem | Padrão dos binários | Ordenação de texto (`ORDER BY nome`) pode divergir |
| Windows | Via Docker | Nativo. **Pode exigir o Visual C++ 2013 Redistributable** | Sem o redistributable, o embedded não sobe: registre como pré-requisito |
| Isolamento e locks | Idênticos ao PostgreSQL | Idênticos (é PostgreSQL real) | Nenhum |
| Falha de rede (latência, banco inacessível) | `@UsesInfra(falhaDeRede = POSTGRESQL)` + `FalhaDeRede` (Toxiproxy) | **Não existe** | Teste de falha de rede só em containers (`@RequiresDocker`) |
