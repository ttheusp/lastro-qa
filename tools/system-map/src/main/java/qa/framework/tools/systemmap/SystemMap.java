package qa.framework.tools.systemmap;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.StreamSupport;

/** Visão agregada do mapa: domínios e componentes por nome, com consultas usadas pelas regras e pelo renderer. */
public final class SystemMap {

    private final Map<String, MapDocument> components = new LinkedHashMap<>();
    private final Map<String, MapDocument> domains = new LinkedHashMap<>();
    private final Map<String, MapDocument> facts = new LinkedHashMap<>();

    public SystemMap(List<MapDocument> docs) {
        for (MapDocument doc : docs) {
            switch (doc.kind()) {
                case "Component" -> components.put(doc.name(), doc);
                case "Domain" -> domains.put(doc.name(), doc);
                case "ComponentFacts" -> facts.put(doc.name(), doc);
                default -> { }
            }
        }
    }

    public Map<String, MapDocument> components() { return components; }

    public Map<String, MapDocument> domains() { return domains; }

    /** Fatos extraídos do código (component.generated.yaml), por componente: entrada da regra MAPA-008. */
    public Map<String, MapDocument> facts() { return facts; }

    /** Entidade e componente dono. */
    public record OwnedEntity(String owner, JsonNode entity) {
        public String name() { return entity.path("name").asString(); }
        public JsonNode stateMachine() { return entity.path("stateMachine"); }
    }

    /** Acesso declarado de um componente a uma entidade. */
    public record Access(String component, JsonNode access) {
        public String entity() { return access.path("entity").asString(); }
        public String mode() { return access.path("mode").asString(); }
        public String via() { return access.path("via").asString(); }
        public boolean writes() { return !mode().equals("read"); }
        public List<String> fields() { return texts(access.path("fields")); }
        public List<String> transitions() { return texts(access.path("transitions")); }
    }

    public List<OwnedEntity> entities() {
        var result = new ArrayList<OwnedEntity>();
        components.forEach((name, doc) -> each(doc.spec().path("entities")).forEach(e -> result.add(new OwnedEntity(name, e))));
        return result;
    }

    public Optional<OwnedEntity> entity(String name) {
        return entities().stream().filter(e -> e.name().equals(name)).findFirst();
    }

    public List<Access> accesses() {
        var result = new ArrayList<Access>();
        components.forEach((name, doc) -> each(doc.spec().path("entityAccess")).forEach(a -> result.add(new Access(name, a))));
        return result;
    }

    public List<String> producersOf(String topic) {
        return components.entrySet().stream()
                .filter(c -> each(c.getValue().spec().path("topics").path("produces")).stream()
                        .anyMatch(t -> t.path("name").asString().equals(topic)))
                .map(Map.Entry::getKey).toList();
    }

    public List<String> consumersOf(String topic) {
        return components.entrySet().stream()
                .filter(c -> each(c.getValue().spec().path("topics").path("consumes")).stream()
                        .anyMatch(t -> t.path("name").asString().equals(topic)))
                .map(Map.Entry::getKey).toList();
    }

    public Optional<JsonNode> providedApi(String component, String apiId) {
        return Optional.ofNullable(components.get(component))
                .flatMap(doc -> each(doc.spec().path("apis").path("provides")).stream()
                        .filter(api -> api.path("id").asString().equals(apiId)).findFirst());
    }

    public static List<JsonNode> each(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        return StreamSupport.stream(arrayNode.spliterator(), false).toList();
    }

    public static List<String> texts(JsonNode arrayNode) {
        return each(arrayNode).stream().map(JsonNode::asString).toList();
    }
}
