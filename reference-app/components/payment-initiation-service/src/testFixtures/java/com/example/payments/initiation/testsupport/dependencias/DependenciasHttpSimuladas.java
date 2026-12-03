package com.example.payments.initiation.testsupport.dependencias;

import org.springframework.test.context.ContextCustomizerFactories;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * As dependências HTTP do payment-initiation-service (consent-service e arranjo de liquidação) viram stubs do WireMock
 * (T-10): {@code clients.consent.base-url} e {@code clients.settlement.base-url} apontam para
 * {@link ServicosSimulados}. Os servidores são únicos por JVM e o customizador é o mesmo para toda classe anotada, então
 * o contexto do Spring é reaproveitado entre as classes (T-22, RV-31).
 *
 * <p>Isolamento (T-11, T-13): cada teste usa consentimento, chave e conta do credor únicos, e os stubs e as verificações
 * filtram por eles. Nada é resetado entre testes.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ContextCustomizerFactories(DependenciasHttpSimuladasContextCustomizerFactory.class)
public @interface DependenciasHttpSimuladas {
}
