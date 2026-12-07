package com.example.payments.statusprocessor;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * PAG-103 · CEN-11 / RISCO-1 (sobrescrita e regressão de estado entre a API e o consumidor, checklist RS-01/RS-08).
 * Gerado pela skill qa-automacao a partir do plano da PAG-103 (aprovação PROVISÓRIA – revisar).
 *
 * <p>Fundamento do resultado esperado: a máquina de estados declarada no mapa do sistema (Payment: CANCELLED é final;
 * SETTLED só parte de PENDING_SETTLEMENT). O que fazer com a liquidação "órfã" (dinheiro movimentado) é a pergunta P-2
 * e NÃO é verificado aqui.
 *
 * <p>Padrão demonstrado: antes de afirmar que o estado não mudou, o teste confirma pelo offset do consumer group que o
 * evento FOI consumido – sem isso o teste passaria só porque o consumidor ainda não tinha lido o evento.
 */
@IntegrationTest(classes = PaymentStatusProcessorApplication.class,
        properties = "spring.flyway.locations=filesystem:../payment-initiation-service/src/main/resources/db/migration")
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class LiquidacaoAposCancelamentoIntegrationTest {

    private static final String RESULTADO = "settlement.result.v1";
    private static final String STATUS_ALTERADO = "payments.status-changed.v1";
    private static final String GRUPO = "payment-status-processor";
    /** O consumidor processa em milissegundos localmente; 3 s cobre a publicação que ele faria logo após o UPDATE. */
    private static final Duration JANELA_SEM_EVENTO = Duration.ofSeconds(3);

    @Autowired
    JdbcTemplate jdbc;

    @Value("${spring.kafka.bootstrap-servers}")
    String bootstrapServers;

    PagamentosNoBanco banco;
    KafkaEventStreamTestSupport eventos;
    Admin admin;

    @BeforeEach
    void prepara() {
        banco = new PagamentosNoBanco(jdbc);
        eventos = new KafkaEventStreamTestSupport(bootstrapServers);
        admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers));
    }

    @AfterEach
    void encerra() {
        eventos.close();
        admin.close();
    }

    @Test
    @Tag("expoe-bug-plantado")
    @Tag("PAG-103")
    @DisplayName("RISCO-1: liquidação que chega depois do cancelamento não faz o pagamento cancelado regredir")
    void deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento() {
        // dado: pagamento já cancelado pela API
        String paymentId = UUID.randomUUID().toString();
        banco.gravarCancelado(paymentId);

        // quando: o arranjo informa a liquidação depois
        String eventId = UUID.randomUUID().toString();
        String resultado = """
                {"eventId":"%s","paymentId":"%s","result":"SETTLED","reason":null,"settledAt":"%s"}
                """.formatted(eventId, paymentId, Instant.now().truncatedTo(ChronoUnit.MILLIS)).trim();
        eventos.publish(RESULTADO, paymentId, resultado, Map.of("eventId", eventId));
        ReceivedEvent publicado = eventos.awaitOne(RESULTADO, e -> paymentId.equals(e.key()), Duration.ofSeconds(15));
        aguardarConsumo(publicado);

        // então: o estado não regrediu e nenhuma mudança de status foi anunciada
        assertThat(banco.status(paymentId)).isEqualTo("CANCELLED");
        eventos.assertNone(STATUS_ALTERADO, e -> paymentId.equals(e.key()), JANELA_SEM_EVENTO);
    }

    /** Espera o consumer group da aplicação confirmar (commit) um offset depois do evento publicado pelo teste. */
    private void aguardarConsumo(ReceivedEvent evento) {
        var particao = new TopicPartition(evento.topic(), evento.partition());
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            Map<TopicPartition, OffsetAndMetadata> offsets =
                    admin.listConsumerGroupOffsets(GRUPO).partitionsToOffsetAndMetadata().get();
            assertThat(offsets.get(particao)).as("offset confirmado do grupo %s em %s", GRUPO, particao).isNotNull();
            assertThat(offsets.get(particao).offset()).isGreaterThan(evento.offset());
        });
    }
}
