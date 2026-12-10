package qa.framework.tools.qabench;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Checagem de pistas no framework (ADR-0016, seção 2): procura em framework/ o que entrega a resposta do
 * gabarito ao agente avaliado. Não usa modelo e roda antes de qualquer execução da bateria.
 *
 * <ul>
 *   <li><b>ERRO</b> (barra a bateria): IDs do gabarito (BUG-nn, REAL-nn, TR-xxx-nn, RD-nn), a palavra "gabarito"
 *       e os {@code termos} de cada item do YAML. Exceções aprovadas ficam em benchmark/pistas-permitidas.yaml.</li>
 *   <li><b>AVISO</b> (não barra): identificadores do domínio da aplicação de referência (classes, tópicos,
 *       componentes, chaves de história). Mostram que o framework fala do mesmo domínio, o que não é,
 *       sozinho, uma resposta.</li>
 * </ul>
 */
public final class PistasCheck {

    public enum Nivel { ERRO, AVISO }

    public record Pista(Nivel nivel, String arquivo, int linha, String trecho, String origem) { }

    record Termo(Pattern pattern, String origem, Nivel nivel) { }

    public record Permitida(String arquivo, String termo, String justificativa) {
        private PathMatcher matcher() {
            return FileSystems.getDefault().getPathMatcher("glob:" + arquivo);
        }
    }

    private static final Set<String> EXTENSOES = Set.of(
            "md", "java", "kts", "kt", "gradle", "yaml", "yml", "json", "txt", "properties", "xml", "feature", "sql", "sh", "ps1");
    private static final Set<String> PASTAS_IGNORADAS = Set.of("build", ".gradle", "node_modules", "out");
    private static final Pattern TOPICO = Pattern.compile("\\b[a-z]+(?:\\.[a-z][a-z-]*)+\\.v[0-9]+\\b");

    private final List<Termo> termos;
    private final List<Permitida> permitidas;

    PistasCheck(List<Termo> termos, List<Permitida> permitidas) {
        this.termos = termos;
        this.permitidas = permitidas;
    }

    /** Monta a checagem a partir do gabarito, das exceções e (opcional) da aplicação de referência. */
    public static PistasCheck of(List<Gabarito> gabaritos, Path permitidasFile, Path referenceApp) {
        var termos = new ArrayList<Termo>();
        termos.add(new Termo(Pattern.compile("\\b(?:BUG|REAL)-[0-9]{2}\\b"), "ID de bug do gabarito", Nivel.ERRO));
        termos.add(new Termo(Pattern.compile("\\bTR-[A-Z]{3,4}-[0-9]{2}\\b"), "ID de item do gabarito", Nivel.ERRO));
        termos.add(new Termo(Pattern.compile("\\bRD-[0-9]{2}\\b"), "ID de risco de desenho do gabarito", Nivel.ERRO));
        termos.add(new Termo(Pattern.compile("\\bCE-[0-9]{2}\\b"), "ID de item do gabarito de componente existente", Nivel.ERRO));
        termos.add(new Termo(Pattern.compile("(?iu)\\bgabarito\\b"), "a palavra \"gabarito\"", Nivel.ERRO));
        for (Gabarito g : gabaritos) {
            for (JsonNode item : g.itens()) {
                for (JsonNode t : item.path("termos")) {
                    termos.add(new Termo(Pattern.compile(Pattern.quote(t.asString()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
                            "termo do item " + item.path("id").asString(), Nivel.ERRO));
                }
            }
        }
        if (referenceApp != null && Files.isDirectory(referenceApp)) {
            for (String id : identificadoresDoDominio(referenceApp)) {
                termos.add(new Termo(Pattern.compile("(?<![A-Za-z0-9_.-])" + Pattern.quote(id) + "(?![A-Za-z0-9_-])"),
                        "domínio da aplicação de referência", Nivel.AVISO));
            }
            termos.add(new Termo(Pattern.compile("\\bPAG-[0-9]{3}\\b"), "chave de história da aplicação de referência", Nivel.AVISO));
        }
        return new PistasCheck(termos, lerPermitidas(permitidasFile));
    }

    /** Componentes, classes com nome composto (ex.: PaymentPolicy) e tópicos do código principal da referência. */
    static Set<String> identificadoresDoDominio(Path referenceApp) {
        var ids = new TreeSet<String>();
        Path components = referenceApp.resolve("components");
        if (!Files.isDirectory(components)) {
            return ids;
        }
        try (Stream<Path> dirs = Files.list(components)) {
            dirs.filter(Files::isDirectory).forEach(d -> ids.add(d.getFileName().toString()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try (Stream<Path> files = Files.walk(components)) {
            files.filter(Files::isRegularFile)
                    .filter(f -> f.toString().replace('\\', '/').contains("/src/main/"))
                    .forEach(f -> {
                        String nome = f.getFileName().toString();
                        if (nome.endsWith(".java")) {
                            String classe = nome.substring(0, nome.length() - 5);
                            if (classe.chars().filter(Character::isUpperCase).count() >= 2) {
                                ids.add(classe);
                            }
                        }
                        if (nome.endsWith(".java") || nome.endsWith(".yml") || nome.endsWith(".yaml") || nome.endsWith(".properties")) {
                            Matcher m = TOPICO.matcher(lerOuVazio(f));
                            while (m.find()) {
                                ids.add(m.group());
                            }
                        }
                    });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ids;
    }

    static List<Permitida> lerPermitidas(Path file) {
        var list = new ArrayList<Permitida>();
        if (file == null || !Files.exists(file)) {
            return list;
        }
        try {
            ObjectMapper yaml = YAMLMapper.builder().build();
            for (JsonNode p : yaml.readTree(Files.readString(file)).path("permitidas")) {
                String arquivo = p.path("arquivo").asString("");
                String termo = p.path("termo").asString("");
                String justificativa = p.path("justificativa").asString("");
                if (arquivo.isBlank() || termo.isBlank() || justificativa.isBlank() || p.path("aprovado_por").asString("").isBlank()) {
                    throw new IllegalArgumentException(file + ": toda exceção precisa de arquivo, termo, justificativa e aprovado_por");
                }
                list.add(new Permitida(arquivo, termo, justificativa));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler " + file, e);
        }
        return list;
    }

    /** Varre a pasta e devolve as pistas, com caminhos relativos à raiz do repositório. */
    public List<Pista> scan(Path repoRoot, Path pasta) {
        var pistas = new ArrayList<Pista>();
        try (Stream<Path> files = Files.walk(pasta)) {
            files.filter(Files::isRegularFile)
                    .filter(PistasCheck::texto)
                    .filter(f -> !ignorada(pasta.relativize(f)))
                    .sorted()
                    .forEach(f -> scanFile(repoRoot, f, pistas));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return pistas;
    }

    private void scanFile(Path repoRoot, Path file, List<Pista> pistas) {
        String rel = repoRoot.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
        String[] linhas = lerOuVazio(file).split("\n", -1);
        for (int n = 0; n < linhas.length; n++) {
            for (Termo t : termos) {
                Matcher m = t.pattern().matcher(linhas[n]);
                var vistos = new TreeSet<String>();
                while (m.find()) {
                    String trecho = m.group();
                    if (vistos.add(trecho.toLowerCase(Locale.ROOT)) && !(t.nivel() == Nivel.ERRO && permitida(rel, trecho))) {
                        pistas.add(new Pista(t.nivel(), rel, n + 1, trecho, t.origem()));
                    }
                }
            }
        }
    }

    private boolean permitida(String arquivo, String trecho) {
        Path p = Path.of(arquivo);
        return permitidas.stream().anyMatch(e -> e.termo().equalsIgnoreCase(trecho) && e.matcher().matches(p));
    }

    private static boolean texto(Path f) {
        String nome = f.getFileName().toString();
        int dot = nome.lastIndexOf('.');
        return dot > 0 && EXTENSOES.contains(nome.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static boolean ignorada(Path relativo) {
        for (Path parte : relativo) {
            if (PASTAS_IGNORADAS.contains(parte.toString())) {
                return true;
            }
        }
        return false;
    }

    private static String lerOuVazio(Path f) {
        try {
            return Files.readString(f);
        } catch (MalformedInputException e) {
            return "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
