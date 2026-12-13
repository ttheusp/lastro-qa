# PostgreSQL: divergências do embedded (zonky) em relação ao real

| Tema | Testcontainers (`postgres:<versão>`) | zonky embedded-postgres | Impacto |
|---|---|---|---|
| Versão | A da imagem fixada | A dos binários do BOM (padrão 14; ajustar para a mesma major da produção) | Funções e sintaxe de versões novas |
| Extensões | As da imagem (pode usar uma imagem com extensões) | Só as que vêm nos binários | Testes que dependem de extensão só rodam com Docker (pulados sem ele) |
| Configuração (`postgresql.conf`, locale, collation) | Controlável via comando da imagem | Padrão dos binários | Ordenação de texto (`ORDER BY nome`) pode divergir |
| Windows | Via Docker | Nativo. **Pode exigir o Visual C++ 2013 Redistributable** | Sem o redistributable, o embedded não sobe: registre como pré-requisito |
| Isolamento e locks | Idênticos ao PostgreSQL | Idênticos (é PostgreSQL real) | Nenhum |
| Falha de rede (latência, banco inacessível) | Toxiproxy entre o componente e o banco (módulo `toxiproxy` do Testcontainers) | **Não existe** | Teste de falha de rede só com Docker |

**Regra:** um teste que depende de algo marcado **Não existe**, ou de extensão que os binários não trazem, é **pulado com aviso visível** no modo embedded, pela anotação de "só com Docker" do suporte do projeto (pack `java-spring`), e roda no CI.
