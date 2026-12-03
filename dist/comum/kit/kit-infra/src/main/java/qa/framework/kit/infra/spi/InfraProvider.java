package qa.framework.kit.infra.spi;

import qa.framework.kit.infra.Infra;
import qa.framework.kit.infra.InfraMode;

import java.util.Map;

/**
 * Sobe uma infra num modo e devolve as propriedades de conexão do Spring. Registrado por
 * {@code META-INF/services/qa.framework.kit.infra.spi.InfraProvider} em cada módulo (kit-postgresql, kit-kafka…).
 * A infra é única por JVM: chamadas repetidas devolvem a mesma instância (suíte rápida, T-22).
 */
public interface InfraProvider {

    Infra infra();

    Map<String, Object> start(InfraMode mode);

    /**
     * Sobe a infra com um proxy de falha de rede na frente e registra o controle em
     * {@link qa.framework.kit.infra.FalhaDeRede#registrar}. Só no modo containers. É uma instância separada da de
     * {@link #start}, também única por JVM.
     */
    default Map<String, Object> startWithNetworkFaults(InfraMode mode) {
        throw new UnsupportedOperationException("O kit ainda não tem falha de rede para " + infra() + ".");
    }
}
