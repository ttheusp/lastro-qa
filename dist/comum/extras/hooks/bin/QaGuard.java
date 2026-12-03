// Guarda do qa-framework para hooks de agentes (extra opcional da Fase 5, ADR-0003). Single-file, JDK 21.
// O agente chama este programa ANTES de gravar um arquivo. Se a escrita põe uma espera fixa (Thread.sleep,
// TimeUnit.X.sleep) num teste Java, a escrita é bloqueada com a regra T-14. Exceção registrada (ADR-0002):
// "qa-excecao: EXC-n" na linha ou na anterior, como no lint de testes (QL-01).
//
//   java .qa/bin/QaGuard.java --formato claude|codex   # bloqueia com código de saída 2 e o motivo no stderr
//   java .qa/bin/QaGuard.java --formato copilot        # bloqueia com {"permissionDecision":"deny",...} no stdout
//
// A entrada é o JSON que o agente manda no stdin. O guarda lê os campos de conteúdo novo (content, new_string,
// newString, newContent, text) e as linhas "+" de um patch (command/input do apply_patch). Ele ignora o que sai
// (old_string). Sem teste Java na entrada, ou sem espera fixa, ele libera em silêncio.

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class QaGuard {

    static final Pattern FIELD = Pattern.compile("\"([A-Za-z_]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    static final Pattern TEST_PATH = Pattern.compile(
            "(src/(test|integrationTest|functionalTest)/|-api-test/|-bff-test/|e2e-tests/|e2e-)[^\"\\s]*\\.java");
    static final Pattern SLEEP = Pattern.compile("\\b(Thread\\.sleep|TimeUnit\\.[A-Z]+\\.sleep|(SECONDS|MILLISECONDS|MINUTES)\\.sleep)\\s*\\(");
    static final Set<String> NEW_CONTENT = Set.of("content", "new_string", "newString", "newContent", "text");
    static final Set<String> PATCH = Set.of("command", "input", "patch");

    public static void main(String[] args) throws Exception {
        // O agente lê a saída como UTF-8. No Windows, o padrão da JVM num pipe é o code page do sistema.
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
        String format = args.length >= 2 && args[0].equals("--formato") ? args[1] : "claude";
        String input = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        String reason = check(input);
        if (reason == null) {
            if (format.equals("copilot")) System.out.println("{}");
            System.exit(0);
        }
        if (format.equals("copilot")) {
            System.out.println("{\"permissionDecision\":\"deny\",\"permissionDecisionReason\":\"" + reason.replace("\"", "'") + "\"}");
            System.exit(0);
        }
        System.err.println(reason);
        System.exit(2);
    }

    /** Devolve o motivo do bloqueio, ou null para liberar. */
    static String check(String json) {
        if (!TEST_PATH.matcher(json.replace("\\\\", "/")).find()) return null;
        List<String> added = new ArrayList<>();
        Matcher m = FIELD.matcher(json);
        while (m.find()) {
            String key = m.group(1);
            String value = unescape(m.group(2));
            if (NEW_CONTENT.contains(key)) {
                added.addAll(List.of(value.split("\n", -1)));
            } else if (PATCH.contains(key) && value.contains("*** ")) {
                for (String line : value.split("\n")) {
                    if (line.startsWith("+") && !line.startsWith("+++")) added.add(line.substring(1));
                }
            }
        }
        for (int i = 0; i < added.size(); i++) {
            String line = added.get(i);
            if (!SLEEP.matcher(line).find()) continue;
            boolean exception = line.contains("qa-excecao:") || i > 0 && added.get(i - 1).contains("qa-excecao:");
            if (!exception) {
                return "qa-framework, regra T-14: espera fixa em teste (" + line.strip()
                        + ") não é permitida. Use Awaitility: await().atMost(...).until(...). "
                        + "Exceção só com 'qa-excecao: EXC-n' registrada em .qa/local/excecoes.md.";
            }
        }
        return null;
    }

    static String unescape(String s) {
        var out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                out.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'r' -> { }
                case 'u' -> {
                    out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                    i += 4;
                }
                default -> out.append(n);
            }
        }
        return out.toString();
    }
}
