package com.example.payments.initiation.api;

import com.example.payments.initiation.testsupport.factories.PedidoDePagamentoTeste;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import static io.restassured.RestAssured.given;

/** Cliente da API do componente na porta aleatória do teste funcional: {@code POST /payments} (DT-1 da PAG-101). */
final class ApiDePagamentos {

    static final String CAMINHO = "/payments";

    private final int porta;

    ApiDePagamentos(int porta) {
        this.porta = porta;
    }

    /** Solicitação válida: header Idempotency-Key + corpo da massa. */
    Response criar(PedidoDePagamentoTeste pedido) {
        return criar(pedido.chaveIdempotencia(), pedido.comoJson());
    }

    /** Solicitação montada pelo teste: {@code chaveIdempotencia} nula = sem o header; {@code corpo} vai como está. */
    Response criar(String chaveIdempotencia, String corpo) {
        RequestSpecification requisicao = given().port(porta).contentType(ContentType.JSON).body(corpo);
        if (chaveIdempotencia != null) {
            requisicao = requisicao.header("Idempotency-Key", chaveIdempotencia);
        }
        return requisicao.when().post(CAMINHO);
    }
}
