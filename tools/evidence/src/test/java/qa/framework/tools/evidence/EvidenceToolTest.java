package qa.framework.tools.evidence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceToolTest {

    private static final Path SCHEMA = Path.of(System.getProperty("qa.schema"));
    private static final Path REPO = SCHEMA.getParent().getParent().getParent().getParent();   // framework/em-espera/schemas/evidence.schema.json
    private static final Path EXEMPLO = REPO.resolve("docs/exemplos/evidencia-PAG-103-CA-1/evidence.json");

    @TempDir
    Path dir;

    @Test
    void deveAceitarAEvidenciaDeExemploSemErros() {
        var findings = new EvidenceCheck(SCHEMA).check(EvidenceFile.read(EXEMPLO));

        assertThat(findings).filteredOn(f -> f.severity() == EvidenceCheck.Finding.Severity.ERRO).isEmpty();
    }

    @Test
    void deveApontarFuncionalSemEstadosIntermediarios() throws IOException {
        String semEstados = Files.readString(EXEMPLO).replaceAll("(?s)\"states\" : \\[ \\{.*?} ],", "\"states\" : [ ],");
        Path file = write("sem-estados/evidence.json", semEstados);

        var findings = new EvidenceCheck(SCHEMA).check(EvidenceFile.read(file));

        assertThat(findings).extracting(EvidenceCheck.Finding::rule).contains("EV-06");
    }

    @Test
    void deveApontarPassoDeAcaoSemEstadoDepoisDele() throws IOException {
        var json = (tools.jackson.databind.node.ObjectNode) EvidenceFile.JSON.readTree(Files.readString(EXEMPLO));
        ((tools.jackson.databind.node.ObjectNode) json.path("steps").get(0)).putArray("states");
        String semEstadoNoQuando = EvidenceFile.JSON.writeValueAsString(json);
        Path file = write("quando-sem-estado/evidence.json", semEstadoNoQuando);

        var findings = new EvidenceCheck(SCHEMA).check(EvidenceFile.read(file));

        assertThat(findings).extracting(EvidenceCheck.Finding::rule).contains("EV-11");
    }

    @Test
    void deveApontarFuncionalSemRastreabilidade() throws IOException {
        String semRastreabilidade = Files.readString(EXEMPLO)
                .replace("\"rules\" : [ \"REGRA-1\", \"REGRA-4\" ]", "\"rules\" : [ ]")
                .replace("\"acceptanceCriteria\" : [ \"CA-1\" ]", "\"acceptanceCriteria\" : [ ]");
        Path file = write("sem-rastreabilidade/evidence.json", semRastreabilidade);

        var findings = new EvidenceCheck(SCHEMA).check(EvidenceFile.read(file));

        assertThat(findings).extracting(EvidenceCheck.Finding::rule).contains("EV-03");
    }

    @Test
    void deveApontarEvidenciaInvalidaContraOSchema() throws IOException {
        Path file = write("invalida/evidence.json", Files.readString(EXEMPLO).replace("\"layer\" : \"funcional\"", "\"layer\" : \"tela\""));

        var findings = new EvidenceCheck(SCHEMA).check(EvidenceFile.read(file));

        assertThat(findings).extracting(EvidenceCheck.Finding::rule).containsOnly("EV-01");
    }

    @Test
    void deveCruzarOPlanoComAsEvidenciasNaMatriz() throws IOException {
        write("ev/evidence.json", Files.readString(EXEMPLO));
        Path plano = write("plano.md", """
                ---
                historia: PAG-103
                status: aprovado
                ---
                # Plano

                | Origem | Texto resumido | Riscos |
                |---|---|---|
                | REGRA-1 | Só cancela pendente | RISCO-1 |
                | REGRA-2 | Antes do horário de corte | — |
                | CA-1 | Cancelar pendente | — |

                | ID | Checklist |
                |---|---|
                | RISCO-1 | RS-01 |
                """);

        var matrix = new TraceabilityMatrix(EvidenceFile.load(List.of(dir.resolve("ev"))), List.of(plano), dir);
        String md = matrix.markdown();

        assertThat(md).contains("Plano: `plano.md` (status: `aprovado`)");
        assertThat(md).containsPattern("\\| REGRA-1 \\| sim \\| Só cancela pendente \\| `PaymentCancellationFunctionalTest#deveCancelarPagamentoPendente` \\(funcional, FAILED\\) \\| \\*\\*falhou\\*\\* \\|");
        assertThat(md).contains("| REGRA-2 | sim | Antes do horário de corte | — | **sem evidência** |");
        assertThat(md).contains("| RISCO-1 | sim | RS-01 | — | **sem evidência** |");
        assertThat(md).contains("| REGRA-4 | **não** |");
        assertThat(matrix.json().path("stories").get(0).path("items").size()).isEqualTo(5);
    }

    @Test
    void deveBarrarTesteDeHistoriaSemPlanoAprovado() throws IOException {
        write("qa/historias/PAG-1/plano.md", "---\nhistoria: PAG-1\nstatus: aprovado\n---\n# Plano\n");
        write("qa/historias/PAG-2/plano.md", "---\nhistoria: PAG-2\nstatus: em-aprovacao\n---\n# Plano\n");
        write("src/functionalTest/java/ATest.java", "class ATest { @QaEvidence(historia = \"PAG-1\", criterios = \"CA-1\") void a() {} }");
        write("src/functionalTest/java/BTest.java", """
                class BTest {
                    @QaEvidence(criterios = {"CA-1"},
                                historia = "PAG-2")
                    void b() {}
                    @QaEvidence(historia = "PAG-3") void c() {}
                }
                """);
        write("src/main/java/Ignorado.java", "class Ignorado { /* @QaEvidence(historia = \"PAG-9\") */ }");

        var results = new PlanGate(dir.resolve("qa/historias"), null).check(PlanGate.testSources(List.of(dir.resolve("src"))));

        assertThat(results).extracting(r -> r.story() + "=" + r.status() + ":" + r.approved())
                .containsExactly("PAG-1=aprovado:true", "PAG-2=em-aprovacao:false", "PAG-3=null:false");
    }

    @Test
    void deveLigarTesteAHistoriaPelaTagEAoPlanoDeArquivoUnico() throws IOException {
        write("qa/historias/LOJ-1.md", "---\nhistoria: LOJ-1\nstatus: aprovado\n---\n# LOJ-1\n");
        write("qa/historias/LOJ-2.md", "---\nhistoria: LOJ-2\nstatus: em-aprovacao\n---\n# LOJ-2\n");
        write("src/functionalTest/java/CTest.java", """
                class CTest {
                    @Tag("LOJ-1") @Tag("LOJ-T15") @Tag("defeito-LOJ-9") void a() {}
                    @Tag(value = "LOJ-2") void b() {}
                    @Tag("LOJ-3") void c() {}
                }
                """);

        var results = new PlanGate(dir.resolve("qa/historias"), null).check(PlanGate.testSources(List.of(dir.resolve("src"))));

        assertThat(results).extracting(r -> r.story() + "=" + r.status() + ":" + r.approved())
                .containsExactly("LOJ-1=aprovado:true", "LOJ-2=em-aprovacao:false", "LOJ-3=null:false");
    }

    private Path write(String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }
}
