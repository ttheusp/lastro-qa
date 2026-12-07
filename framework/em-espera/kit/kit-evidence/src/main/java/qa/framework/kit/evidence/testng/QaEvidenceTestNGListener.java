package qa.framework.kit.evidence.testng;

import org.testng.ITestListener;
import org.testng.ITestResult;
import qa.framework.kit.evidence.Evidence;
import qa.framework.kit.evidence.spi.EvidenceSession;
import qa.framework.kit.evidence.spi.Outcome;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Integração com TestNG (automações existentes não migram para JUnit). Registrada por ServiceLoader
 * (META-INF/services/org.testng.ITestNGListener) ou explicitamente com {@code @Listeners(QaEvidenceTestNGListener.class)}.
 * No teste, use {@code Evidence.current()}. O título vem de {@code @Test(description = "…")}.
 */
public class QaEvidenceTestNGListener implements ITestListener {

    private static final String KEY = "qa.framework.evidence.session";

    @Override
    public void onTestStart(ITestResult result) {
        Method method = result.getMethod().getConstructorOrMethod().getMethod();
        String description = result.getMethod().getDescription();
        String parameters = result.getParameters().length == 0 ? null
                : Arrays.stream(result.getParameters()).map(String::valueOf).collect(Collectors.joining(", "));
        Evidence.start(result.getTestClass().getRealClass(), method, description, parameters)
                .ifPresent(session -> result.setAttribute(KEY, session));
    }

    @Override
    public void onTestSuccess(ITestResult result) {
        finish(result, Outcome.passed());
    }

    @Override
    public void onTestFailure(ITestResult result) {
        finish(result, result.getThrowable() == null ? Outcome.failed(new AssertionError("falha sem exceção")) : Outcome.failed(result.getThrowable()));
    }

    @Override
    public void onTestSkipped(ITestResult result) {
        finish(result, Outcome.skipped(result.getThrowable() == null ? null : result.getThrowable().getMessage()));
    }

    @Override
    public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
        onTestFailure(result);
    }

    private static void finish(ITestResult result, Outcome outcome) {
        Object session = result.getAttribute(KEY);
        if (session instanceof EvidenceSession evidence) {
            result.removeAttribute(KEY);
            Evidence.finish(evidence, outcome);
        }
    }
}
