package qa.framework.kit.infra;

import org.testcontainers.DockerClientFactory;

import java.util.Locale;

/**
 * Modo de infra (ADR-0010): {@code qa.infra.mode} (propriedade de sistema) ou {@code QA_INFRA_MODE} (env) =
 * {@code auto} (padrão), {@code containers} ou {@code embedded}.
 * <ul>
 *   <li>{@code auto}: Docker disponível → containers; senão → embedded.</li>
 *   <li>{@code CI=true}: sempre containers; sem Docker, falha (nunca há fallback silencioso no CI).</li>
 * </ul>
 * O modo efetivo é publicado em {@code qa.infra.mode.resolved}, para o relatório ou a ferramenta de evidência do projeto registrar.
 */
public enum InfraMode {
    CONTAINERS, EMBEDDED;

    private static volatile InfraMode resolved;

    public static InfraMode resolve() {
        InfraMode current = resolved;
        if (current == null) {
            synchronized (InfraMode.class) {
                if (resolved == null) {
                    resolved = decide();
                    System.setProperty("qa.infra.mode.resolved", resolved.name().toLowerCase(Locale.ROOT));
                }
                current = resolved;
            }
        }
        return current;
    }

    private static InfraMode decide() {
        String requested = setting("qa.infra.mode", "QA_INFRA_MODE", "auto").toLowerCase(Locale.ROOT);
        boolean ci = "true".equalsIgnoreCase(System.getenv("CI"));
        if (ci) {
            requireDocker("CI=true exige Testcontainers (ADR-0010)");
            return CONTAINERS;
        }
        return switch (requested) {
            case "containers" -> {
                requireDocker("qa.infra.mode=containers");
                yield CONTAINERS;
            }
            case "embedded" -> EMBEDDED;
            case "auto" -> dockerAvailable() ? CONTAINERS : EMBEDDED;
            default -> throw new IllegalStateException("qa.infra.mode inválido: '" + requested + "' (use auto, containers ou embedded)");
        };
    }

    private static void requireDocker(String reason) {
        if (!dockerAvailable()) {
            throw new IllegalStateException(reason + ", mas o Docker não está disponível nesta máquina.");
        }
    }

    private static boolean dockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static String setting(String property, String env, String fallback) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        return value == null || value.isBlank() ? fallback : value;
    }
}
