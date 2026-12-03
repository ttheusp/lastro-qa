package qa.framework.kit.kafka.tck;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TCK da porta EventStreamTestSupport (ADR-0009). A implementação pública e o adaptador da {@code <lib-kafka-interna>}
 * (overlay interno) estendem esta classe. Se passar, trocar a implementação não muda o comportamento dos testes.
 */
public abstract class EventStreamTestSupportContract {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    protected EventStreamTestSupport events;
    private String topic;

    /** Cria a implementação sob teste, conectada ao broker do teste. */
    protected abstract EventStreamTestSupport create();

    @BeforeEach
    void setUp() {
        events = create();
        topic = "qa-kit-tck-" + UUID.randomUUID();
    }

    @AfterEach
    void tearDown() {
        events.close();
    }

    @Test
    @DisplayName("Publica e recebe o evento com chave, headers e payload inteiros")
    void devePublicarEReceberComChaveHeadersEPayload() {
        String key = UUID.randomUUID().toString();
        events.publish(topic, key, "{\"status\":\"CANCELLED\"}", Map.of("eventId", "e-1", "eventType", "PaymentStatusChanged"));

        ReceivedEvent received = events.awaitOne(topic, e -> key.equals(e.key()), TIMEOUT);

        assertThat(received.topic()).isEqualTo(topic);
        assertThat(received.payload()).isEqualTo("{\"status\":\"CANCELLED\"}");
        assertThat(received.headers()).containsEntry("eventId", "e-1").containsEntry("eventType", "PaymentStatusChanged");
        assertThat(received.timestamp()).isNotNull();
    }

    @Test
    @DisplayName("Ignora eventos de outras chaves (tópicos são compartilhados entre testes)")
    void deveIgnorarEventosDeOutrasChaves() {
        String minha = UUID.randomUUID().toString();
        events.publish(topic, UUID.randomUUID().toString(), "{\"de\":\"outro teste\"}", Map.of());
        events.publish(topic, minha, "{\"de\":\"este teste\"}", Map.of());

        ReceivedEvent received = events.awaitOne(topic, e -> minha.equals(e.key()), TIMEOUT);

        assertThat(received.payload()).isEqualTo("{\"de\":\"este teste\"}");
    }

    @Test
    @DisplayName("awaitAll conta duplicados e falha quando chegam mais eventos que o esperado")
    void deveContarDuplicados() {
        String key = UUID.randomUUID().toString();
        events.publish(topic, key, "{\"n\":1}", Map.of("eventId", "mesmo"));
        events.publish(topic, key, "{\"n\":1}", Map.of("eventId", "mesmo"));

        assertThat(events.awaitAll(topic, e -> key.equals(e.key()), 2, TIMEOUT)).hasSize(2);
        assertThatThrownBy(() -> events.awaitAll(topic, e -> key.equals(e.key()), 1, TIMEOUT))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("exatamente 1");
    }

    @Test
    @DisplayName("Falha com mensagem clara quando o evento esperado não chega no tempo")
    void deveFalharComMensagemClaraNoTimeout() {
        String key = UUID.randomUUID().toString();

        assertThatThrownBy(() -> events.awaitOne(topic, e -> key.equals(e.key()), Duration.ofSeconds(2)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(topic);
    }

    @Test
    @DisplayName("assertNone passa sem eventos e falha quando um evento que casa aparece")
    void deveProvarAusenciaNaJanela() {
        String ausente = UUID.randomUUID().toString();
        String presente = UUID.randomUUID().toString();
        events.publish(topic, presente, "{}", Map.of());
        events.awaitOne(topic, e -> presente.equals(e.key()), TIMEOUT);

        events.assertNone(topic, e -> ausente.equals(e.key()), Duration.ofSeconds(1));
        assertThatThrownBy(() -> events.assertNone(topic, e -> presente.equals(e.key()), Duration.ofSeconds(1)))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("Preserva a ordem de publicação dos eventos da mesma chave")
    void devePreservarOrdemPorChave() {
        String key = UUID.randomUUID().toString();
        for (int i = 1; i <= 3; i++) {
            events.publish(topic, key, "{\"seq\":" + i + "}", Map.of());
        }

        events.awaitAll(topic, e -> key.equals(e.key()), 3, TIMEOUT);
        List<String> payloads = events.drain(topic).stream().filter(e -> key.equals(e.key())).map(ReceivedEvent::payload).toList();

        assertThat(payloads).containsExactly("{\"seq\":1}", "{\"seq\":2}", "{\"seq\":3}");
    }
}
