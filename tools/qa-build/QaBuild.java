// Gerador de dist/ do qa-framework (ADR-0001, ADR-0003). Single-file, JDK 21, sem dependências.
//
//   java tools/qa-build/QaBuild.java              # gera dist/ a partir de framework/ e adapters/
//   java tools/qa-build/QaBuild.java --verificar  # CI do framework: falha se dist/ estiver desatualizado
//
// As duas formas falham se a API do qa-kit aparecer fora do pack qa-kit (regra D2 do ADR-0021): o núcleo, as
// skills, o conhecimento e os outros packs descrevem capacidades, não a API de uma biblioteca opcional.
//
// framework/ é a única pasta editada por humanos. dist/ é gerado, versionado e copiado pelo QaSync para os
// repositórios dos times. Estrutura gerada:
//
//   dist/VERSAO
//   dist/comum/nucleo/AGENTS.bloco.md          conteúdo do bloco gerenciado do AGENTS.md (todos os alvos)
//   dist/comum/local/{regras,excecoes}.md      modelos da camada N3 (o sync só cria se não existirem)
//   dist/comum/packs/<pack>.properties         dependências do pack (requer=)
//   dist/comum/kit/...                         kit como fonte (vai para .qa/kit)
//   dist/comum/bin/QaSync.java                 a própria CLI (vai para .qa/bin)
//   dist/comum/bin/QaInventario.java           inventário de testes sem IA (vai para .qa/bin, ADR-0020)
//   dist/<alvo>/adaptador.properties           o que o sync precisa saber do alvo (pasta de skills etc.)
//   dist/<alvo>/base/<caminho no repo>         regras do núcleo e skills
//   dist/<alvo>/packs/<pack>/<caminho no repo> regras do pack e referências do pack dentro das skills
//   dist/<alvo>/nucleo/*.md                    acréscimos do alvo ao bloco (ex.: CLAUDE.md, resumo de regras do Codex)
//
// Fim de linha: LF. A saída é determinística (ordem alfabética, sem data), então gerar duas vezes dá o mesmo resultado.

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class QaBuild {

    static final String BEGIN_PACKS = "<!-- qa-framework:referencias-de-packs -->";
    static final List<String> BINARY = List.of(".jar", ".png", ".jpg");
    /** ADR-0021, D2: símbolos da API do qa-kit que só o pack qa-kit pode citar. */
    static final Pattern KIT_API = Pattern.compile("@UsesInfra\\b|@IntegrationTest\\b|@FunctionalTest\\b|@RequiresDocker\\b"
            + "|\\bFalhaDeRede\\b|\\b\\w*EventStreamTestSupport\\b|\\bawaitOne\\b|\\bawaitAll\\b|\\bassertNone\\b|\\bInfraMode\\b"
            + "|qa\\.kit\\.|qa\\.framework\\.kit|\\bmutacaoAlterada\\b|qa\\.infra\\.mode|@QaEvidence\\b|\\bEvidenceRecorder\\b");
    /** Pastas de framework/ onde vale a D2. O kit, o build-logic, os perfis e o CI saem do repositório na etapa 3. */
    static final List<String> NEUTRAL_DIRS = List.of("nucleo", "skills", "conhecimento", "packs");
    static final String KIT_PACK = "packs/qa-kit/";

    final Path repo;
    final Path framework;
    final String version;
    /** caminho relativo a dist/ → conteúdo (String para texto, byte[] para binário). */
    final Map<String, Object> out = new TreeMap<>();

    QaBuild(Path repo) throws IOException {
        this.repo = repo;
        this.framework = repo.resolve("framework");
        this.version = read(framework.resolve("VERSAO")).strip();
    }

    public static void main(String[] args) throws Exception {
        Path repo = Path.of(".").toAbsolutePath().normalize();
        boolean verify = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--verificar" -> verify = true;
                case "--repo" -> repo = Path.of(args[++i]).toAbsolutePath().normalize();
                default -> {
                    System.err.println("uso: java tools/qa-build/QaBuild.java [--verificar] [--repo <raiz do framework-qa>]");
                    System.exit(2);
                }
            }
        }
        QaBuild build = new QaBuild(repo);
        build.render();
        Path dist = repo.resolve("dist");
        if (verify) {
            List<String> diff = build.diff(dist);
            if (diff.isEmpty()) {
                System.out.printf("dist/ atualizado (v%s, %d arquivos)%n", build.version, build.out.size());
            } else {
                System.out.println("dist/ DESATUALIZADO em relação a framework/ e adapters/. Rode: java tools/qa-build/QaBuild.java");
                diff.forEach(d -> System.out.println("  " + d));
                System.exit(1);
            }
        } else {
            build.write(dist);
            System.out.printf("dist/ gerado (v%s, alvos %s): %d arquivos%n", build.version, build.targets(), build.out.size());
        }
    }

    // ------------------------------------------------------------------ renderização

    void render() throws IOException {
        List<String> kitApi = kitApiOutsidePack(framework);
        if (!kitApi.isEmpty()) {
            throw new IllegalStateException("A API do qa-kit só pode aparecer em framework/" + KIT_PACK
                    + " (ADR-0021, D2). Descreva a capacidade, não a anotação:\n  " + String.join("\n  ", kitApi));
        }
        out.put("VERSAO", version + "\n");
        renderCommon();
        for (String target : targets()) {
            renderTarget(target, yamlFlat(read(repo.resolve("adapters").resolve(target).resolve("mapping.yaml"))));
        }
    }

    /** "caminho:linha: símbolo" de cada citação da API do qa-kit fora do pack qa-kit (D2). */
    static List<String> kitApiOutsidePack(Path framework) throws IOException {
        List<String> found = new ArrayList<>();
        for (String dir : NEUTRAL_DIRS) {
            Path base = framework.resolve(dir);
            if (!Files.isDirectory(base)) continue;
            for (Path file : walkAll(base)) {
                String rel = framework.relativize(file).toString().replace('\\', '/');
                if (rel.startsWith(KIT_PACK) || BINARY.stream().anyMatch(rel::endsWith)) continue;
                String[] lines = read(file).split("\n", -1);
                for (int i = 0; i < lines.length; i++) {
                    Matcher m = KIT_API.matcher(lines[i]);
                    while (m.find()) found.add(rel + ":" + (i + 1) + ": " + m.group());
                }
            }
        }
        return found;
    }

    List<String> targets() throws IOException {
        return listDirs(repo.resolve("adapters")).stream()
                .filter(d -> Files.exists(d.resolve("mapping.yaml")))
                .map(d -> d.getFileName().toString()).toList();
    }

    List<String> packs() throws IOException {
        return listDirs(framework.resolve("packs")).stream().map(d -> d.getFileName().toString()).toList();
    }

    String managed() {
        return "<!-- gerenciado pelo qa-framework v" + version + " — não edite; personalize em .qa/local/ -->";
    }

    void renderCommon() throws IOException {
        out.put("comum/nucleo/AGENTS.bloco.md", body(read(framework.resolve("nucleo/nucleo.md"))));
        out.put("comum/local/regras.md",
                "# Regras do repositório (camada N3)\n\nConvenções do time. Vencem os packs, mas não os inegociáveis do núcleo (ADR-0002).\n");
        out.put("comum/local/excecoes.md",
                "# Exceções aos inegociáveis\n\n| ID | Regra | Motivo | Escopo | Aprovador | Validade |\n|---|---|---|---|---|---|\n");
        for (String pack : packs()) {
            Map<String, Object> manifest = yamlFlat(read(framework.resolve("packs/" + pack + "/pack.yaml")));
            out.put("comum/packs/" + pack + ".properties", "# Gerado de framework/packs/" + pack + "/pack.yaml\n"
                    + "versao=" + manifest.getOrDefault("versao", version) + "\n"
                    + "requer=" + String.join(",", list(manifest, "requer")) + "\n");
        }
        Path kit = framework.resolve("kit");
        for (Path file : walk(kit)) {
            String rel = kit.relativize(file).toString().replace('\\', '/');
            out.put("comum/kit/" + rel, content(file));
        }
        // Perfis do init (F5.3): build-logic e catálogo gerenciados; esqueleto só criado na primeira vez
        Path buildLogic = framework.resolve("build-logic");
        for (Path file : walk(buildLogic)) {
            out.put("comum/build-logic/" + buildLogic.relativize(file).toString().replace('\\', '/'), content(file));
        }
        Path profiles = framework.resolve("perfis");
        for (Path file : walk(profiles)) {
            String rel = profiles.relativize(file).toString().replace('\\', '/');
            out.put(rel.equals("qa.versions.toml") ? "comum/qa.versions.toml" : "comum/perfis/" + rel, content(file));
        }
        out.put("comum/extras/hooks/bin/QaGuard.java", read(framework.resolve("extras/hooks/QaGuard.java")));
        Path sync = repo.resolve("tools/qa-sync/QaSync.java");
        if (Files.exists(sync)) {
            out.put("comum/bin/QaSync.java", read(sync));
        }
        Path inventario = repo.resolve("tools/qa-inventario/QaInventario.java");
        if (Files.exists(inventario)) {
            out.put("comum/bin/QaInventario.java", read(inventario)); // ADR-0020: vai para .qa/bin com a CLI
        }
    }

    void renderTarget(String target, Map<String, Object> mapping) throws IOException {
        String skillsDir = (String) mapping.get("skills.destino");
        String ruleFormat = (String) mapping.getOrDefault("regras.formato", "nenhum");
        String ruleDest = (String) mapping.getOrDefault("regras.destino", "");

        var adapter = new StringBuilder("# Gerado de adapters/" + target + "/mapping.yaml\n");
        adapter.append("alvo=").append(target).append('\n');
        adapter.append("skills.destino=").append(skillsDir).append('\n');
        adapter.append("skills.dispensavel-com=").append(String.join(",", list(mapping, "skills.dispensavel-com"))).append('\n');
        adapter.append("nucleo.limite-bytes=").append(mapping.getOrDefault("nucleo.limite-bytes", "")).append('\n');
        out.put(target + "/adaptador.properties", adapter.toString());

        if ("sim".equals(mapping.get("nucleo.claude-md"))) {
            out.put(target + "/nucleo/CLAUDE.bloco.md", "@AGENTS.md\n\nAs regras de QA estão no bloco do qa-framework em AGENTS.md (importado acima). "
                    + "As skills qa-* estão em " + skillsDir + "/ e as regras por caminho em .claude/rules/.\n");
        }

        // regras por caminho: núcleo em base/, packs em packs/<pack>/
        renderRules(target, "base", list(framework.resolve("nucleo/regras"), ".md"), ruleFormat, ruleDest);
        for (String pack : packs()) {
            renderRules(target, "packs/" + pack, packRules(pack), ruleFormat, ruleDest);
        }

        // skills: núcleo em base/, referências de pack em packs/<pack>/
        Map<String, Map<String, List<Path>>> packKnowledge = packKnowledgeBySkill();
        for (Path skill : listDirs(framework.resolve("skills"))) {
            String name = skill.getFileName().toString();
            String skillText = read(skill.resolve("SKILL.md"));
            Map<String, Object> fm = frontmatter(skillText);
            String prefix = target + "/base/" + skillsDir + "/" + name + "/";
            var installed = new StringBuilder(insertAfterFrontmatter(skillText, managed()));
            installed.append("\n## Referências instaladas\n\n");
            for (String ref : String.valueOf(fm.getOrDefault("metadata.references", "")).split(",")) {
                if (ref.isBlank()) continue;
                Path refPath = resolveReference(ref.trim());
                String refName = referenceName(refPath);
                out.put(prefix + "references/" + refName, read(refPath));
                installed.append("- `references/").append(refName).append("`\n");
            }
            for (Path ref : list(skill.resolve("references"), "")) {
                String refName = ref.getFileName().toString();
                out.put(prefix + "references/" + refName, read(ref));
                installed.append("- `references/").append(refName).append("`\n");
            }
            installed.append(BEGIN_PACKS).append('\n');
            out.put(prefix + "SKILL.md", installed.toString());
            for (Path asset : list(skill.resolve("assets"), "")) {
                out.put(prefix + "assets/" + asset.getFileName(), content(asset));
            }
            for (var byPack : packKnowledge.getOrDefault(name, Map.of()).entrySet()) {
                for (Path ref : byPack.getValue()) {
                    out.put(target + "/packs/" + byPack.getKey() + "/" + skillsDir + "/" + name + "/references/" + referenceName(ref), read(ref));
                }
            }
        }

        renderExtras(target, mapping);

        // Sem regras por caminho no alvo (Codex): um resumo de cada regra entra no bloco do AGENTS.md (ADR-0003, item 2)
        if ("nenhum".equals(ruleFormat)) {
            out.put(target + "/nucleo/AGENTS.resumo-de-regras.md", rulesSummary(list(framework.resolve("nucleo/regras"), ".md")));
            for (String pack : packs()) {
                List<Path> rules = packRules(pack);
                if (!rules.isEmpty()) {
                    out.put(target + "/packs/" + pack + "/nucleo/AGENTS.resumo-de-regras.md", rulesSummary(rules));
                }
            }
            checkLimit(target, mapping);
        }
    }

    /**
     * Extras opcionais (ADR-0003, item 5): o agent revisor só de leitura e o hook contra espera fixa em teste.
     * Saída em <alvo>/extras/agentes/, <alvo>/extras/hooks/ (gerenciado) ou <alvo>/extras/hooks-se-ausente/ (arquivo do
     * time: o sync só cria se não existir).
     */
    void renderExtras(String target, Map<String, Object> mapping) throws IOException {
        String agentFormat = (String) mapping.get("extras.agentes.formato");
        if (agentFormat != null) {
            for (Path agent : list(framework.resolve("extras/agentes"), ".md")) {
                String text = read(agent);
                Map<String, Object> fm = frontmatter(text);
                String id = (String) fm.get("id");
                String description = (String) fm.get("descricao");
                String body = body(text);
                String path = target + "/extras/agentes/" + ((String) mapping.get("extras.agentes.destino")).replace("{id}", id);
                out.put(path, switch (agentFormat) {
                    case "copilot-agent" -> "---\nname: " + id + "\ndescription: " + description
                            + "\ntools: ['read', 'search']\n---\n" + managed() + "\n\n" + body;
                    case "claude-agent" -> "---\nname: " + id + "\ndescription: " + description
                            + "\ntools: Read, Glob, Grep\n---\n" + managed() + "\n\n" + body;
                    case "codex-toml" -> "# gerenciado pelo qa-framework v" + version + " — não edite; personalize em .qa/local/\n"
                            + "name = \"" + id.replace('-', '_') + "\"\ndescription = \"" + description.replace("\"", "'") + "\"\n"
                            + "developer_instructions = \"\"\"\n" + body.replace("\"\"\"", "'''") + "\"\"\"\n";
                    default -> throw new IllegalArgumentException("adapters/" + target + ": formato de agent desconhecido: " + agentFormat);
                });
            }
        }
        String hookFormat = (String) mapping.get("extras.hooks.formato");
        if (hookFormat != null) {
            String guard = "java .qa/bin/QaGuard.java --formato " + target;
            String content = switch (hookFormat) {
                case "copilot-hooks" -> """
                        {
                          "version": 1,
                          "hooks": {
                            "preToolUse": [
                              { "type": "command", "command": "%s", "timeoutSec": 30 }
                            ]
                          }
                        }
                        """.formatted(guard);
                case "claude-settings" -> """
                        {
                          "hooks": {
                            "PreToolUse": [
                              {
                                "matcher": "Edit|Write|MultiEdit",
                                "hooks": [ { "type": "command", "command": "java \\"${CLAUDE_PROJECT_DIR}/.qa/bin/QaGuard.java\\" --formato claude", "timeout": 30 } ]
                              }
                            ]
                          }
                        }
                        """;
                case "codex-hooks" -> """
                        {
                          "hooks": {
                            "PreToolUse": [
                              {
                                "matcher": "apply_patch|Edit|Write",
                                "hooks": [ { "type": "command", "command": "%s", "timeout": 30 } ]
                              }
                            ]
                          }
                        }
                        """.formatted(guard);
                default -> throw new IllegalArgumentException("adapters/" + target + ": formato de hook desconhecido: " + hookFormat);
            };
            String section = "sim".equals(mapping.get("extras.hooks.gerenciado")) ? "hooks" : "hooks-se-ausente";
            out.put(target + "/extras/" + section + "/" + mapping.get("extras.hooks.destino"), content);
        }
    }

    void renderRules(String target, String section, List<Path> rules, String format, String dest) throws IOException {
        for (Path ruleFile : rules) {
            String text = read(ruleFile);
            Map<String, Object> fm = frontmatter(text);
            String id = (String) fm.get("id");
            String description = (String) fm.getOrDefault("descricao", id);
            List<String> paths = list(fm, "escopo.caminhos");
            String path = target + "/" + section + "/" + dest.replace("{id}", id);
            switch (format) {
                case "copilot-applyto" -> out.put(path, "---\nname: qa-" + id + "\ndescription: " + description
                        + "\napplyTo: \"" + String.join(",", paths) + "\"\n---\n" + managed() + "\n\n" + body(text));
                case "claude-paths" -> {
                    var yamlPaths = new StringBuilder();
                    paths.forEach(p -> yamlPaths.append("  - \"").append(p).append("\"\n"));
                    out.put(path, "---\npaths:\n" + yamlPaths + "---\n" + managed() + "\n\n" + body(text));
                }
                case "nenhum" -> { }
                default -> throw new IllegalArgumentException("adapters/" + target + ": formato de regra desconhecido: " + format);
            }
        }
    }

    /** As regras numeradas em negrito ("- **T-01 ...**") viram uma linha cada. */
    String rulesSummary(List<Path> rules) throws IOException {
        Pattern rule = Pattern.compile("^- \\*\\*([A-Z]+-\\d+ [^*]+)\\*\\*", Pattern.MULTILINE);
        var summary = new StringBuilder();
        for (Path ruleFile : rules) {
            String text = read(ruleFile);
            Map<String, Object> fm = frontmatter(text);
            summary.append("\n## Resumo das regras: ").append(fm.get("descricao")).append("\n\n");
            summary.append("Aplica-se a: ").append(String.join(", ", list(fm, "escopo.caminhos"))).append("\n\n");
            Matcher m = rule.matcher(body(text));
            while (m.find()) {
                summary.append("- ").append(m.group(1).strip().replaceAll("\\.$", "")).append('\n');
            }
        }
        return summary.toString().stripLeading();
    }

    void checkLimit(String target, Map<String, Object> mapping) {
        Object limit = mapping.get("nucleo.limite-bytes");
        if (limit == null) return;
        int max = Integer.parseInt(limit.toString());
        int size = 0;
        for (var e : out.entrySet()) {
            if (e.getKey().equals("comum/nucleo/AGENTS.bloco.md") || e.getKey().startsWith(target + "/") && e.getKey().contains("/nucleo/AGENTS.")) {
                size += ((String) e.getValue()).getBytes(StandardCharsets.UTF_8).length;
            }
        }
        // Metade do limite fica para o conteúdo do time (ADR-0003: o núcleo deixa espaço no orçamento).
        if (size > max / 2) {
            throw new IllegalStateException("adapters/" + target + ": o bloco do AGENTS.md teria " + size
                    + " bytes, acima da metade do limite do alvo (" + max + "). Reduza o núcleo ou o resumo das regras.");
        }
    }

    List<Path> packRules(String pack) throws IOException {
        Map<String, Object> manifest = yamlFlat(read(framework.resolve("packs/" + pack + "/pack.yaml")));
        List<Path> rules = new ArrayList<>();
        for (String rule : list(manifest, "regras")) {
            rules.add(framework.resolve("packs/" + pack).resolve(rule));
        }
        rules.addAll(list(framework.resolve("packs/" + pack + "/regras"), ".md"));
        return rules;
    }

    /** skill → pack → arquivos de conhecimento do pack que a skill recebe. */
    Map<String, Map<String, List<Path>>> packKnowledgeBySkill() throws IOException {
        Map<String, Map<String, List<Path>>> bySkill = new TreeMap<>();
        for (String pack : packs()) {
            Path packDir = framework.resolve("packs/" + pack);
            Map<String, Object> manifest = yamlFlat(read(packDir.resolve("pack.yaml")));
            for (String skill : list(manifest, "skills")) {
                for (String file : list(manifest, "conhecimento")) {
                    bySkill.computeIfAbsent(skill, k -> new TreeMap<>()).computeIfAbsent(pack, k -> new ArrayList<>()).add(packDir.resolve(file));
                }
            }
        }
        return bySkill;
    }

    Path resolveReference(String ref) {
        Path inKnowledge = framework.resolve("conhecimento").resolve(ref);
        Path path = Files.exists(inKnowledge) ? inKnowledge : framework.resolve(ref);
        if (!Files.exists(path)) {
            throw new IllegalStateException("referência inexistente: " + ref);
        }
        return path;
    }

    String referenceName(Path ref) {
        Path rel = framework.relativize(ref);
        if (rel.startsWith("packs")) {
            return "pack-" + rel.getName(1) + "-" + rel.getFileName();
        }
        if (rel.startsWith("kit")) {
            return "kit-" + rel.getFileName().toString().toLowerCase(Locale.ROOT);
        }
        return rel.getFileName().toString();
    }

    // ------------------------------------------------------------------ escrita e verificação

    void write(Path dist) throws IOException {
        if (Files.exists(dist)) {
            for (Path old : walkAll(dist)) {
                String rel = dist.relativize(old).toString().replace('\\', '/');
                if (!out.containsKey(rel)) Files.delete(old);
            }
            deleteEmptyDirs(dist);
        }
        for (var e : out.entrySet()) {
            Path file = dist.resolve(e.getKey());
            Files.createDirectories(file.getParent());
            if (e.getValue() instanceof byte[] bytes) {
                Files.write(file, bytes);
            } else {
                Files.writeString(file, (String) e.getValue(), StandardCharsets.UTF_8);
            }
        }
    }

    List<String> diff(Path dist) throws IOException {
        List<String> diff = new ArrayList<>();
        for (var e : out.entrySet()) {
            Path file = dist.resolve(e.getKey());
            if (!Files.exists(file)) {
                diff.add("falta:      " + e.getKey());
            } else if (!same(e.getValue(), file)) {
                diff.add("diferente:  " + e.getKey());
            }
        }
        if (Files.exists(dist)) {
            for (Path file : walkAll(dist)) {
                String rel = dist.relativize(file).toString().replace('\\', '/');
                if (!out.containsKey(rel)) diff.add("sobrando:   " + rel);
            }
        }
        return diff;
    }

    static boolean same(Object expected, Path file) throws IOException {
        if (expected instanceof byte[] bytes) {
            return Arrays.equals(bytes, Files.readAllBytes(file));
        }
        return expected.equals(read(file));
    }

    // ------------------------------------------------------------------ utilitários

    static Object content(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return BINARY.stream().anyMatch(name::endsWith) ? Files.readAllBytes(file) : read(file);
    }

    static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Arquivos do kit, sem saídas de build. */
    static List<Path> walk(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> {
                        String rel = dir.relativize(p).toString().replace('\\', '/');
                        return !rel.matches("(.*/)?(build|\\.gradle|out|\\.idea|\\.kotlin)/.*");
                    })
                    .sorted().toList();
        }
    }

    static List<Path> walkAll(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).sorted().toList();
        }
    }

    static void deleteEmptyDirs(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).filter(Files::isDirectory).forEach(d -> {
                try (Stream<Path> children = Files.list(d)) {
                    if (children.findAny().isEmpty() && !d.equals(dir)) Files.delete(d);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
    }

    static List<Path> list(Path dir, String suffix) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(suffix)).sorted().toList();
        }
    }

    static List<Path> listDirs(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isDirectory).sorted().toList();
        }
    }

    @SuppressWarnings("unchecked")
    static List<String> list(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof List<?> l ? (List<String>) l : List.of();
    }

    static String body(String text) {
        if (!text.startsWith("---\n")) return text;
        int end = text.indexOf("\n---\n", 4);
        return text.substring(end + 5).strip() + "\n";
    }

    static String insertAfterFrontmatter(String text, String line) {
        int end = text.indexOf("\n---\n", 4);
        return text.substring(0, end + 5) + line + "\n" + text.substring(end + 5);
    }

    static Map<String, Object> frontmatter(String text) {
        int end = text.indexOf("\n---\n", 4);
        return yamlFlat(text.substring(4, end + 1));
    }

    /**
     * YAML mínimo, suficiente para os frontmatters, pack.yaml e mapping.yaml: "chave: valor", "chave: [a, b]",
     * mapas aninhados por indentação (chaves achatadas com ".") e listas "- item".
     */
    static Map<String, Object> yamlFlat(String yaml) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<String> stack = new ArrayList<>();
        List<Integer> indents = new ArrayList<>();
        String listKey = null;
        for (String raw : yaml.split("\n")) {
            String noComment = raw.replaceAll("\\s+#.*$", "");
            if (noComment.isBlank() || noComment.trim().startsWith("#")) continue;
            int indent = noComment.length() - noComment.stripLeading().length();
            String line = noComment.trim();
            if (line.startsWith("- ")) {
                if (listKey != null) {
                    @SuppressWarnings("unchecked") List<String> l = (List<String>) out.computeIfAbsent(listKey, k -> new ArrayList<String>());
                    l.add(unquote(line.substring(2).trim()));
                }
                continue;
            }
            while (!indents.isEmpty() && indents.getLast() >= indent) {
                indents.removeLast();
                stack.removeLast();
            }
            int colon = line.indexOf(':');
            String key = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            List<String> full = new ArrayList<>(stack);
            full.add(key);
            String fullKey = String.join(".", full);
            if (value.isEmpty()) {
                stack.add(key);
                indents.add(indent);
                listKey = fullKey;
            } else if (value.startsWith("[") && value.endsWith("]")) {
                List<String> items = new ArrayList<>();
                for (String item : value.substring(1, value.length() - 1).split(",")) {
                    if (!item.isBlank()) items.add(unquote(item.trim()));
                }
                out.put(fullKey, items);
                listKey = null;
            } else {
                out.put(fullKey, unquote(value));
                listKey = null;
            }
        }
        return out;
    }

    static String unquote(String s) {
        return (s.length() >= 2 && (s.startsWith("\"") && s.endsWith("\"") || s.startsWith("'") && s.endsWith("'")))
                ? s.substring(1, s.length() - 1) : s;
    }
}
