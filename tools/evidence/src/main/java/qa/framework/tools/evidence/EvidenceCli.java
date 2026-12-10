package qa.framework.tools.evidence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * CLI das evidências (ADR-0011). Roda a partir da raiz do repositório do framework.
 *
 * <pre>
 * check  [--schema arquivo] caminho...                              valida cada evidence.json (schema + regras EV-nn);
 *                                                                   sai com 1 se houver ERRO
 * matrix [--plano plano.md]... [--out matriz.md] [--json m.json] caminho...
 *                                                                   matriz de rastreabilidade plano × evidências
 * gate-plano --historias qa/historias [--ref origin/main] caminho...
 *                                                                   testes com @Tag("X") ou @QaEvidence(historia = X) exigem
 *                                                                   qa/historias/X.md (ou X/plano.md), ou um qa/diagnosticos/*.md
 *                                                                   que liste X, aprovado (ADR-0018, ADR-0020, ADR-0022).
 *                                                                   Sem --ref, lê o checkout atual (a branch do MR)
 * </pre>
 * Os caminhos podem ser diretórios (busca recursiva por evidence.json), como build/qa-evidences.
 */
public final class EvidenceCli {

    private EvidenceCli() { }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("uso: check [--schema arquivo] caminho... | matrix [--plano plano.md]... [--out m.md] [--json m.json] caminho...");
            System.exit(2);
        }
        Path schema = Path.of("framework/em-espera/schemas/evidence.schema.json");
        Path out = null;
        Path json = null;
        Path qaDir = null;
        String ref = null;
        List<Path> plans = new ArrayList<>();
        List<Path> inputs = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--schema" -> schema = Path.of(args[++i]);
                case "--plano" -> plans.add(Path.of(args[++i]));
                case "--out" -> out = Path.of(args[++i]);
                case "--json" -> json = Path.of(args[++i]);
                case "--historias" -> qaDir = Path.of(args[++i]);
                case "--ref" -> ref = args[++i].isBlank() ? null : args[i];
                default -> inputs.add(Path.of(args[i]));
            }
        }
        if (args[0].equals("gate-plano")) {
            if (qaDir == null) {
                System.err.println("gate-plano exige --historias <pasta qa/historias>");
                System.exit(2);
            }
            System.exit(planGate(new PlanGate(qaDir, ref), PlanGate.testSources(inputs), ref));
        }
        List<EvidenceFile> evidences = EvidenceFile.load(inputs);
        switch (args[0]) {
            case "check" -> System.exit(check(evidences, schema));
            case "matrix" -> matrix(evidences, plans, out, json);
            default -> {
                System.err.println("comando desconhecido: " + args[0]);
                System.exit(2);
            }
        }
    }

    static int check(List<EvidenceFile> evidences, Path schema) {
        var checker = new EvidenceCheck(schema);
        int errors = 0;
        int warnings = 0;
        for (EvidenceFile evidence : evidences) {
            var findings = checker.check(evidence);
            if (findings.isEmpty()) {
                System.out.println("ok      " + evidence.label());
            }
            for (var f : findings) {
                System.out.println(f);
                if (f.severity() == EvidenceCheck.Finding.Severity.ERRO) errors++;
                else warnings++;
            }
        }
        System.out.printf("%n%d evidência(s): %d ERRO (corrigir o teste), %d AVISO (melhorar a evidência)%n",
                evidences.size(), errors, warnings);
        if (evidences.isEmpty()) {
            System.out.println("Nenhum evidence.json encontrado: rode os testes antes (ex.: ./gradlew check).");
        }
        return errors > 0 ? 1 : 0;
    }

    static int planGate(PlanGate gate, List<Path> testFiles, String ref) {
        var results = gate.check(testFiles);
        String where = ref == null ? "no checkout atual" : "em " + ref;
        int blocked = 0;
        for (var r : results) {
            if (r.approved()) {
                System.out.println("ok      " + r.story() + ": plano aprovado (qa/" + r.plan() + ") " + where);
            } else {
                blocked++;
                String why = r.status() == null
                        ? "não existe qa/historias/" + r.story() + ".md (nem " + r.story() + "/plano.md), nem um qa/diagnosticos/*.md que a liste em historias:"
                        : r.problem() != null ? "qa/" + r.plan() + ": " + r.problem()
                        : "qa/" + r.plan() + " está com status '" + r.status() + "', não 'aprovado'";
                System.out.println("[ERRO] PLANO " + r.story() + ": " + why + " " + where + ". Testes: " + String.join(", ", r.tests())
                        + ". Peça ao agente para apresentar o plano e aprove-o na conversa antes do código de teste (N-01, ADR-0022).");
            }
        }
        System.out.printf("%n%d história(s) citadas nos testes (@Tag ou @QaEvidence): %d sem plano aprovado%n", results.size(), blocked);
        return blocked > 0 ? 1 : 0;
    }

    static void matrix(List<EvidenceFile> evidences, List<Path> plans, Path out, Path json) throws IOException {
        var matrix = new TraceabilityMatrix(evidences, plans, Path.of(""));
        String md = matrix.markdown();
        if (out != null) {
            write(out, md);
            System.out.println("gerado: " + out);
        } else {
            System.out.println(md);
        }
        if (json != null) {
            write(json, EvidenceFile.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(matrix.json()));
            System.out.println("gerado: " + json);
        }
    }

    private static void write(Path file, String content) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(file, content);
    }
}
