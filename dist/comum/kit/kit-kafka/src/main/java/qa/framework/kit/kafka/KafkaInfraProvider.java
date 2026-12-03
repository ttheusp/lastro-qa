package qa.framework.kit.kafka;

import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.testcontainers.kafka.KafkaContainer;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.InfraMode;
import qa.framework.kit.infra.spi.InfraProvider;

import java.util.Map;

/**
 * Kafka nos dois modos (ADR-0009/0010): containers = imagem {@code qa.infra.kafka.image} (padrão apache/kafka:4.4.0);
 * embedded = EmbeddedKafkaKraftBroker (spring-kafka-test, KRaft, 1 broker, 3 partições por padrão).
 * Divergências do embedded: framework/packs/kafka/divergencias-embedded.md.
 */
public class KafkaInfraProvider implements InfraProvider {

    private static Map<String, Object> started;

    @Override
    public Infra infra() {
        return Infra.KAFKA;
    }

    @Override
    public synchronized Map<String, Object> start(InfraMode mode) {
        if (started == null) {
            String bootstrap = mode == InfraMode.CONTAINERS ? containers() : embedded();
            started = Map.of("spring.kafka.bootstrap-servers", bootstrap);
        }
        return started;
    }

    private static String containers() {
        var container = new KafkaContainer(System.getProperty("qa.infra.kafka.image", "apache/kafka:4.4.0"))
                .withEnv("KAFKA_NUM_PARTITIONS", "3");
        container.start();
        Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
        return container.getBootstrapServers();
    }

    private static String embedded() {
        var broker = new EmbeddedKafkaKraftBroker(1, 3);
        broker.afterPropertiesSet();
        Runtime.getRuntime().addShutdownHook(new Thread(broker::destroy));
        return broker.getBrokersAsString();
    }
}
