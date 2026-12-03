package qa.framework.kit.infra;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * O teste só faz sentido com a infra real (ex.: Oracle, falha de rede com Toxiproxy, recurso que o embedded não tem).
 * No modo embedded ele é PULADO com motivo visível no relatório; no CI (sempre containers) ele roda (ADR-0010).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@ExtendWith(RequiresDocker.Condition.class)
public @interface RequiresDocker {

    /** Por que o embedded não serve (vai para o relatório). */
    String value();

    class Condition implements ExecutionCondition {
        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            String reason = context.getElement().map(e -> e.getAnnotation(RequiresDocker.class)).map(RequiresDocker::value).orElse("");
            return InfraMode.resolve() == InfraMode.EMBEDDED
                    ? ConditionEvaluationResult.disabled("Requer Docker (modo embedded): " + reason)
                    : ConditionEvaluationResult.enabled("modo containers");
        }
    }
}
