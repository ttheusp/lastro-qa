package com.example.payments.apoio;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.util.Map;

/**
 * PostgreSQL e Kafka dos testes integrados e funcionais, nos dois modos de {@link ModoDeInfra}: Testcontainers, com as
 * versões do docker-compose, ou embedded (zonky, PostgreSQL de verdade, e o broker do spring-kafka-test). A diferença
 * entre os modos fica toda aqui; os testes não mudam. A infra sobe uma vez por JVM, na primeira classe que precisar.
 * Se a subida falha, as classes seguintes recebem o mesmo erro, sem tentar de novo.
 * Quem usa: as anotações {@link TesteIntegrado} e {@link TesteFuncional}. A classe de teste não declara infra.
 * Os endereços daqui têm precedência sobre as {@code properties} do {@code @SpringBootTest}.
 */
public final class InfraDeTeste implements BeforeAllCallback, ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String POSTGRES_IMAGE = "postgres:17.12";
    private static final String KAFKA_IMAGE = "apache/kafka:4.4.0";
    private static final int PARTICOES = 3;

    private record Conexoes(String jdbcUrl, String usuario, String senha, String kafka) { }

    private static Conexoes conexoes;
    private static RuntimeException falha;

    @Override
    public void beforeAll(ExtensionContext contexto) {
        // sobe antes de o Spring carregar o contexto: a falha aparece com a própria mensagem, não como "Failed to load ApplicationContext"
        conexoes();
    }

    @Override
    public void initialize(ConfigurableApplicationContext contexto) {
        Conexoes c = conexoes();
        contexto.getEnvironment().getPropertySources().addFirst(new MapPropertySource("infraDeTeste", Map.of(
                "spring.datasource.url", c.jdbcUrl(),
                "spring.datasource.username", c.usuario(),
                "spring.datasource.password", c.senha(),
                "spring.kafka.bootstrap-servers", c.kafka())));
    }

    /** Endereço do Kafka para o leitor de eventos ({@link EventosKafka}). */
    public static String kafka() {
        return conexoes().kafka();
    }

    private static synchronized Conexoes conexoes() {
        if (falha != null) {
            throw new IllegalStateException("A infra de teste não subiu: " + falha.getMessage(), falha);
        }
        if (conexoes == null) {
            try {
                conexoes = ModoDeInfra.atual() == ModoDeInfra.CONTAINERS ? containers() : embedded();
            } catch (RuntimeException e) {
                falha = e;
                throw e;
            }
        }
        return conexoes;
    }

    private static Conexoes containers() {
        // quem remove os containers no fim da JVM é o Ryuk, do Testcontainers
        var postgres = new PostgreSQLContainer(POSTGRES_IMAGE);
        var kafka = new KafkaContainer(KAFKA_IMAGE).withEnv("KAFKA_NUM_PARTITIONS", String.valueOf(PARTICOES));
        try {
            postgres.start();
            kafka.start();
        } catch (RuntimeException e) {
            kafka.stop();
            postgres.stop();
            throw e;
        }
        return new Conexoes(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword(), kafka.getBootstrapServers());
    }

    private static Conexoes embedded() {
        EmbeddedPostgres postgres = postgresEmbedded();
        var kafka = new EmbeddedKafkaKraftBroker(1, PARTICOES);
        try {
            kafka.afterPropertiesSet();
        } catch (RuntimeException e) {
            fechar(postgres);
            throw new IllegalStateException("Falha ao subir o Kafka embedded.", e);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            kafka.destroy();
            fechar(postgres);
        }));
        return new Conexoes(postgres.getJdbcUrl("postgres", "postgres"), "postgres", "postgres", kafka.getBrokersAsString());
    }

    private static EmbeddedPostgres postgresEmbedded() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Falha ao subir o PostgreSQL embedded. No Windows, confira o Visual C++ "
                    + "Redistributable (ver o README, seção Testes).", e);
        }
    }

    private static void fechar(EmbeddedPostgres postgres) {
        try {
            postgres.close();
        } catch (IOException ignorada) {
            // a JVM está encerrando ou a subida já falhou
        }
    }
}
