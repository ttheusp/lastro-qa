package qa.framework.tools.contracts;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Comandos {@code compat} e {@code compat-arquivos} (ADR-0008, item 5). No CI do produtor, o job compara os contratos
 * do MR com os da última tag: {@code compat --ref ultima-tag contracts/}.
 */
final class ContractCompatCli {

    static final String LAST_TAG = "ultima-tag";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final YAMLMapper YAML = YAMLMapper.builder().build();

    private ContractCompatCli() { }

    static int run(List<String> args) {
        List<ContractCompat.Finding> findings;
        if (args.get(0).equals("compat-arquivos")) {
            Path old = Path.of(args.get(1));
            Path neu = Path.of(args.get(2));
            findings = ContractCompat.compare(neu.getFileName().toString(), parse(old.toString(), read(old)), parse(neu.toString(), read(neu)));
        } else {
            int refIndex = args.indexOf("--ref");
            if (refIndex < 0 || args.size() < refIndex + 3) {
                System.err.println("uso: compat --ref <ref|ultima-tag> <arquivo|pasta>...");
                return 2;
            }
            String ref = args.get(refIndex + 1);
            var paths = new ArrayList<Path>();
            for (int i = 1; i < args.size(); i++) {
                if (i != refIndex && i != refIndex + 1) {
                    paths.add(Path.of(args.get(i)).toAbsolutePath().normalize());
                }
            }
            findings = new ArrayList<>();
            for (Path path : paths) {
                Path top = Path.of(git(Files.isDirectory(path) ? path : path.getParent(), "rev-parse", "--show-toplevel").strip());
                String resolved = ref.equals(LAST_TAG) ? lastTag(top) : ref;
                if (resolved == null) {
                    System.out.println("Sem tag no repositório: nada a comparar (primeira versão dos contratos).");
                    return 0;
                }
                System.out.println("Comparando " + top.relativize(path) + " com " + resolved);
                findings.addAll(compareWithRef(top, path, resolved));
            }
        }
        findings.forEach(System.out::println);
        long errors = findings.stream().filter(ContractCompat.Finding::error).count();
        System.out.println(errors == 0 ? "OK: nenhuma quebra de compatibilidade (" + findings.size() + " aviso(s))"
                : errors + " quebra(s) de compatibilidade: publique um v<N> novo ou aumente a MAJOR do contrato (ADR-0008)");
        return errors == 0 ? 0 : 1;
    }

    static List<ContractCompat.Finding> compareWithRef(Path top, Path path, String ref) {
        String rel = top.relativize(path).toString().replace('\\', '/');
        var files = new TreeSet<String>();
        for (String line : git(top, "ls-tree", "-r", "--name-only", ref, "--", rel.isEmpty() ? "." : rel).split("\n")) {
            if (isContractFile(line)) {
                files.add(line.strip());
            }
        }
        var inRef = new TreeSet<>(files);
        if (Files.isDirectory(path)) {
            try (Stream<Path> walk = Files.walk(path)) {
                walk.filter(Files::isRegularFile).map(f -> top.relativize(f).toString().replace('\\', '/'))
                        .filter(ContractCompatCli::isContractFile).forEach(files::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        } else if (Files.exists(path)) {
            files.add(rel);
        }
        var findings = new ArrayList<ContractCompat.Finding>();
        for (String file : files) {
            Path current = top.resolve(file);
            boolean existsNow = Files.exists(current);
            if (!inRef.contains(file)) {
                System.out.println("novo   " + file + " (sem versão anterior)");
                continue;
            }
            JsonNode old = parse(file, git(top, "show", ref + ":" + file));
            if (!isContract(old)) {
                continue;
            }
            if (!existsNow) {
                findings.add(ContractCompat.removed(file));
                continue;
            }
            findings.addAll(ContractCompat.compare(file, old, parse(file, read(current))));
        }
        return findings;
    }

    static boolean isContractFile(String file) {
        String f = file.strip();
        return !f.contains("/build/") && (f.endsWith(".json") || f.endsWith(".yaml") || f.endsWith(".yml"));
    }

    static boolean isContract(JsonNode node) {
        return node.has("openapi") || node.has("$schema") || node.has("properties");
    }

    private static String lastTag(Path top) {
        try {
            return git(top, "describe", "--tags", "--abbrev=0").strip();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    private static JsonNode parse(String name, String content) {
        return name.endsWith(".json") ? JSON.readTree(content) : YAML.readTree(content);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String git(Path dir, String... args) {
        var command = new ArrayList<String>(List.of("git", "-C", dir.toString()));
        command.addAll(List.of(args));
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(false).start();
            String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            String err = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) {
                throw new IllegalStateException("git " + String.join(" ", args) + " falhou: " + err.strip());
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
