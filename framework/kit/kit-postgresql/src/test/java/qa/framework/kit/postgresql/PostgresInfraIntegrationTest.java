package qa.framework.kit.postgresql;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;

import static org.assertj.core.api.Assertions.assertThat;

/** O mesmo teste roda com Testcontainers (tarefa test) e embedded (testEmbedded), sem nenhuma diferença no código. */
@IntegrationTest(classes = PostgresInfraIntegrationTest.App.class)
@UsesInfra(Infra.POSTGRESQL)
class PostgresInfraIntegrationTest {

    @SpringBootApplication
    static class App { }

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("O contexto Spring conecta num PostgreSQL real, no modo resolvido")
    void deveConectarNoPostgresReal() {
        String version = jdbc.queryForObject("select version()", String.class);

        assertThat(version).startsWith("PostgreSQL");
        assertThat(System.getProperty("qa.infra.mode.resolved")).isIn("containers", "embedded");
        assertThat(System.getProperty("qa.infra.mode.resolved")).isEqualTo(System.getProperty("qa.infra.mode", "containers"));
    }

    @Test
    @DisplayName("Transação e tipos reais do PostgreSQL (numeric com escala) funcionam")
    void deveUsarTiposReais() {
        jdbc.execute("create table if not exists amostra (id serial primary key, valor numeric(18,2))");
        jdbc.update("insert into amostra(valor) values (150.10)");

        String valor = jdbc.queryForObject("select valor::text from amostra order by id desc limit 1", String.class);

        assertThat(valor).isEqualTo("150.10");
    }
}
