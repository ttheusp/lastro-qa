package com.example.payments.e2e.suporte;

import io.restassured.response.Response;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Converte o que o teste observou (resposta de API, evento lido do tópico) para os estados da evidência (ADR-0011),
 * sem mudar a forma do dado: um decimal publicado como {@code 500.00} aparece como {@code 500.00}, não {@code 500.0}.
 */
public final class ComoEvidencia {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    private ComoEvidencia() { }

    /** Requisição enviada (as APIs de referência não têm autenticação, então não há credencial a ocultar). */
    public static Map<String, Object> requisicao(String metodo, String caminho, String chaveIdempotencia, String corpo) {
        Map<String, Object> requisicao = new LinkedHashMap<>();
        requisicao.put("requisição", metodo + " " + caminho);
        if (chaveIdempotencia != null) {
            requisicao.put("header Idempotency-Key", chaveIdempotencia);
        }
        requisicao.put("corpo", corpo == null ? "(sem corpo)" : corpo(corpo));
        return requisicao;
    }

    /** Resposta da API: status HTTP e corpo inteiro. */
    public static Map<String, Object> resposta(Response resposta) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("status HTTP", resposta.statusCode());
        estado.put("corpo", corpo(resposta.asString()));
        return estado;
    }

    /** Payload do evento como foi publicado no tópico. */
    public static Object payload(ReceivedEvent evento) {
        return corpo(evento.payload());
    }

    /** Chave, headers e posição do evento no tópico (o que prova que ele foi de fato publicado e lido). */
    public static Map<String, Object> metadados(ReceivedEvent evento) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("tópico", evento.topic());
        estado.put("chave", evento.key());
        estado.put("headers", evento.headers());
        estado.put("partição", evento.partition());
        estado.put("offset", evento.offset());
        estado.put("publicado em", String.valueOf(evento.timestamp()));
        return estado;
    }

    private static Object corpo(String texto) {
        if (texto == null || texto.isBlank()) {
            return "(sem corpo)";
        }
        try {
            return JSON.readTree(texto);
        } catch (JacksonException naoJson) {
            return texto;
        }
    }
}
