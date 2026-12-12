package com.example.payments.initiation.testsupport.dependencias;

import com.github.tomakehurst.wiremock.WireMockServer;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/**
 * Os dois servidores WireMock (consent-service e arranjo), únicos por JVM e criados na primeira vez em que um contexto
 * anotado com {@link DependenciasHttpSimuladas} sobe. Infra compartilhada, como o banco e o broker de teste; os testes não
 * guardam estado aqui: eles registram stubs com os próprios IDs únicos.
 */
public final class ServicosSimulados {

    private static ConsentServiceSimulado consentService;
    private static ArranjoSimulado arranjo;

    private ServicosSimulados() { }

    public static synchronized ConsentServiceSimulado consentService() {
        if (consentService == null) {
            consentService = new ConsentServiceSimulado(iniciar());
        }
        return consentService;
    }

    public static synchronized ArranjoSimulado arranjo() {
        if (arranjo == null) {
            arranjo = new ArranjoSimulado(iniciar());
        }
        return arranjo;
    }

    /**
     * HTTP/2 em texto puro (h2c) desligado: os produtores reais (Spring Boot com Tomcat) não fazem h2c, e o HttpClient do
     * JDK usado pelo RestClient tenta o upgrade, que o Jetty do WireMock recusa em POST com corpo (RST_STREAM).
     */
    private static WireMockServer iniciar() {
        var servidor = new WireMockServer(options().dynamicPort().http2PlainDisabled(true));
        servidor.start();
        Runtime.getRuntime().addShutdownHook(new Thread(servidor::stop));
        return servidor;
    }
}
