package qa.framework.tools.testlint;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Lint estático do código de teste (proibições da seção 6.9 que uma ferramenta verifica). Roda a partir da raiz do
 * repositório do framework, ou de qualquer pasta, com caminhos absolutos.
 *
 * <pre>
 * check [--excecoes .qa/local/excecoes.md] [--avisos-falham] caminho...
 * </pre>
 * Analisa os .java fora de src/main/ (test, integrationTest, functionalTest, testFixtures...). Sai com 1 se houver ERRO
 * (ou AVISO, com --avisos-falham).
 */
public final class TestLintCli {

    private TestLintCli() { }

    public static void main(String[] args) {
        if (args.length < 2 || !args[0].equals("check")) {
            System.err.println("uso: check [--excecoes .qa/local/excecoes.md] [--avisos-falham] caminho...");
            System.exit(2);
        }
        Path exceptions = null;
        boolean warningsFail = false;
        List<Path> inputs = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--excecoes" -> exceptions = Path.of(args[++i]);
                case "--avisos-falham" -> warningsFail = true;
                default -> inputs.add(Path.of(args[i]));
            }
        }
        var lint = new TestLint(TestLint.readExceptions(exceptions));
        List<Path> files = testSources(inputs);
        int errors = 0;
        int warnings = 0;
        for (Path file : files) {
            for (var f : lint.check(file)) {
                System.out.println(f);
                if (f.severity() == TestLint.Finding.Severity.ERRO) errors++;
                else warnings++;
            }
        }
        System.out.printf("%n%d arquivo(s) de teste: %d ERRO (proibido pelo N-05), %d AVISO (confira)%n", files.size(), errors, warnings);
        System.exit(errors > 0 || (warningsFail && warnings > 0) ? 1 : 0);
    }

    static List<Path> testSources(List<Path> inputs) {
        var files = new ArrayList<Path>();
        for (Path input : inputs) {
            if (Files.isRegularFile(input)) {
                files.add(input);
                continue;
            }
            try (Stream<Path> s = Files.walk(input)) {
                s.filter(p -> p.toString().endsWith(".java"))
                        .filter(p -> {
                            String unix = p.toString().replace('\\', '/');
                            // .qa/ é do framework (kit, build-logic): o código dele não é do time e tem os próprios testes.
                            boolean framework = input.relativize(p).toString().replace('\\', '/').startsWith(".qa/");
                            return unix.contains("/src/") && !unix.contains("/src/main/") && !unix.contains("/build/") && !framework;
                        })
                        .forEach(files::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return files.stream().sorted().toList();
    }
}
