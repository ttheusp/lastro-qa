package qa.framework.tools.systemmap;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;

/** Documento YAML do mapa do sistema já lido (Domain, Component ou ComponentFacts). */
public record MapDocument(Path source, JsonNode node) {

    public String kind() {
        return node.path("kind").asString("");
    }

    public String name() {
        return node.path("metadata").path("name").asString("");
    }

    public JsonNode spec() {
        return node.path("spec");
    }

    public String label() {
        return kind() + ":" + name();
    }
}
