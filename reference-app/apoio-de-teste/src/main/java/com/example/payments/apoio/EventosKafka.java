package com.example.payments.apoio;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Predicate;

/**
 * Publica e lê tópicos nos testes. Cada tópico é lido desde o início, em todas as partições, sem consumer group: o teste
 * não disputa mensagens com a aplicação nem depende de rebalanceamento. Como os tópicos são compartilhados, o filtro usa
 * sempre um dado único do teste (a chave, o consentimento). Use numa só thread e feche no {@code @AfterEach}.
 */
public final class EventosKafka implements AutoCloseable {

    private static final Duration POLL = Duration.ofMillis(100);

    private final String bootstrapServers;
    private final Map<String, Leitor> leitores = new HashMap<>();

    public EventosKafka(String bootstrapServers) {
        this.bootstrapServers = bootstrapServers;
    }

    public void publicar(String topico, String chave, String payload, Map<String, String> headers) {
        var registro = new ProducerRecord<>(topico, chave, payload);
        headers.forEach((nome, valor) -> registro.headers().add(nome, valor.getBytes(StandardCharsets.UTF_8)));
        Map<String, Object> config = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.ACKS_CONFIG, "all");
        try (var produtor = new KafkaProducer<>(config, new StringSerializer(), new StringSerializer())) {
            produtor.send(registro).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Publicação interrompida em " + topico, e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Falha ao publicar em " + topico, e.getCause());
        }
    }

    /** Espera o evento que casa com o filtro. Falha se nenhum chegar no prazo ou se houver mais de um. */
    public EventoRecebido esperarUm(String topico, Predicate<EventoRecebido> filtro, Duration prazo) {
        Leitor leitor = leitor(topico);
        Instant limite = Instant.now().plus(prazo);
        List<EventoRecebido> casam = leitor.queCasam(filtro);
        while (casam.isEmpty() && Instant.now().isBefore(limite)) {
            leitor.ler();
            casam = leitor.queCasam(filtro);
        }
        if (!casam.isEmpty()) {
            // lê até o fim antes de contar: uma duplicata noutra partição também reprova
            leitor.lerAteOFim();
            casam = leitor.queCasam(filtro);
        }
        if (casam.size() != 1) {
            throw new AssertionError("Esperava 1 evento em '%s' em até %s, mas casaram %d de %d lidos: %s"
                    .formatted(topico, prazo, casam.size(), leitor.lidos.size(), casam));
        }
        return casam.getFirst();
    }

    /** Prova que nenhum evento casa com o filtro: lê o tópico durante a janela inteira e até o fim dele. */
    public void garantirNenhum(String topico, Predicate<EventoRecebido> filtro, Duration janela) {
        Leitor leitor = leitor(topico);
        Instant limite = Instant.now().plus(janela);
        do {
            leitor.ler();
            verificarNenhum(topico, leitor.queCasam(filtro), janela);
        } while (Instant.now().isBefore(limite));
        leitor.lerAteOFim();
        verificarNenhum(topico, leitor.queCasam(filtro), janela);
    }

    /** O que já foi lido do tópico por {@link #esperarUm} ou {@link #garantirNenhum}. */
    public List<EventoRecebido> lidos(String topico) {
        return List.copyOf(leitor(topico).lidos);
    }

    @Override
    public void close() {
        leitores.values().forEach(l -> l.consumidor.close());
        leitores.clear();
    }

    private static void verificarNenhum(String topico, List<EventoRecebido> casam, Duration janela) {
        if (!casam.isEmpty()) {
            throw new AssertionError("Nenhum evento deveria casar em '%s' na janela de %s, mas chegou: %s"
                    .formatted(topico, janela, casam));
        }
    }

    private Leitor leitor(String topico) {
        return leitores.computeIfAbsent(topico, t -> new Leitor(t, bootstrapServers));
    }

    private static final class Leitor {

        private final KafkaConsumer<String, String> consumidor;
        private final List<EventoRecebido> lidos = new ArrayList<>();

        private Leitor(String topico, String bootstrapServers) {
            consumidor = new KafkaConsumer<>(Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers),
                    new StringDeserializer(), new StringDeserializer());
            var particoes = particoes(topico);
            consumidor.assign(particoes);
            consumidor.seekToBeginning(particoes);
        }

        /**
         * Tópico que o componente só cria ao publicar (criação automática) ainda não tem partições na primeira consulta:
         * repete a consulta, que dispara a criação, até elas existirem.
         */
        private List<TopicPartition> particoes(String topico) {
            Instant limite = Instant.now().plusSeconds(30);
            var encontradas = consumidor.partitionsFor(topico);
            while (encontradas.isEmpty()) {
                if (Instant.now().isAfter(limite)) {
                    throw new IllegalStateException("Tópico sem partições depois de 30 s: " + topico);
                }
                LockSupport.parkNanos(POLL.toNanos());
                encontradas = consumidor.partitionsFor(topico);
            }
            return encontradas.stream().map(p -> new TopicPartition(p.topic(), p.partition())).toList();
        }

        private void ler() {
            for (ConsumerRecord<String, String> registro : consumidor.poll(POLL)) {
                lidos.add(evento(registro));
            }
        }

        private void lerAteOFim() {
            var fim = consumidor.endOffsets(consumidor.assignment());
            Instant limite = Instant.now().plusSeconds(30);
            while (fim.entrySet().stream().anyMatch(e -> consumidor.position(e.getKey()) < e.getValue())) {
                if (Instant.now().isAfter(limite)) {
                    throw new IllegalStateException("Não consegui ler o tópico até o fim em 30 s: " + consumidor.assignment());
                }
                ler();
            }
        }

        private List<EventoRecebido> queCasam(Predicate<EventoRecebido> filtro) {
            return lidos.stream().filter(filtro).toList();
        }

        private static EventoRecebido evento(ConsumerRecord<String, String> r) {
            Map<String, String> headers = new LinkedHashMap<>();
            for (Header h : r.headers()) {
                if (h.value() != null) {
                    headers.put(h.key(), new String(h.value(), StandardCharsets.UTF_8));
                }
            }
            return new EventoRecebido(r.topic(), r.partition(), r.offset(), r.key(), headers, r.value());
        }
    }
}
