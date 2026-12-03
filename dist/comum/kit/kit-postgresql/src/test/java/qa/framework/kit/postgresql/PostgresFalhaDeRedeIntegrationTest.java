package qa.framework.kit.postgresql;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.FalhaDeRede;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.RequiresDocker;
import qa.framework.kit.infra.UsesInfra;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/** Falha de rede entre o componente e o PostgreSQL (Toxiproxy). No embedded, é pulado com o motivo no relatório. */
@IntegrationTest(classes = PostgresFalhaDeRedeIntegrationTest.App.class, properties = {
        // sem isto, uma conexão nova esperaria o padrão do Hikari (30 s) antes de falhar
        "spring.datasource.hikari.connection-timeout=2000",
        "spring.datasource.hikari.validation-timeout=1000"})
@UsesInfra(value = Infra.POSTGRESQL, falhaDeRede = Infra.POSTGRESQL)
@RequiresDocker("falha de rede usa Toxiproxy, que só existe no modo containers")
class PostgresFalhaDeRedeIntegrationTest {

    @SpringBootApplication
    static class App { }

    @Autowired
    JdbcTemplate jdbc;

    private FalhaDeRede rede;

    // o proxy nasce com o contexto Spring, que sobe depois de a instância do teste ser criada
    @BeforeEach
    void obterControleDaRede() {
        rede = FalhaDeRede.de(Infra.POSTGRESQL);
    }

    @AfterEach
    void restaurarRede() {
        rede.restaurar();
    }

    @Test
    @DisplayName("Com latência na rede, cada consulta ao banco demora pelo menos o atraso pedido")
    void deveAtrasarAsConsultasQuandoHaLatencia() {
        jdbc.queryForObject("select 1", Integer.class);
        rede.latencia(Duration.ofSeconds(1));

        long inicio = System.nanoTime();
        Integer resultado = jdbc.queryForObject("select 1", Integer.class);
        Duration decorrido = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(resultado).isEqualTo(1);
        // margem de 10%: o relógio do container e o do teste não medem o mesmo instante
        assertThat(decorrido).isGreaterThanOrEqualTo(Duration.ofMillis(900));
    }

    @Test
    @DisplayName("Com o banco inacessível a consulta falha, e volta a funcionar quando a rede é restaurada")
    void deveFalharQuandoOBancoFicaInacessivelEVoltarAoRestaurar() {
        rede.indisponivel();

        assertThatThrownBy(() -> jdbc.queryForObject("select 1", Integer.class)).isInstanceOf(DataAccessException.class);

        rede.restaurar();
        // as conexões do pool cortadas são descartadas no próximo uso; a recuperação é eventual, com prazo explícito
        await().atMost(Duration.ofSeconds(10)).ignoreExceptions()
                .untilAsserted(() -> assertThat(jdbc.queryForObject("select 1", Integer.class)).isEqualTo(1));
    }
}
