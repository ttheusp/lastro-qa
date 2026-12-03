package qa.framework.tools.qabench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * CLI da bateria de validação do framework (ADR-0016). Roda a partir da raiz do repositório.
 *
 * <pre>
 * gerar     [pasta]   regrava cada Markdown do gabarito a partir do YAML (padrão: benchmark/gabarito)
 * verificar [pasta]   schema + consistência + Markdown em dia com o YAML; sai com 1 se algo falhar
 * pistas    [--framework pasta] [--gabarito pasta] [--permitidas arquivo] [--referencia pasta] [--avisos]
 *           checagem de pistas no framework; sai com 1 se houver ERRO. Com --avisos, lista cada aviso
 * executar  cenario.yaml [--n N] [--modelo id] [--claude exe] [--saida pasta] [--preparar-so] [--aceitar-pistas]
 *           roda a bateria do cenário (ADR-0016). O executável vem de --claude ou QA_BATERIA_CLAUDE_EXE; o token,
 *           de CLAUDE_CODE_OAUTH_TOKEN (gerado com 'claude setup-token'; lido do processo ou da variável de usuário). Com --preparar-so, só cria e confere as cópias (não gasta cota). Barra se a
 *           checagem de pistas achar erro, salvo com --aceitar-pistas (só para spike; fica no manifesto)
 * </pre>
 */
public final class QaBenchCli {

    private QaBenchCli() { }

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length == 0) {
            System.err.println("uso: gerar|verificar [pasta] | pistas [--framework pasta] [--gabarito pasta] [--permitidas arquivo] [--referencia pasta] [--avisos]");
            System.exit(2);
        }
        int status = switch (args[0]) {
            case "gerar" -> gerar(pasta(args));
            case "verificar" -> verificar(pasta(args));
            case "pistas" -> pistas(List.of(args).subList(1, args.length));
            case "executar" -> executar(List.of(args).subList(1, args.length));
            default -> {
                System.err.println("comando desconhecido: " + args[0]);
                yield 2;
            }
        };
        System.exit(status);
    }

    private static Path pasta(String[] args) {
        return Path.of(args.length > 1 ? args[1] : "benchmark/gabarito");
    }

    static int gerar(Path pasta) throws IOException {
        var generator = new MarkdownGenerator();
        for (Gabarito g : Gabarito.readAll(pasta)) {
            Files.writeString(g.markdownTarget(), generator.render(g), StandardCharsets.UTF_8);
            System.out.println("gerado: " + g.markdownTarget());
        }
        return 0;
    }

    static int verificar(Path pasta) throws IOException {
        List<Gabarito> gabaritos = Gabarito.readAll(pasta);
        var erros = new ArrayList<>(new GabaritoCheck(pasta.resolve("gabarito.schema.json")).check(gabaritos));
        var generator = new MarkdownGenerator();
        for (Gabarito g : gabaritos) {
            Path md = g.markdownTarget();
            String atual = Files.exists(md) ? Files.readString(md).replace("\r\n", "\n") : "";
            if (!atual.equals(generator.render(g))) {
                erros.add(md.getFileName() + " está diferente do que " + g.nome() + " gera. Altere o YAML e rode 'gerar'; não edite o Markdown.");
            }
        }
        erros.forEach(e -> System.out.println("ERRO " + e));
        System.out.println(gabaritos.size() + " gabarito(s), " + gabaritos.stream().mapToInt(g -> g.itens().size()).sum()
                + " item(ns), " + erros.size() + " erro(s)");
        return erros.isEmpty() ? 0 : 1;
    }

    static int executar(List<String> args) throws IOException, InterruptedException {
        if (args.isEmpty()) {
            System.err.println("uso: executar cenario.yaml [--n N] [--modelo id] [--claude exe] [--saida pasta] [--preparar-so] [--aceitar-pistas]");
            return 2;
        }
        Cenario cenario = Cenario.read(Path.of(args.getFirst()));
        int n = cenario.n();
        String modelo = "claude-sonnet-5-5";
        String exe = null;
        Path saida = null;
        boolean preparar = false;
        boolean aceitarPistas = false;
        for (int i = 1; i < args.size(); i++) {
            switch (args.get(i)) {
                case "--n" -> n = Integer.parseInt(args.get(++i));
                case "--modelo" -> modelo = args.get(++i);
                case "--claude" -> exe = args.get(++i);
                case "--saida" -> saida = Path.of(args.get(++i));
                case "--preparar-so" -> preparar = true;
                case "--aceitar-pistas" -> aceitarPistas = true;
                default -> throw new IllegalArgumentException("argumento desconhecido: " + args.get(i));
            }
        }
        if (exe == null) {
            exe = Bateria.variavel(Bateria.VAR_EXE);
        }
        if (!preparar && (exe == null || !Files.isRegularFile(Path.of(exe)))) {
            System.err.println("Informe o executável do Claude Code em --claude ou em " + Bateria.VAR_EXE + ".");
            return 2;
        }
        // ADR-0016: a checagem de pistas no framework roda antes de gastar cota e barra a execução
        long pistas = PistasCheck.of(Gabarito.readAll(Path.of("benchmark/gabarito")), Path.of("benchmark/pistas-permitidas.yaml"), null)
                .scan(Path.of("").toAbsolutePath(), Path.of("framework")).size();
        if (pistas > 0 && !preparar && !aceitarPistas) {
            System.err.println("A checagem de pistas achou " + pistas + " erro(s) em framework/ (rode 'pistas'). Corrija antes de executar,"
                    + " ou use --aceitar-pistas só em spike, ciente de que o resultado pode estar contaminado.");
            return 1;
        }
        Path destino = saida != null ? saida : Bateria.saidaPadrao(cenario, modelo);
        return new Bateria(Path.of("").toAbsolutePath(), cenario, modelo, n, destino).executar(exe, preparar, pistas);
    }

    static int pistas(List<String> args) {
        Path framework = Path.of("framework");
        Path gabarito = Path.of("benchmark/gabarito");
        Path permitidas = Path.of("benchmark/pistas-permitidas.yaml");
        Path referencia = Path.of("reference-app");
        boolean avisos = false;
        for (int i = 0; i < args.size(); i++) {
            switch (args.get(i)) {
                case "--framework" -> framework = Path.of(args.get(++i));
                case "--gabarito" -> gabarito = Path.of(args.get(++i));
                case "--permitidas" -> permitidas = Path.of(args.get(++i));
                case "--referencia" -> referencia = Path.of(args.get(++i));
                case "--avisos" -> avisos = true;
                default -> throw new IllegalArgumentException("argumento desconhecido: " + args.get(i));
            }
        }
        var check = PistasCheck.of(Gabarito.readAll(gabarito), permitidas, referencia);
        List<PistasCheck.Pista> pistas = check.scan(Path.of("").toAbsolutePath(), framework);
        long erros = pistas.stream().filter(p -> p.nivel() == PistasCheck.Nivel.ERRO).count();
        pistas.stream().filter(p -> p.nivel() == PistasCheck.Nivel.ERRO)
                .forEach(p -> System.out.println("ERRO  " + p.arquivo() + ":" + p.linha() + "  \"" + p.trecho() + "\"  (" + p.origem() + ")"));
        var avisosPorTrecho = new TreeMap<String, Integer>();
        pistas.stream().filter(p -> p.nivel() == PistasCheck.Nivel.AVISO)
                .forEach(p -> avisosPorTrecho.merge(p.trecho(), 1, Integer::sum));
        if (avisos) {
            pistas.stream().filter(p -> p.nivel() == PistasCheck.Nivel.AVISO)
                    .forEach(p -> System.out.println("AVISO " + p.arquivo() + ":" + p.linha() + "  \"" + p.trecho() + "\"  (" + p.origem() + ")"));
        } else if (!avisosPorTrecho.isEmpty()) {
            System.out.println("AVISO domínio da aplicação de referência no framework (não barra; --avisos lista cada um):");
            for (Map.Entry<String, Integer> e : avisosPorTrecho.entrySet()) {
                System.out.println("      " + e.getKey() + ": " + e.getValue());
            }
        }
        System.out.println(erros + " erro(s), " + (pistas.size() - erros) + " aviso(s)");
        return erros == 0 ? 0 : 1;
    }
}
