// CLI de sincronização do qa-framework (ADR-0004, ADR-0005). Single-file, JDK 21, sem dependências.
// Nos repositórios dos times, ela fica em .qa/bin/QaSync.java e roda da raiz do repositório:
//
//   java .qa/bin/QaSync.java init   --fonte <url git | pasta> --versao 1.0.0 --alvos copilot,claude --packs java-spring,kafka
//                                   [--fonte-interna <url | pasta> --versao-interna 1.0.0] [--extras agentes,hooks]
//                                   [--sem-kit] [--forcar]
//                                   [--perfil api|projeto-de-teste --componente nome --pacote br.com.x]   # repositório novo
//   java .qa/bin/QaSync.java update [--para 1.1.0] [--forcar]   # aplica a versão do manifesto (ou a nova) e lista o que mudou
//   java .qa/bin/QaSync.java check                              # CI: falha com drift; avisa quando há versão mais nova
//   java .qa/bin/QaSync.java diff   [--para 1.1.0]              # o que mudaria, sem gravar
//
// Opção comum: --repo <pasta> (padrão: a pasta atual).
//
// A fonte é o repositório do framework: o sync lê dist/ dele. Com uma URL git, faz
// "git clone --depth 1 --branch v<versão>" usando as credenciais que o dev já tem. Com uma pasta local, usa a pasta
// (precisa estar na versão pedida).
//
// Proteções:
//   - .qa/local/ (camada N3) nunca é tocada depois de criada;
//   - em AGENTS.md, CLAUDE.md e .github/copilot-instructions.md, só o bloco entre os marcadores é reescrito;
//   - arquivo gerenciado alterado à mão, ou arquivo do time no caminho de um arquivo gerenciado: o sync recusa e
//     lista os conflitos, sem gravar nada (--forcar aceita);
//   - o overlay interno adiciona packs e arquivos e pode especializar um pack (N2), mas não altera o núcleo (N1).

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class QaSync {

    static final String BEGIN = "<!-- qa-framework:begin -->";
    static final String END = "<!-- qa-framework:end -->";
    static final String PACKS_PLACEHOLDER = "<!-- qa-framework:referencias-de-packs -->";
    static final String MANIFEST = ".qa/qa-framework.properties";
    static final String LOCK = ".qa/qa-framework.lock";
    static final String BLOCK_SUFFIX = "#bloco";
    static final List<String> BINARY = List.of(".jar", ".png", ".jpg");
    /** Arquivos compartilhados com o time: o sync só gerencia o bloco entre os marcadores. */
    static final Set<String> SHARED = Set.of("AGENTS.md", "CLAUDE.md", ".github/copilot-instructions.md");

    final PrintStream out;
    final Path repo;

    QaSync(Path repo, PrintStream out) {
        this.repo = repo;
        this.out = out;
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out));
    }

    /** Ponto de entrada testável: devolve o código de saída. */
    static int run(String[] args, PrintStream out) {
        if (args.length == 0) {
            out.println("uso: java .qa/bin/QaSync.java <init|update|check|diff> [opções]  (veja o cabeçalho do arquivo)");
            return 2;
        }
        Map<String, String> opts = new LinkedHashMap<>();
        for (int i = 1; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                out.println("argumento inesperado: " + a);
                return 2;
            }
            String key = a.substring(2);
            boolean flag = key.equals("forcar") || key.equals("sem-kit");
            opts.put(key, flag ? "sim" : (i + 1 < args.length ? args[++i] : ""));
        }
        Path repo = Path.of(opts.getOrDefault("repo", ".")).toAbsolutePath().normalize();
        try {
            QaSync sync = new QaSync(repo, out);
            return switch (args[0]) {
                case "init" -> sync.init(opts);
                case "update" -> sync.update(opts, true);
                case "diff" -> sync.update(opts, false);
                case "check" -> sync.check();
                default -> {
                    out.println("comando desconhecido: " + args[0]);
                    yield 2;
                }
            };
        } catch (SyncException e) {
            out.println("ERRO: " + e.getMessage());
            return 1;
        } catch (IOException e) {
            out.println("ERRO de E/S: " + e.getMessage());
            return 1;
        }
    }

    static final class SyncException extends RuntimeException {
        SyncException(String message) {
            super(message);
        }
    }

    // ================================================================== comandos

    int init(Map<String, String> opts) throws IOException {
        if (Files.exists(repo.resolve(MANIFEST))) {
            throw new SyncException(MANIFEST + " já existe. Use update.");
        }
        Manifest m = new Manifest();
        m.version = require(opts, "versao");
        m.source = require(opts, "fonte");
        m.internalSource = opts.getOrDefault("fonte-interna", "");
        m.internalVersion = opts.getOrDefault("versao-interna", "");
        m.targets = split(opts.getOrDefault("alvos", "copilot"));
        m.packs = split(opts.getOrDefault("packs", ""));
        m.kit = !opts.containsKey("sem-kit");
        m.copilotInstructions = opts.getOrDefault("copilot-instrucoes", "agents-md");
        m.extras = split(opts.getOrDefault("extras", "agentes"));
        m.profile = opts.getOrDefault("perfil", "");
        if (!m.profile.isBlank()) {
            m.component = require(opts, "componente");
            m.javaPackage = require(opts, "pacote");
            if (!m.component.matches("[a-z][a-z0-9-]*")) throw new SyncException("--componente em kebab-case minúsculo: " + m.component);
            if (!m.javaPackage.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*")) throw new SyncException("--pacote inválido: " + m.javaPackage);
            if (!m.kit) throw new SyncException("o perfil precisa do kit (não use --sem-kit)");
            m.createSkeleton = true;
        }
        Plan plan = plan(m);
        plan.warnings.forEach(w -> out.println("AVISO: " + w));
        int code = apply(plan, Lock.empty(), opts.containsKey("forcar"), true);
        if (code == 0) {
            writeText(repo.resolve(MANIFEST), m.render());
            out.printf("qa-framework %s instalado (alvos %s, packs %s): %d arquivos gerenciados%n",
                    m.version, m.targets, m.packs, plan.files.size() + plan.blocks.size());
        }
        return code;
    }

    int update(Map<String, String> opts, boolean write) throws IOException {
        Manifest m = Manifest.read(repo.resolve(MANIFEST));
        String from = m.version;
        if (opts.containsKey("para")) m.version = opts.get("para");
        Plan plan = plan(m);
        Lock lock = Lock.read(repo.resolve(LOCK));
        int code = apply(plan, lock, opts.containsKey("forcar"), write);
        if (code == 0 && write) {
            writeText(repo.resolve(MANIFEST), m.render());
            out.printf("qa-framework %s -> %s aplicado.%n", from, m.version);
        }
        return code;
    }

    int check() throws IOException {
        Manifest m = Manifest.read(repo.resolve(MANIFEST));
        Lock lock = Lock.read(repo.resolve(LOCK));
        List<String> problems = new ArrayList<>();
        if (!m.version.equals(lock.version)) {
            problems.add("o manifesto pede v" + m.version + ", mas o lock é da v" + lock.version + ": rode update");
        }
        Plan plan = plan(m);
        Map<String, String> expected = plan.hashes();
        for (var e : expected.entrySet()) {
            String actual = currentHash(e.getKey());
            if (actual == null) {
                problems.add("falta:      " + e.getKey());
            } else if (!actual.equals(e.getValue())) {
                problems.add("alterado:   " + e.getKey() + (lock.hashes.containsKey(e.getKey()) && !actual.equals(lock.hashes.get(e.getKey()))
                        ? " (editado à mão: personalize em .qa/local/)" : ""));
            }
        }
        for (String old : lock.hashes.keySet()) {
            if (!expected.containsKey(old) && currentHash(old) != null) {
                problems.add("sobrando:   " + old + " (não faz mais parte da versão; rode update)");
            }
        }
        plan.warnings.forEach(w -> out.println("AVISO: " + w));
        newerVersion(m).ifPresent(v -> out.println("AVISO: existe a versão " + v + " do qa-framework (a atual é " + m.version + "). Rode update --para " + v + "."));
        if (problems.isEmpty()) {
            out.printf("qa-framework %s sem drift (%d arquivos gerenciados).%n", m.version, expected.size());
            return 0;
        }
        out.println("qa-framework com drift:");
        problems.forEach(p -> out.println("  " + p));
        return 1;
    }

    // ================================================================== plano (o que a versão pede)

    static final class Plan {
        final Map<String, Object> files = new TreeMap<>();     // caminho → String | byte[]
        final Map<String, String> blocks = new TreeMap<>();    // arquivo compartilhado → conteúdo do bloco
        final Map<String, Object> createIfAbsent = new TreeMap<>();
        final List<String> warnings = new ArrayList<>();
        String version;

        Map<String, String> hashes() {
            Map<String, String> h = new TreeMap<>();
            files.forEach((k, v) -> h.put(k, hash(v)));
            blocks.forEach((k, v) -> h.put(k + BLOCK_SUFFIX, hash(v)));
            return h;
        }
    }

    Plan plan(Manifest m) throws IOException {
        Version.parse(m.version);   // recusa "v1.0.0" e outros formatos antes de clonar (ADR-0024)
        if (!m.internalVersion.isBlank()) Version.parse(m.internalVersion);
        Source pub = Source.open(m.source, m.version, repo, out);
        Source internal = m.internalSource.isBlank() ? null : Source.open(m.internalSource, m.internalVersion, repo, out);
        try {
            return plan(m, pub.dist, internal == null ? null : internal.dist);
        } finally {
            pub.close();
            if (internal != null) internal.close();
        }
    }

    Plan plan(Manifest m, Path pub, Path internal) throws IOException {
        Plan plan = new Plan();
        plan.version = m.version;
        String distVersion = readText(pub.resolve("VERSAO")).strip();
        if (!distVersion.equals(m.version)) {
            throw new SyncException("a fonte " + m.source + " está na versão " + distVersion + ", e o manifesto pede " + m.version);
        }
        if (internal != null) {
            String internalVersion = readText(internal.resolve("VERSAO")).strip();
            if (!m.internalVersion.isBlank() && !internalVersion.equals(m.internalVersion)) {
                throw new SyncException("a fonte interna está na versão " + internalVersion + ", e o manifesto pede " + m.internalVersion);
            }
            checkOverlayCompatibility(internal, m.version);
        }

        // alvos e packs
        for (String target : m.targets) {
            if (!Files.exists(pub.resolve(target).resolve("adaptador.properties"))) {
                throw new SyncException("alvo desconhecido: " + target + " (a versão " + m.version + " tem: " + knownTargets(pub) + ")");
            }
        }
        List<String> missing = new ArrayList<>();
        for (String pack : m.packs) {
            Path props = packProps(pub, internal, pack);
            if (props == null) throw new SyncException("pack desconhecido: " + pack);
            for (String required : split(loadProps(props).getProperty("requer", ""))) {
                if (!m.packs.contains(required)) missing.add(pack + " requer " + required);
            }
        }
        if (!missing.isEmpty()) throw new SyncException("packs incompletos no manifesto: " + String.join("; ", missing));

        Map<String, String> origin = new TreeMap<>(); // caminho → N1 | N2:<pack> | kit
        for (String target : m.targets) {
            Properties adapter = loadProps(pub.resolve(target).resolve("adaptador.properties"));
            String skillsDir = adapter.getProperty("skills.destino");
            boolean skipSkills = split(adapter.getProperty("skills.dispensavel-com", "")).stream().anyMatch(m.targets::contains);
            addTree(plan, origin, pub.resolve(target).resolve("base"), "N1", skipSkills ? skillsDir : null);
            for (String pack : m.packs) {
                addTree(plan, origin, pub.resolve(target).resolve("packs").resolve(pack), "N2:" + pack, skipSkills ? skillsDir : null);
            }
            if (internal != null) {
                for (String pack : m.packs) {
                    Path dir = internal.resolve(target).resolve("packs").resolve(pack);
                    for (var e : tree(dir, skipSkills ? skillsDir : null).entrySet()) {
                        String previous = origin.get(e.getKey());
                        if (previous != null && !previous.startsWith("N2:")) {
                            throw new SyncException("o overlay interno não pode alterar o núcleo (N1): " + e.getKey());
                        }
                        plan.files.put(e.getKey(), e.getValue());
                        origin.put(e.getKey(), "N2:" + pack + " (interno)");
                    }
                }
                if (Files.isDirectory(internal.resolve(target).resolve("base"))) {
                    throw new SyncException("o overlay interno não pode ter " + target + "/base: ele só adiciona packs (ADR-0005)");
                }
            }
        }
        fillPackReferences(plan);

        // blocos dos arquivos compartilhados
        var agents = new StringBuilder(readText(pub.resolve("comum/nucleo/AGENTS.bloco.md")).strip());
        Set<String> extras = new LinkedHashSet<>();
        for (String target : m.targets) {
            extras.addAll(blockExtras(pub.resolve(target).resolve("nucleo")));
            for (String pack : m.packs) {
                extras.addAll(blockExtras(pub.resolve(target).resolve("packs").resolve(pack).resolve("nucleo")));
                if (internal != null) extras.addAll(blockExtras(internal.resolve(target).resolve("packs").resolve(pack).resolve("nucleo")));
            }
        }
        extras.forEach(x -> agents.append("\n\n").append(x.strip()));
        String managed = "<!-- gerenciado pelo qa-framework v" + m.version + " — não edite dentro do bloco; personalize em .qa/local/ -->";
        plan.blocks.put("AGENTS.md", managed + "\n\n" + agents + "\n");
        if (m.targets.contains("claude")) {
            plan.blocks.put("CLAUDE.md", managed + "\n\n" + readText(pub.resolve("claude/nucleo/CLAUDE.bloco.md")).strip() + "\n");
        }
        if (m.targets.contains("copilot") && "copilot-instructions".equals(m.copilotInstructions)) {
            plan.blocks.put(".github/copilot-instructions.md", plan.blocks.get("AGENTS.md"));
        }
        for (String target : m.targets) {
            String limit = loadProps(pub.resolve(target).resolve("adaptador.properties")).getProperty("nucleo.limite-bytes", "");
            if (!limit.isBlank()) {
                Path agentsFile = repo.resolve("AGENTS.md");
                String team = Files.exists(agentsFile) ? withoutBlock(readText(agentsFile)) : "";
                int size = (team + plan.blocks.get("AGENTS.md")).getBytes(StandardCharsets.UTF_8).length;
                if (size > Integer.parseInt(limit)) {
                    plan.warnings.add("AGENTS.md teria " + size + " bytes; o alvo " + target + " lê só " + limit + ". O que passar do limite é ignorado por ele.");
                }
            }
        }

        // extras opcionais (ADR-0003, item 5): agentes e hooks
        for (String extra : m.extras) {
            if (!List.of("agentes", "hooks").contains(extra)) throw new SyncException("extra desconhecido: " + extra + " (use agentes, hooks)");
            for (String target : m.targets) {
                addTree(plan, origin, pub.resolve(target).resolve("extras").resolve(extra), "extra", null);
            }
        }
        if (m.extras.contains("hooks")) {
            addTree(plan, origin, pub.resolve("comum/extras/hooks"), "extra", null, ".qa/");
            for (String target : m.targets) {
                for (var e : tree(pub.resolve(target).resolve("extras/hooks-se-ausente"), null).entrySet()) {
                    Path existing = repo.resolve(e.getKey());
                    if (!Files.exists(existing)) {
                        plan.createIfAbsent.put(e.getKey(), e.getValue());
                    } else if (!readText(existing).contains("QaGuard")) {
                        plan.warnings.add(e.getKey() + " é do time e não chama o guarda do qa-framework. Para ligar o hook, acrescente:\n"
                                +((String) e.getValue()).strip());
                    }
                }
            }
        }

        // comum: kit, a própria CLI, as ferramentas de arquivo único (ex.: QaInventario, ADR-0020) e os modelos da N3
        if (m.kit) addTree(plan, origin, pub.resolve("comum/kit"), "kit", null, ".qa/kit/");
        for (Path tool : list(pub.resolve("comum/bin"))) {
            if (tool.getFileName().toString().endsWith(".java")) {
                plan.files.put(".qa/bin/" + tool.getFileName(), readText(tool));
            }
        }
        for (Path local : list(pub.resolve("comum/local"))) {
            plan.createIfAbsent.put(".qa/local/" + local.getFileName(), readText(local));
        }

        // perfil (F5.3): build-logic e catálogo de versões gerenciados; o esqueleto só é criado no init
        if (!m.profile.isBlank()) {
            Path profileDir = pub.resolve("comum/perfis").resolve(m.profile);
            if (!Files.isDirectory(profileDir)) throw new SyncException("perfil desconhecido: " + m.profile + " (use api ou projeto-de-teste)");
            addTree(plan, origin, pub.resolve("comum/build-logic"), "perfil", null, ".qa/build-logic/");
            plan.files.put(".qa/qa.versions.toml", readText(pub.resolve("comum/qa.versions.toml")));
            if (m.createSkeleton) skeleton(plan, pub, profileDir, m);
        }
        for (String path : plan.files.keySet()) {
            if (path.startsWith(".qa/local/")) throw new SyncException("a versão tenta gerenciar a camada N3: " + path);
        }
        return plan;
    }

    static final List<String> EXISTING_BUILD = List.of("build.gradle.kts", "build.gradle", "settings.gradle.kts", "settings.gradle", "pom.xml");
    static final List<String> WRAPPER = List.of("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties");

    /**
     * Esqueleto do perfil, só no init e só em repositório sem build: o time é dono dele depois (não entra no lock).
     * Repositório que já tem build (Gradle ou Maven) não ganha nenhum arquivo de build: nada do build dele é alterado.
     */
    void skeleton(Plan plan, Path pub, Path profileDir, Manifest m) throws IOException {
        List<String> existing = EXISTING_BUILD.stream().filter(f -> Files.exists(repo.resolve(f))).toList();
        if (!existing.isEmpty()) {
            plan.warnings.add("o repositório já tem build (" + String.join(", ", existing) + "): o esqueleto do perfil " + m.profile
                    + " não foi criado e nada do build foi alterado. Para usar o kit e as convenções do framework, ligue .qa/kit,"
                    + " .qa/build-logic e o catálogo .qa/qa.versions.toml no seu build: veja docs/uso/02-componente-existente.md"
                    + " (ou 04-projeto-de-teste-do-ambiente-integrado.md) no repositório do framework.");
            return;
        }
        Map<String, Object> files = new TreeMap<>();
        for (var e : tree(profileDir, null).entrySet()) {
            String path = e.getKey().replace("__pacote__", m.javaPackage.replace('.', '/'));
            files.put(path, e.getValue() instanceof String text
                    ? text.replace("{{componente}}", m.component).replace("{{pacote}}", m.javaPackage) : e.getValue());
        }
        for (String wrapper : WRAPPER) files.put(wrapper, content(pub.resolve("comum/kit").resolve(wrapper)));
        List<String> kept = new ArrayList<>();
        files.forEach((path, value) -> {
            if (Files.exists(repo.resolve(path))) kept.add(path);
            else plan.createIfAbsent.put(path, value);
        });
        if (!kept.isEmpty()) plan.warnings.add("do esqueleto, já existiam e ficaram como estavam: " + String.join(", ", kept));
    }

    void addTree(Plan plan, Map<String, String> origin, Path dir, String layer, String skipDir) throws IOException {
        addTree(plan, origin, dir, layer, skipDir, "");
    }

    void addTree(Plan plan, Map<String, String> origin, Path dir, String layer, String skipDir, String prefix) throws IOException {
        for (var e : tree(dir, skipDir).entrySet()) {
            String path = prefix + e.getKey();
            Object previous = plan.files.put(path, e.getValue());
            if (previous != null && !same(previous, e.getValue())) {
                throw new SyncException("dois alvos geram " + path + " com conteúdos diferentes");
            }
            origin.putIfAbsent(path, layer);
        }
    }

    /** Arquivos de uma pasta do dist/, com o caminho relativo a ela (exceto nucleo/, que vira bloco). */
    static Map<String, Object> tree(Path dir, String skipDir) throws IOException {
        Map<String, Object> files = new TreeMap<>();
        if (!Files.isDirectory(dir)) return files;
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path file : s.filter(Files::isRegularFile).sorted().toList()) {
                String rel = dir.relativize(file).toString().replace('\\', '/');
                if (rel.startsWith("nucleo/")) continue;
                if (skipDir != null && rel.startsWith(skipDir + "/")) continue;
                files.put(rel, content(file));
            }
        }
        return files;
    }

    /** Lista, em cada SKILL.md, as referências de pack instaladas (só as dos packs do manifesto). */
    static void fillPackReferences(Plan plan) {
        for (String path : new ArrayList<>(plan.files.keySet())) {
            if (!path.endsWith("/SKILL.md")) continue;
            String text = (String) plan.files.get(path);
            if (!text.contains(PACKS_PLACEHOLDER)) continue;
            String skillDir = path.substring(0, path.length() - "SKILL.md".length());
            var refs = new StringBuilder();
            for (String other : plan.files.keySet()) {
                if (other.startsWith(skillDir + "references/pack-")) {
                    refs.append("- `").append(other.substring(skillDir.length())).append("`\n");
                }
            }
            plan.files.put(path, text.replace(PACKS_PLACEHOLDER + "\n", refs.toString()).replace(PACKS_PLACEHOLDER, refs.toString()));
        }
    }

    static List<String> blockExtras(Path nucleoDir) throws IOException {
        List<String> extras = new ArrayList<>();
        for (Path file : list(nucleoDir)) {
            String name = file.getFileName().toString();
            if (name.startsWith("AGENTS.") && name.endsWith(".md")) extras.add(readText(file));
        }
        return extras;
    }

    static Path packProps(Path pub, Path internal, String pack) {
        Path p = pub.resolve("comum/packs/" + pack + ".properties");
        if (Files.exists(p)) return p;
        if (internal != null) {
            Path i = internal.resolve("comum/packs/" + pack + ".properties");
            if (Files.exists(i)) return i;
        }
        return null;
    }

    static String knownTargets(Path pub) throws IOException {
        List<String> targets = new ArrayList<>();
        try (Stream<Path> s = Files.list(pub)) {
            s.filter(d -> Files.exists(d.resolve("adaptador.properties"))).sorted().forEach(d -> targets.add(d.getFileName().toString()));
        }
        return String.join(", ", targets);
    }

    /** O overlay declara a faixa do público que aceita (ex.: requer-publico=^1.2), em dist/overlay.properties. */
    static void checkOverlayCompatibility(Path internal, String publicVersion) throws IOException {
        Path props = internal.resolve("overlay.properties");
        if (!Files.exists(props)) throw new SyncException("o overlay interno não tem dist/overlay.properties (requer-publico)");
        String range = loadProps(props).getProperty("requer-publico", "").strip();
        if (!caretAccepts(range, publicVersion)) {
            throw new SyncException("o overlay interno requer o público " + range + ", e o manifesto pede " + publicVersion);
        }
    }

    /**
     * Faixa ^X.Y[.Z][-pré] (ADR-0024): versão estável da mesma MAJOR, a partir da mínima, pela precedência do semver.
     * Uma pré-release só satisfaz se for exatamente a mínima: entre RCs pode haver quebra, então quem declara a
     * faixa (o overlay) confirma cada RC. ^1.0.0-rc.1 aceita 1.0.0-rc.1 e 1.x estável; recusa 1.0.0-rc.2.
     */
    static boolean caretAccepts(String range, String version) {
        if (!range.startsWith("^")) throw new SyncException("faixa não suportada: " + range + " (use ^MAJOR.MINOR)");
        Version min = Version.parse(range.substring(1), true);
        if (min.major() == 0) throw new SyncException("faixa não suportada: " + range + " (^0.x não é suportada; use MAJOR >= 1)");
        Version v = Version.parse(version);
        if (v.preRelease()) return v.equals(min);
        return v.major() == min.major() && v.compareTo(min) >= 0;
    }

    /** Versão do semver 2.0.0: MAJOR.MINOR.PATCH com pré-release opcional (1.0.0-rc.1). Sem metadado de build (ADR-0024). */
    record Version(int major, int minor, int patch, List<String> pre) implements Comparable<Version> {
        static final Pattern FORMAT = Pattern.compile(
                "(0|[1-9]\\d*)(?:\\.(0|[1-9]\\d*))?(?:\\.(0|[1-9]\\d*))?(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?");

        static Version parse(String s) {
            return parse(s, false);
        }

        /** Com partial, aceita X ou X.Y (como na faixa ^1.2); as partes que faltam valem 0. */
        static Version parse(String s, boolean partial) {
            String text = s == null ? "" : s.strip();
            Matcher m = FORMAT.matcher(text);
            if (!m.matches() || !partial && m.group(3) == null) {
                throw new SyncException("versão inválida: '" + text + "' (use MAJOR.MINOR.PATCH, com pré-release opcional, ex.: 1.0.0 ou 1.0.0-rc.1; sem 'v' na frente)");
            }
            List<String> pre = m.group(4) == null ? List.of() : List.of(m.group(4).split("\\."));
            for (String id : pre) {
                if (id.matches("0\\d+")) throw new SyncException("versão inválida: '" + text + "' (identificador numérico com zero à esquerda: " + id + ")");
            }
            try {
                return new Version(Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2)),
                        m.group(3) == null ? 0 : Integer.parseInt(m.group(3)), pre);
            } catch (NumberFormatException e) {
                throw new SyncException("versão inválida: '" + text + "' (número grande demais)");
            }
        }

        boolean preRelease() {
            return !pre.isEmpty();
        }

        @Override
        public String toString() {
            return major + "." + minor + "." + patch + (pre.isEmpty() ? "" : "-" + String.join(".", pre));
        }

        /** Precedência do semver 2.0.0, item 11: 1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0-rc.10 < 1.0.0 < 1.0.1. */
        @Override
        public int compareTo(Version o) {
            int c = Integer.compare(major, o.major);
            if (c == 0) c = Integer.compare(minor, o.minor);
            if (c == 0) c = Integer.compare(patch, o.patch);
            if (c != 0) return c;
            if (pre.isEmpty() || o.pre.isEmpty()) return Boolean.compare(pre.isEmpty(), o.pre.isEmpty());
            for (int i = 0; i < Math.min(pre.size(), o.pre.size()); i++) {
                c = compareIdentifier(pre.get(i), o.pre.get(i));
                if (c != 0) return c;
            }
            return Integer.compare(pre.size(), o.pre.size());
        }

        /** Numérico com numérico, como número; alfanumérico em ordem ASCII; o numérico é menor. */
        static int compareIdentifier(String a, String b) {
            boolean na = a.matches("\\d+");
            boolean nb = b.matches("\\d+");
            if (na && nb) return new java.math.BigInteger(a).compareTo(new java.math.BigInteger(b));
            if (na != nb) return na ? -1 : 1;
            return a.compareTo(b);
        }
    }

    // ================================================================== aplicação

    /** Compara o plano com o disco e o lock. Grava só se não houver conflito (ou com --forcar). */
    int apply(Plan plan, Lock lock, boolean force, boolean write) throws IOException {
        List<String> created = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        Map<String, String> expected = plan.hashes();

        for (var e : expected.entrySet()) {
            String path = e.getKey();
            String actual = currentHash(path);
            String locked = lock.hashes.get(path);
            if (actual == null) {
                created.add(path);
            } else if (!actual.equals(e.getValue())) {
                if (locked == null) {
                    conflicts.add(path + ": arquivo do time no caminho de um arquivo gerenciado");
                } else if (!actual.equals(locked)) {
                    conflicts.add(path + ": alterado à mão desde a última sincronização");
                } else {
                    changed.add(path);
                }
            }
        }
        for (var e : lock.hashes.entrySet()) {
            if (expected.containsKey(e.getKey())) continue;
            String actual = currentHash(e.getKey());
            if (actual == null) continue;
            if (!actual.equals(e.getValue())) {
                conflicts.add(e.getKey() + ": sai nesta versão, mas foi alterado à mão");
            } else {
                removed.add(e.getKey());
            }
        }

        report("novo", created);
        report("alterado", changed);
        report("removido", removed);
        if (!write) {
            for (String path : changed) printDiff(path, plan);
            report("CONFLITO", conflicts);
            return conflicts.isEmpty() ? 0 : 1;
        }
        if (!conflicts.isEmpty() && !force) {
            out.println("Nada foi gravado. Conflitos (personalize em .qa/local/, ou rode de novo com --forcar para aceitar a versão do framework):");
            conflicts.forEach(c -> out.println("  " + c));
            return 1;
        }
        if (!conflicts.isEmpty()) {
            out.println("--forcar: os conflitos abaixo foram sobrescritos pela versão do framework:");
            conflicts.forEach(c -> out.println("  " + c));
        }

        for (var e : plan.files.entrySet()) {
            Path file = repo.resolve(e.getKey());
            Files.createDirectories(file.getParent());
            if (e.getValue() instanceof byte[] bytes) Files.write(file, bytes);
            else writeText(file, (String) e.getValue());
        }
        for (var e : plan.blocks.entrySet()) {
            writeBlock(repo.resolve(e.getKey()), e.getValue());
        }
        for (String path : removed) {
            if (path.endsWith(BLOCK_SUFFIX)) {
                Path file = repo.resolve(path.substring(0, path.length() - BLOCK_SUFFIX.length()));
                writeText(file, withoutBlock(readText(file)));
            } else {
                Files.deleteIfExists(repo.resolve(path));
                deleteEmptyParents(repo.resolve(path).getParent());
            }
        }
        for (var e : plan.createIfAbsent.entrySet()) {
            Path file = repo.resolve(e.getKey());
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                if (e.getValue() instanceof byte[] bytes) Files.write(file, bytes);
                else writeText(file, (String) e.getValue());
                if (file.getFileName().toString().equals("gradlew")) file.toFile().setExecutable(true, false);
            }
        }
        new Lock(plan.version, expected).write(repo.resolve(LOCK));
        return 0;
    }

    void report(String kind, List<String> paths) {
        if (paths.isEmpty()) return;
        out.printf("%s (%d):%n", kind, paths.size());
        paths.stream().limit(40).forEach(p -> out.println("  " + p));
        if (paths.size() > 40) out.println("  ... e mais " + (paths.size() - 40));
    }

    /** Diff simples por linha (o que sai e o que entra), para revisão no terminal ou no MR. */
    void printDiff(String path, Plan plan) throws IOException {
        String now;
        String next;
        if (path.endsWith(BLOCK_SUFFIX)) {
            String file = path.substring(0, path.length() - BLOCK_SUFFIX.length());
            now = blockOf(readText(repo.resolve(file)));
            next = plan.blocks.get(file);
        } else {
            Object v = plan.files.get(path);
            if (!(v instanceof String s)) return;
            now = readText(repo.resolve(path));
            next = s;
        }
        List<String> a = Arrays.asList(now.split("\n"));
        List<String> b = Arrays.asList(next.split("\n"));
        out.println("--- " + path);
        a.stream().filter(l -> !b.contains(l)).limit(20).forEach(l -> out.println("  - " + l));
        b.stream().filter(l -> !a.contains(l)).limit(20).forEach(l -> out.println("  + " + l));
    }

    String currentHash(String path) throws IOException {
        if (path.endsWith(BLOCK_SUFFIX)) {
            Path file = repo.resolve(path.substring(0, path.length() - BLOCK_SUFFIX.length()));
            if (!Files.exists(file)) return null;
            String block = blockOf(readText(file));
            return block == null ? null : hash(block);
        }
        Path file = repo.resolve(path);
        return Files.exists(file) ? hash(content(file)) : null;
    }

    /** Conteúdo entre os marcadores, sem eles (null se não houver bloco). */
    static String blockOf(String text) {
        int b = text.indexOf(BEGIN);
        int e = text.indexOf(END);
        if (b < 0 || e < b) return null;
        return text.substring(b + BEGIN.length(), e).strip() + "\n";
    }

    static String withoutBlock(String text) {
        int b = text.indexOf(BEGIN);
        int e = text.indexOf(END);
        if (b < 0 || e < b) return text;
        return (text.substring(0, b).stripTrailing() + "\n" + text.substring(e + END.length()).stripLeading()).strip() + "\n";
    }

    /** Reescreve só o bloco; o resto do arquivo pertence ao time (ADR-0002). */
    static void writeBlock(Path file, String content) throws IOException {
        String block = BEGIN + "\n" + content.strip() + "\n" + END;
        String header = "# " + file.getFileName() + "\n\n<!-- Conteúdo do time: escreva fora do bloco do qa-framework. -->\n";
        String current = Files.exists(file) ? readText(file) : header;
        int b = current.indexOf(BEGIN);
        int e = current.indexOf(END);
        String updated = b >= 0 && e > b
                ? current.substring(0, b) + block + current.substring(e + END.length())
                : current.stripTrailing() + "\n\n" + block + "\n";
        Files.createDirectories(file.toAbsolutePath().getParent());
        writeText(file, updated);
    }

    void deleteEmptyParents(Path dir) throws IOException {
        while (dir != null && !dir.equals(repo) && Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.list(dir)) {
                if (s.findAny().isPresent()) return;
            }
            Files.delete(dir);
            dir = dir.getParent();
        }
    }

    // ================================================================== fonte (pasta local ou git)

    static final class Source implements AutoCloseable {
        final Path dist;
        final Path temp;

        Source(Path dist, Path temp) {
            this.dist = dist;
            this.temp = temp;
        }

        static Source open(String location, String version, Path repo, PrintStream out) throws IOException {
            // URL primeiro: no Windows, "https://..." nem é um caminho válido (o ':' quebra o Path).
            if (!looksLikeUrl(location)) {
                Path local = repo.resolve(location).normalize();
                if (!Files.isDirectory(local)) throw new SyncException("fonte não encontrada: " + location);
                Path dist = Files.isDirectory(local.resolve("dist")) ? local.resolve("dist") : local;
                if (!Files.exists(dist.resolve("VERSAO"))) throw new SyncException(location + " não tem dist/VERSAO");
                return new Source(dist, null);
            }
            Path temp = Files.createTempDirectory("qa-sync-");
            out.println("Obtendo " + location + " v" + version + " ...");
            // core.longpaths: no Windows, a pasta temporária + os caminhos mais fundos do repositório passam de 260 caracteres.
            git(null, "-c", "core.longpaths=true", "clone", "--quiet", "--depth", "1", "--branch", "v" + version, location, temp.toString());
            return new Source(temp.resolve("dist"), temp);
        }

        @Override
        public void close() {
            if (temp == null) return;
            try (Stream<Path> s = Files.walk(temp)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    static boolean looksLikeUrl(String s) {
        return s.matches("^(https?|ssh|git|file)://.*") || s.matches("^[\\w.-]+@[\\w.-]+:.*");
    }

    /**
     * A versão mais nova da fonte (só para fonte git): a maior estável acima da do manifesto; sem estável nova, e só
     * para quem já está numa pré-release, a maior pré-release acima dela. Tags fora do padrão vX.Y.Z[-pré]
     * (arquivo/v1.0.0, v3.0.0-rc.01) não entram (ADR-0024).
     */
    java.util.Optional<String> newerVersion(Manifest m) {
        if (!looksLikeUrl(m.source)) return java.util.Optional.empty();
        try {
            String tags = git(null, "ls-remote", "--tags", "--refs", m.source);
            Matcher matcher = Pattern.compile("refs/tags/v(\\d+\\.\\d+\\.\\d+(?:-[0-9A-Za-z.-]+)?)$", Pattern.MULTILINE).matcher(tags);
            Version current = Version.parse(m.version);
            Version stable = null;
            Version pre = null;
            while (matcher.find()) {
                Version candidate;
                try {
                    candidate = Version.parse(matcher.group(1));
                } catch (SyncException invalid) {
                    continue;
                }
                if (candidate.compareTo(current) <= 0) continue;
                if (!candidate.preRelease()) {
                    if (stable == null || candidate.compareTo(stable) > 0) stable = candidate;
                } else if (current.preRelease() && (pre == null || candidate.compareTo(pre) > 0)) {
                    pre = candidate;
                }
            }
            Version best = stable != null ? stable : pre;
            return java.util.Optional.ofNullable(best).map(Version::toString);
        } catch (SyncException | IOException e) {
            out.println("AVISO: não foi possível consultar as versões da fonte (" + e.getMessage() + ")");
            return java.util.Optional.empty();
        }
    }

    static int compare(String a, String b) {
        return Version.parse(a).compareTo(Version.parse(b));
    }

    static String git(Path dir, String... args) throws IOException {
        List<String> cmd = new ArrayList<>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        if (dir != null) pb.directory(dir.toFile());
        Process p = pb.start();
        String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (p.waitFor() != 0) throw new SyncException("git " + String.join(" ", args) + " falhou: " + output.strip());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SyncException("interrompido");
        }
        return output;
    }

    // ================================================================== manifesto e lock

    static final class Manifest {
        String version;
        String source;
        String internalSource = "";
        String internalVersion = "";
        List<String> targets = List.of();
        List<String> packs = List.of();
        boolean kit = true;
        String copilotInstructions = "agents-md";
        List<String> extras = List.of("agentes");
        String profile = "";
        // Só no init, para o esqueleto (não ficam no manifesto):
        String component = "";
        String javaPackage = "";
        boolean createSkeleton = false;

        static Manifest read(Path file) throws IOException {
            if (!Files.exists(file)) throw new SyncException(MANIFEST + " não existe. Rode init.");
            Properties p = loadProps(file);
            Manifest m = new Manifest();
            m.version = p.getProperty("versao", "").strip();
            m.source = p.getProperty("fonte.publico", "").strip();
            m.internalSource = p.getProperty("fonte.interno", "").strip();
            m.internalVersion = p.getProperty("versao.interno", "").strip();
            m.targets = split(p.getProperty("alvos", "copilot"));
            m.packs = split(p.getProperty("packs", ""));
            m.kit = !"nao".equals(p.getProperty("kit", "sim").strip());
            m.copilotInstructions = p.getProperty("copilot.instrucoes", "agents-md").strip();
            m.extras = split(p.getProperty("extras", "agentes"));
            m.profile = p.getProperty("perfil", "").strip();
            if (m.version.isBlank() || m.source.isBlank()) throw new SyncException(MANIFEST + " precisa de versao e fonte.publico");
            return m;
        }

        String render() {
            return """
                    # Manifesto do qa-framework (ADR-0004). Editável: depois de mudar, rode QaSync update.
                    versao=%s
                    fonte.publico=%s
                    fonte.interno=%s
                    versao.interno=%s
                    alvos=%s
                    packs=%s
                    kit=%s
                    # agents-md (padrão) ou copilot-instructions (plugins do Copilot sem suporte a AGENTS.md)
                    copilot.instrucoes=%s
                    # Extras opcionais: agentes (revisor só de leitura) e hooks (bloqueia espera fixa em teste). Vazio = nenhum.
                    extras=%s
                    # Perfil do repositório (api, projeto-de-teste ou vazio): com perfil, .qa/build-logic e .qa/qa.versions.toml são gerenciados.
                    perfil=%s
                    """.formatted(version, escape(source), escape(internalSource), internalVersion, String.join(",", targets),
                    String.join(",", packs), kit ? "sim" : "nao", copilotInstructions, String.join(",", extras), profile);
        }

        /** Em .properties, a barra invertida é escape: caminhos do Windows precisam dela dobrada. */
        static String escape(String value) {
            return value.replace("\\", "\\\\");
        }
    }

    record Lock(String version, Map<String, String> hashes) {
        static Lock empty() {
            return new Lock("", Map.of());
        }

        static Lock read(Path file) throws IOException {
            if (!Files.exists(file)) return empty();
            String version = "";
            Map<String, String> hashes = new TreeMap<>();
            for (String line : readText(file).split("\n")) {
                if (line.startsWith("# versao=")) version = line.substring("# versao=".length()).strip();
                if (line.isBlank() || line.startsWith("#")) continue;
                int sep = line.indexOf("  ");
                if (sep != 64) continue;
                String path = line.substring(sep + 2).strip();
                // O instalador provisório da Fase 4 registrava o arquivo compartilhado inteiro, e não o bloco:
                // essa entrada não serve para comparar e é descartada (o arquivo nunca é apagado por isso).
                if (SHARED.contains(path)) continue;
                hashes.put(path, line.substring(0, sep));
            }
            return new Lock(version, hashes);
        }

        void write(Path file) throws IOException {
            var text = new StringBuilder("# Arquivos gerenciados pelo qa-framework (sha256). Gerado pelo QaSync; não edite.\n");
            text.append("# versao=").append(version).append('\n');
            hashes.forEach((path, h) -> text.append(h).append("  ").append(path).append('\n'));
            Files.createDirectories(file.getParent());
            writeText(file, text.toString());
        }
    }

    // ================================================================== utilitários

    static String require(Map<String, String> opts, String key) {
        String v = opts.get(key);
        if (v == null || v.isBlank()) throw new SyncException("falta --" + key);
        return v;
    }

    static List<String> split(String csv) {
        List<String> items = new ArrayList<>();
        for (String s : csv.split(",")) if (!s.isBlank()) items.add(s.strip());
        return items;
    }

    static Properties loadProps(Path file) throws IOException {
        Properties p = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        }
        return p;
    }

    static Object content(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return BINARY.stream().anyMatch(name::endsWith) ? Files.readAllBytes(file) : readText(file);
    }

    static boolean same(Object a, Object b) {
        if (a instanceof byte[] x && b instanceof byte[] y) return Arrays.equals(x, y);
        return a.equals(b);
    }

    static String hash(Object content) {
        byte[] bytes = content instanceof byte[] b ? b : ((String) content).getBytes(StandardCharsets.UTF_8);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String readText(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    static void writeText(Path file, String text) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    static List<Path> list(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).sorted().toList();
        }
    }
}
