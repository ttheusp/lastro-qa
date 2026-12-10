import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Inventário de testes de um componente existente e do seu projeto de uat (ADR-0020). Sem IA e sem dependências:
 * lê o código-fonte por padrões de texto e entrega à skill qa-componente-existente uma tabela pronta, para que o
 * agente não gaste créditos lendo centenas de testes só para saber o que eles fazem.
 *
 * <pre>
 * java QaInventario.java &lt;componente&gt; [--uat &lt;projeto-de-uat&gt;] [--saida qa/diagnosticos/inventario.md]
 *     inventário de um componente; sem --uat, procura uma pasta irmã &lt;nome&gt;-api-test ou &lt;nome&gt;-bff-test
 * java QaInventario.java triagem &lt;pasta&gt;... [--saida triagem.md]
 *     uma linha por componente encontrado nas pastas (subpastas com build), para escolher a ordem do passivo
 * </pre>
 *
 * <p>Limite declarado: não compila o código. O que a detecção não reconhece aparece como "?" ou "não detectado", e a
 * skill confere no código. Asserções feitas em métodos auxiliares não entram na contagem do método de teste.
 */
public final class QaInventario {

    // ------------------------------------------------------------------ modelo

    enum Framework { JUNIT5, JUNIT4, TESTNG, DESCONHECIDO }

    record TestMethod(String clazz, String name, Framework framework, String layer, List<String> calls,
                      List<String> topics, List<String> tags, String disabled, int assertions, List<String> signals,
                      String description) {
        String id() {
            return clazz + "#" + name;
        }
    }

    record TestClass(Path file, String name, String sourceSet, Framework framework, String layer,
                     List<TestMethod> methods) { }

    record EntryPoint(String kind, String value, String where) { }

    /** Constantes {@code static final String} e corpos de métodos não-teste do projeto (classes de suporte incluídas). */
    record Helpers(Map<String, String> constants, Map<String, String> bodies) {
        static final Helpers NONE = new Helpers(Map.of(), Map.of());
    }

    record Project(Path dir, String name, String build, Set<Framework> frameworks, List<TestClass> classes,
                   List<EntryPoint> entryPoints) {
        long methods() {
            return classes.stream().mapToLong(c -> c.methods().size()).sum();
        }
    }

    // ------------------------------------------------------------------ CLI

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("uso: java QaInventario.java <componente> [--uat <projeto>] [--saida arquivo]"
                    + " | triagem <pasta>... [--saida arquivo]");
            System.exit(2);
        }
        Path out = null;
        Path uat = null;
        List<Path> paths = new ArrayList<>();
        boolean triage = args[0].equals("triagem");
        for (int i = triage ? 1 : 0; i < args.length; i++) {
            switch (args[i]) {
                case "--saida" -> out = Path.of(args[++i]);
                case "--uat" -> uat = Path.of(args[++i]);
                default -> paths.add(Path.of(args[i]));
            }
        }
        String md;
        if (triage) {
            md = triage(paths.isEmpty() ? List.of(Path.of(".")) : paths, LocalDate.now());
        } else {
            if (paths.size() != 1) {
                System.err.println("informe uma pasta de componente");
                System.exit(2);
            }
            Path component = paths.get(0);
            if (uat == null) uat = findUatProject(component);
            md = inventory(component, uat, LocalDate.now());
        }
        if (out == null) {
            System.out.write(md.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            System.out.flush();
        } else {
            Path parent = out.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(out, md);
            System.out.println("gerado: " + out);
        }
    }

    /** Pasta irmã {@code <nome>-api-test} ou {@code <nome>-bff-test}, se existir. */
    static Path findUatProject(Path component) {
        Path abs = component.toAbsolutePath().normalize();
        Path parent = abs.getParent();
        if (parent == null) return null;
        for (String suffix : List.of("-api-test", "-bff-test")) {
            Path candidate = parent.resolve(abs.getFileName() + suffix);
            if (Files.isDirectory(candidate)) return candidate;
        }
        return null;
    }

    // ------------------------------------------------------------------ inventário

    static String inventory(Path componentDir, Path uatDir, LocalDate date) {
        Project component = scan(componentDir, false);
        Project uat = uatDir == null ? null : scan(uatDir, true);
        var md = new StringBuilder();
        md.append("# Inventário de testes – ").append(component.name()).append("\n\n");
        md.append("Gerado pelo `qa-inventario` em ").append(date).append(" (ADR-0020). Detecção por padrão de texto, sem")
                .append(" compilar: confira no código o que estiver com `?`. Chamadas e asserções de métodos auxiliares (até")
                .append(" dois níveis, achados pelo nome) contam para o teste que os chama.")
                .append("\n\n");

        md.append("## Projetos\n\n| Projeto | Pasta | Build | Framework de teste |\n|---|---|---|---|\n");
        md.append(projectRow("componente", component));
        md.append(uat == null ? "| uat | não encontrado | — | — |\n" : projectRow("uat", uat));

        md.append("\n## Testes por camada\n\n| Projeto | Camada | Classes | Métodos de teste | Desligados |\n|---|---|---|---|---|\n");
        for (Project p : uat == null ? List.of(component) : List.of(component, uat)) {
            Map<String, List<TestClass>> byLayer = new TreeMap<>(Comparator.comparingInt(QaInventario::layerOrder));
            p.classes().forEach(c -> byLayer.computeIfAbsent(c.layer(), k -> new ArrayList<>()).add(c));
            byLayer.forEach((layer, classes) -> {
                long methods = classes.stream().mapToLong(c -> c.methods().size()).sum();
                long disabled = classes.stream().flatMap(c -> c.methods().stream()).filter(m -> m.disabled() != null).count();
                md.append("| ").append(p == component ? "componente" : "uat").append(" | ").append(layer).append(" | ")
                        .append(classes.size()).append(" | ").append(methods).append(" | ").append(disabled).append(" |\n");
            });
        }
        md.append("\nCamada com `?`: inferida pelo conteúdo da classe (`src/test` com Spring, Testcontainers ou chamada HTTP).\n");

        if (uat != null) {
            md.append("\n## Testes de uat\n\n")
                    .append("| Teste | Dispara | Tags / groups | Desligado | Asserções | Sinais | Descrição |\n")
                    .append("|---|---|---|---|---|---|---|\n");
            for (TestClass c : uat.classes()) {
                for (TestMethod m : c.methods()) {
                    md.append("| `").append(m.id()).append("` | ").append(join(concat(m.calls(), m.topics())))
                            .append(" | ").append(join(m.tags())).append(" | ").append(m.disabled() == null ? "não" : m.disabled())
                            .append(" | ").append(m.assertions()).append(" | ").append(join(m.signals()))
                            .append(" | ").append(m.description() == null ? "" : cell(m.description())).append(" |\n");
                }
            }
        }

        md.append("\n## Testes do componente\n\n| Classe | Camada | Métodos | Dispara | Desligados | Sinais |\n|---|---|---|---|---|---|\n");
        for (TestClass c : component.classes()) {
            Set<String> calls = new LinkedHashSet<>();
            Set<String> signals = new LinkedHashSet<>();
            c.methods().forEach(m -> { calls.addAll(m.calls()); calls.addAll(m.topics()); signals.addAll(m.signals()); });
            long disabled = c.methods().stream().filter(m -> m.disabled() != null).count();
            md.append("| `").append(c.name()).append("` | ").append(c.layer()).append(" | ").append(c.methods().size())
                    .append(" | ").append(join(List.copyOf(calls))).append(" | ").append(disabled).append(" | ")
                    .append(join(List.copyOf(signals))).append(" |\n");
        }

        md.append("\n## Pontos de entrada do componente\n\n")
                .append("| Tipo | Ponto de entrada | Onde | Testes que o citam |\n|---|---|---|---|\n");
        List<TestMethod> all = new ArrayList<>();
        for (Project p : uat == null ? List.of(component) : List.of(component, uat)) {
            p.classes().forEach(c -> all.addAll(c.methods()));
        }
        int uncovered = 0;
        for (EntryPoint e : component.entryPoints()) {
            List<String> hits = all.stream().filter(m -> cites(e, m)).map(TestMethod::id).distinct().toList();
            if (hits.isEmpty()) uncovered++;
            md.append("| ").append(e.kind()).append(" | `").append(e.value()).append("` | ").append(e.where()).append(" | ")
                    .append(hits.isEmpty() ? "**nenhum**" : hits.size() <= 3 ? join(hits) : hits.size() + " testes")
                    .append(" |\n");
        }
        md.append("\n").append(uncovered).append(" ponto(s) de entrada sem teste que cite o caminho ou o tópico.")
                .append(" Um teste unitário que chama a classe direto não aparece aqui: confira antes de tratar como lacuna.\n");
        return md.toString();
    }

    private static String projectRow(String kind, Project p) {
        String fw = p.frameworks().isEmpty() ? "não detectado" : String.join(", ", p.frameworks().stream().map(QaInventario::label).toList());
        return "| " + kind + " | `" + p.name() + "` | " + p.build() + " | " + fw + " |\n";
    }

    // ------------------------------------------------------------------ triagem

    static String triage(List<Path> roots, LocalDate date) {
        Map<String, Path> components = new TreeMap<>();
        Map<String, Path> uats = new TreeMap<>();
        for (Path root : roots) {
            for (Path dir : subprojects(root)) {
                String name = dir.getFileName().toString();
                if (name.endsWith("-api-test") || name.endsWith("-bff-test")) {
                    uats.put(name.replaceAll("-(api|bff)-test$", ""), dir);
                } else {
                    components.put(name, dir);
                }
            }
        }
        Set<String> names = new java.util.TreeSet<>(components.keySet());
        names.addAll(uats.keySet());
        var md = new StringBuilder("# Triagem do passivo de testes\n\n");
        md.append("Gerado pelo `qa-inventario triagem` em ").append(date).append(" (ADR-0020). Junte a duração e a taxa")
                .append(" de falha dos pipelines de uat para decidir a ordem.\n\n")
                .append("| Componente | Unitário | Integrado | Funcional | Contrato | uat | % em uat | uat desligados | uat com espera fixa |\n")
                .append("|---|---|---|---|---|---|---|---|---|\n");
        for (String name : names) {
            Map<String, Long> counts = new LinkedHashMap<>();
            Project c = components.containsKey(name) ? scan(components.get(name), false) : null;
            Project u = uats.containsKey(name) ? scan(uats.get(name), true) : null;
            if (c != null) {
                for (TestClass tc : c.classes()) counts.merge(tc.layer().replace("?", ""), (long) tc.methods().size(), Long::sum);
            }
            long uatCount = u == null ? 0 : u.methods();
            long local = counts.values().stream().mapToLong(Long::longValue).sum();
            long total = local + uatCount;
            long disabled = u == null ? 0 : u.classes().stream().flatMap(t -> t.methods().stream()).filter(m -> m.disabled() != null).count();
            long sleeps = u == null ? 0 : u.classes().stream().flatMap(t -> t.methods().stream()).filter(m -> m.signals().contains("espera fixa")).count();
            md.append("| ").append(name).append(c == null ? " (só uat)" : "").append(u == null ? " (sem uat)" : "")
                    .append(" | ").append(counts.getOrDefault("unitário", 0L))
                    .append(" | ").append(counts.getOrDefault("integrado", 0L))
                    .append(" | ").append(counts.getOrDefault("funcional", 0L))
                    .append(" | ").append(counts.getOrDefault("contrato", 0L))
                    .append(" | ").append(uatCount)
                    .append(" | ").append(total == 0 ? "—" : Math.round(100.0 * uatCount / total) + "%")
                    .append(" | ").append(disabled).append(" | ").append(sleeps).append(" |\n");
        }
        return md.toString();
    }

    private static List<Path> subprojects(Path root) {
        if (isProject(root)) return List.of(root);
        try (Stream<Path> s = Files.list(root)) {
            return s.filter(Files::isDirectory).filter(QaInventario::isProject).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean isProject(Path dir) {
        return Stream.of("pom.xml", "build.gradle", "build.gradle.kts").anyMatch(f -> Files.exists(dir.resolve(f)));
    }

    // ------------------------------------------------------------------ varredura

    private static final Pattern CLASS = Pattern.compile("\\b(?:class|record)\\s+(\\w+)");
    private static final Pattern TEST_ANNOTATION = Pattern.compile("@(?:org\\.testng\\.annotations\\.|org\\.junit\\.(?:jupiter\\.api\\.)?)?"
            + "(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\\b");
    private static final Pattern METHOD = Pattern.compile("\\b(?:void|[A-Z][\\w<>\\[\\], ?]*)\\s+(\\w+)\\s*\\(");
    private static final Pattern HTTP_CALL = Pattern.compile("\\b(get|post|put|patch|delete)\\s*\\(\\s*\"(/[^\"]*)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HTTP_CALL_CONCAT = Pattern.compile("\\b(get|post|put|patch|delete)\\s*\\(\\s*\"(/[^\"]*)\"\\s*\\+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HTTP_CALL_CONSTANT = Pattern.compile("\\b(get|post|put|patch|delete)\\s*\\(\\s*(?:\\w+\\.)?([A-Z][A-Z0-9_]*)\\s*([,)+])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONSTANT = Pattern.compile("\\bstatic\\s+final\\s+String\\s+([A-Z][A-Z0-9_]*)\\s*=\\s*\"([^\"]*)\"\\s*;");
    private static final Pattern METHOD_DECL = Pattern.compile("\\b[\\w<>\\[\\],.?]+\\s+(\\w+)\\s*\\(");
    private static final Pattern INVOCATION = Pattern.compile("\\b(\\w+)\\s*\\(");
    private static final Set<String> KEYWORDS = Set.of("if", "for", "while", "switch", "catch", "synchronized", "return", "new",
            "throw", "else", "try", "do", "assert", "super", "this");
    private static final Pattern TOPIC_LITERAL = Pattern.compile("\"([a-z][a-z0-9]*(?:[.\\-_][a-z0-9]+){1,6})\"");
    private static final Pattern TOPIC_CONTEXT = Pattern.compile("(?i)\\btopic|t[oó]pico|kafka|\\bsend\\s*\\(|publish|\\bconsum|\\bawait\\w*\\s*\\(|\\blisten");
    private static final Pattern ASSERTION = Pattern.compile("\\b(assertThat\\w*|assertEquals|assertNotEquals|assertTrue|assertFalse"
            + "|assertNull|assertNotNull|assertSame|assertThrows|assertThatThrownBy|assertThatCode|assertAll|assertNone|awaitOne"
            + "|fail|verify)\\s*\\(|\\bstatusCode\\s*\\(\\s*\\w");
    private static final Pattern THEN_BODY = Pattern.compile("\\.body\\s*\\(");
    private static final Pattern SLEEP = Pattern.compile("Thread\\.sleep|TimeUnit\\.\\w+\\.sleep|\\.sleep\\s*\\(");
    private static final Pattern UUID_LITERAL = Pattern.compile("\"[^\"\\n]*[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern PATH_ID = Pattern.compile("\"/[^\"]*/\\d{3,}(?:[/?\"])");
    private static final Pattern NUMERIC_ID = Pattern.compile("(?i)\\b\\w*(?:id|cpf|cnpj|conta|account)\\w*\\s*=\\s*\"?\\d{3,}\"?\\s*;");
    private static final Pattern MAPPING = Pattern.compile("@(Get|Post|Put|Patch|Delete|Request)Mapping\\s*(\\(([^)]*)\\))?");
    private static final Pattern MAPPING_PATH = Pattern.compile("(?:value\\s*=\\s*|path\\s*=\\s*)?\\{?\\s*\"([^\"]*)\"");
    private static final Pattern REQUEST_METHOD = Pattern.compile("RequestMethod\\.(\\w+)");
    private static final Pattern LISTENER = Pattern.compile("@KafkaListener\\s*\\(([^)]*)\\)", Pattern.DOTALL);
    private static final Pattern STRING = Pattern.compile("\"([^\"]+)\"");

    static Project scan(Path dir, boolean uatProject) {
        String build = Files.exists(dir.resolve("pom.xml")) ? "Maven"
                : Files.exists(dir.resolve("build.gradle.kts")) || Files.exists(dir.resolve("build.gradle")) ? "Gradle" : "não detectado";
        List<TestClass> classes = new ArrayList<>();
        List<EntryPoint> entryPoints = new ArrayList<>();
        Set<Framework> frameworks = new java.util.TreeSet<>();
        Map<Path, String> testCode = new TreeMap<>();
        Map<Path, String> sourceSets = new LinkedHashMap<>();
        for (Path file : javaFiles(dir)) {
            String unix = dir.relativize(file).toString().replace('\\', '/');
            Matcher set = Pattern.compile("(?:^|/)src/(\\w+)/java/").matcher(unix);
            if (!set.find()) continue;
            String sourceSet = set.group(1);
            String code = stripComments(read(file));
            if (sourceSet.equals("main")) {
                if (!uatProject) entryPoints.addAll(entryPoints(code, unix));
                continue;
            }
            testCode.put(file, code);
            sourceSets.put(file, sourceSet);
        }
        Helpers helpers = helpers(testCode.values());
        for (var entry : testCode.entrySet()) {
            String sourceSet = sourceSets.get(entry.getKey());
            if (sourceSet.equals("testFixtures")) continue;
            TestClass tc = testClass(entry.getKey(), entry.getValue(), sourceSet, uatProject, helpers);
            if (tc != null && !tc.methods().isEmpty()) {
                classes.add(tc);
                frameworks.add(tc.framework());
            }
        }
        classes.sort(Comparator.comparing((TestClass c) -> layerOrder(c.layer())).thenComparing(TestClass::name));
        return new Project(dir, dir.toAbsolutePath().normalize().getFileName().toString(), build, frameworks, classes, entryPoints);
    }

    static TestClass testClass(Path file, String code, String sourceSet, boolean uatProject) {
        return testClass(file, code, sourceSet, uatProject, helpers(List.of(code)));
    }

    static TestClass testClass(Path file, String code, String sourceSet, boolean uatProject, Helpers helpers) {
        Matcher cm = CLASS.matcher(code);
        if (!cm.find()) return null;
        String name = cm.group(1);
        int classStart = cm.start();
        Framework fw = code.contains("org.testng") ? Framework.TESTNG
                : code.contains("org.junit.jupiter") ? Framework.JUNIT5
                : code.contains("org.junit.Test") || code.contains("org.junit.Assert") ? Framework.JUNIT4 : Framework.DESCONHECIDO;
        String classHeader = code.substring(0, classStart);
        List<String> classTags = tags(classHeader);
        String classDisabled = disabled(classHeader, annotationArgs(classHeader, "Test"));
        String layer = uatProject ? "uat" : layer(sourceSet, code);
        List<TestMethod> methods = new ArrayList<>();
        boolean classLevelTest = fw == Framework.TESTNG && TEST_ANNOTATION.matcher(classHeader).find();

        Matcher am = TEST_ANNOTATION.matcher(code);
        Set<Integer> seen = new java.util.HashSet<>();
        while (am.find()) {
            if (am.start() < classStart) continue;
            int argsEnd = am.end();
            String args = "";
            int open = skipSpaces(code, am.end());
            if (open < code.length() && code.charAt(open) == '(') {
                int close = matching(code, open, '(', ')');
                args = code.substring(open + 1, close);
                argsEnd = close + 1;
            }
            Matcher mm = METHOD.matcher(code);
            if (!mm.find(argsEnd) || seen.contains(mm.start())) continue;
            seen.add(mm.start());
            methods.add(method(name, mm.group(1), fw, layer, code, annotationRegion(code, am.start(), mm.start()), args,
                    mm.end() - 1, classTags, classDisabled, helpers));
        }
        if (methods.isEmpty() && classLevelTest) {
            Matcher pm = Pattern.compile("\\bpublic\\s+void\\s+(\\w+)\\s*\\(").matcher(code);
            while (pm.find()) {
                methods.add(method(name, pm.group(1), fw, layer, code, "", annotationArgs(classHeader, "Test"), pm.end() - 1,
                        classTags, classDisabled, helpers));
            }
        }
        return new TestClass(file, name, sourceSet, fw, layer, methods);
    }

    private static TestMethod method(String clazz, String name, Framework fw, String layer, String code, String annotations,
                                     String testArgs, int parenIndex, List<String> classTags, String classDisabled,
                                     Helpers helpers) {
        int close = matching(code, parenIndex, '(', ')');
        int bodyOpen = code.indexOf('{', close);
        int bodyClose = bodyOpen < 0 ? code.length() - 1 : matching(code, bodyOpen, '{', '}');
        String body = bodyOpen < 0 ? "" : code.substring(bodyOpen, bodyClose + 1);

        List<String> tags = new ArrayList<>(classTags);
        tags.addAll(tags(annotations));
        tags.addAll(groups(testArgs));
        String disabled = disabled(annotations, testArgs);
        if (disabled == null) disabled = classDisabled;

        // O corpo do teste mais os auxiliares que ele chama (dois níveis), para não perder chamadas e asserções delegadas.
        String expanded = expand(body, helpers, name);
        List<String> calls = httpCalls(expanded, helpers.constants());
        List<String> topics = topics(expanded);
        int thenBody = thenBodyAssertions(expanded);
        int assertions = count(ASSERTION, expanded) + thenBody;

        List<String> signals = new ArrayList<>();
        if (SLEEP.matcher(expanded).find()) signals.add("espera fixa");
        if (testArgs.matches("(?s).*\\bdependsOnMethods\\b.*") || testArgs.matches("(?s).*\\bdependsOnGroups\\b.*")) signals.add("depende de outro teste");
        if (testArgs.matches("(?s).*\\bpriority\\s*=.*") || annotations.contains("@Order")) signals.add("ordem");
        if (UUID_LITERAL.matcher(body).find() || NUMERIC_ID.matcher(body).find() || PATH_ID.matcher(body).find()) signals.add("ID literal?");
        if (assertions == 0) signals.add("sem asserção no método?");
        else if (thenBody == 0 && onlyStatus(expanded)) signals.add("só status?");
        if (body.matches("(?s).*assertTrue\\s*\\(\\s*true\\s*\\).*")) signals.add("asserção que sempre passa");
        if (testArgs.matches("(?s).*\\bdataProvider\\s*=.*") || annotations.contains("@ParameterizedTest")) signals.add("parametrizado");
        if (testArgs.matches("(?s).*\\b(retryAnalyzer|invocationCount)\\s*=.*")) signals.add("retry");

        String description = firstString(annotationArgs(annotations, "DisplayName"));
        if (description == null) description = argValue(testArgs, "description");
        return new TestMethod(clazz, name, fw, layer, calls, topics, distinct(tags), disabled, assertions, signals, description);
    }

    static String layer(String sourceSet, String code) {
        String s = sourceSet.toLowerCase(Locale.ROOT);
        if (s.contains("integration") || s.contains("integrad")) return "integrado";
        if (s.contains("functional") || s.contains("funcional") || s.contains("component")) return "funcional";
        if (s.contains("contract") || s.contains("contrato")) return "contrato";
        if (s.contains("e2e")) return "e2e";
        boolean http = HTTP_CALL.matcher(code).find() || code.contains("RestAssured") || code.contains("MockMvc")
                || code.contains("WebTestClient") || code.contains("TestRestTemplate");
        boolean spring = code.contains("@SpringBootTest") || code.contains("@DataJpaTest") || code.contains("@DataMongoTest")
                || code.contains("@JdbcTest") || code.contains("@WebMvcTest") || code.contains("@EmbeddedKafka")
                || code.contains("Testcontainers") || code.contains("@Container");
        if (spring && http) return "funcional?";
        if (spring) return "integrado?";
        return "unitário";
    }

    private static int layerOrder(String layer) {
        return switch (layer.replace("?", "")) {
            case "unitário" -> 0;
            case "integrado" -> 1;
            case "funcional" -> 2;
            case "contrato" -> 3;
            case "uat" -> 4;
            case "e2e" -> 5;
            default -> 6;
        } * 2 + (layer.endsWith("?") ? 1 : 0);
    }

    static List<EntryPoint> entryPoints(String code, String where) {
        List<EntryPoint> out = new ArrayList<>();
        Matcher cm = CLASS.matcher(code);
        int classStart = cm.find() ? cm.start() : 0;
        String prefix = "";
        Matcher classMapping = MAPPING.matcher(code.substring(0, classStart));
        while (classMapping.find()) {
            if (classMapping.group(1).equals("Request")) prefix = firstPath(classMapping.group(3));
        }
        Matcher m = MAPPING.matcher(code);
        while (m.find()) {
            if (m.start() < classStart) continue;
            String verb = m.group(1).toUpperCase(Locale.ROOT);
            if (verb.equals("REQUEST")) {
                Matcher rm = REQUEST_METHOD.matcher(m.group(3) == null ? "" : m.group(3));
                verb = rm.find() ? rm.group(1) : "ANY";
            }
            String path = joinPath(prefix, firstPath(m.group(3)));
            int line = lineOf(code, m.start());
            out.add(new EntryPoint("HTTP", verb + " " + path, where + ":" + line));
        }
        Matcher lm = LISTENER.matcher(code);
        while (lm.find()) {
            String args = lm.group(1);
            Matcher topicsArg = Pattern.compile("topics\\s*=\\s*(\\{[^}]*\\}|\"[^\"]*\")").matcher(args);
            List<String> topics = new ArrayList<>();
            if (topicsArg.find()) {
                Matcher s = STRING.matcher(topicsArg.group(1));
                while (s.find()) topics.add(s.group(1));
            }
            if (topics.isEmpty()) topics.add("?");
            for (String t : topics) out.add(new EntryPoint("consumidor", t, where + ":" + lineOf(code, lm.start())));
        }
        return out;
    }

    /** O teste cita o ponto de entrada: mesmo verbo e caminho compatível, ou o tópico (literal ou chave de propriedade). */
    static boolean cites(EntryPoint e, TestMethod m) {
        if (e.kind().equals("HTTP")) {
            int space = e.value().indexOf(' ');
            String verb = e.value().substring(0, space);
            String path = e.value().substring(space + 1);
            String regex = "^" + Pattern.quote(path).replaceAll("\\{[^}/]*}", "\\\\E[^/]+\\\\Q") + "/?$";
            String prefixRegex = "^" + Pattern.quote(path).replaceAll("\\{[^}/]*}.*$", "\\\\E") + "$";
            for (String call : m.calls()) {
                int s = call.indexOf(' ');
                String callVerb = call.substring(0, s);
                String callPath = call.substring(s + 1);
                if (!verb.equals("ANY") && !verb.equals(callVerb)) continue;
                if (callPath.endsWith("…")) {
                    String literal = callPath.substring(0, callPath.length() - 1);
                    if (path.startsWith(literal) && path.length() > literal.length()) return true;
                    continue;
                }
                String normalized = callPath.replaceAll("\\{[^}/]*}", "x");
                if (normalized.matches(regex) || callPath.matches(prefixRegex)) return true;
            }
            return false;
        }
        String topic = e.value();
        if (topic.equals("?")) return false;
        if (topic.startsWith("${")) {
            String key = topic.substring(2, topic.indexOf('}') > 0 ? topic.indexOf('}') : topic.length()).split(":")[0];
            String last = key.substring(key.lastIndexOf('.') + 1);
            return m.topics().stream().anyMatch(t -> t.contains(last));
        }
        return m.topics().contains(topic);
    }

    // ------------------------------------------------------------------ auxiliares

    /** Indexa constantes e métodos com corpo de todos os fontes de teste (classes de teste e de suporte). */
    static Helpers helpers(java.util.Collection<String> sources) {
        Map<String, String> constants = new LinkedHashMap<>();
        Map<String, String> bodies = new LinkedHashMap<>();
        for (String code : sources) {
            Matcher c = CONSTANT.matcher(code);
            while (c.find()) constants.putIfAbsent(c.group(1), c.group(2));
            Matcher m = METHOD_DECL.matcher(code);
            int from = 0;
            while (m.find(from)) {
                from = m.end();
                String name = m.group(1);
                if (KEYWORDS.contains(name) || m.group().startsWith("new ") || m.group().startsWith("return ")) continue;
                int close = matching(code, m.end() - 1, '(', ')');
                int next = skipSpaces(code, close + 1);
                if (code.startsWith("throws", next)) next = code.indexOf('{', next);
                if (next < 0 || next >= code.length() || code.charAt(next) != '{') continue;
                int end = matching(code, next, '{', '}');
                bodies.merge(name, code.substring(next, end + 1), (a, b) -> a + "\n" + b);
                from = next + 1;
            }
        }
        return new Helpers(constants, bodies);
    }

    /** O corpo mais o corpo dos métodos que ele chama, até dois níveis, sem repetir. */
    static String expand(String body, Helpers helpers, String self) {
        var seen = new LinkedHashSet<String>(List.of(self));
        var out = new StringBuilder(body);
        String level = body;
        for (int depth = 0; depth < 2; depth++) {
            var next = new StringBuilder();
            Matcher inv = INVOCATION.matcher(level);
            while (inv.find()) {
                String name = inv.group(1);
                if (KEYWORDS.contains(name) || !seen.add(name)) continue;
                String helper = helpers.bodies().get(name);
                if (helper != null) next.append('\n').append(helper);
            }
            if (next.isEmpty()) break;
            out.append(next);
            level = next.toString();
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ extração

    static List<String> httpCalls(String body) {
        return httpCalls(body, Map.of());
    }

    static List<String> httpCalls(String body, Map<String, String> constants) {
        Set<String> out = new LinkedHashSet<>();
        Matcher byConstant = HTTP_CALL_CONSTANT.matcher(body);
        while (byConstant.find()) {
            String value = constants.get(byConstant.group(2));
            if (value != null && value.startsWith("/")) {
                out.add(byConstant.group(1).toUpperCase(Locale.ROOT) + " " + value + (byConstant.group(3).equals("+") ? "…" : ""));
            }
        }
        Matcher concat = HTTP_CALL_CONCAT.matcher(body);
        Set<Integer> concatStarts = new java.util.HashSet<>();
        while (concat.find()) {
            out.add(concat.group(1).toUpperCase(Locale.ROOT) + " " + concat.group(2) + "…");
            concatStarts.add(concat.start());
        }
        Matcher m = HTTP_CALL.matcher(body);
        while (m.find()) {
            if (!concatStarts.contains(m.start())) out.add(m.group(1).toUpperCase(Locale.ROOT) + " " + m.group(2));
        }
        return List.copyOf(out);
    }

    static List<String> topics(String body) {
        Set<String> out = new LinkedHashSet<>();
        for (String line : body.split("\\R")) {
            if (!TOPIC_CONTEXT.matcher(line).find()) continue;
            Matcher m = TOPIC_LITERAL.matcher(line);
            while (m.find()) {
                String t = m.group(1);
                if (!t.contains("/") && (t.contains(".") || t.contains("-"))) out.add(t);
            }
        }
        return List.copyOf(out);
    }

    /** {@code .body(...)} do RestAssured só conta como asserção depois do {@code then()}. */
    private static int thenBodyAssertions(String body) {
        int then = body.indexOf("then()");
        return then < 0 ? 0 : count(THEN_BODY, body.substring(then));
    }

    private static boolean onlyStatus(String body) {
        Matcher m = ASSERTION.matcher(body);
        boolean any = false;
        while (m.find()) {
            any = true;
            if (m.group(1) != null) return false;
        }
        return any;
    }

    private static List<String> tags(String annotations) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("@Tag\\s*\\(\\s*(?:value\\s*=\\s*)?\"([^\"]+)\"").matcher(annotations);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    private static List<String> groups(String testArgs) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\bgroups\\s*=\\s*(\\{[^}]*\\}|\"[^\"]*\")").matcher(testArgs);
        if (m.find()) {
            Matcher s = STRING.matcher(m.group(1));
            while (s.find()) out.add(s.group(1));
        }
        return out;
    }

    private static String disabled(String annotations, String testArgs) {
        Matcher d = Pattern.compile("@(Disabled|Ignore)\\b\\s*(\\(\\s*\"([^\"]*)\"\\s*\\))?").matcher(annotations);
        if (d.find()) return d.group(3) == null || d.group(3).isBlank() ? "sim, sem motivo" : "sim: " + cell(d.group(3));
        if (testArgs.matches("(?s).*\\benabled\\s*=\\s*false.*")) {
            return "sim, sem motivo";
        }
        return null;
    }

    private static String annotationArgs(String text, String annotation) {
        Matcher m = Pattern.compile("@(?:[\\w.]+\\.)?" + annotation + "\\b").matcher(text);
        if (!m.find()) return "";
        int open = skipSpaces(text, m.end());
        if (open >= text.length() || text.charAt(open) != '(') return "";
        int close = matching(text, open, '(', ')');
        return text.substring(open + 1, Math.min(close, text.length()));
    }

    /** Anotações entre o fim do método anterior e a assinatura deste. */
    private static String annotationRegion(String code, int annotationStart, int methodStart) {
        int from = Math.max(code.lastIndexOf('}', annotationStart), code.lastIndexOf(';', annotationStart));
        int brace = code.lastIndexOf('{', annotationStart);
        from = Math.max(from, brace);
        return code.substring(Math.max(0, from + 1), methodStart);
    }

    private static String argValue(String args, String key) {
        Matcher m = Pattern.compile("\\b" + key + "\\s*=\\s*\"([^\"]*)\"").matcher(args);
        return m.find() ? m.group(1) : null;
    }

    private static String firstString(String text) {
        Matcher m = STRING.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String firstPath(String args) {
        if (args == null) return "";
        Matcher m = MAPPING_PATH.matcher(args);
        return m.find() ? m.group(1) : "";
    }

    private static String joinPath(String prefix, String path) {
        String p = (prefix + (path.isEmpty() || path.startsWith("/") || prefix.endsWith("/") ? "" : "/") + path).replaceAll("/+", "/");
        return p.isEmpty() ? "/" : p;
    }

    // ------------------------------------------------------------------ utilitários

    /** Remove comentários, preservando strings, text blocks e as quebras de linha (para manter os números de linha). */
    static String stripComments(String src) {
        var out = new StringBuilder(src.length());
        int i = 0;
        while (i < src.length()) {
            char c = src.charAt(i);
            if (src.startsWith("\"\"\"", i)) {
                int end = src.indexOf("\"\"\"", i + 3);
                end = end < 0 ? src.length() : end + 3;
                out.append(src, i, end);
                i = end;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < src.length() && src.charAt(j) != c && src.charAt(j) != '\n') {
                    if (src.charAt(j) == '\\') j++;
                    j++;
                }
                int end = Math.min(j + 1, src.length());
                out.append(src, i, end);
                i = end;
            } else if (src.startsWith("//", i)) {
                int end = src.indexOf('\n', i);
                i = end < 0 ? src.length() : end;
            } else if (src.startsWith("/*", i)) {
                int end = src.indexOf("*/", i + 2);
                end = end < 0 ? src.length() : end + 2;
                for (int k = i; k < end; k++) if (src.charAt(k) == '\n') out.append('\n');
                i = end;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    /** Índice do fechamento que casa com a abertura em {@code open}, ignorando strings. */
    static int matching(String code, int open, char opening, char closing) {
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            char c = code.charAt(i);
            if (code.startsWith("\"\"\"", i)) {
                int end = code.indexOf("\"\"\"", i + 3);
                if (end < 0) return code.length() - 1;
                i = end + 2;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < code.length() && code.charAt(j) != c && code.charAt(j) != '\n') {
                    if (code.charAt(j) == '\\') j++;
                    j++;
                }
                i = j;
            } else if (c == opening) {
                depth++;
            } else if (c == closing && --depth == 0) {
                return i;
            }
        }
        return code.length() - 1;
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static int lineOf(String code, int index) {
        int line = 1;
        for (int i = 0; i < index && i < code.length(); i++) if (code.charAt(i) == '\n') line++;
        return line;
    }

    private static int count(Pattern p, String text) {
        Matcher m = p.matcher(text);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    private static List<Path> javaFiles(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                String unix = p.toString().replace('\\', '/');
                return !unix.contains("/build/") && !unix.contains("/target/") && !unix.contains("/.gradle/")
                        && !unix.contains("/.qa/");
            }).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    private static List<String> distinct(List<String> values) {
        return List.copyOf(new LinkedHashSet<>(values));
    }

    private static String join(List<String> values) {
        return values.isEmpty() ? "" : String.join(", ", values.stream().map(QaInventario::cell).toList());
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("\n", " ");
    }

    private static String label(Framework f) {
        return switch (f) {
            case JUNIT5 -> "JUnit 5";
            case JUNIT4 -> "JUnit 4";
            case TESTNG -> "TestNG";
            case DESCONHECIDO -> "não detectado";
        };
    }
}
