package qa.framework.tools.evidence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Gate do N-01 (ADR-0015, revisto nos ADRs 0018 e 0022): um teste ligado à história X só entra se houver um plano
 * aprovado que a cubra. Garante que o plano foi aprovado antes do código de teste.
 *
 * <p>Ligação com a história: {@code @Tag("X")} (T-19), ou {@code @QaEvidence(historia = "X")} nos testes antigos. Só
 * conta a tag que é uma chave de história inteira ({@code PAG-101}); tags como {@code defeito-PAG-9} ou a chave de um
 * caso do Zephyr ({@code PAG-T12}) não contam.
 *
 * <p>Planos aceitos, nesta ordem: {@code qa/historias/X.md}, {@code qa/historias/X/plano.md} (formato antigo) e
 * qualquer {@code qa/diagnosticos/*.md} que liste X em {@code historias:} (ADR-0020).
 *
 * <p>Aprovado (ADR-0022): {@code status: aprovado}. Com {@code aprovacao.modo: local}, também {@code aprovacao.por},
 * {@code aprovacao.data} e {@code aprovacao.versao} igual a {@code versao}. Planos sem {@code aprovacao.modo} (formato
 * do MR de plano do ADR-0015) valem só pelo status.
 *
 * <p>Por padrão o plano é lido no checkout atual, que no CI é a branch do MR (ADR-0022). Com {@code ref}, é lido
 * nessa ref (o comportamento do ADR-0015, para o time que mantém o MR de plano).
 */
public final class PlanGate {

    private static final List<Pattern> STORY = List.of(
            Pattern.compile("@Tag\\s*\\(\\s*(?:value\\s*=\\s*)?\"([A-Z][A-Z0-9]+-\\d+)\"\\s*\\)"),
            Pattern.compile("@QaEvidence\\s*\\([^)]*?historia\\s*=\\s*\"([A-Z][A-Z0-9]+-\\d+)\"", Pattern.DOTALL));
    private static final List<String> PLAN_FILES = List.of("%s.md", "%s/plano.md");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s*-\\s*(.+)$");

    /**
     * Resultado por história.
     *
     * @param status  o status do plano encontrado (null se não há plano)
     * @param problem o que falta no registro da aprovação, quando o status é aprovado (null se nada falta)
     * @param plan    o arquivo do plano, relativo a {@code qa/} (null se não há plano)
     */
    public record Result(String story, String status, String problem, String plan, Set<String> tests) {
        boolean approved() {
            return "aprovado".equals(status) && problem == null;
        }
    }

    private final Path storiesDir;
    private final Path diagnosticsDir;
    private final String ref;

    /**
     * @param storiesDir pasta {@code qa/historias} do componente; os diagnósticos são lidos em
     *                   {@code qa/diagnosticos}, ao lado dela
     * @param ref        ref git onde ler os planos (ex.: origin/main); null = ler o checkout atual
     */
    public PlanGate(Path storiesDir, String ref) {
        this.storiesDir = storiesDir;
        Path parent = storiesDir.toAbsolutePath().getParent();
        this.diagnosticsDir = parent == null ? storiesDir.resolveSibling("diagnosticos") : parent.resolve("diagnosticos");
        this.ref = ref;
    }

    public List<Result> check(List<Path> testFiles) {
        Map<String, Set<String>> testsByStory = new TreeMap<>();
        for (Path file : testFiles) {
            String source = read(file);
            for (Pattern story : STORY) {
                Matcher m = story.matcher(source);
                while (m.find()) {
                    testsByStory.computeIfAbsent(m.group(1), k -> new TreeSet<>()).add(file.getFileName().toString());
                }
            }
        }
        Map<String, String> diagnostics = testsByStory.isEmpty() ? Map.of() : diagnostics();
        var results = new ArrayList<Result>();
        testsByStory.forEach((story, tests) -> results.add(result(story, tests, diagnostics)));
        return results;
    }

    private Result result(String story, Set<String> tests, Map<String, String> diagnostics) {
        for (String name : PLAN_FILES) {
            String rel = name.formatted(story);
            String plan = ref == null ? readIfExists(storiesDir.resolve(rel)) : gitShow(storiesDir, rel);
            if (plan != null) {
                return evaluate(story, "historias/" + rel, plan, tests);
            }
        }
        // Diagnóstico de componente existente: o primeiro aprovado que lista a história; senão, o primeiro que a lista.
        Result found = null;
        for (var d : diagnostics.entrySet()) {
            Map<String, Object> front = frontMatter(d.getValue());
            if (!list(front.get("historias")).contains(story)) continue;
            Result r = evaluate(story, "diagnosticos/" + d.getKey(), d.getValue(), tests);
            if (r.approved()) return r;
            if (found == null) found = r;
        }
        return found != null ? found : new Result(story, null, null, null, tests);
    }

    private static Result evaluate(String story, String rel, String plan, Set<String> tests) {
        Map<String, Object> front = frontMatter(plan);
        String status = String.valueOf(front.getOrDefault("status", ""));
        return new Result(story, status, "aprovado".equals(status) ? approvalProblem(front) : null, rel, tests);
    }

    /** O que falta no bloco {@code aprovacao} de um plano aprovado localmente (ADR-0022); null se nada falta. */
    static String approvalProblem(Map<String, Object> front) {
        if (!front.containsKey("aprovacao.modo")) {
            return null; // formato do MR de plano (ADR-0015): vale o status
        }
        String mode = text(front.get("aprovacao.modo"));
        if (mode.isEmpty()) {
            return "aprovacao.modo vazio: a aprovação não foi registrada";
        }
        if (!"local".equals(mode)) {
            return null;
        }
        var missing = new ArrayList<String>();
        if (text(front.get("aprovacao.por")).isEmpty()) missing.add("aprovacao.por");
        if (text(front.get("aprovacao.data")).isEmpty()) missing.add("aprovacao.data");
        if (!missing.isEmpty()) {
            return "aprovação local sem " + String.join(" e ", missing);
        }
        String approved = text(front.get("aprovacao.versao"));
        String current = text(front.get("versao"));
        if (!approved.equals(current)) {
            return "o plano está na versão " + (current.isEmpty() ? "?" : current) + ", e a aprovação é da versão "
                    + (approved.isEmpty() ? "?" : approved) + ": aprove de novo";
        }
        return null;
    }

    /**
     * Frontmatter YAML simples: chaves de primeiro nível, um nível de mapa aninhado ({@code aprovacao.modo}) e listas
     * ({@code [A, B]} ou com hífen). Comentários {@code #} e aspas são removidos.
     */
    static Map<String, Object> frontMatter(String doc) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!doc.startsWith("---")) return out;
        int end = doc.indexOf("\n---", 3);
        if (end < 0) return out;
        String parent = null;
        String listKey = null;
        for (String raw : doc.substring(3, end).split("\\R")) {
            String line = stripComment(raw);
            if (line.isBlank()) continue;
            Matcher item = LIST_ITEM.matcher(line);
            if (listKey != null && item.matches()) {
                @SuppressWarnings("unchecked")
                List<String> values = (List<String>) out.computeIfAbsent(listKey, k -> new ArrayList<String>());
                values.add(unquote(item.group(1)));
                continue;
            }
            listKey = null;
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            boolean nested = Character.isWhitespace(line.charAt(0));
            String key = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            if (!nested) parent = null;
            String fullKey = nested && parent != null ? parent + "." + key : key;
            if (value.isEmpty()) {
                if (!nested) parent = key;
                listKey = fullKey;
            } else if (value.startsWith("[") && value.endsWith("]")) {
                var values = new ArrayList<String>();
                for (String v : value.substring(1, value.length() - 1).split(",")) {
                    if (!v.isBlank()) values.add(unquote(v.trim()));
                }
                out.put(fullKey, values);
            } else {
                out.put(fullKey, unquote(value));
            }
        }
        return out;
    }

    private static String stripComment(String line) {
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQuotes = !inQuotes;
            if (c == '#' && !inQuotes && (i == 0 || Character.isWhitespace(line.charAt(i - 1)))) {
                return line.substring(0, i).stripTrailing();
            }
        }
        return line.stripTrailing();
    }

    private static String unquote(String v) {
        String t = v.trim();
        if (t.length() >= 2 && (t.startsWith("\"") && t.endsWith("\"") || t.startsWith("'") && t.endsWith("'"))) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    private static String text(Object value) {
        return value instanceof String s ? s.trim() : "";
    }

    @SuppressWarnings("unchecked")
    private static List<String> list(Object value) {
        return value instanceof List<?> l ? (List<String>) l : List.of();
    }

    /** Diagnósticos ({@code qa/diagnosticos/*.md}, exceto o inventário), por nome de arquivo. */
    private Map<String, String> diagnostics() {
        Map<String, String> out = new TreeMap<>();
        if (ref != null) {
            String listing = git(diagnosticsDir.getParent(), "ls-tree", "--name-only", ref + ":./diagnosticos");
            if (listing == null) return out;
            for (String name : listing.split("\\R")) {
                if (name.endsWith(".md") && !name.equals("inventario.md")) {
                    String content = gitShow(diagnosticsDir.getParent(), "diagnosticos/" + name);
                    if (content != null) out.put(name, content);
                }
            }
            return out;
        }
        if (!Files.isDirectory(diagnosticsDir)) return out;
        try (Stream<Path> s = Files.list(diagnosticsDir)) {
            s.filter(p -> p.toString().endsWith(".md") && !p.getFileName().toString().equals("inventario.md"))
                    .forEach(p -> out.put(p.getFileName().toString(), read(p)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    private String gitShow(Path dir, String rel) {
        return Files.isDirectory(dir) ? git(dir, "show", ref + ":./" + rel) : null;
    }

    private static String git(Path dir, String... args) {
        if (dir == null || !Files.isDirectory(dir)) return null;
        var command = new ArrayList<String>(List.of("git", "-C", dir.toString()));
        command.addAll(List.of(args));
        try {
            Process p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return p.waitFor() == 0 ? out : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Arquivos .java de teste (fora de src/main) nos caminhos. */
    public static List<Path> testSources(List<Path> inputs) {
        var files = new ArrayList<Path>();
        for (Path input : inputs) {
            if (Files.isRegularFile(input)) {
                files.add(input);
                continue;
            }
            try (Stream<Path> s = Files.walk(input)) {
                s.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                    String unix = p.toString().replace('\\', '/');
                    return unix.contains("/src/") && !unix.contains("/src/main/") && !unix.contains("/build/");
                }).forEach(files::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return files.stream().sorted().toList();
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String readIfExists(Path file) {
        return Files.exists(file) ? read(file) : null;
    }
}
