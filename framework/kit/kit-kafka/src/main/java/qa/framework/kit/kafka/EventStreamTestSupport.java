package qa.framework.kit.kafka;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Porta de testes com eventos (ADR-0009). Toda interação de teste com Kafka passa por aqui; nunca KafkaConsumer ou a
 * lib interna direto. A implementação pública é {@link KafkaEventStreamTestSupport}; a {@code <lib-kafka-interna>} entra por
 * um adaptador no overlay interno, aprovado no TCK {@code EventStreamTestSupportContract}.
 *
 * <p>Sempre filtre pela chave do teste (os tópicos são compartilhados): {@code e -> e.key().equals(paymentId)}.
 */
public interface EventStreamTestSupport extends AutoCloseable {

    /** Publica e espera a confirmação do broker. */
    void publish(String topic, String key, String payload, Map<String, String> headers);

    /** Espera (sem sleep) o primeiro evento que casa com o predicado; falha com mensagem clara no timeout. */
    ReceivedEvent awaitOne(String topic, Predicate<ReceivedEvent> match, Duration timeout);

    /** Espera exatamente {@code expected} eventos que casam (útil para provar duplicidade ou a falta dela). */
    List<ReceivedEvent> awaitAll(String topic, Predicate<ReceivedEvent> match, int expected, Duration timeout);

    /** Prova que nenhum evento que casa aparece durante a janela (T-16: janela explícita e justificada). */
    void assertNone(String topic, Predicate<ReceivedEvent> match, Duration window);

    /** Todos os eventos já recebidos do tópico, na ordem de chegada por partição (para verificar ordem por chave). */
    List<ReceivedEvent> drain(String topic);

    @Override
    void close();

    /** Evento recebido, com tudo o que o teste precisa para asserções completas (payload inteiro, headers, chave). */
    record ReceivedEvent(String topic, int partition, long offset, String key, Map<String, String> headers, String payload, Instant timestamp) {
        public ReceivedEvent {
            headers = Map.copyOf(headers);
        }
    }
}
