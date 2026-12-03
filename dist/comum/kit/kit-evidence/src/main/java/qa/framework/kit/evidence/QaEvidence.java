package qa.framework.kit.evidence;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Liga o teste à história e ativa o registro de evidência (ADR-0011, regra T-19).
 *
 * <p>Funciona com JUnit 5 (extensão registrada por autodetecção) e com TestNG (listener registrado por ServiceLoader).
 * Pode ser usada na classe (vale para todos os testes) e no método (sobrescreve a da classe).
 *
 * <pre>{@code
 * @Test
 * @DisplayName("Pagamento pendente fica cancelado")
 * @QaEvidence(historia = "PAG-103", criterios = "CA-1", regras = {"REGRA-1", "REGRA-4"},
 *             tecnica = "transicao-estados", casoZephyr = "PAG-T21", camada = "funcional")
 * void deveCancelarPagamentoPendente(EvidenceRecorder evidence) { ... }
 * }</pre>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface QaEvidence {

    /** Chave da história no Jira (ex.: PAG-103). */
    String historia();

    /** REGRA-n cobertas. */
    String[] regras() default {};

    /** CA-n cobertos. */
    String[] criterios() default {};

    /** RISCO-n tratados. */
    String[] riscos() default {};

    /** Técnica de design (tecnicas-de-design.md): valor-limite, transicao-estados… */
    String tecnica() default "";

    /** Chave do caso no Zephyr, se cadastrado. */
    String casoZephyr() default "";

    /** unitario, integrado, funcional, contrato, integracao-sistemas, e2e. */
    String camada() default "";

    /** Objetivo do teste em linguagem de negócio (opcional; o título vem do @DisplayName/description). */
    String objetivo() default "";
}
