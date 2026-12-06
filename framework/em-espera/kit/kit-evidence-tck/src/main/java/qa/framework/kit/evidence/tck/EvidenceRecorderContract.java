package qa.framework.kit.evidence.tck;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import qa.framework.kit.evidence.spi.EvidenceMetadata;
import qa.framework.kit.evidence.spi.EvidenceRecorderProvider;
import qa.framework.kit.evidence.spi.EvidenceSession;
import qa.framework.kit.evidence.spi.Outcome;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TCK da porta EvidenceRecorder (ADR-0005/0011). Toda implementação – a simples do kit e a lib corporativa – estende
 * esta classe num teste e implementa {@link #provider()}. Se todos os testes passam, a implementação cumpre o contrato
 * de evidência do framework: exporta no formato canônico, preserva a rastreabilidade, registra passos e estados
 * intermediários na ordem, registra falhas sem engoli-las e mascara só credenciais.
 *
 * <pre>{@code
 * class MinhaLibEvidenceContractTest extends EvidenceRecorderContract {
 *     @Override protected EvidenceRecorderProvider provider() { return new MinhaLibProvider(); }
 * }
 * }</pre>
 */
public abstract class EvidenceRecorderContract {

    private static final Schema SCHEMA = loadSchema();

    /** A implementação sob teste. */
    protected abstract EvidenceRecorderProvider provider();

    protected EvidenceMetadata metadata() {
        return new EvidenceMetadata("PAG-999", List.of("REGRA-1"), List.of("CA-1", "CA-2"), List.of("RISCO-1"),
                "transicao-estados", "PAG-T1", "com.example.ContractTest", "deveRegistrarEvidencia",
                "Pagamento pendente fica cancelado", null, "funcional", "Provar o cancelamento", "local",
                "containers", "abc123", null);
    }

    @Test
    @DisplayName("Exporta uma evidência completa válida contra o schema canônico")
    void deveExportarEvidenciaValidaContraOSchema() {
        EvidenceSession session = provider().open(metadata());
        session.input("pedido", "{\"paymentId\":\"p-1\",\"amount\":\"10.00\"}");
        session.step("Quando a empresa cancela o pagamento").state("payments-db: payment", "{\"status\":\"CANCELLED\"}").verified("status CANCELLED");
        session.finalState("payments-db: payment", "{\"status\":\"CANCELLED\"}");
        session.finish(Outcome.passed());

        List<Error> errors = SCHEMA.validate(session.export(), ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));

        assertThat(errors).as("violações do schema canônico").isEmpty();
    }

    @Test
    @DisplayName("Preserva a rastreabilidade informada na anotação")
    void devePreservarRastreabilidade() {
        EvidenceSession session = provider().open(metadata());
        session.finish(Outcome.passed());

        JsonNode t = session.export().path("traceability");

        assertThat(t.path("story").asString()).isEqualTo("PAG-999");
        assertThat(texts(t.path("rules"))).containsExactly("REGRA-1");
        assertThat(texts(t.path("acceptanceCriteria"))).containsExactly("CA-1", "CA-2");
        assertThat(texts(t.path("risks"))).containsExactly("RISCO-1");
        assertThat(t.path("technique").asString()).isEqualTo("transicao-estados");
        assertThat(t.path("testCase").asString()).isEqualTo("PAG-T1");
        assertThat(t.path("test").path("className").asString()).isEqualTo("com.example.ContractTest");
        assertThat(t.path("test").path("methodName").asString()).isEqualTo("deveRegistrarEvidencia");
        assertThat(t.path("layer").asString()).isEqualTo("funcional");
        assertThat(session.export().path("narrative").path("title").asString()).isEqualTo("Pagamento pendente fica cancelado");
    }

    @Test
    @DisplayName("Registra os passos na ordem, cada um com os seus estados intermediários")
    void deveRegistrarPassosNaOrdemComEstados() {
        EvidenceSession session = provider().open(metadata());
        session.step("Dado um pagamento pendente").state("payments-db: payment", "{\"status\":\"PENDING_SETTLEMENT\"}");
        session.step("Quando a empresa cancela").state("payments-db: payment", "{\"status\":\"CANCELLED\"}")
                .state("tópico payments.status-changed.v1", "{\"status\":\"CANCELLED\"}");
        session.finish(Outcome.passed());

        JsonNode steps = session.export().path("steps");

        assertThat(steps).hasSize(2);
        assertThat(steps.get(0).path("order").asInt()).isEqualTo(1);
        assertThat(steps.get(0).path("states")).hasSize(1);
        assertThat(steps.get(0).path("states").get(0).path("content").path("status").asString()).isEqualTo("PENDING_SETTLEMENT");
        assertThat(steps.get(1).path("order").asInt()).isEqualTo(2);
        assertThat(steps.get(1).path("states")).hasSize(2);
        assertThat(steps.get(1).path("states").get(1).path("source").asString()).isEqualTo("tópico payments.status-changed.v1");
        Instant firstEnd = Instant.parse(steps.get(0).path("finishedAt").asString());
        Instant secondStart = Instant.parse(steps.get(1).path("startedAt").asString());
        assertThat(secondStart).isAfterOrEqualTo(firstEnd);
    }

    @Test
    @DisplayName("Registra a falha do passo e relança a exceção original sem engoli-la")
    void deveRegistrarFalhaDoPassoERelancarAExcecao() {
        EvidenceSession session = provider().open(metadata());
        var original = new IllegalStateException("arranjo indisponível " + UUID.randomUUID());

        assertThatThrownBy(() -> session.step("Quando a empresa cria o pagamento", () -> { throw original; }))
                .isSameAs(original);
        session.finish(Outcome.failed(original));

        JsonNode exported = session.export();
        JsonNode step = exported.path("steps").get(0);
        assertThat(step.path("status").asString()).isEqualTo("FAILED");
        assertThat(step.path("error").asString()).isEqualTo(original.getMessage());
        assertThat(exported.path("execution").path("result").asString()).isEqualTo("FAILED");
        assertThat(exported.path("execution").path("failure").path("type").asString()).isEqualTo(IllegalStateException.class.getName());
    }

    @Test
    @DisplayName("Teste pulado é registrado como SKIPPED, sem falha")
    void deveRegistrarTestePulado() {
        EvidenceSession session = provider().open(metadata());
        session.finish(Outcome.skipped("sem Docker"));

        JsonNode execution = session.export().path("execution");

        assertThat(execution.path("result").asString()).isEqualTo("SKIPPED");
        assertThat(execution.path("failure").isNull()).isTrue();
    }

    @Test
    @DisplayName("Mantém dados de negócio e mascara só credenciais, registrando o que foi mascarado")
    void deveMascararSoCredenciais() {
        EvidenceSession session = provider().open(metadata());
        session.input("requisição", "{\"headers\":{\"Authorization\":\"Bearer abc\"},\"body\":{\"amount\":\"10.00\",\"customerName\":\"Fulano de Tal\"}}");
        session.finish(Outcome.passed());

        JsonNode exported = session.export();
        JsonNode content = exported.path("inputs").get(0).path("content");

        assertThat(content.path("headers").path("Authorization").asString()).isEqualTo("***");
        assertThat(content.path("body").path("amount").asString()).isEqualTo("10.00");
        assertThat(content.path("body").path("customerName").asString()).isEqualTo("Fulano de Tal");
        assertThat(texts(exported.path("redactions"))).contains("Authorization");
    }

    @Test
    @DisplayName("JSON vira conteúdo JSON e texto livre vira texto")
    void deveDistinguirJsonDeTexto() {
        EvidenceSession session = provider().open(metadata());
        session.input("json", "{\"a\":1}");
        session.input("texto", "linha de log qualquer");
        session.finish(Outcome.passed());

        JsonNode inputs = session.export().path("inputs");

        assertThat(inputs.get(0).path("contentType").asString()).isEqualTo("application/json");
        assertThat(inputs.get(0).path("content").path("a").asInt()).isEqualTo(1);
        assertThat(inputs.get(1).path("contentType").asString()).isEqualTo("text/plain");
        assertThat(inputs.get(1).path("content").asString()).isEqualTo("linha de log qualquer");
    }

    @Test
    @DisplayName("Preserva os números como foram registrados: 150.00 continua 150.00 (fidelidade para a auditoria)")
    void devePreservarDecimaisComoForamRegistrados() {
        EvidenceSession session = provider().open(metadata());
        session.step("Então o evento é publicado")
                .state("tópico payments.status-changed.v1", "{\"amount\":150.00,\"fee\":0.10,\"count\":3}");
        session.finish(Outcome.passed());

        JsonNode content = session.export().path("steps").get(0).path("states").get(0).path("content");

        assertThat(content.path("amount").toString()).isEqualTo("150.00");
        assertThat(content.path("fee").toString()).isEqualTo("0.10");
        assertThat(content.path("count").toString()).isEqualTo("3");
    }

    @Test
    @DisplayName("Registra o estado final das entidades no resultado")
    void deveRegistrarEstadoFinal() {
        EvidenceSession session = provider().open(metadata());
        session.finalState("consents-db: consent", "{\"status\":\"AUTHORISED\"}");
        session.finish(Outcome.passed());

        JsonNode states = session.export().path("outcome").path("states");

        assertThat(states).hasSize(1);
        assertThat(states.get(0).path("source").asString()).isEqualTo("consents-db: consent");
        assertThat(states.get(0).path("content").path("status").asString()).isEqualTo("AUTHORISED");
    }

    private static List<String> texts(JsonNode array) {
        var values = new java.util.ArrayList<String>();
        array.forEach(v -> values.add(v.asString()));
        return values;
    }

    private static Schema loadSchema() {
        try (InputStream in = EvidenceRecorderContract.class.getResourceAsStream("/qa-framework/evidence.schema.json")) {
            if (in == null) {
                throw new IllegalStateException("evidence.schema.json não encontrado no classpath do TCK");
            }
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
