package com.example.payments.apoio;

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
 * Teste que depende de algo que o embedded não reproduz (ex.: falha de rede com Toxiproxy, extensão do banco). No modo
 * embedded é pulado com aviso; no CI, sempre com containers, ele roda. Nenhum teste da aplicação precisa disto hoje.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@ExtendWith(SoComDocker.Condicao.class)
public @interface SoComDocker {

    /** O que falta no embedded; aparece no aviso e no relatório. */
    String value();

    class Condicao implements ExecutionCondition {
        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext contexto) {
            String motivo = contexto.getElement()
                    .map(e -> e.getAnnotation(SoComDocker.class))
                    .map(SoComDocker::value)
                    .orElse("");
            if (ModoDeInfra.atual() == ModoDeInfra.CONTAINERS) {
                return ConditionEvaluationResult.enabled("containers");
            }
            System.out.println("AVISO: pulado no embedded, só roda com Docker (" + motivo + "): " + contexto.getDisplayName());
            return ConditionEvaluationResult.disabled("Só com Docker: " + motivo);
        }
    }
}
