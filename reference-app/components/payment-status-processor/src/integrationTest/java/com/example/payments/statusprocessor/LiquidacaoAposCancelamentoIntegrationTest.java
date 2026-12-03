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
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.QaEvidence;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.IntegrationTest;
import qa.framework.kit.infra.UsesInfra;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import qa.framework.kit.kafka.KafkaEventStreamTestSupport;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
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
    @DisplayName("Liquidação que chega depois do cancelamento não faz o pagamento cancelado regredir")
    @QaEvidence(historia = "PAG-103", riscos = "RISCO-1", tecnica = "transicao-estados", camada = "integrado",
            objetivo = "Provar que a liquidação informada pelo arranjo depois do cancelamento não faz o pagamento voltar "
                    + "para SETTLED nem anuncia nova mudança de status (RISCO-1). O que fazer com o dinheiro liquidado "
                    + "(P-2) não é verificado aqui.")
    void deveManterCanceladoQuandoLiquidacaoChegaDepoisDoCancelamento(EvidenceRecorder evidence) {
        // dado: pagamento já cancelado pela API
        String paymentId = UUID.randomUUID().toString();
        evidence.step("Dado um pagamento já cancelado (gravado no payments-db com status CANCELLED)",
                        () -> banco.gravarCancelado(paymentId))
                .state("payments-db: payment", banco.registro(paymentId));
        evidence.input("massa: pagamento cancelado", banco.registro(paymentId));

        // quando: o arranjo informa a liquidação depois
        String eventId = UUID.randomUUID().toString();
        String resultado = """
                {"eventId":"%s","paymentId":"%s","result":"SETTLED","reason":null,"settledAt":"%s"}
                """.formatted(eventId, paymentId, Instant.now().truncatedTo(ChronoUnit.MILLIS)).trim();
        evidence.input("evento " + RESULTADO + " enviado pelo arranjo (simulado pelo teste)", resultado);
        ReceivedEvent[] publicado = new ReceivedEvent[1];
        evidence.step("Quando o arranjo informa que o pagamento foi liquidado", () -> {
                    eventos.publish(RESULTADO, paymentId, resultado, Map.of("eventId", eventId));
                    publicado[0] = eventos.awaitOne(RESULTADO, e -> paymentId.equals(e.key()), Duration.ofSeconds(15));
                })
                .state("tópico " + RESULTADO + ": payload", publicado[0].payload())
                .state("tópico " + RESULTADO + ": chave, headers e posição", metadados(publicado[0]));
        long[] offsetConfirmado = new long[1];
        evidence.step("E o payment-status-processor consome o evento",
                        () -> offsetConfirmado[0] = aguardarConsumo(publicado[0]))
                .state("kafka: offset confirmado do grupo " + GRUPO, consumo(publicado[0], offsetConfirmado[0]))
                .state("payments-db: payment", banco.registro(paymentId))
                .verified("O grupo " + GRUPO + " confirmou um offset maior que o do evento: o evento foi consumido");

        // então: o estado não regrediu e nenhuma mudança de status foi anunciada
        evidence.step("Então o pagamento continua cancelado e nenhuma mudança de status é anunciada");
        assertThat(banco.status(paymentId)).isEqualTo("CANCELLED");
        evidence.verified("No payments-db, o pagamento continua CANCELLED");
        eventos.assertNone(STATUS_ALTERADO, e -> paymentId.equals(e.key()), JANELA_SEM_EVENTO);
        evidence.verified("Nenhum evento " + STATUS_ALTERADO + " com a chave do pagamento foi publicado em "
                + JANELA_SEM_EVENTO.toSeconds() + " s");
        evidence.finalState("payments-db: payment", banco.registro(paymentId));
    }

    /**
     * Espera o consumer group da aplicação confirmar (commit) o offset do evento publicado pelo teste e devolve o offset
     * confirmado (para a evidência).
     */
    private long aguardarConsumo(ReceivedEvent evento) {
        var particao = new TopicPartition(evento.topic(), evento.partition());
        long[] confirmado = new long[1];
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            Map<TopicPartition, OffsetAndMetadata> offsets =
                    admin.listConsumerGroupOffsets(GRUPO).partitionsToOffsetAndMetadata().get();
            assertThat(offsets.get(particao)).as("offset confirmado do grupo %s em %s", GRUPO, particao).isNotNull();
            assertThat(offsets.get(particao).offset()).isGreaterThan(evento.offset());
            confirmado[0] = offsets.get(particao).offset();
        });
        return confirmado[0];
    }

    /** Posição do evento e offset confirmado pelo consumer group: prova, na evidência, que o evento foi consumido. */
    private static Map<String, Object> consumo(ReceivedEvent evento, long offsetConfirmado) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("grupo", GRUPO);
        estado.put("tópico", evento.topic());
        estado.put("partição", evento.partition());
        estado.put("offset do evento", evento.offset());
        estado.put("offset confirmado pelo grupo", offsetConfirmado);
        return estado;
    }

    /** Chave, headers e posição do evento no tópico, para a evidência. */
    private static Map<String, Object> metadados(ReceivedEvent evento) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("tópico", evento.topic());
        estado.put("chave", evento.key());
        estado.put("headers", evento.headers());
        estado.put("partição", evento.partition());
        estado.put("offset", evento.offset());
        estado.put("publicado em", String.valueOf(evento.timestamp()));
        return estado;
    }
}
