package qa.framework.tools.evidence;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Um {@code evidence.json} no formato canônico (framework/em-espera/schemas/evidence.schema.json, ADR-0011). */
public record EvidenceFile(Path path, JsonNode json) {

    static final JsonMapper JSON = JsonMapper.builder().build();

    /** Encontra todos os {@code evidence.json} nos caminhos (arquivos ou diretórios, recursivo), em ordem estável. */
    public static List<EvidenceFile> load(List<Path> inputs) {
        var files = new ArrayList<Path>();
        for (Path input : inputs) {
            if (Files.isRegularFile(input)) {
                files.add(input);
            } else if (Files.isDirectory(input)) {
                try (Stream<Path> s = Files.walk(input)) {
                    s.filter(p -> p.getFileName().toString().equals("evidence.json")).forEach(files::add);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        return files.stream().sorted().map(EvidenceFile::read).toList();
    }

    static EvidenceFile read(Path file) {
        try {
            return new EvidenceFile(file, JSON.readTree(Files.readString(file)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    JsonNode traceability() {
        return json.path("traceability");
    }

    String story() {
        return traceability().path("story").asString("");
    }

    String layer() {
        return traceability().path("layer").asString("");
    }

    String result() {
        return json.path("execution").path("result").asString("");
    }

    List<String> ids(String field) {
        var ids = new ArrayList<String>();
        traceability().path(field).forEach(n -> ids.add(n.asString()));
        return ids;
    }

    /** Todos os REGRA-n, CA-n e RISCO-n citados pela evidência. */
    List<String> traceIds() {
        var ids = new ArrayList<String>();
        ids.addAll(ids("rules"));
        ids.addAll(ids("acceptanceCriteria"));
        ids.addAll(ids("risks"));
        return ids;
    }

    /** {@code ClasseSimples#metodo [parâmetros]}: identifica a execução para quem lê o relatório. */
    String label() {
        JsonNode test = traceability().path("test");
        String className = test.path("className").asString("?");
        String simple = className.substring(className.lastIndexOf('.') + 1);
        String params = test.path("parameters").isString() ? " [" + test.path("parameters").asString() + "]" : "";
        return simple + "#" + test.path("methodName").asString("?") + params;
    }

    int stateCount() {
        int count = 0;
        for (JsonNode step : json.path("steps")) {
            count += step.path("states").size();
        }
        return count;
    }
}
