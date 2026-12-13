package com.example.payments.apoio;

import org.testcontainers.DockerClientFactory;

import java.util.Locale;

/**
 * Onde a infra dos testes roda: containers (Testcontainers) ou embedded. Os testes são os mesmos nos dois modos.
 * <ul>
 *   <li>{@code auto} (padrão): com Docker, containers; sem Docker, embedded.</li>
 *   <li>{@code -Pinfra=containers|embedded|auto} no Gradle escolhe o modo.</li>
 *   <li>{@code CI=true}: sempre containers; sem Docker o teste falha.</li>
 * </ul>
 */
public enum ModoDeInfra {
    CONTAINERS, EMBEDDED;

    private static ModoDeInfra escolhido;

    /** Decide uma vez por JVM. Lança {@link IllegalStateException} se o modo exigido não puder ser atendido. */
    public static synchronized ModoDeInfra atual() {
        if (escolhido == null) {
            escolhido = escolher();
            if (escolhido == EMBEDDED) {
                // a tarefa de teste repassa as linhas "AVISO:" para o console do build
                System.out.println("AVISO: testes com infra EMBEDDED (PostgreSQL zonky e Kafka no próprio JVM). "
                        + "No CI eles rodam com containers; o que passar aqui e falhar lá vale o resultado do CI.");
            }
        }
        return escolhido;
    }

    private static ModoDeInfra escolher() {
        if ("true".equalsIgnoreCase(System.getenv("CI"))) {
            exigirDocker("CI=true exige containers (Testcontainers)");
            return CONTAINERS;
        }
        String pedido = System.getProperty("infra", "auto").toLowerCase(Locale.ROOT);
        return switch (pedido) {
            case "auto" -> temDocker() ? CONTAINERS : EMBEDDED;
            case "embedded" -> EMBEDDED;
            case "containers" -> {
                exigirDocker("infra=containers");
                yield CONTAINERS;
            }
            default -> throw new IllegalStateException("infra inválida: '" + pedido + "' (use auto, containers ou embedded)");
        };
    }

    private static void exigirDocker(String motivo) {
        if (!temDocker()) {
            throw new IllegalStateException(motivo + ", mas o Docker não está disponível nesta máquina.");
        }
    }

    private static boolean temDocker() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
