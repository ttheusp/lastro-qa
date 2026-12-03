package com.example.payments.initiation.api;

import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import qa.framework.kit.kafka.EventStreamTestSupport;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Filtros de {@code payments.status-changed.v1} pelos dados únicos da solicitação do teste (o tópico é compartilhado).
 * O payload traz consentId e amount, mas não a chave de idempotência nem a conta: por isso o filtro usa esses dois.
 */
final class EventosDePagamento {

    static final String TOPICO = "payments.status-changed.v1";
    /**
     * Janela para provar que um evento NÃO saiu (T-16): o publisher entrega o evento ao produtor Kafka durante a
     * requisição, antes da resposta; 3 s cobre a latência local com folga (a mesma janela dos testes da PAG-103).
     */
    static final Duration JANELA_SEM_EVENTO = Duration.ofSeconds(3);

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private EventosDePagamento() { }

    /** Evento de um pagamento do consentimento informado. */
    static Predicate<ReceivedEvent> doConsentimento(String consentId) {
        return e -> consentId != null && consentId.equals(pagamento(e).path("consentId").asString(null));
    }

    /**
     * Evento que a solicitação do teste pode ter gerado: mesmo consentId ou mesmo valor. O valor precisa ser único por
     * teste ({@code PedidosDePagamento.validoComValorUnico}).
     */
    static Predicate<ReceivedEvent> daSolicitacao(PedidoDePagamentoTeste pedido) {
        return doConsentimento(pedido.consentId()).or(e -> mesmoValor(pagamento(e).path("amount"), pedido.valor()));
    }

    /**
     * Casa com qualquer evento que satisfaça {@code filtro} quando já há MAIS DE UM evento que o satisfaz: usado com
     * {@code assertNone} para provar "no máximo um evento" sem decidir se a criação publica (P-12).
     */
    static Predicate<ReceivedEvent> segundoEvento(EventStreamTestSupport eventos, Predicate<ReceivedEvent> filtro) {
        return e -> filtro.test(e) && eventos.drain(TOPICO).stream().filter(filtro).count() > 1;
    }

    /** Eventos já recebidos que satisfazem o filtro (para a evidência). */
    static List<ReceivedEvent> recebidos(EventStreamTestSupport eventos, Predicate<ReceivedEvent> filtro) {
        return eventos.drain(TOPICO).stream().filter(filtro).toList();
    }

    private static JsonNode pagamento(ReceivedEvent e) {
        try {
            return JSON.readTree(Objects.requireNonNullElse(e.payload(), "{}")).path("payment");
        } catch (JacksonException payloadQueNaoEJson) {
            return MissingNode.getInstance();
        }
    }

    private static boolean mesmoValor(JsonNode amount, String valor) {
        if (valor == null || amount.isMissingNode() || amount.isNull()) {
            return false;
        }
        try {
            return new BigDecimal(amount.asString()).compareTo(new BigDecimal(valor)) == 0;
        } catch (NumberFormatException naoNumerico) {
            return false;
        }
    }
}
