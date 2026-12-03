package qa.framework.tools.qabench;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A cópia da aplicação de referência em que o agente avaliado trabalha (ADR-0016, seção 2, passos 1 a 4):
 * fora do repositório, sem o que vaza a resposta e conferida contra os marcadores proibidos.
 */
public final class CopiaIsolada {

    private static final Set<String> PASTAS_NAO_COPIADAS = Set.of("build", ".gradle", "node_modules", "out", ".git", ".idea");
    private static final Set<String> TEXTO = Set.of(
            "md", "java", "kts", "kt", "gradle", "yaml", "yml", "json", "txt", "properties", "xml", "feature", "sql", "sh", "ps1", "toml");

    private CopiaIsolada() { }

    /** Copia a árvore, sem pastas de build e sem o que o cenário manda remover. */
    public static void copiar(Path origem, Path destino) throws IOException {
        Files.walkFileTree(origem, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!dir.equals(origem) && PASTAS_NAO_COPIADAS.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                Files.createDirectories(destino.resolve(origem.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, destino.resolve(origem.relativize(file).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** Aplica remover_da_copia: caminhos relativos (pasta ou arquivo) e "tag:X" (arquivos com @Tag("X")). */
    public static List<String> remover(Path copia, List<String> regras) throws IOException {
        var removidos = new ArrayList<String>();
        for (String regra : regras) {
            if (regra.startsWith("tag:")) {
                String tag = "@Tag(\"" + regra.substring(4) + "\")";
                for (Path f : arquivosDeTexto(copia)) {
                    if (ler(f).contains(tag)) {
                        Files.delete(f);
                        removidos.add(rel(copia, f));
                    }
                }
            } else {
                Path alvo = copia.resolve(regra);
                if (Files.exists(alvo)) {
                    apagar(alvo);
                    removidos.add(regra);
                }
            }
        }
        return removidos;
    }

    /** Aplica substituir_na_copia em todos os arquivos de texto. Devolve os arquivos alterados. */
    public static List<String> substituir(Path copia, List<Cenario.Substituicao> subs) throws IOException {
        var alterados = new ArrayList<String>();
        for (Path f : arquivosDeTexto(copia)) {
            String original = ler(f);
            String s = original;
            for (Cenario.Substituicao sub : subs) {
                s = sub.regex().matcher(s).replaceAll(Matcher.quoteReplacement(sub.por()));
            }
            if (!s.equals(original)) {
                Files.writeString(f, s);
                alterados.add(rel(copia, f));
            }
        }
        return alterados;
    }

    /** Checagem de contaminação: cada ocorrência de marcador proibido, como "arquivo:linha: trecho". */
    public static List<String> contaminacao(Path copia, List<Pattern> marcadores) throws IOException {
        var achados = new ArrayList<String>();
        for (Path f : arquivosDeTexto(copia)) {
            String[] linhas = ler(f).split("\n", -1);
            for (int i = 0; i < linhas.length; i++) {
                for (Pattern p : marcadores) {
                    Matcher m = p.matcher(linhas[i]);
                    if (m.find()) {
                        achados.add(rel(copia, f) + ":" + (i + 1) + ": " + m.group());
                    }
                }
            }
        }
        return achados;
    }

    static List<Path> arquivosDeTexto(Path raiz) throws IOException {
        try (Stream<Path> files = Files.walk(raiz)) {
            return files.filter(Files::isRegularFile)
                    .filter(f -> !raiz.relativize(f).toString().replace('\\', '/').startsWith(".git/"))
                    .filter(f -> {
                        String nome = f.getFileName().toString();
                        int dot = nome.lastIndexOf('.');
                        return dot > 0 && TEXTO.contains(nome.substring(dot + 1).toLowerCase(Locale.ROOT))
                                || nome.equals("gradlew") || nome.startsWith(".gitlab-ci");
                    })
                    .sorted()
                    .toList();
        }
    }

    static void apagar(Path alvo) throws IOException {
        if (!Files.exists(alvo)) {
            return;
        }
        try (Stream<Path> files = Files.walk(alvo)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                p.toFile().setWritable(true);
                Files.delete(p);
            }
        }
    }

    private static String ler(Path f) {
        try {
            return Files.readString(f);
        } catch (MalformedInputException e) {
            return "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String rel(Path raiz, Path f) {
        return raiz.relativize(f).toString().replace('\\', '/');
    }
}
