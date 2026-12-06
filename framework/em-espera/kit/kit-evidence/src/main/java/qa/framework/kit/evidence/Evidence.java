package qa.framework.kit.evidence;

import qa.framework.kit.evidence.spi.EvidenceMetadata;
import qa.framework.kit.evidence.spi.EvidenceRecorderProvider;
import qa.framework.kit.evidence.spi.EvidenceSession;
import qa.framework.kit.evidence.spi.Outcome;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.stream.StreamSupport;

/**
 * Ciclo de vida da evidência, usado pelas integrações com JUnit 5 e TestNG (e por quem integrar outro framework).
 *
 * <p>No teste, use o {@link EvidenceRecorder} recebido por parâmetro (JUnit 5) ou {@link #current()} (TestNG, ou
 * qualquer lugar da thread do teste, como uma fixture).
 */
public final class Evidence {

    private static final ThreadLocal<EvidenceSession> CURRENT = new ThreadLocal<>();

    private Evidence() { }

    /** Evidência do teste em execução nesta thread. */
    public static EvidenceRecorder current() {
        EvidenceSession session = CURRENT.get();
        if (session == null) {
            throw new IllegalStateException("Nenhuma evidência ativa nesta thread. Anote o teste (ou a classe) com @QaEvidence "
                    + "e confirme que a integração está ativa: JUnit 5 com junit.jupiter.extensions.autodetection.enabled=true, "
                    + "ou TestNG com o listener qa.framework.kit.evidence.testng.QaEvidenceTestNGListener.");
        }
        return session;
    }

    /** Abre a evidência do teste, se ele (ou a classe) tiver @QaEvidence. */
    public static Optional<EvidenceSession> start(Class<?> testClass, Method method, String displayName, String parameters) {
        QaEvidence annotation = Optional.ofNullable(method.getAnnotation(QaEvidence.class))
                .orElse(testClass.getAnnotation(QaEvidence.class));
        if (annotation == null) {
            return Optional.empty();
        }
        EvidenceSession session = provider().open(metadata(annotation, testClass, method, displayName, parameters));
        CURRENT.set(session);
        return Optional.of(session);
    }

    /** Fecha a evidência aberta nesta thread. */
    public static void finish(EvidenceSession session, Outcome outcome) {
        try {
            session.finish(outcome);
        } finally {
            CURRENT.remove();
        }
    }

    static EvidenceMetadata metadata(QaEvidence a, Class<?> testClass, Method method, String displayName, String parameters) {
        return new EvidenceMetadata(
                a.historia(),
                Arrays.asList(a.regras()),
                Arrays.asList(a.criterios()),
                Arrays.asList(a.riscos()),
                a.tecnica(),
                blankToNull(a.casoZephyr()),
                testClass.getName(),
                method.getName(),
                displayName == null || displayName.isBlank() ? method.getName() : displayName,
                blankToNull(parameters),
                a.camada(),
                blankToNull(a.objetivo()),
                setting("qa.environment", "QA_ENVIRONMENT", "local"),
                setting("qa.infra.mode.resolved", "QA_INFRA_MODE_RESOLVED", "nao-se-aplica"),
                setting("qa.commit", "CI_COMMIT_SHA", null),
                setting("qa.pipeline", "CI_JOB_URL", null));
    }

    static EvidenceRecorderProvider provider() {
        List<EvidenceRecorderProvider> providers = StreamSupport
                .stream(ServiceLoader.load(EvidenceRecorderProvider.class).spliterator(), false)
                .toList();
        return providers.stream()
                .max(Comparator.comparingInt(EvidenceRecorderProvider::priority))
                .orElseThrow(() -> new IllegalStateException("Nenhum EvidenceRecorderProvider no classpath."));
    }

    private static String setting(String property, String env, String fallback) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
