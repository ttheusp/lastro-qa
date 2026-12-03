package com.example.payments.settlement;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

/**
 * Regras do arranjo simulado (fictício). Configuráveis por propriedade para os testes forçarem cada cenário:
 *
 * @param resultDelay       tempo entre o aceite (202) e a publicação do resultado
 * @param rejectionsByCents centavos do valor → motivo de rejeição (ex.: "99" → INSUFFICIENT_FUNDS)
 * @param duplicateResults  publica cada resultado duas vezes (reentrega at-least-once)
 */
@ConfigurationProperties(prefix = "simulator")
public record SimulationProperties(Duration resultDelay, Map<String, String> rejectionsByCents, boolean duplicateResults) {

    public SimulationProperties {
        resultDelay = resultDelay == null ? Duration.ofSeconds(2) : resultDelay;
        rejectionsByCents = rejectionsByCents == null ? Map.of() : Map.copyOf(rejectionsByCents);
    }
}
