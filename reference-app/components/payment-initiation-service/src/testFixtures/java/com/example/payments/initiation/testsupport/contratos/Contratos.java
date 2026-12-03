package com.example.payments.initiation.testsupport.contratos;

import java.nio.file.Path;

/**
 * Contratos usados pelos testes do payment-initiation-service. Os caminhos são relativos à pasta do módulo (o diretório
 * de trabalho das tarefas de teste do Gradle).
 *
 * <p>Os contratos consumidos são lidos direto dos produtores (consent-service e settlement-simulator), porque a
 * aplicação de referência é um monorepo: não há cópia que possa divergir. Num repositório separado, o pack rest-api
 * (seção 6) manda guardar uma cópia em {@code contracts/consumidos/} com a origem no cabeçalho.
 */
public final class Contratos {

    /** Ponteiros dos schemas usados nos testes. */
    public static final String PAYMENT = "/components/schemas/Payment";
    public static final String ERRO_PAYMENTS = "/components/schemas/Error";
    public static final String CONSENT = "/components/schemas/Consent";
    public static final String ERRO_CONSENTS = "/components/schemas/Error";
    public static final String PEDIDO_DE_LIQUIDACAO = "/paths/~1settlements/post/requestBody/content/application~1json/schema";
    public static final String LIQUIDACAO_ACEITA = "/paths/~1settlements/post/responses/202/content/application~1json/schema";

    private static ContratoOpenApi paymentsApi;
    private static ContratoOpenApi consentsApi;
    private static ContratoOpenApi settlementApi;

    private Contratos() { }

    /** O que este componente produz: contracts/openapi/payments-api.yaml. */
    public static synchronized ContratoOpenApi paymentsApi() {
        if (paymentsApi == null) {
            paymentsApi = ContratoOpenApi.de(Path.of("contracts/openapi/payments-api.yaml"));
        }
        return paymentsApi;
    }

    /** Contrato do produtor consent-service (GET /consents/{id}). */
    public static synchronized ContratoOpenApi consentsApi() {
        if (consentsApi == null) {
            consentsApi = ContratoOpenApi.de(Path.of("../consent-service/contracts/openapi/consents-api.yaml"));
        }
        return consentsApi;
    }

    /** Contrato do produtor settlement-simulator (POST /settlements). */
    public static synchronized ContratoOpenApi settlementApi() {
        if (settlementApi == null) {
            settlementApi = ContratoOpenApi.de(Path.of("../settlement-simulator/contracts/openapi/settlement-api.yaml"));
        }
        return settlementApi;
    }
}
