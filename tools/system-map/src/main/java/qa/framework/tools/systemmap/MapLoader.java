package qa.framework.tools.systemmap;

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

/** Lê os documentos do mapa a partir de arquivos ou diretórios (busca recursiva por domain.yaml e component*.yaml). */
public final class MapLoader {

    private final ObjectMapper yaml = YAMLMapper.builder().build();

    public List<MapDocument> load(List<Path> paths) {
        var docs = new ArrayList<MapDocument>();
        for (Path path : paths) {
            if (Files.isDirectory(path)) {
                try (Stream<Path> files = Files.walk(path)) {
                    files.filter(MapLoader::isMapFile).sorted().forEach(f -> docs.add(read(f)));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            } else {
                docs.add(read(path));
            }
        }
        return docs;
    }

    static boolean isMapFile(Path file) {
        String name = file.getFileName().toString();
        boolean ignored = file.toString().replace('\\', '/').contains("/build/");
        return !ignored && (name.equals("domain.yaml") || name.equals("component.yaml") || name.equals("component.generated.yaml"));
    }

    private MapDocument read(Path file) {
        try {
            JsonNode node = yaml.readTree(Files.readString(file));
            return new MapDocument(file, node);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler " + file, e);
        }
    }
}
