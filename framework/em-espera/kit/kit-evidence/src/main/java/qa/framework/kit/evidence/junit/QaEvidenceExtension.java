package qa.framework.kit.evidence.junit;

import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.opentest4j.TestAbortedException;
import qa.framework.kit.evidence.Evidence;
import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.spi.EvidenceSession;
import qa.framework.kit.evidence.spi.Outcome;

/**
 * Integração com JUnit 5. Registrada por autodetecção (META-INF/services), ativa só em testes com @QaEvidence.
 * O teste recebe o {@link EvidenceRecorder} como parâmetro, ou usa {@link Evidence#current()}.
 *
 * <p>Requer {@code junit.jupiter.extensions.autodetection.enabled=true} (os convention plugins do framework já
 * configuram); sem autodetecção, use {@code @ExtendWith(QaEvidenceExtension.class)}.
 */
public class QaEvidenceExtension implements BeforeTestExecutionCallback, AfterTestExecutionCallback, ParameterResolver {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(QaEvidenceExtension.class);

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        session(context);
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        EvidenceSession session = context.getStore(NAMESPACE).remove("session", EvidenceSession.class);
        if (session == null) {
            return;
        }
        Outcome outcome = context.getExecutionException()
                .map(error -> error instanceof TestAbortedException ? Outcome.skipped(error.getMessage()) : Outcome.failed(error))
                .orElseGet(Outcome::passed);
        Evidence.finish(session, outcome);
    }

    @Override
    public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
        return parameterContext.getParameter().getType() == EvidenceRecorder.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameterContext, ExtensionContext context) {
        EvidenceSession session = session(context);
        if (session == null) {
            throw new ParameterResolutionException("EvidenceRecorder só está disponível em testes anotados com @QaEvidence (no método ou na classe).");
        }
        return session;
    }

    /** Abre a sessão uma vez por execução (a resolução de parâmetros acontece antes do beforeTestExecution). */
    private EvidenceSession session(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        EvidenceSession existing = store.get("session", EvidenceSession.class);
        if (existing != null) {
            return existing;
        }
        String parameters = context.getDisplayName().equals(context.getRequiredTestMethod().getName() + "()")
                || !context.getUniqueId().contains("test-template-invocation") ? null : context.getDisplayName();
        String displayName = parameters == null ? context.getDisplayName() : context.getParent().map(ExtensionContext::getDisplayName).orElse(context.getDisplayName());
        return Evidence.start(context.getRequiredTestClass(), context.getRequiredTestMethod(), displayName, parameters)
                .map(session -> {
                    store.put("session", session);
                    return session;
                })
                .orElse(null);
    }
}
