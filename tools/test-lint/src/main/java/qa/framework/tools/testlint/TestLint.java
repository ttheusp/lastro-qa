package qa.framework.tools.testlint;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.LiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.ThrowStmt;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lint estático das proibições da seção 6.9 do briefing (núcleo N-05) que uma ferramenta consegue verificar sem rodar
 * o teste. O que a ferramenta verifica sai do agente: a revisão (qa-revisao-suite) cuida do que exige julgamento.
 *
 * <pre>
 * QL-01 ERRO   espera fixa: Thread.sleep / TimeUnit.X.sleep (use Awaitility)               T-14
 * QL-02 ERRO   asserção que sempre passa: assertTrue(true), assertEquals(x, x), assertThat(true).isTrue()
 * QL-03 ERRO   teste desligado sem motivo (@Disabled, @Ignore, enabled = false)          RV-43
 *       AVISO  desligado com motivo, mas sem ticket (ABC-123) nem data (AAAA-MM-DD)
 * QL-04 ERRO   catch que engole a exceção no teste (vazio, só comentário ou só log)
 * QL-05 AVISO  teste sem nenhuma asserção ou verificação aparente
 * QL-06 AVISO  ordem de execução definida (@Order / @TestMethodOrder / dependsOnMethods): dependência entre testes?
 * QL-07 AVISO  cliente HTTP do JDK no código de teste (java.net.http, HttpURLConnection): use RestAssured        T-23
 * QL-08 AVISO  Javadoc em método de teste, ou de mais de uma linha na classe de teste                          T-26
 * </pre>
 *
 * Exceção registrada (ADR-0002): um comentário {@code qa-excecao: EXC-n} na linha do achado ou na anterior, com o ID
 * presente em .qa/local/excecoes.md, suprime o achado. Um ID que não existe no arquivo vira ERRO.
 */
public final class TestLint {

    private static final Set<String> TEST_ANNOTATIONS = Set.of("Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate");
    private static final Set<String> DISABLED = Set.of("Disabled", "Ignore");
    private static final Pattern REFERENCE = Pattern.compile("[A-Z][A-Z0-9]+-\\d+|\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern EXCEPTION_ID = Pattern.compile("qa-excecao:\\s*(EXC-\\d+)");
    private static final Pattern ASSERTION_NAME = Pattern.compile(
            "^(assert\\w*|verify\\w*|fail|then|expect\\w*|untilAsserted|isEqualTo\\w*|matches|should\\w*|awaitOne|awaitAll|assertNone)$");

    private final JavaParser parser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
    private final Set<String> registeredExceptions;

    public TestLint(Set<String> registeredExceptions) {
        this.registeredExceptions = registeredExceptions;
    }

    /** IDs EXC-n declarados num .qa/local/excecoes.md (primeira coluna da tabela). */
    public static Set<String> readExceptions(Path file) {
        if (file == null || !Files.exists(file)) return Set.of();
        try {
            var ids = new java.util.HashSet<String>();
            Matcher m = Pattern.compile("^\\|\\s*(EXC-\\d+)\\s*\\|", Pattern.MULTILINE).matcher(Files.readString(file));
            while (m.find()) ids.add(m.group(1));
            return ids;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public record Finding(Severity severity, String rule, Path file, int line, String message) {

        public enum Severity { ERRO, AVISO }

        @Override
        public String toString() {
            return "[" + severity + "] " + rule + " " + file.toString().replace('\\', '/') + ":" + line + ": " + message;
        }
    }

    public List<Finding> check(Path file) {
        String source;
        try {
            source = Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var result = parser.parse(source);
        if (result.getResult().isEmpty() || !result.isSuccessful()) {
            return List.of(new Finding(Finding.Severity.AVISO, "QL-00", file, 1, "não foi possível analisar o arquivo: "
                    + result.getProblems().stream().findFirst().map(Object::toString).orElse("?")));
        }
        CompilationUnit cu = result.getResult().get();
        String[] lines = source.split("\\R", -1);
        var findings = new ArrayList<Finding>();

        cu.findAll(MethodCallExpr.class).forEach(call -> {
            if (isFixedWait(call)) {
                add(findings, lines, Finding.Severity.ERRO, "QL-01", file, call,
                        "espera fixa (" + call.getNameAsString() + "): use Awaitility com condição e timeout explícito (T-14)");
            }
            if (alwaysPasses(call)) {
                add(findings, lines, Finding.Severity.ERRO, "QL-02", file, call,
                        "asserção que sempre passa: `" + call + "` (N-05)");
            }
        });

        cu.findAll(AnnotationExpr.class).forEach(a -> checkDisabled(a, findings, lines, file));
        cu.findAll(MethodDeclaration.class).forEach(m -> {
            m.getAnnotations().stream().filter(a -> a.getName().getIdentifier().equals("Test")).forEach(a -> checkTestNgEnabled(a, findings, lines, file));
            m.getAnnotations().stream().filter(a -> a.getName().getIdentifier().equals("Test")).forEach(a -> checkTestNgDependsOn(a, findings, lines, file));
        });

        cu.findAll(CatchClause.class).stream()
                .filter(c -> c.findAncestor(MethodDeclaration.class).map(TestLint::isTest).orElse(false))
                .filter(TestLint::swallows)
                .forEach(c -> add(findings, lines, Finding.Severity.ERRO, "QL-04", file, c,
                        "catch de " + c.getParameter().getType() + " engole a exceção: o teste passa mesmo se ela não acontecer. "
                                + "Use assertThatThrownBy/assertThrows"));

        cu.findAll(MethodDeclaration.class).stream().filter(TestLint::isTest).forEach(m -> {
            if (m.getBody().isPresent() && m.getBody().get().findAll(MethodCallExpr.class).stream()
                    .noneMatch(c -> ASSERTION_NAME.matcher(c.getNameAsString()).matches())) {
                add(findings, lines, Finding.Severity.AVISO, "QL-05", file, m,
                        "o teste " + m.getNameAsString() + " não tem asserção nem verificação aparente (confira se um helper verifica)");
            }
        });

        cu.getImports().stream()
                .filter(i -> i.getNameAsString().startsWith("java.net.http") || i.getNameAsString().equals("java.net.HttpURLConnection"))
                .forEach(i -> add(findings, lines, Finding.Severity.AVISO, "QL-07", file, i,
                        "cliente HTTP do JDK (" + i.getNameAsString() + ") no teste: use RestAssured com a especificação da classe base (T-23)"));

        cu.findAll(MethodDeclaration.class).stream().filter(TestLint::isTest).filter(m -> m.getJavadocComment().isPresent())
                .forEach(m -> add(findings, lines, Finding.Severity.AVISO, "QL-08", file, m.getJavadocComment().get(),
                        "Javadoc no teste " + m.getNameAsString() + ": o nome e o @DisplayName já dizem o que ele faz (T-26)"));

        cu.findAll(com.github.javaparser.ast.body.ClassOrInterfaceDeclaration.class).stream()
                .filter(c -> c.getMethods().stream().anyMatch(TestLint::isTest))
                .filter(c -> c.getJavadocComment().map(j -> j.getContent().strip().lines()
                        .map(l -> l.strip().replaceFirst("^\\*\\s?", "")).filter(l -> !l.isBlank()).count() > 1).orElse(false))
                .forEach(c -> add(findings, lines, Finding.Severity.AVISO, "QL-08", file, c.getJavadocComment().get(),
                        "Javadoc de várias linhas na classe de teste " + c.getNameAsString()
                                + ": no máximo uma linha; cenários, lacunas e aprovação ficam no plano da história (T-26)"));

        cu.findAll(AnnotationExpr.class).stream()
                .filter(a -> a.getName().getIdentifier().equals("Order") || a.getName().getIdentifier().equals("TestMethodOrder"))
                .forEach(a -> add(findings, lines, Finding.Severity.AVISO, "QL-06", file, a,
                        "@" + a.getNameAsString() + " define a ordem dos testes: confira se um depende do outro (N-05)"));
        return findings;
    }

    static boolean isTest(MethodDeclaration m) {
        return m.getAnnotations().stream().anyMatch(a -> TEST_ANNOTATIONS.contains(a.getName().getIdentifier()));
    }

    static boolean isFixedWait(MethodCallExpr call) {
        if (!call.getNameAsString().equals("sleep")) return false;
        String scope = call.getScope().map(Object::toString).orElse("");
        return scope.equals("Thread") || scope.contains("TimeUnit") || scope.matches("(NANO|MICRO|MILLI)?SECONDS|MINUTES|HOURS");
    }

    static boolean alwaysPasses(MethodCallExpr call) {
        String name = call.getNameAsString();
        var args = call.getArguments();
        if ((name.equals("assertTrue") || name.equals("assertFalse")) && !args.isEmpty()
                && args.get(0) instanceof BooleanLiteralExpr b) {
            return b.getValue() == name.equals("assertTrue");
        }
        if ((name.equals("assertEquals") || name.equals("assertSame")) && args.size() >= 2) {
            return args.get(0).toString().equals(args.get(1).toString());
        }
        if ((name.equals("isTrue") || name.equals("isFalse")) && call.getScope().orElse(null) instanceof MethodCallExpr inner
                && inner.getNameAsString().equals("assertThat") && inner.getArguments().size() == 1
                && inner.getArgument(0) instanceof BooleanLiteralExpr b) {
            return b.getValue() == name.equals("isTrue");
        }
        if (name.equals("isEqualTo") && call.getScope().orElse(null) instanceof MethodCallExpr inner
                && inner.getNameAsString().equals("assertThat") && inner.getArguments().size() == 1 && args.size() == 1) {
            Expression actual = inner.getArgument(0);
            return actual instanceof LiteralExpr && actual.toString().equals(args.get(0).toString());
        }
        return false;
    }

    /** O catch engole quando não relança, não falha e não verifica nada: vazio, só comentários ou só log/print. */
    static boolean swallows(CatchClause c) {
        if (!c.getBody().findAll(ThrowStmt.class).isEmpty()) return false;
        boolean verifies = c.getBody().findAll(MethodCallExpr.class).stream()
                .anyMatch(m -> ASSERTION_NAME.matcher(m.getNameAsString()).matches());
        if (verifies) return false;
        for (Statement s : c.getBody().getStatements()) {
            if (!(s instanceof ExpressionStmt es && es.getExpression() instanceof MethodCallExpr m && isLogging(m))) {
                return false;
            }
        }
        return true;
    }

    static boolean isLogging(MethodCallExpr m) {
        String scope = m.getScope().map(Object::toString).orElse("");
        return scope.startsWith("System.out") || scope.startsWith("System.err") || scope.matches("(?i)log(ger)?")
                || m.getNameAsString().equals("printStackTrace");
    }

    private void checkDisabled(AnnotationExpr a, List<Finding> findings, String[] lines, Path file) {
        if (!DISABLED.contains(a.getName().getIdentifier())) return;
        Optional<String> reason = switch (a) {
            case SingleMemberAnnotationExpr s -> Optional.of(s.getMemberValue().toString());
            case NormalAnnotationExpr n -> n.getPairs().stream().filter(p -> p.getNameAsString().equals("value"))
                    .map(p -> p.getValue().toString()).findFirst();
            default -> Optional.empty();
        };
        String text = reason.map(r -> r.replace("\"", "").strip()).orElse("");
        if (text.isEmpty()) {
            add(findings, lines, Finding.Severity.ERRO, "QL-03", file, a,
                    "@" + a.getNameAsString() + " sem motivo: diga por que, com o ticket e o prazo (RV-43)");
        } else if (!REFERENCE.matcher(text).find()) {
            add(findings, lines, Finding.Severity.AVISO, "QL-03", file, a,
                    "@" + a.getNameAsString() + "(\"" + text + "\") sem ticket nem data: quarentena sem dono vira permanente (RV-43)");
        }
    }

    private void checkTestNgEnabled(AnnotationExpr a, List<Finding> findings, String[] lines, Path file) {
        if (a instanceof NormalAnnotationExpr n && n.getPairs().stream()
                .anyMatch(p -> p.getNameAsString().equals("enabled") && p.getValue().toString().equals("false"))) {
            add(findings, lines, Finding.Severity.ERRO, "QL-03", file, a,
                    "@Test(enabled = false): teste desligado. Diga o motivo, o ticket e o prazo (RV-43)");
        }
    }

    private void checkTestNgDependsOn(AnnotationExpr a, List<Finding> findings, String[] lines, Path file) {
        if (a instanceof NormalAnnotationExpr n && n.getPairs().stream().anyMatch(p -> p.getNameAsString().equals("dependsOnMethods"))) {
            add(findings, lines, Finding.Severity.AVISO, "QL-06", file, a,
                    "dependsOnMethods: um teste depende de outro (N-05)");
        }
    }

    private void add(List<Finding> findings, String[] lines, Finding.Severity severity, String rule, Path file, Node node,
                     String message) {
        int line = node.getBegin().map(p -> p.line).orElse(1);
        String exception = exceptionId(lines, line);
        if (exception != null) {
            if (registeredExceptions.contains(exception)) return;
            findings.add(new Finding(Finding.Severity.ERRO, rule, file, line,
                    "cita a exceção " + exception + ", que não está registrada em .qa/local/excecoes.md. " + message));
            return;
        }
        findings.add(new Finding(severity, rule, file, line, message));
    }

    private static String exceptionId(String[] lines, int line) {
        for (int i = Math.max(0, line - 2); i < Math.min(lines.length, line); i++) {
            Matcher m = EXCEPTION_ID.matcher(lines[i]);
            if (m.find()) return m.group(1);
        }
        return null;
    }
}
