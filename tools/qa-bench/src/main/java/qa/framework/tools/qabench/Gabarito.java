package qa.framework.tools.qabench;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Um arquivo de gabarito em YAML (ADR-0016): a fonte de um Markdown gerado na mesma pasta. */
public record Gabarito(Path source, JsonNode root) {

    private static final ObjectMapper YAML = YAMLMapper.builder().build();

    public static Gabarito read(Path file) {
        try {
            return new Gabarito(file, YAML.readTree(Files.readString(file)));
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler " + file, e);
        }
    }

    /** Lê todos os gabaritos (*.yaml com o campo tipo) de uma pasta, em ordem de nome. */
    public static List<Gabarito> readAll(Path dir) {
        var result = new ArrayList<Gabarito>();
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".yaml"))
                    .sorted()
                    .map(Gabarito::read)
                    .filter(g -> g.root().has("tipo"))
                    .forEach(result::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }

    public String tipo() {
        return root.path("tipo").asString();
    }

    /** Caminho do Markdown gerado, ao lado do YAML. */
    public Path markdownTarget() {
        return source.resolveSibling(root.path("gera").asString());
    }

    public List<JsonNode> itens() {
        var list = new ArrayList<JsonNode>();
        root.path("itens").forEach(list::add);
        return list;
    }

    public List<JsonNode> secoes() {
        var list = new ArrayList<JsonNode>();
        root.path("secoes").forEach(list::add);
        return list;
    }

    public String nome() {
        return source.getFileName().toString();
    }
}
