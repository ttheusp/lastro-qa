package qa.framework.kit.kafka;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.awaitility.core.ConditionTimeoutException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Predicate;

import static org.awaitility.Awaitility.await;

/**
 * Implementação pública da porta com kafka-clients + Awaitility. Cada tópico observado ganha um consumidor com group
 * único (não rouba mensagens da aplicação nem de outros testes), lendo desde o início para não perder eventos
 * publicados antes da observação começar.
 */
public class KafkaEventStreamTestSupport implements EventStreamTestSupport {

    private static final Duration POLL = Duration.ofMillis(100);

    private final String bootstrapServers;
    private final KafkaProducer<String, String> producer;
    private final Map<String, Capture> captures = new ConcurrentHashMap<>();

    public KafkaEventStreamTestSupport(String bootstrapServers) {
        this.bootstrapServers = bootstrapServers;
        this.producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.ACKS_CONFIG, "all"));
    }

    @Override
    public void publish(String topic, String key, String payload, Map<String, String> headers) {
        var record = new ProducerRecord<>(topic, key, payload);
        headers.forEach((name, value) -> record.headers().add(name, value.getBytes(StandardCharsets.UTF_8)));
        try {
            producer.send(record).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Publicação interrompida em " + topic, e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Falha ao publicar em " + topic, e.getCause());
        }
    }

    @Override
    public ReceivedEvent awaitOne(String topic, Predicate<ReceivedEvent> match, Duration timeout) {
        return awaitAll(topic, match, 1, timeout).getFirst();
    }

    @Override
    public List<ReceivedEvent> awaitAll(String topic, Predicate<ReceivedEvent> match, int expected, Duration timeout) {
        Capture capture = capture(topic);
        try {
            await().atMost(timeout).pollInterval(POLL).until(() -> capture.matching(match).size() >= expected);
        } catch (ConditionTimeoutException e) {
            throw new AssertionError("Esperava %d evento(s) em '%s' em até %s; recebidos que casam: %d; total recebido no tópico: %d"
                    .formatted(expected, topic, timeout, capture.matching(match).size(), capture.events.size()), e);
        }
        List<ReceivedEvent> found = capture.matching(match);
        if (found.size() > expected) {
            throw new AssertionError("Esperava exatamente %d evento(s) em '%s', mas chegaram %d: %s"
                    .formatted(expected, topic, found.size(), found));
        }
        return found;
    }

    @Override
    public void assertNone(String topic, Predicate<ReceivedEvent> match, Duration window) {
        Capture capture = capture(topic);
        try {
            await().during(window).atMost(window.plusSeconds(2)).pollInterval(POLL).until(() -> capture.matching(match).isEmpty());
        } catch (ConditionTimeoutException e) {
            throw new AssertionError("Nenhum evento deveria casar em '%s' na janela de %s, mas chegou: %s"
                    .formatted(topic, window, capture.matching(match)), e);
        }
    }

    @Override
    public List<ReceivedEvent> drain(String topic) {
        return List.copyOf(capture(topic).events);
    }

    @Override
    public void close() {
        captures.values().forEach(Capture::stop);
        producer.close();
    }

    private Capture capture(String topic) {
        return captures.computeIfAbsent(topic, t -> new Capture(t, bootstrapServers));
    }

    /** Consumidor em segundo plano que acumula tudo o que chega ao tópico. */
    private static final class Capture {
        final List<ReceivedEvent> events = new CopyOnWriteArrayList<>();
        private final Thread thread;
        private volatile boolean running = true;
        private volatile boolean assigned;

        Capture(String topic, String bootstrapServers) {
            thread = Thread.ofPlatform().daemon().name("qa-kit-capture-" + topic).start(() -> {
                try (var consumer = new KafkaConsumer<String, String>(Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                        ConsumerConfig.GROUP_ID_CONFIG, "qa-kit-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                        ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
                    consumer.subscribe(List.of(topic));
                    while (running) {
                        for (ConsumerRecord<String, String> r : consumer.poll(POLL)) {
                            events.add(toEvent(r));
                        }
                        assigned = assigned || !consumer.assignment().isEmpty();
                    }
                }
            });
            await().atMost(Duration.ofSeconds(30)).pollInterval(POLL).until(() -> assigned);
        }

        List<ReceivedEvent> matching(Predicate<ReceivedEvent> match) {
            List<ReceivedEvent> result = new ArrayList<>();
            for (ReceivedEvent e : events) {
                if (match.test(e)) {
                    result.add(e);
                }
            }
            return result;
        }

        void stop() {
            running = false;
            try {
                thread.join(Duration.ofSeconds(5));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private static ReceivedEvent toEvent(ConsumerRecord<String, String> r) {
            Map<String, String> headers = new LinkedHashMap<>();
            for (Header h : r.headers()) {
                headers.put(h.key(), h.value() == null ? null : new String(h.value(), StandardCharsets.UTF_8));
            }
            headers.values().removeIf(v -> v == null);
            return new ReceivedEvent(r.topic(), r.partition(), r.offset(), r.key(), headers, r.value(), Instant.ofEpochMilli(r.timestamp()));
        }
    }
}
