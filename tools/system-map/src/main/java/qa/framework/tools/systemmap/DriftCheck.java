package qa.framework.tools.systemmap;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static qa.framework.tools.systemmap.SystemMap.each;
import static qa.framework.tools.systemmap.SystemMap.texts;

/**
 * MAPA-008 (ADR-0007): drift entre o código (documento {@code ComponentFacts}, gerado pelo extrator) e o que o time
 * declarou no {@code Component}. Compara nos dois sentidos o que o extrator sabe ler: entidades de que o componente é
 * dono, índices dessas entidades, operações REST e tópicos produzidos e consumidos (com o grupo).
 */
final class DriftCheck {

    private final SystemMap map;
    private final List<Finding> findings = new ArrayList<>();

    DriftCheck(SystemMap map) {
        this.map = map;
    }

    List<Finding> check() {
        map.facts().forEach((name, facts) -> {
            MapDocument declared = map.components().get(name);
            if (declared == null) {
                findings.add(drift(name, "Há fatos extraídos do código do componente, mas nenhum component.yaml com metadata.name '%s'.".formatted(name),
                        "Crie o component.yaml com a skill qa-mapa-sistema, partindo do component.generated.yaml."));
                return;
            }
            entities(name, declared.spec(), facts.spec());
            indexes(name, declared.spec(), facts.spec());
            operations(name, declared.spec(), facts.spec());
            topics(name, declared.spec(), facts.spec());
        });
        return findings;
    }

    private void entities(String name, JsonNode declared, JsonNode facts) {
        Map<String, String> inCode = byKey(facts.path("entities"), e -> e.path("name").asString());
        var owned = new ArrayList<String>();
        each(declared.path("entities")).forEach(e -> owned.add(e.path("name").asString()));
        inCode.forEach((entity, evidence) -> {
            if (!owned.contains(entity)) {
                findings.add(drift(name, "O código tem a entidade persistida %s (%s), mas o mapa não a declara em entities.".formatted(entity, evidence),
                        "Declare a entidade (store, identity, concurrencyControl, máquina de estados) ou explique em notes por que ela não é do componente."));
            }
        });
        owned.forEach(entity -> {
            if (!inCode.containsKey(entity) && !facts.path("entities").isEmpty()) {
                findings.add(drift(name, "O mapa declara a entidade %s, mas o extrator não a encontrou no código (@Entity/@Document).".formatted(entity),
                        "Confira se a entidade foi renomeada ou removida e atualize o mapa."));
            }
        });
    }

    private void indexes(String name, JsonNode declared, JsonNode facts) {
        // chave normalizada (created_at = createdAt) → texto para a mensagem
        var declaredIndexes = new LinkedHashMap<String, String>();
        each(declared.path("entities")).forEach(e -> each(e.path("indexes")).forEach(i ->
                declaredIndexes.put(e.path("name").asString() + " " + normalizeFields(texts(i.path("fields"))),
                        e.path("name").asString() + " " + texts(i.path("fields")))));
        var codeIndexes = new LinkedHashMap<String, JsonNode>();
        each(facts.path("indexes")).forEach(i -> codeIndexes.put(i.path("entity").asString() + " " + normalizeFields(texts(i.path("fields"))), i));
        codeIndexes.forEach((key, index) -> {
            String entity = index.path("entity").asString();
            boolean ownedEntity = each(declared.path("entities")).stream().anyMatch(e -> e.path("name").asString().equals(entity));
            if (ownedEntity && !declaredIndexes.containsKey(key)) {
                findings.add(drift(name, "O banco tem o índice %s %s (%s), mas o mapa não o declara em entities[].indexes.".formatted(
                                entity, texts(index.path("fields")), index.path("evidence").asString()),
                        "Declare o índice no mapa: a análise de performance (PF) usa essa lista para saber quais consultas são cobertas."));
            }
        });
        declaredIndexes.forEach((key, label) -> {
            if (!codeIndexes.containsKey(key)) {
                findings.add(drift(name, "O mapa declara o índice %s, mas não há migração que o crie.".formatted(label),
                        "Confira as migrações (db/migration). Se o índice não existe, remova-o do mapa e avalie o risco de performance."));
            }
        });
    }

    private void operations(String name, JsonNode declared, JsonNode facts) {
        Map<String, String> inCode = byKey(facts.path("apiOperations"), o -> o.path("method").asString() + " " + normalizePath(o.path("path").asString()));
        var inMap = new ArrayList<String>();
        each(declared.path("apis").path("provides")).forEach(api -> each(api.path("operations")).forEach(o ->
                inMap.add(o.path("method").asString() + " " + normalizePath(o.path("path").asString()))));
        inCode.forEach((op, evidence) -> {
            if (!inMap.contains(op)) {
                findings.add(drift(name, "O código expõe %s (%s), mas o mapa não declara essa operação em apis.provides.".formatted(op, evidence),
                        "Declare a operação (id, idempotência, entidades lidas e escritas). Sem isso, a análise de risco não sabe que ela existe."));
            }
        });
        inMap.forEach(op -> {
            if (!inCode.containsKey(op)) {
                findings.add(drift(name, "O mapa declara %s, mas o extrator não encontrou essa rota no código.".formatted(op),
                        "Confira se a rota mudou ou foi removida e atualize o mapa e o contrato."));
            }
        });
    }

    private void topics(String name, JsonNode declared, JsonNode facts) {
        Map<String, String> producedInCode = byKey(facts.path("topicsProduced"), t -> t.path("name").asString());
        var producedInMap = new ArrayList<String>();
        each(declared.path("topics").path("produces")).forEach(t -> producedInMap.add(t.path("name").asString()));
        producedInCode.forEach((topic, evidence) -> {
            if (!producedInMap.contains(topic)) {
                findings.add(drift(name, "O código publica em %s (%s), mas o mapa não declara o tópico em topics.produces.".formatted(topic, evidence),
                        topic.startsWith("unresolved:") ? "O extrator não resolveu o nome do tópico: confira à mão e declare-o."
                                : "Declare o tópico (chave, schema, ordem, entrega). Consumidores e a análise de impacto dependem disso."));
            }
        });
        producedInMap.forEach(topic -> {
            if (!producedInCode.containsKey(topic)) {
                findings.add(drift(name, "O mapa declara que o componente publica em %s, mas o extrator não encontrou a publicação no código.".formatted(topic),
                        "Confira se a publicação mudou ou foi removida e atualize o mapa."));
            }
        });

        Map<String, String> consumedInCode = byKey(facts.path("topicsConsumed"), t -> t.path("name").asString() + " (grupo " + t.path("group").asString() + ")");
        var consumedInMap = new ArrayList<String>();
        each(declared.path("topics").path("consumes")).forEach(t ->
                consumedInMap.add(t.path("name").asString() + " (grupo " + t.path("group").asString() + ")"));
        consumedInCode.forEach((topic, evidence) -> {
            if (!consumedInMap.contains(topic)) {
                findings.add(drift(name, "O código consome %s (%s), mas o mapa não declara esse consumo em topics.consumes.".formatted(topic, evidence),
                        "Declare o consumo (grupo, idempotência, ordem, retry, DLQ). O produtor precisa saber que você depende do evento."));
            }
        });
        consumedInMap.forEach(topic -> {
            if (!consumedInCode.containsKey(topic)) {
                findings.add(drift(name, "O mapa declara o consumo de %s, mas o extrator não encontrou o @KafkaListener correspondente.".formatted(topic),
                        "Confira o tópico e o groupId no código e atualize o mapa."));
            }
        });
    }

    private static Map<String, String> byKey(JsonNode array, java.util.function.Function<JsonNode, String> key) {
        var map = new LinkedHashMap<String, String>();
        each(array).forEach(item -> map.putIfAbsent(key.apply(item), item.path("evidence").asString("")));
        return map;
    }

    /** {id} e {paymentId} são a mesma rota; barra final não conta. */
    static String normalizePath(String path) {
        String p = path.replaceAll("\\{[^}]*}", "{}");
        return p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }

    /** created_at e createdAt são o mesmo campo. */
    static String normalizeFields(List<String> fields) {
        return fields.stream().map(f -> f.replace("_", "").toLowerCase(Locale.ROOT)).toList().toString();
    }

    private static Finding drift(String component, String fact, String action) {
        return Finding.erro("MAPA-008", "Componente " + component, fact + " (drift entre o código e o mapa)", action);
    }
}
