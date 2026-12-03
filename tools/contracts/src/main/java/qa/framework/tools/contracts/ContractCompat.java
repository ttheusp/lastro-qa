package qa.framework.tools.contracts;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Compatibilidade de um contrato com a versão anterior (ADR-0008, item 5: "Evolução"). Compara dois documentos do
 * mesmo contrato, um JSON Schema de evento ou um OpenAPI, e classifica cada diferença.
 *
 * <p>As regras de ERRO são as do ADR-0008, aplicadas do mesmo jeito em requisição, resposta e evento: <b>remover um
 * campo, estreitar um tipo, adicionar um campo obrigatório ou alterar os valores de um enum fechado</b>. Tudo isso
 * exige um {@code v<N>} novo (tópico ou caminho) ou uma MAJOR do contrato. Com a MAJOR do OpenAPI aumentada
 * ({@code info.version}), os ERROs viram AVISO, com a MAJOR citada.
 *
 * <pre>
 * CC-01 ERRO   campo removido
 * CC-02 ERRO   tipo estreitado (tipo, null retirado, format, pattern novo, limite mais restrito, additionalProperties fechado)
 * CC-03 ERRO   campo ou parâmetro obrigatório adicionado (ou opcional que virou obrigatório)
 * CC-04 ERRO   valores de enum (ou const) alterados
 * CC-05 ERRO   operação removida (OpenAPI) ou contrato removido
 * CC-06 AVISO  status de resposta removido (OpenAPI)
 * CC-07 AVISO  pattern alterado (pode estreitar: revise)
 * CC-08 AVISO  composição (oneOf/anyOf/allOf) com número de ramos diferente: revise à mão
 * CC-09 AVISO  ampliação que quebra quem lê: campo obrigatório que virou opcional, tipo ampliado (inclui null)
 * CC-10 ERRO   campo opcional novo num objeto fechado (consumidores com cópia do contrato rejeitam o campo; decisão do mantenedor, 02/12)
 * </pre>
 */
public final class ContractCompat {

    public record Finding(boolean error, String rule, String file, String where, String message) {
        @Override
        public String toString() {
            return (error ? "ERRO " : "AVISO") + " " + rule + " " + file + " " + where + ": " + message;
        }
    }

    private static final List<String> UPPER_LIMITS = List.of("maxLength", "maxItems", "maxProperties", "maximum", "exclusiveMaximum");
    private static final List<String> LOWER_LIMITS = List.of("minLength", "minItems", "minProperties", "minimum", "exclusiveMinimum");
    private static final Set<String> METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options", "trace");

    private final String file;
    private final JsonNode oldRoot;
    private final JsonNode newRoot;
    private final List<Finding> findings = new ArrayList<>();
    private final Set<String> visited = new HashSet<>();

    private ContractCompat(String file, JsonNode oldRoot, JsonNode newRoot) {
        this.file = file;
        this.oldRoot = oldRoot;
        this.newRoot = newRoot;
    }

    /** Compara a versão anterior ({@code old}) com a atual ({@code neu}) do mesmo arquivo de contrato. */
    public static List<Finding> compare(String file, JsonNode old, JsonNode neu) {
        var compat = new ContractCompat(file, old, neu);
        if (old.has("openapi")) {
            compat.openApi();
        } else {
            compat.schema(old, neu, "#");
        }
        return compat.acceptMajor();
    }

    /** O contrato existia na versão anterior e não existe mais. */
    public static Finding removed(String file) {
        return new Finding(true, "CC-05", file, "#", "contrato removido: consumidores da versão anterior perdem o contrato (publique um v<N> novo sem remover o anterior)");
    }

    // ---------------------------------------------------------------- OpenAPI

    private void openApi() {
        JsonNode oldPaths = oldRoot.path("paths");
        JsonNode newPaths = newRoot.path("paths");
        for (String path : names(oldPaths)) {
            for (String method : names(oldPaths.path(path))) {
                if (!METHODS.contains(method)) {
                    continue;
                }
                String op = method.toUpperCase() + " " + path;
                JsonNode newOp = newPaths.path(path).path(method);
                if (newOp.isMissingNode()) {
                    error("CC-05", op, "operação removida");
                    continue;
                }
                JsonNode oldOp = oldPaths.path(path).path(method);
                parameters(op, params(oldPaths.path(path), oldOp, oldRoot), params(newPaths.path(path), newOp, newRoot));
                requestBody(op, deref(oldOp.path("requestBody"), oldRoot), deref(newOp.path("requestBody"), newRoot));
                responses(op, oldOp.path("responses"), newOp.path("responses"));
            }
        }
    }

    private Map<String, JsonNode> params(JsonNode pathItem, JsonNode op, JsonNode root) {
        var byKey = new java.util.LinkedHashMap<String, JsonNode>();
        for (JsonNode source : List.of(pathItem.path("parameters"), op.path("parameters"))) {
            for (JsonNode p : source) {
                JsonNode param = deref(p, root);
                byKey.put(param.path("in").asString("") + ":" + param.path("name").asString(""), param);
            }
        }
        return byKey;
    }

    private void parameters(String op, Map<String, JsonNode> oldParams, Map<String, JsonNode> newParams) {
        newParams.forEach((key, param) -> {
            JsonNode oldParam = oldParams.get(key);
            boolean required = param.path("required").asBoolean(false);
            if (oldParam == null && required) {
                error("CC-03", op + " parâmetro " + key, "parâmetro obrigatório novo");
            } else if (oldParam != null && required && !oldParam.path("required").asBoolean(false)) {
                error("CC-03", op + " parâmetro " + key, "parâmetro opcional virou obrigatório");
            }
            if (oldParam != null) {
                schema(oldParam.path("schema"), param.path("schema"), op + " parâmetro " + key);
            }
        });
    }

    private void requestBody(String op, JsonNode oldBody, JsonNode newBody) {
        if (oldBody.isMissingNode() && newBody.path("required").asBoolean(false)) {
            error("CC-03", op + " requestBody", "corpo obrigatório novo");
        }
        content(op + " requestBody", oldBody.path("content"), newBody.path("content"));
    }

    private void responses(String op, JsonNode oldResponses, JsonNode newResponses) {
        for (String status : names(oldResponses)) {
            String where = op + " " + status;
            JsonNode newResponse = newResponses.path(status);
            if (newResponse.isMissingNode()) {
                warn("CC-06", where, "status de resposta removido");
                continue;
            }
            content(where, deref(oldResponses.path(status), oldRoot).path("content"), deref(newResponse, newRoot).path("content"));
        }
    }

    private void content(String where, JsonNode oldContent, JsonNode newContent) {
        for (String media : names(oldContent)) {
            JsonNode newMedia = newContent.path(media);
            if (newMedia.isMissingNode()) {
                error("CC-01", where + " " + media, "tipo de conteúdo removido");
            } else {
                schema(oldContent.path(media).path("schema"), newMedia.path("schema"), where + " " + media);
            }
        }
    }

    // ---------------------------------------------------------------- JSON Schema

    private void schema(JsonNode oldNode, JsonNode newNode, String where) {
        String oldRef = oldNode.path("$ref").asString(null);
        String newRef = newNode.path("$ref").asString(null);
        if (oldRef != null || newRef != null) {
            if (!visited.add(oldRef + "|" + newRef)) {
                return; // mesmo par de schemas já comparado (referências repetidas ou recursivas)
            }
        }
        JsonNode o = deref(oldNode, oldRoot);
        JsonNode n = deref(newNode, newRoot);
        if (o.isMissingNode() || n.isMissingNode() || o.isBoolean() || n.isBoolean()) {
            return;
        }
        types(o, n, where);
        enums(o, n, where);
        constraints(o, n, where);
        objects(o, n, where);
        if (o.has("items") || n.has("items")) {
            schema(o.path("items"), n.path("items"), where + "[]");
        }
        for (String keyword : List.of("oneOf", "anyOf", "allOf")) {
            JsonNode oldParts = o.path(keyword);
            JsonNode newParts = n.path(keyword);
            if (oldParts.isMissingNode() && newParts.isMissingNode()) {
                continue;
            }
            if (oldParts.size() != newParts.size()) {
                warn("CC-08", where, keyword + " passou de " + oldParts.size() + " para " + newParts.size() + " ramos: revise à mão");
                continue;
            }
            for (int i = 0; i < oldParts.size(); i++) {
                schema(oldParts.get(i), newParts.get(i), where + "/" + keyword + "[" + i + "]");
            }
        }
    }

    private void types(JsonNode o, JsonNode n, String where) {
        Set<String> oldTypes = typeSet(o);
        Set<String> newTypes = typeSet(n);
        if (newTypes.isEmpty()) {
            return; // sem "type" na versão nova: não restringe o tipo
        }
        if (oldTypes.isEmpty()) {
            if (!o.has("enum") && !o.has("const")) {
                error("CC-02", where, "tipo restringido para " + newTypes);
            }
            return;
        }
        var missing = new TreeSet<String>();
        for (String t : oldTypes) {
            if (!newTypes.contains(t) && !(t.equals("integer") && newTypes.contains("number"))) {
                missing.add(t);
            }
        }
        if (!missing.isEmpty()) {
            error("CC-02", where, "tipo estreitado: " + oldTypes + " → " + newTypes + (missing.contains("null") ? " (null deixou de ser aceito)" : ""));
        }
        var added = new TreeSet<>(newTypes);
        added.removeAll(oldTypes);
        if (oldTypes.contains("integer") && added.remove("number")) {
            added.add("number");
        }
        if (!added.isEmpty() && missing.isEmpty()) {
            warn("CC-09", where, "tipo ampliado com " + added + ": quem lê precisa tratar o valor novo");
        }
    }

    private void enums(JsonNode o, JsonNode n, String where) {
        Set<String> oldValues = enumValues(o);
        Set<String> newValues = enumValues(n);
        if (oldValues == null && newValues == null) {
            return;
        }
        if (oldValues == null) {
            error("CC-04", where, "enum novo restringe os valores a " + newValues);
            return;
        }
        if (newValues == null) {
            error("CC-04", where, "enum removido: valores fora de " + oldValues + " passam a ser aceitos");
            return;
        }
        var removed = new TreeSet<>(oldValues);
        removed.removeAll(newValues);
        var added = new TreeSet<>(newValues);
        added.removeAll(oldValues);
        if (!removed.isEmpty() || !added.isEmpty()) {
            error("CC-04", where, "valores do enum alterados" + (removed.isEmpty() ? "" : "; removidos " + removed) + (added.isEmpty() ? "" : "; adicionados " + added));
        }
    }

    private void constraints(JsonNode o, JsonNode n, String where) {
        String oldFormat = o.path("format").asString(null);
        String newFormat = n.path("format").asString(null);
        if (newFormat != null && !newFormat.equals(oldFormat)) {
            error("CC-02", where, oldFormat == null ? "format novo: " + newFormat : "format alterado: " + oldFormat + " → " + newFormat);
        }
        String oldPattern = o.path("pattern").asString(null);
        String newPattern = n.path("pattern").asString(null);
        if (newPattern != null && oldPattern == null) {
            error("CC-02", where, "pattern novo: " + newPattern);
        } else if (newPattern != null && !newPattern.equals(oldPattern)) {
            warn("CC-07", where, "pattern alterado: " + oldPattern + " → " + newPattern + " (pode estreitar: revise)");
        }
        for (String limit : UPPER_LIMITS) {
            if (n.has(limit) && (!o.has(limit) || n.path(limit).asDouble() < o.path(limit).asDouble())) {
                error("CC-02", where, limit + " mais restrito: " + (o.has(limit) ? o.path(limit).asString() : "sem limite") + " → " + n.path(limit).asString());
            }
        }
        for (String limit : LOWER_LIMITS) {
            if (n.has(limit) && (!o.has(limit) || n.path(limit).asDouble() > o.path(limit).asDouble())) {
                error("CC-02", where, limit + " mais restrito: " + (o.has(limit) ? o.path(limit).asString() : "sem limite") + " → " + n.path(limit).asString());
            }
        }
    }

    private void objects(JsonNode o, JsonNode n, String where) {
        JsonNode oldProps = o.path("properties");
        JsonNode newProps = n.path("properties");
        boolean newClosed = closed(n);
        if (!closed(o) && newClosed && (o.has("properties") || o.path("type").asString("").equals("object"))) {
            error("CC-02", where, "additionalProperties fechado: campos extras passam a ser recusados");
        }
        Set<String> oldRequired = strings(o.path("required"));
        Set<String> newRequired = strings(n.path("required"));
        for (String name : names(oldProps)) {
            if (newProps.path(name).isMissingNode()) {
                error("CC-01", where + "." + name, "campo removido");
            } else {
                schema(oldProps.path(name), newProps.path(name), where + "." + name);
            }
        }
        for (String name : newRequired) {
            if (!oldRequired.contains(name)) {
                error("CC-03", where + "." + name, oldProps.has(name) ? "campo opcional virou obrigatório" : "campo obrigatório novo");
            }
        }
        for (String name : oldRequired) {
            if (!newRequired.contains(name) && newProps.has(name)) {
                warn("CC-09", where + "." + name, "campo obrigatório virou opcional: quem lê pode não recebê-lo");
            }
        }
        if (newClosed) {
            for (String name : names(newProps)) {
                if (!oldProps.has(name) && !newRequired.contains(name)) {
                    error("CC-10", where + "." + name, "campo opcional novo num objeto fechado: consumidores com cópia do contrato rejeitam o campo");
                }
            }
        }
    }

    // ---------------------------------------------------------------- utilitários

    private List<Finding> acceptMajor() {
        int oldMajor = major(oldRoot.path("info").path("version").asString(""));
        int newMajor = major(newRoot.path("info").path("version").asString(""));
        if (newMajor > oldMajor && oldMajor >= 0) {
            return findings.stream()
                    .map(f -> f.error() ? new Finding(false, f.rule(), f.file(), f.where(), f.message() + " (aceito: MAJOR " + oldMajor + " → " + newMajor + ")") : f)
                    .toList();
        }
        return findings;
    }

    private static int major(String version) {
        String digits = version.replaceFirst("^[vV]", "").split("\\.")[0];
        return digits.matches("\\d+") ? Integer.parseInt(digits) : -1;
    }

    /** Resolve um $ref local ("#/components/schemas/X"). Referência externa fica como está. */
    private static JsonNode deref(JsonNode node, JsonNode root) {
        JsonNode current = node;
        for (int guard = 0; guard < 20 && current.has("$ref"); guard++) {
            String ref = current.path("$ref").asString("");
            if (!ref.startsWith("#")) {
                return current;
            }
            current = root.at(ref.substring(1));
        }
        return current;
    }

    private static boolean closed(JsonNode schema) {
        JsonNode additional = schema.path("additionalProperties");
        JsonNode unevaluated = schema.path("unevaluatedProperties");
        return (additional.isBoolean() && !additional.asBoolean()) || (unevaluated.isBoolean() && !unevaluated.asBoolean());
    }

    private static Set<String> typeSet(JsonNode schema) {
        JsonNode type = schema.path("type");
        var set = new TreeSet<String>();
        if (type.isString()) {
            set.add(type.asString());
        } else {
            type.forEach(t -> set.add(t.asString()));
        }
        return set;
    }

    private static Set<String> enumValues(JsonNode schema) {
        if (schema.has("const")) {
            return Set.of(schema.path("const").toString());
        }
        if (!schema.has("enum")) {
            return null;
        }
        var values = new TreeSet<String>();
        schema.path("enum").forEach(v -> values.add(v.toString()));
        return values;
    }

    private static Set<String> strings(JsonNode array) {
        var set = new LinkedHashSet<String>();
        array.forEach(v -> set.add(v.asString()));
        return set;
    }

    private static List<String> names(JsonNode object) {
        var list = new ArrayList<String>();
        for (Iterator<String> it = object.propertyNames().iterator(); it.hasNext(); ) {
            list.add(it.next());
        }
        return list;
    }

    private void error(String rule, String where, String message) {
        findings.add(new Finding(true, rule, file, where, message));
    }

    private void warn(String rule, String where, String message) {
        findings.add(new Finding(false, rule, file, where, message));
    }
}
