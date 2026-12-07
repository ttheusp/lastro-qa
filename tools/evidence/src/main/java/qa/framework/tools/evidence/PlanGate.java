package qa.framework.tools.evidence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Gate do ADR-0015 (revisto no ADR-0018): um teste ligado à história X só entra se o plano dela existir com
 * {@code status: aprovado} (na branch de destino do MR, quando {@code --ref} é informado). Garante N-01: o plano é
 * aprovado antes do código de teste.
 *
 * <p>Ligação com a história: {@code @Tag("X")} (T-19), ou {@code @QaEvidence(historia = "X")} nos testes antigos. Só
 * conta a tag que é uma chave de história inteira ({@code PAG-101}); tags como {@code defeito-PAG-9} ou a chave de um
 * caso do Zephyr ({@code PAG-T12}) não contam. Plano: {@code qa/historias/X.md}, ou {@code qa/historias/X/plano.md}
 * no formato antigo.
 */
public final class PlanGate {

    private static final List<Pattern> STORY = List.of(
            Pattern.compile("@Tag\\s*\\(\\s*(?:value\\s*=\\s*)?\"([A-Z][A-Z0-9]+-\\d+)\"\\s*\\)"),
            Pattern.compile("@QaEvidence\\s*\\([^)]*?historia\\s*=\\s*\"([A-Z][A-Z0-9]+-\\d+)\"", Pattern.DOTALL));
    private static final List<String> PLAN_FILES = List.of("%s.md", "%s/plano.md");
    private static final Pattern STATUS = Pattern.compile("^status:\\s*([\\w-]+)", Pattern.MULTILINE);

    /** Resultado por história: o status encontrado (ou null se não há plano) e os testes que a citam. */
    public record Result(String story, String status, Set<String> tests) {
        boolean approved() {
            return "aprovado".equals(status);
        }
    }

    private final Path qaDir;
    private final String ref;

    /**
     * @param qaDir pasta {@code qa/historias} do componente
     * @param ref   ref git da branch de destino (ex.: origin/main); null = ler o arquivo do checkout atual
     */
    public PlanGate(Path qaDir, String ref) {
        this.qaDir = qaDir;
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
        var results = new ArrayList<Result>();
        testsByStory.forEach((story, tests) -> results.add(new Result(story, status(story), tests)));
        return results;
    }

    private String status(String story) {
        String plan = null;
        for (String name : PLAN_FILES) {
            String rel = name.formatted(story);
            plan = ref == null ? readIfExists(qaDir.resolve(rel)) : gitShow(rel);
            if (plan != null) break;
        }
        if (plan == null) return null;
        String front = plan.startsWith("---") ? plan.substring(0, Math.max(3, plan.indexOf("\n---", 3))) : "";
        Matcher m = STATUS.matcher(front);
        return m.find() ? m.group(1) : "";
    }

    private String gitShow(String rel) {
        if (!Files.isDirectory(qaDir)) {
            return null;
        }
        try {
            Process p = new ProcessBuilder("git", "-C", qaDir.toString(), "show", ref + ":./" + rel)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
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
