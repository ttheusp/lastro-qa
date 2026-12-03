package com.example.payments.initiation.testsupport.dependencias;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import java.util.List;
import java.util.Map;

/** Registrada por {@link DependenciasHttpSimuladas}: aponta os clientes HTTP da aplicação para os stubs do WireMock. */
public class DependenciasHttpSimuladasContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass, List<ContextConfigurationAttributes> configAttributes) {
        return new Customizador();
    }

    /** Sem estado: equals/hashCode do record fazem todas as classes anotadas usarem o mesmo contexto. */
    record Customizador() implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration mergedConfig) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("qa-dependencias-http-simuladas", Map.of(
                    "clients.consent.base-url", ServicosSimulados.consentService().baseUrl(),
                    "clients.settlement.base-url", ServicosSimulados.arranjo().baseUrl())));
        }
    }
}
