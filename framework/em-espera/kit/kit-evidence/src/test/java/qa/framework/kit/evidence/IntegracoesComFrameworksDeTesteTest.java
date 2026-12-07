package qa.framework.kit.evidence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.testng.TestNG;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

/** As integrações com JUnit 5 e TestNG abrem, preenchem e gravam a evidência a partir da anotação @QaEvidence. */
class IntegracoesComFrameworksDeTesteTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    Path dir;

    @BeforeEach
    void evidenciasNoDiretorioTemporario() {
        System.setProperty("qa.evidence.dir", dir.toString());
    }

    @AfterEach
    void limpa() {
        System.clearProperty("qa.evidence.dir");
    }

    @Test
    @DisplayName("JUnit 5: grava evidência PASSED com passos, injeta o recorder e ignora testes sem @QaEvidence")
    void deveGravarEvidenciaNoJUnit5() throws IOException {
        EngineTestKit.engine("junit-jupiter")
                .configurationParameter("junit.jupiter.extensions.autodetection.enabled", "true")
                .selectors(selectClass(ExemploJUnit.class))
                .execute()
                .testEvents().assertStatistics(s -> s.started(4).succeeded(3).failed(1));

        JsonNode passou = read("ExemploJUnit", "deveCancelar");
        assertThat(passou.path("traceability").path("story").asString()).isEqualTo("PAG-103");
        assertThat(passou.path("narrative").path("title").asString()).isEqualTo("Pagamento pendente fica cancelado");
        assertThat(passou.path("execution").path("result").asString()).isEqualTo("PASSED");
        assertThat(passou.path("steps").get(0).path("states").get(0).path("content").path("status").asString()).isEqualTo("CANCELLED");
        assertThat(dir.resolve("ExemploJUnit/deveCancelar/index.html")).exists();

        JsonNode falhou = read("ExemploJUnit", "deveFalhar");
        assertThat(falhou.path("execution").path("result").asString()).isEqualTo("FAILED");
        assertThat(falhou.path("execution").path("failure").path("message").asString()).isEqualTo("esperado CANCELLED");

        assertThat(dir.resolve("ExemploJUnit/semAnotacao")).doesNotExist();
        try (Stream<Path> parametrizados = Files.list(dir.resolve("ExemploJUnit"))) {
            assertThat(parametrizados.map(p -> p.getFileName().toString()).filter(n -> n.startsWith("deveAceitarValor-"))).hasSize(1);
        }
    }

    @Test
    @DisplayName("TestNG: grava evidência a partir da description e usa Evidence.current()")
    void deveGravarEvidenciaNoTestNG() throws IOException {
        TestNG testng = new TestNG(false);
        testng.setTestClasses(new Class<?>[] {ExemploTestNG.class});
        testng.setUseDefaultListeners(false);
        testng.run();

        JsonNode evidencia = read("ExemploTestNG", "deveCancelarNoTestNG");
        assertThat(evidencia.path("narrative").path("title").asString()).isEqualTo("Cancelamento pelo TestNG");
        assertThat(evidencia.path("traceability").path("acceptanceCriteria").get(0).asString()).isEqualTo("CA-1");
        assertThat(evidencia.path("steps").get(0).path("description").asString()).isEqualTo("Quando cancela");
        assertThat(evidencia.path("execution").path("result").asString()).isEqualTo("PASSED");
    }

    private JsonNode read(String testClass, String method) throws IOException {
        return JSON.readTree(Files.readString(dir.resolve(testClass).resolve(method).resolve("evidence.json")));
    }

    // ---- classes de exemplo executadas pelos motores de teste ----

    /** Executada só pelo EngineTestKit; o Gradle a exclui pela tag "exemplo". */
    @org.junit.jupiter.api.Tag("exemplo")
    static class ExemploJUnit {

        @org.junit.jupiter.api.Test
        @DisplayName("Pagamento pendente fica cancelado")
        @QaEvidence(historia = "PAG-103", criterios = "CA-1", tecnica = "transicao-estados", camada = "funcional")
        void deveCancelar(EvidenceRecorder evidence) {
            evidence.step("Quando a empresa cancela").state("payments-db: payment", "{\"status\":\"CANCELLED\"}");
        }

        @org.junit.jupiter.api.Test
        @QaEvidence(historia = "PAG-103")
        void deveFalhar() {
            Evidence.current().step("Quando a empresa cancela");
            throw new AssertionError("esperado CANCELLED");
        }

        @ParameterizedTest(name = "valor {0}")
        @ValueSource(strings = "10.00")
        @QaEvidence(historia = "PAG-101", tecnica = "valor-limite")
        void deveAceitarValor(String valor, EvidenceRecorder evidence) {
            evidence.input("valor", valor);
        }

        @org.junit.jupiter.api.Test
        void semAnotacao() {
            // sem @QaEvidence: nenhuma evidência
        }
    }

    public static class ExemploTestNG {

        @org.testng.annotations.Test(description = "Cancelamento pelo TestNG")
        @QaEvidence(historia = "PAG-103", criterios = "CA-1")
        public void deveCancelarNoTestNG() {
            Evidence.current().step("Quando cancela").state("payments-db: payment", "{\"status\":\"CANCELLED\"}");
        }
    }
}
