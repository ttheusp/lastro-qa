package com.example.payments.apoio;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * Regra das camadas com containers: sem Docker o teste <strong>falha</strong>, para o build nunca ficar verde sem ter
 * testado. Só é pulado a pedido, com {@code ./gradlew check -PsemDocker} (o build avisa no fim).
 */
public final class ExigeDocker implements ExecutionCondition, BeforeAllCallback {

    private static final String SEM_DOCKER = "semDocker";

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext contexto) {
        return Boolean.getBoolean(SEM_DOCKER)
                ? ConditionEvaluationResult.disabled("Pulado a pedido (-PsemDocker)")
                : ConditionEvaluationResult.enabled("Precisa de Docker");
    }

    @Override
    public void beforeAll(ExtensionContext contexto) {
        if (!DockerClientFactory.instance().isDockerAvailable()) {
            throw new IllegalStateException(
                    "Docker indisponível: estes testes precisam de containers; para pular de propósito, use -PsemDocker");
        }
    }
}
