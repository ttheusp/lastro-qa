package com.example.payments.apoio;

import java.util.Map;

/** Um registro lido de um tópico: o que o teste verifica (chave, headers, payload) e onde ele está. */
public record EventoRecebido(String topic, int partition, long offset, String key, Map<String, String> headers, String payload) {

    public EventoRecebido {
        headers = Map.copyOf(headers);
    }
}
