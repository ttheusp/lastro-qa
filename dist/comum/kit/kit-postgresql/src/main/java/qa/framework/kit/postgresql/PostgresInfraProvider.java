package qa.framework.kit.postgresql;

import eu.rekawek.toxiproxy.Proxy;
import eu.rekawek.toxiproxy.ToxiproxyClient;
import eu.rekawek.toxiproxy.model.ToxicDirection;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.testcontainers.containers.Network;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.toxiproxy.ToxiproxyContainer;
import qa.framework.kit.infra.FalhaDeRede;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.InfraMode;
import qa.framework.kit.infra.spi.InfraProvider;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Map;

/**
 * PostgreSQL real nos dois modos (ADR-0010; nunca H2):
 * containers = imagem {@code qa.infra.postgresql.image} (padrão postgres:17.12); embedded = zonky (binários reais).
 * Divergências do embedded: framework/packs/postgresql/divergencias-embedded.md.
 * Com falha de rede: o mesmo PostgreSQL atrás de um Toxiproxy ({@code qa.infra.toxiproxy.image}, padrão
 * ghcr.io/shopify/toxiproxy:2.12.0), numa instância separada, só no modo containers.
 */
public class PostgresInfraProvider implements InfraProvider {

    private static final int PROXY_PORT = 8666;

    private static Map<String, Object> started;
    private static Map<String, Object> startedWithFaults;

    @Override
    public Infra infra() {
        return Infra.POSTGRESQL;
    }

    @Override
    public synchronized Map<String, Object> start(InfraMode mode) {
        if (started == null) {
            started = mode == InfraMode.CONTAINERS ? containers() : embedded();
        }
        return started;
    }

    @Override
    public synchronized Map<String, Object> startWithNetworkFaults(InfraMode mode) {
        if (startedWithFaults == null) {
            startedWithFaults = proxied();
        }
        return startedWithFaults;
    }

    private static Map<String, Object> proxied() {
        Network network = Network.newNetwork();
        var postgres = new PostgreSQLContainer(System.getProperty("qa.infra.postgresql.image", "postgres:17.12"))
                .withNetwork(network).withNetworkAliases("postgres");
        var toxiproxy = new ToxiproxyContainer(System.getProperty("qa.infra.toxiproxy.image", "ghcr.io/shopify/toxiproxy:2.12.0"))
                .withNetwork(network);
        postgres.start();
        toxiproxy.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            toxiproxy.stop();
            postgres.stop();
            network.close();
        }));
        try {
            Proxy proxy = new ToxiproxyClient(toxiproxy.getHost(), toxiproxy.getControlPort())
                    .createProxy("postgresql", "0.0.0.0:" + PROXY_PORT, "postgres:5432");
            FalhaDeRede.registrar(Infra.POSTGRESQL, new ToxiproxyFalhaDeRede(proxy));
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao criar o proxy do Toxiproxy para o PostgreSQL", e);
        }
        String url = "jdbc:postgresql://" + toxiproxy.getHost() + ":" + toxiproxy.getMappedPort(PROXY_PORT) + "/" + postgres.getDatabaseName();
        return Map.of(
                "spring.datasource.url", url,
                "spring.datasource.username", postgres.getUsername(),
                "spring.datasource.password", postgres.getPassword());
    }

    /** Latência e indisponibilidade pelo Toxiproxy (toxics no sentido infra → componente). */
    private record ToxiproxyFalhaDeRede(Proxy proxy) implements FalhaDeRede {

        @Override
        public void latencia(Duration atraso) {
            restaurar();
            run(() -> proxy.toxics().latency("qa-latencia", ToxicDirection.DOWNSTREAM, atraso.toMillis()));
        }

        @Override
        public void indisponivel() {
            run(proxy::disable);
        }

        @Override
        public void restaurar() {
            run(() -> {
                for (var toxic : proxy.toxics().getAll()) {
                    toxic.remove();
                }
                proxy.enable();
            });
        }

        private interface IoAction {
            void run() throws IOException;
        }

        private static void run(IoAction action) {
            try {
                action.run();
            } catch (IOException e) {
                throw new UncheckedIOException("Falha ao controlar o Toxiproxy", e);
            }
        }
    }

    private static Map<String, Object> containers() {
        var container = new PostgreSQLContainer(System.getProperty("qa.infra.postgresql.image", "postgres:17.12"));
        container.start();
        Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
        return Map.of(
                "spring.datasource.url", container.getJdbcUrl(),
                "spring.datasource.username", container.getUsername(),
                "spring.datasource.password", container.getPassword());
    }

    private static Map<String, Object> embedded() {
        try {
            EmbeddedPostgres postgres = EmbeddedPostgres.builder().start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    postgres.close();
                } catch (IOException ignored) {
                    // encerrando a JVM
                }
            }));
            return Map.of(
                    "spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"),
                    "spring.datasource.username", "postgres",
                    "spring.datasource.password", "postgres");
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao subir o PostgreSQL embedded (zonky). No Windows, confirme o Visual C++ 2013 Redistributable.", e);
        }
    }
}
