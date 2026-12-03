package com.example.payments.initiation.api;

import io.restassured.response.Response;
import qa.framework.kit.kafka.EventStreamTestSupport.ReceivedEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converte o que o teste observou (resposta da API, evento lido do tópico) para os estados da evidência (ADR-0011),
 * sem mudar a forma do dado: um decimal publicado como {@code 150.00} aparece como {@code 150.00}, não {@code 150.0}.
 * O corpo vai DENTRO de um mapa (status HTTP + corpo), então é interpretado aqui, com a mesma regra de decimais do kit.
 */
final class ComoEvidencia {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    private ComoEvidencia() { }

    /** Requisição enviada à API (o serviço de referência não tem autenticação, então não há credencial a ocultar). */
    static String requisicao(String metodo, String caminho) {
        return metodo + " " + caminho + " (sem corpo)";
    }

    /** Resposta da API: status HTTP e corpo inteiro. */
    static Map<String, Object> resposta(Response resposta) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("status HTTP", resposta.statusCode());
        estado.put("corpo", corpo(resposta.asString()));
        return estado;
    }

    /** Payload do evento como foi publicado no tópico. */
    static Object payload(ReceivedEvent evento) {
        return corpo(evento.payload());
    }

    /** Chave, headers e posição do evento no tópico (o que identifica o evento além do payload). */
    static Map<String, Object> metadados(ReceivedEvent evento) {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("tópico", evento.topic());
        estado.put("chave", evento.key());
        estado.put("headers", evento.headers());
        estado.put("partição", evento.partition());
        estado.put("offset", evento.offset());
        estado.put("publicado em", String.valueOf(evento.timestamp()));
        return estado;
    }

    /** Requisição com header de idempotência (ou a falta dele) e corpo, como foi enviada à API. */
    static Map<String, Object> requisicao(String metodo, String caminho, String chaveIdempotencia, String corpo) {
        Map<String, Object> requisicao = new LinkedHashMap<>();
        requisicao.put("requisição", metodo + " " + caminho);
        requisicao.put("header Idempotency-Key", chaveIdempotencia == null ? "(ausente)" : chaveIdempotencia);
        requisicao.put("corpo", corpo(corpo));
        return requisicao;
    }

    /** Corpos recebidos por uma dependência simulada (ex.: pedidos ao arranjo), na ordem de chegada. */
    static List<Object> corpos(List<String> corpos) {
        return corpos.stream().map(ComoEvidencia::corpo).toList();
    }

    /** Eventos lidos do tópico: payload e metadados de cada um. */
    static List<Map<String, Object>> eventos(List<ReceivedEvent> eventos) {
        return eventos.stream().map(e -> {
            Map<String, Object> estado = new LinkedHashMap<>();
            estado.put("payload", payload(e));
            estado.put("metadados", metadados(e));
            return estado;
        }).toList();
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
