package qa.framework.tools.testlint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TestLintTest {

    private static final Path REPO = Path.of(System.getProperty("qa.repo"));

    @TempDir
    Path dir;

    @Test
    void deveEncontrarAsProibicoesPlantadasNosTestesRuins() {
        var files = TestLintCli.testSources(List.of(REPO.resolve("reference-app/testes-ruins")));
        var lint = new TestLint(Set.of());

        var findings = files.stream().flatMap(f -> lint.check(f).stream()).toList();

        assertThat(findings).extracting(f -> f.rule() + " " + f.file().getFileName() + ":" + f.line())
                .contains("QL-01 PaymentServiceTest.java:91", "QL-02 PaymentPolicyTest.java:56",
                        "QL-04 PaymentServiceTest.java:81", "QL-03 ConsentTest.java:33");
    }

    @Test
    void naoAnalisaOCodigoDoFrameworkInstaladoEmPontoQa() throws IOException {
        Path doTime = dir.resolve("src/test/java/x/DoTimeTest.java");
        Path doKit = dir.resolve(".qa/kit/kit-infra/src/test/java/y/DoKitTest.java");
        Files.createDirectories(doTime.getParent());
        Files.createDirectories(doKit.getParent());
        Files.writeString(doTime, "class DoTimeTest {}");
        Files.writeString(doKit, "class DoKitTest {}");

        assertThat(TestLintCli.testSources(List.of(dir))).containsExactly(doTime);
    }

    @Test
    void naoDeveApontarErroNosTestesGeradosPeloFramework() {
        var files = TestLintCli.testSources(List.of(REPO.resolve("reference-app/components")));
        var lint = new TestLint(Set.of());

        var erros = files.stream().flatMap(f -> lint.check(f).stream())
                .filter(f -> f.severity() == TestLint.Finding.Severity.ERRO).toList();

        assertThat(files).isNotEmpty();
        assertThat(erros).isEmpty();
    }

    @Test
    void deveAceitarExcecaoRegistradaERecusarExcecaoInexistente() throws IOException {
        Path teste = write("src/test/java/ExemploTest.java", """
                class ExemploTest {
                    @org.junit.jupiter.api.Test
                    void esperaOHardwareDoSimulador() throws Exception {
                        // qa-excecao: EXC-1
                        Thread.sleep(100);
                        org.assertj.core.api.Assertions.assertThat(1).isPositive();
                    }

                    @org.junit.jupiter.api.Test
                    void outro() throws Exception {
                        Thread.sleep(100); // qa-excecao: EXC-9
                        org.assertj.core.api.Assertions.assertThat(1).isPositive();
                    }
                }
                """);

        var findings = new TestLint(Set.of("EXC-1")).check(teste);

        assertThat(findings).hasSize(1);
        assertThat(findings.getFirst().line()).isEqualTo(11);
        assertThat(findings.getFirst().message()).contains("EXC-9", "não está registrada");
    }

    @Test
    void deveDiferenciarCatchQueVerificaDeCatchQueEngole() throws IOException {
        Path teste = write("src/test/java/CatchTest.java", """
                class CatchTest {
                    @org.junit.jupiter.api.Test
                    void verifica() {
                        try {
                            servico.executar();
                            org.junit.jupiter.api.Assertions.fail("deveria falhar");
                        } catch (IllegalStateException e) {
                            org.assertj.core.api.Assertions.assertThat(e).hasMessage("x");
                        }
                    }

                    @org.junit.jupiter.api.Test
                    void engole() {
                        try {
                            servico.executar();
                        } catch (IllegalStateException e) {
                            System.out.println("ok");
                        }
                    }
                }
                """);

        var findings = new TestLint(Set.of()).check(teste);

        assertThat(findings).filteredOn(f -> f.rule().equals("QL-04")).extracting(TestLint.Finding::line).containsExactly(16);
    }

    @Test
    void deveAvisarClienteHttpDoJdkEJavadocEmMetodoDeTeste() throws IOException {
        Path teste = write("src/test/java/ConsultaTest.java", """
                import java.net.http.HttpClient;
                import java.net.http.HttpResponse;
                import io.restassured.RestAssured;

                /**
                 * Consulta de cotações.
                 * Cenários não automatizados: CEN-09.
                 */
                class ConsultaTest {
                    /** Consulta e confere. */
                    @Test
                    void consulta() { assertThat(cotacoes()).isNotEmpty(); }

                    /** Helper sem teste: pode ter Javadoc. */
                    void helper() {}
                }
                """);

        var findings = new TestLint(Set.of()).check(teste);

        assertThat(findings).extracting(f -> f.rule() + ":" + f.line() + ":" + f.severity())
                .containsExactlyInAnyOrder("QL-07:1:AVISO", "QL-07:2:AVISO", "QL-08:5:AVISO", "QL-08:10:AVISO");
    }

    @Test
    void deveLerOsIdsDoArquivoDeExcecoes() throws IOException {
        Path excecoes = write(".qa/local/excecoes.md", """
                # Exceções
                | ID | Regra | Motivo | Escopo | Aprovador | Validade |
                |---|---|---|---|---|---|
                | EXC-1 | N-05 | hardware | ExemploTest | tech lead | 2027-01-31 |
                """);

        assertThat(TestLint.readExceptions(excecoes)).containsExactly("EXC-1");
    }

    private Path write(String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }
}
