package qa.framework.kit.infra.spi;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;
import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.InfraMode;
import qa.framework.kit.infra.UsesInfra;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;

/** Lê @UsesInfra (também em classes externas, para @Nested), sobe a infra e injeta as propriedades no contexto. */
public class InfraContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass, List<ContextConfigurationAttributes> configAttributes) {
        Set<Infra> infras = EnumSet.noneOf(Infra.class);
        Set<Infra> withFaults = EnumSet.noneOf(Infra.class);
        for (Class<?> c = testClass; c != null; c = c.getEnclosingClass()) {
            MergedAnnotations.from(c, MergedAnnotations.SearchStrategy.TYPE_HIERARCHY)
                    .stream(UsesInfra.class)
                    .forEach(a -> {
                        infras.addAll(List.of(a.getEnumArray("value", Infra.class)));
                        withFaults.addAll(List.of(a.getEnumArray("falhaDeRede", Infra.class)));
                    });
        }
        infras.addAll(withFaults);
        return infras.isEmpty() ? null : new InfraContextCustomizer(infras, withFaults);
    }

    /**
     * equals/hashCode pelos conjuntos de infras: o cache de contexto do Spring é reaproveitado entre classes (T-22).
     * Infra com falha de rede é outra instância (atrás do proxy), então é outro contexto.
     */
    record InfraContextCustomizer(Set<Infra> infras, Set<Infra> withFaults) implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration mergedConfig) {
            InfraMode mode = InfraMode.resolve();
            Map<String, Object> properties = new LinkedHashMap<>();
            for (Infra infra : infras) {
                if (withFaults.contains(infra)) {
                    if (mode == InfraMode.EMBEDDED) {
                        throw new IllegalStateException("Falha de rede (" + infra + ") só existe no modo containers."
                                + " Marque o teste com @RequiresDocker para que ele seja pulado no embedded (ADR-0010).");
                    }
                    properties.putAll(provider(infra).startWithNetworkFaults(mode));
                } else {
                    properties.putAll(provider(infra).start(mode));
                }
            }
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("qa-framework-infra", properties));
        }

        private static InfraProvider provider(Infra infra) {
            for (InfraProvider provider : ServiceLoader.load(InfraProvider.class)) {
                if (provider.infra() == infra) {
                    return provider;
                }
            }
            throw new IllegalStateException("Nenhum provider para " + infra + ". Adicione a dependência de teste qa.framework.kit:kit-"
                    + infra.name().toLowerCase(java.util.Locale.ROOT) + ".");
        }
    }
}
