package com.example.payments.apoio;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Infra dos testes integrados e funcionais: um PostgreSQL e um Kafka de verdade, com as versões do docker-compose.
 * Os campos são estáticos, então os containers sobem uma vez por JVM, mesmo com mais de um contexto do Spring.
 * Não use {@code @DirtiesContext}: fechar um contexto no meio da execução pode parar os containers dos outros.
 * Quem usa: as anotações {@link TesteIntegrado} e {@link TesteFuncional}. A classe de teste não declara containers.
 */
public interface InfraDeTeste {

    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12");

    @ServiceConnection
    KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.4.0").withEnv("KAFKA_NUM_PARTITIONS", "3");
}
