package com.example.payments.e2e.suporte;

import io.restassured.response.Response;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Ações de jornada reutilizadas pelos testes E2E. */
public final class Acoes {

    private static final Duration INTERVALO = Duration.ofMillis(500);

    /** O pagamento recém-criado (201), com o que os passos seguintes comparam. */
    public record PagamentoCriado(String paymentId, String endToEndId, String criadoEm, String atualizadoEm) { }

    private Acoes() { }

    /** Inicia o pagamento (POST /payments) e verifica a resposta 201 inteira: PENDING_SETTLEMENT, sem motivo nem liquidação. */
    public static PagamentoCriado iniciarPagamento(PedidoDePagamento pedido) {
        Instant inicio = Instant.now();

        Response resposta = ApiDoAmbiente.criarPagamento(pedido);

        assertThat(resposta.statusCode()).isEqualTo(201);
        assertThatJson(resposta.asString())
                .withMatcher("uuid", Esperados.uuid())
                .withMatcher("endToEndId", Esperados.endToEndId())
                .withMatcher("agora", Esperados.instanteEntre(inicio))
                .isEqualTo(Esperados.pagamento(Esperados.UUID, pedido.consentId(), "PENDING_SETTLEMENT", pedido.valor(),
                        Esperados.END_TO_END, Esperados.NULO, Esperados.NULO, Esperados.AGORA, Esperados.AGORA));
        String corpo = resposta.asString();
        String criadoEmBruto = Dado.campo(corpo, "createdAt");
        assertThat(Dado.campo(corpo, "updatedAt")).as("createdAt = updatedAt na criação").isEqualTo(criadoEmBruto);
        String criadoEm = emMicrossegundos(criadoEmBruto);
        return new PagamentoCriado(Dado.campo(corpo, "paymentId"), Dado.campo(corpo, "endToEndId"), criadoEm, criadoEm);
    }

    /**
     * A resposta do POST traz o instante com a precisão da JVM (nanossegundos) e as consultas (GET) o trazem como o banco o
     * guardou (microssegundos, com arredondamento do PostgreSQL). É a mesma data: a comparação entre as duas respostas usa a precisão do banco.
     */
    public static String emMicrossegundos(String instante) {
        return Instant.parse(instante).plusNanos(500).truncatedTo(ChronoUnit.MICROS).toString();
    }

    /** Espera (Awaitility, até a espera máxima do ambiente) o pagamento chegar ao status e devolve a consulta feita. */
    public static Response aguardarPagamentoComStatus(String paymentId, String status) {
        Response[] ultima = new Response[1];
        await().atMost(Ambiente.atual().esperaMaxima()).pollInterval(INTERVALO).until(() -> {
            ultima[0] = ApiDoAmbiente.consultarPagamento(paymentId);
            return ultima[0].statusCode() == 200 && status.equals(Dado.campo(ultima[0].asString(), "status"));
        });
        return ultima[0];
    }

    /** Espera o consentimento chegar ao status e devolve a consulta feita. */
    public static Response aguardarConsentimentoComStatus(String consentId, String status) {
        Response[] ultima = new Response[1];
        await().atMost(Ambiente.atual().esperaMaxima()).pollInterval(INTERVALO).until(() -> {
            ultima[0] = ApiDoAmbiente.consultarConsentimento(consentId);
            return ultima[0].statusCode() == 200 && status.equals(Dado.campo(ultima[0].asString(), "status"));
        });
        return ultima[0];
    }
}
