package qa.framework.tools.qabench;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * Executor da bateria (ADR-0016, seção 2): para cada uma das N execuções, cria uma cópia isolada da
 * aplicação de referência, instala o framework do commit atual, remove e neutraliza as pistas, confere a
 * contaminação e roda cada etapa do cenário num processo novo do Claude Code, sem a configuração do usuário.
 *
 * <p>O executável vem de QA_BATERIA_CLAUDE_EXE (ou --claude). O token vem de CLAUDE_CODE_OAUTH_TOKEN (do processo
 * ou, no Windows, da variável de usuário no registro, para sessões abertas antes de ela existir) e é repassado só ao
 * processo filho, de forma explícita: o filho não herda nenhuma outra variável CLAUDE* ou ANTHROPIC* e usa um
 * CLAUDE_CONFIG_DIR próprio. O token nunca é gravado em arquivo nem impresso.
 */
public final class Bateria {

    static final String VAR_EXE = "QA_BATERIA_CLAUDE_EXE";
    static final String VAR_TOKEN = "CLAUDE_CODE_OAUTH_TOKEN";
    private static final List<String> NEGADAS = List.of("Bash", "PowerShell", "WebFetch", "WebSearch", "AskUserQuestion");
    private static final long TIMEOUT_MIN = 30;

    private final Path repo;
    private final Cenario cenario;
    private final String modelo;
    private final int n;
    private final Path saida;
    private final ObjectMapper json = JsonMapper.builder().build();

    public Bateria(Path repo, Cenario cenario, String modelo, int n, Path saida) {
        this.repo = repo;
        this.cenario = cenario;
        this.modelo = modelo;
        this.n = n;
        this.saida = saida;
    }

    public static Path saidaPadrao(Cenario c, String modelo) {
        String quando = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        return Path.of(System.getProperty("java.io.tmpdir"), "qa-bateria", c.id() + "-" + modelo + "-" + quando);
    }

    /** Roda as N execuções. Com somentePreparar, para depois da checagem de contaminação (não gasta cota). */
    public int executar(String exe, boolean somentePreparar, long pistasNoFramework) throws IOException, InterruptedException {
        String token = somentePreparar ? null : variavel(VAR_TOKEN);
        if (!somentePreparar && (token == null || token.isBlank())) {
            System.err.println("Falta a variável " + VAR_TOKEN + " (gere com 'claude setup-token'). Nada foi executado.");
            return 2;
        }
        String versao = somentePreparar ? "—" : versaoDoExecutor(exe);
        String commit = git(repo, "rev-parse", "HEAD").strip();
        boolean sujo = !git(repo, "status", "--porcelain", "--", "framework", "reference-app", "benchmark/cenarios").isBlank();
        verificarDist();
        Files.createDirectories(saida);
        ArrayNode resumo = json.createArrayNode();
        int falhas = 0;
        boolean interrompida = false;
        for (int i = 1; i <= n; i++) {
            Path dir = saida.resolve("execucao-" + i);
            ObjectNode manifesto = json.createObjectNode();
            manifesto.put("cenario", cenario.id()).put("execucao", i).put("modelo", modelo)
                    .put("executor", "claude-code " + versao).put("commit", commit).put("arvore_suja", sujo)
                    .put("pistas_no_framework", pistasNoFramework)
                    .put("inicio", LocalDateTime.now().toString());
            Path copia = dir.resolve("copia");
            preparar(copia, manifesto);
            List<String> contaminacao = CopiaIsolada.contaminacao(copia, cenario.marcadoresProibidos());
            manifesto.set("contaminacao", json.valueToTree(contaminacao));
            if (!contaminacao.isEmpty()) {
                manifesto.put("abortada", "contaminação: " + contaminacao.size() + " ocorrência(s) de marcador proibido");
                escrever(dir.resolve("manifesto.json"), manifesto);
                System.out.println("execução " + i + ": ABORTADA por contaminação (" + contaminacao.size() + "), ver " + dir.resolve("manifesto.json"));
                contaminacao.stream().limit(20).forEach(c -> System.out.println("    " + c));
                return 1;
            }
            gitInit(copia);
            if (somentePreparar) {
                escrever(dir.resolve("manifesto.json"), manifesto);
                System.out.println("execução " + i + ": cópia pronta e limpa em " + copia);
                continue;
            }
            ArrayNode etapas = manifesto.putArray("etapas");
            boolean limite = false;
            for (int e = 0; e < cenario.etapas().size() && !limite; e++) {
                for (Cenario.Entrada en : cenario.etapas().get(e).entradas()) {
                    Path destino = copia.resolve(en.para());
                    Files.createDirectories(destino.getParent());
                    Files.copy(repo.resolve(en.de()), destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                ObjectNode r = rodarEtapa(exe, token, copia, dir, e + 1, cenario.etapas().get(e));
                etapas.add(r);
                limite = "rejected".equals(r.path("limite_de_uso").path("status").asString(""));
                if (!limite && !r.path("saidas_ok").asBoolean()) {
                    falhas++;
                }
            }
            manifesto.set("arquivos_alterados", json.valueToTree(linhas(git(copia, "status", "--porcelain", "--untracked-files=all"))));
            manifesto.put("fim", LocalDateTime.now().toString());
            if (limite) {
                // Corte da conta, não falha do framework: a execução não conta para k/N e a bateria para aqui
                manifesto.put("interrompida", "limite de uso da conta");
            }
            escrever(dir.resolve("manifesto.json"), manifesto);
            resumo.add(manifesto);
            imprimir(manifesto);
            if (limite) {
                System.out.println("execução " + i + ": INTERROMPIDA pelo limite de uso da conta. As execuções seguintes não rodam;"
                        + " repita a bateria depois que o limite voltar.");
                interrompida = true;
                break;
            }
        }
        if (!somentePreparar) {
            escrever(saida.resolve("resumo.json"), resumo);
            System.out.println("resultados em " + saida);
        }
        return interrompida ? 3 : falhas == 0 ? 0 : 1;
    }

    private void preparar(Path copia, ObjectNode manifesto) throws IOException, InterruptedException {
        CopiaIsolada.apagar(copia);
        CopiaIsolada.copiar(repo.resolve("reference-app"), copia);
        instalarFramework(copia);
        manifesto.set("removidos", json.valueToTree(CopiaIsolada.remover(copia, cenario.removerDaCopia())));
        manifesto.set("neutralizados", json.valueToTree(CopiaIsolada.substituir(copia, cenario.substituirNaCopia())));
        manifesto.set("sem_ia", json.valueToTree(cenario.semIa()));
        for (String comando : cenario.semIa()) {
            // Ferramenta sem IA que o fluxo roda antes do agente (ex.: o inventário, ADR-0020): programa Java de arquivo
            // único, com o caminho relativo à cópia. Entra no commit base, como entrada da etapa.
            if (java(copia, comando.strip().split("\\s+")) == null) {
                throw new IllegalStateException("Comando sem IA falhou na cópia: " + comando);
            }
        }
    }

    static final String MANIFESTO_QA = ".qa/qa-framework.properties";
    static final String LOCK_QA = ".qa/qa-framework.lock";

    /** Falha se o dist/ não corresponder a framework/ e adapters/ do commit avaliado (QaBuild --verificar). */
    private void verificarDist() throws IOException, InterruptedException {
        String out = java(repo, repo.resolve("tools/qa-build/QaBuild.java").toString(), "--verificar");
        if (out == null) {
            throw new IllegalStateException("O dist/ está desatualizado em relação a framework/ e adapters/."
                    + " Rode 'java tools/qa-build/QaBuild.java' e faça o commit antes de executar a bateria.");
        }
    }

    /**
     * Instala na cópia o framework do commit avaliado, como um time instalaria (ADR-0004): tira o que o QaSync
     * gerencia na cópia (pelo lock da referência) e roda QaSync init a partir do dist/ deste repositório, com
     * alvos, packs, kit e instruções do manifesto da referência. Depois, devolve ao manifesto da cópia a fonte
     * original, para ele não apontar para este repositório. Os packs_adicionais do cenário (ex.: o braço com o pack
     * qa-kit, ADR-0021) entram junto com os do manifesto.
     */
    private void instalarFramework(Path copia) throws IOException, InterruptedException {
        var props = new Properties();
        try (var in = Files.newBufferedReader(copia.resolve(MANIFESTO_QA))) {
            props.load(in);
        }
        Path lock = copia.resolve(LOCK_QA);
        if (Files.exists(lock)) {
            for (String linha : Files.readAllLines(lock)) {
                String[] partes = linha.strip().split("\\s+", 2);
                if (linha.startsWith("#") || partes.length < 2 || partes[1].endsWith("#bloco")) {
                    continue;
                }
                Files.deleteIfExists(copia.resolve(partes[1]));
            }
            Files.delete(lock);
        }
        Files.delete(copia.resolve(MANIFESTO_QA));
        String versao = Files.readString(repo.resolve("dist/VERSAO")).strip();
        var args = new ArrayList<>(List.of(repo.resolve("tools/qa-sync/QaSync.java").toString(), "init",
                "--fonte", repo.toString(), "--versao", versao,
                "--alvos", props.getProperty("alvos", "copilot,claude"), "--packs", packs(props.getProperty("packs", "")),
                "--copilot-instrucoes", props.getProperty("copilot.instrucoes", "agents-md"), "--repo", copia.toString()));
        if ("nao".equals(props.getProperty("kit", "sim").strip())) {
            args.add("--sem-kit");
        }
        String out = java(repo, args.toArray(String[]::new));
        if (out == null) {
            throw new IllegalStateException("QaSync init falhou na cópia " + copia);
        }
        String fonteOriginal = props.getProperty("fonte.publico", "");
        String manifesto = Files.readString(copia.resolve(MANIFESTO_QA))
                .replaceAll("(?m)^fonte\\.publico=.*$", java.util.regex.Matcher.quoteReplacement("fonte.publico=" + fonteOriginal));
        Files.writeString(copia.resolve(MANIFESTO_QA), manifesto);
    }

    private String packs(String doManifesto) {
        var packs = new ArrayList<String>();
        for (String p : (doManifesto + "," + String.join(",", cenario.packsAdicionais())).split(",")) {
            if (!p.isBlank() && !packs.contains(p.strip())) packs.add(p.strip());
        }
        return String.join(",", packs);
    }

    /** Roda um programa Java de arquivo único. Devolve a saída, ou null (e imprime a saída) se o código de saída não for 0. */
    private static String java(Path dir, String... args) throws IOException, InterruptedException {
        var cmd = new ArrayList<String>();
        cmd.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) {
            System.err.println(out);
            return null;
        }
        return out;
    }

    private ObjectNode rodarEtapa(String exe, String token, Path copia, Path dir, int numero, Cenario.Etapa etapa)
            throws IOException, InterruptedException {
        Path config = dir.resolve("config-claude");
        Files.createDirectories(config);
        var cmd = new ArrayList<>(List.of(exe, "-p", etapa.prompt(),
                "--output-format", "stream-json", "--verbose",
                "--model", modelo,
                "--permission-mode", "dontAsk",
                // --tools limita o que o modelo vê; sem ele, o CLI oferece Task, SendMessage, Cron etc. (negados pelo dontAsk)
                "--tools", String.join(",", cenario.ferramentas()),
                "--allowedTools", String.join(",", cenario.ferramentas()),
                "--disallowedTools", String.join(",", NEGADAS),
                "--setting-sources", "project,local",
                "--strict-mcp-config",
                "--no-session-persistence",
                "--max-budget-usd", String.valueOf(cenario.tetoUsdPorEtapa())));
        Path vazio = dir.resolve("stdin-vazio.txt");
        Files.writeString(vazio, "");
        var pb = new ProcessBuilder(cmd).directory(copia.toFile())
                .redirectInput(vazio.toFile())
                .redirectOutput(dir.resolve("etapa-" + numero + ".jsonl").toFile())
                .redirectError(dir.resolve("etapa-" + numero + ".err").toFile());
        Map<String, String> env = pb.environment();
        env.keySet().removeIf(k -> k.startsWith("CLAUDE") || k.startsWith("ANTHROPIC"));
        env.put("CLAUDE_CONFIG_DIR", config.toString());
        env.put("CLAUDE_CODE_OAUTH_TOKEN", token);
        long t0 = System.nanoTime();
        Process p = pb.start();
        boolean terminou = p.waitFor(TIMEOUT_MIN, TimeUnit.MINUTES);
        if (!terminou) {
            p.destroyForcibly();
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        ObjectNode r = json.createObjectNode();
        r.put("etapa", numero).put("skill", etapa.skill()).put("duracao_ms", ms).put("timeout", !terminou)
                .put("exit", terminou ? p.exitValue() : -1);
        List<JsonNode> eventos = lerEventos(dir.resolve("etapa-" + numero + ".jsonl"));
        JsonNode resultado = eventos.stream().filter(ev -> "result".equals(ev.path("type").asString(""))).reduce((a, b) -> b)
                .orElse(json.createObjectNode());
        for (String campo : List.of("is_error", "subtype", "total_cost_usd", "num_turns", "duration_ms", "duration_api_ms", "session_id",
                "usage", "modelUsage")) {
            if (resultado.has(campo)) {
                r.set(campo, resultado.get(campo));
            }
        }
        // O que o executor carregou (evento init): confirma que nada da configuração do usuário entrou
        eventos.stream().filter(ev -> "init".equals(ev.path("subtype").asString(""))).findFirst().ifPresent(init -> {
            ObjectNode carregado = r.putObject("carregado");
            for (String campo : List.of("model", "cwd", "apiKeySource", "permissionMode", "tools", "mcp_servers", "skills",
                    "slash_commands", "agents", "plugins", "output_style", "memory_paths")) {
                if (init.has(campo)) {
                    carregado.set(campo, init.get(campo));
                }
            }
        });
        // Skills que o agente invocou (ferramenta Skill)
        var invocadas = new ArrayList<String>();
        eventos.stream().filter(ev -> "assistant".equals(ev.path("type").asString("")))
                .forEach(ev -> ev.path("message").path("content").forEach(c -> {
                    if ("tool_use".equals(c.path("type").asString("")) && "Skill".equals(c.path("name").asString(""))) {
                        invocadas.add(c.path("input").path("skill").asString(c.path("input").toString()));
                    }
                }));
        r.set("skills_invocadas", json.valueToTree(invocadas));
        // Limite de uso da assinatura (evento rate_limit_event): o último estado visto na etapa
        eventos.stream().filter(ev -> "rate_limit_event".equals(ev.path("type").asString(""))).reduce((a, b) -> b).ifPresent(ev -> {
            JsonNode info = ev.path("rate_limit_info");
            ObjectNode lim = r.putObject("limite_de_uso");
            for (String campo : List.of("status", "rateLimitType", "utilization", "resetsAt")) {
                if (info.has(campo)) {
                    lim.set(campo, info.get(campo));
                }
            }
        });
        r.put("negacoes_de_permissao", resultado.path("permission_denials").size());
        if (resultado.has("permission_denials")) {
            var ferramentas = new ArrayList<String>();
            resultado.path("permission_denials").forEach(d -> ferramentas.add(d.path("tool_name").asString("?")));
            r.set("ferramentas_negadas", json.valueToTree(ferramentas));
        }
        boolean ok = true;
        for (String s : etapa.saidas()) {
            Path arquivo = copia.resolve(s);
            ok &= Files.isRegularFile(arquivo);
            if (Files.isRegularFile(arquivo)) {
                Path destino = dir.resolve("saidas").resolve(s);
                Files.createDirectories(destino.getParent());
                Files.copy(arquivo, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        r.put("saidas_ok", ok);
        return r;
    }

    private void imprimir(ObjectNode m) {
        System.out.printf("execução %d (%s):%n", m.path("execucao").asInt(), m.path("modelo").asString());
        for (JsonNode e : m.path("etapas")) {
            System.out.printf("  etapa %d %-22s exit=%s erro=%s saídas=%s custo=US$%s turnos=%s tempo=%ds negações=%s limite=%s/%s%n",
                    e.path("etapa").asInt(), e.path("skill").asString(), e.path("exit").asString(), e.path("is_error").asString("?"),
                    e.path("saidas_ok").asBoolean() ? "ok" : "FALTAM", e.path("total_cost_usd").asString("?"),
                    e.path("num_turns").asString("?"), e.path("duracao_ms").asLong() / 1000, e.path("negacoes_de_permissao").asString(),
                    e.path("limite_de_uso").path("status").asString("?"), e.path("limite_de_uso").path("utilization").asString("?"));
        }
    }

    private String versaoDoExecutor(String exe) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(exe, "--version").redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        p.waitFor();
        return out;
    }

    private List<JsonNode> lerEventos(Path f) throws IOException {
        var eventos = new ArrayList<JsonNode>();
        if (!Files.exists(f)) {
            return eventos;
        }
        for (String linha : Files.readAllLines(f)) {
            if (linha.isBlank()) {
                continue;
            }
            try {
                eventos.add(json.readTree(linha));
            } catch (Exception e) {
                eventos.add(json.createObjectNode().put("erro_de_leitura", e.getClass().getSimpleName()));
            }
        }
        return eventos;
    }

    private void escrever(Path f, JsonNode node) throws IOException {
        Files.createDirectories(f.getParent());
        Files.writeString(f, json.writerWithDefaultPrettyPrinter().writeValueAsString(node));
    }

    private static void gitInit(Path copia) throws IOException, InterruptedException {
        git(copia, "init", "-q");
        // a cópia é um repositório local e descartável: sem conversão de fim de linha e com caminhos longos (Windows)
        git(copia, "config", "core.autocrlf", "false");
        git(copia, "config", "core.longpaths", "true");
        git(copia, "add", "-A");
        git(copia, "-c", "user.name=qa-bench", "-c", "user.email=qa-bench@example.invalid", "commit", "-q", "-m", "base da execução");
    }

    static String git(Path dir, String... args) throws IOException, InterruptedException {
        var cmd = new ArrayList<String>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " falhou em " + dir + ":\n" + out);
        }
        return out;
    }

    private static List<String> linhas(String s) {
        return s.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
    }

    /** Lê a variável do processo; no Windows, se ela não estiver no processo, lê a variável de usuário no registro. */
    static String variavel(String nome) throws IOException, InterruptedException {
        String v = System.getenv(nome);
        if (v != null && !v.isBlank()) {
            return v;
        }
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            return null;
        }
        Process p = new ProcessBuilder("reg", "query", "HKCU\\Environment", "/v", nome).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) {
            return null;
        }
        Map<String, String> achado = new HashMap<>();
        out.lines().map(String::strip).filter(l -> l.startsWith(nome + " ")).forEach(l -> {
            String[] partes = l.split("\\s+REG_(?:EXPAND_)?SZ\\s+", 2);
            if (partes.length == 2) {
                achado.put(nome, partes[1].strip());
            }
        });
        return achado.get(nome);
    }
}
