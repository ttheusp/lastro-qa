package qa.framework.kit.evidence.simple;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Converte conteúdos para o formato canônico e mascara credenciais (S-02).
 *
 * <p>Chaves mascaradas (sem diferenciar maiúsculas): {@code qa.evidence.redact-keys} (lista separada por vírgula).
 * Padrão: authorization, password, senha, token, access_token, refresh_token, secret, client_secret, apikey, api-key,
 * x-api-key. Propriedade vazia = não mascara nada.
 */
final class Content {

    static final String JSON = "application/json";
    static final String TEXT = "text/plain";
    static final String MASK = "***";
    private static final String DEFAULT_KEYS =
            "authorization,password,senha,token,access_token,refresh_token,secret,client_secret,apikey,api-key,x-api-key";

    record Converted(String contentType, JsonNode content) { }

    private final JsonMapper mapper;
    private final Set<String> redactKeys = new TreeSet<>();
    private final Set<String> redacted = new TreeSet<>();

    Content(JsonMapper mapper) {
        this.mapper = mapper;
        for (String key : System.getProperty("qa.evidence.redact-keys", DEFAULT_KEYS).split(",")) {
            if (!key.isBlank()) {
                redactKeys.add(key.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    Converted convert(Object content) {
        if (content instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                try {
                    return new Converted(JSON, redact(mapper.readTree(trimmed)));
                } catch (RuntimeException notJson) {
                    return new Converted(TEXT, mapper.getNodeFactory().textNode(text));
                }
            }
            return new Converted(TEXT, mapper.getNodeFactory().textNode(text));
        }
        if (content instanceof JsonNode node) {
            return new Converted(JSON, redact(node.deepCopy()));
        }
        return new Converted(JSON, redact(mapper.valueToTree(content)));
    }

    /** Chaves efetivamente mascaradas nesta evidência. */
    Set<String> redacted() {
        return redacted;
    }

    private JsonNode redact(JsonNode node) {
        if (node instanceof ObjectNode object) {
            for (String name : object.propertyNames()) {
                if (redactKeys.contains(name.toLowerCase(Locale.ROOT))) {
                    object.put(name, MASK);
                    redacted.add(name);
                } else {
                    redact(object.get(name));
                }
            }
        } else if (node != null && node.isArray()) {
            node.forEach(this::redact);
        }
        return node;
    }
}
