package qa.framework.tools.systemmap;

import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Extrator do mapa do sistema (ADR-0007): lê o código e a configuração de um componente Spring e escreve o documento
 * {@code ComponentFacts} ({@code component.generated.yaml}). Só registra O QUE existe, cada fato com
 * {@code arquivo:linha}. Semântica (ordem, idempotência, concorrência, campos escritos) não é extraída.
 *
 * <ul>
 *   <li>entidades: {@code @Entity} e {@code @Document};</li>
 *   <li>operações REST: {@code @RestController} + {@code @RequestMapping}/{@code @GetMapping}/...;</li>
 *   <li>tópicos consumidos: {@code @KafkaListener(topics, groupId)};</li>
 *   <li>tópicos produzidos: {@code new ProducerRecord<>(tópico, ...)} e {@code kafkaTemplate.send(tópico, ...)};</li>
 *   <li>clientes HTTP: campos {@code RestClient}/{@code RestTemplate}/{@code WebClient} e a URL base de {@code @Value};</li>
 *   <li>bancos: {@code spring.datasource.url} e {@code spring.data.mongodb} no {@code application*.yml};</li>
 *   <li>índices: {@code CREATE [UNIQUE] INDEX} das migrações em {@code src/main/resources/db/migration}.</li>
 * </ul>
 * Tópicos e grupos aceitam literal, constante {@code static final String} (de qualquer classe do componente) e
 * placeholder {@code ${prop:padrão}} resolvido no {@code application.yml}. O que não dá para resolver vira
 * {@code unresolved:<expressão>}, que o drift reporta como fato a conferir.
 */
public final class FactsExtractor {

    private static final Set<String> MAPPINGS = Set.of("GetMapping", "PostMapping", "PutMapping", "PatchMapping", "DeleteMapping");
    private static final Set<String> HTTP_CLIENTS = Set.of("RestClient", "RestTemplate", "WebClient");
    private static final Pattern INDEX = Pattern.compile(
            "CREATE\\s+(UNIQUE\\s+)?INDEX\\s+(?:CONCURRENTLY\\s+)?(?:IF\\s+NOT\\s+EXISTS\\s+)?\\S+\\s+ON\\s+(?:ONLY\\s+)?([\\w.\"]+)\\s*(?:USING\\s+\\w+\\s*)?\\(([^)]*)\\)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^:}]+)(?::([^}]*))?}");

    private final Path componentDir;
    private final Map<String, String> constants = new HashMap<>();
    private final Map<String, String> properties = new LinkedHashMap<>();
    private final Map<String, String> tableToEntity = new HashMap<>();
    private final List<Parsed> units = new ArrayList<>();

    private record Parsed(Path file, CompilationUnit unit) { }

    public FactsExtractor(Path componentDir) {
        this.componentDir = componentDir;
        StaticJavaParser.getParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21);
    }

    /** Extrai os fatos e devolve o documento ComponentFacts. */
    public ObjectNode extract(String componentName) {
        loadProperties();
        parseSources();
        collectConstants();

        ObjectNode doc = JsonNodeFactory.instance.objectNode();
        doc.put("apiVersion", "qa-framework/system-map/v1");
        doc.put("kind", "ComponentFacts");
        ObjectNode metadata = doc.putObject("metadata");
        metadata.put("name", componentName);
        metadata.put("generatedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        metadata.put("generator", "qa-framework tools/system-map extract");
        ObjectNode spec = doc.putObject("spec");
        ArrayNode stores = spec.putArray("stores");
        ArrayNode entities = spec.putArray("entities");
        ArrayNode indexes = spec.putArray("indexes");
        ArrayNode operations = spec.putArray("apiOperations");
        ArrayNode clients = spec.putArray("httpClients");
        ArrayNode produced = spec.putArray("topicsProduced");
        ArrayNode consumed = spec.putArray("topicsConsumed");

        stores(stores);
        for (Parsed p : units) {
            for (ClassOrInterfaceDeclaration type : p.unit().findAll(ClassOrInterfaceDeclaration.class)) {
                entity(p, type, entities);
                restOperations(p, type, operations);
                httpClients(p, type, clients);
            }
            kafkaListeners(p, consumed);
            producedTopics(p, produced);
        }
        indexes(indexes);
        return doc;
    }

    /** Grava o documento em YAML. */
    public static void write(ObjectNode doc, Path out) {
        try {
            Files.createDirectories(out.toAbsolutePath().getParent());
            String yaml = YAMLMapper.builder().build().writeValueAsString(doc);
            Files.writeString(out, "# GERADO por tools/system-map extract (ADR-0007). Não edite à mão: rode o extrator de novo.\n" + yaml);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ leitura

    private void parseSources() {
        Path src = componentDir.resolve("src/main/java");
        if (!Files.isDirectory(src)) {
            return;
        }
        try (Stream<Path> files = Files.walk(src)) {
            files.filter(f -> f.toString().endsWith(".java")).sorted().forEach(f -> {
                try {
                    units.add(new Parsed(f, StaticJavaParser.parse(f)));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } catch (RuntimeException e) {
                    System.err.println("AVISO: não consegui ler " + f + ": " + e.getMessage());
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void loadProperties() {
        Path resources = componentDir.resolve("src/main/resources");
        if (!Files.isDirectory(resources)) {
            return;
        }
        try (Stream<Path> files = Files.list(resources)) {
            for (Path f : files.filter(f -> f.getFileName().toString().matches("application\\.(ya?ml|properties)")).sorted().toList()) {
                if (f.toString().endsWith(".properties")) {
                    for (String line : Files.readAllLines(f)) {
                        int eq = line.indexOf('=');
                        if (eq > 0 && !line.startsWith("#")) {
                            properties.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
                        }
                    }
                } else {
                    flatten("", YAMLMapper.builder().build().readTree(Files.readString(f)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void flatten(String prefix, JsonNode node) {
        if (node.isObject()) {
            for (String name : node.propertyNames()) {
                flatten(prefix.isEmpty() ? name : prefix + "." + name, node.path(name));
            }
        } else if (!node.isArray() && !node.isMissingNode() && !node.isNull()) {
            properties.put(prefix, node.asString());
        }
    }

    private void collectConstants() {
        for (Parsed p : units) {
            for (ClassOrInterfaceDeclaration type : p.unit().findAll(ClassOrInterfaceDeclaration.class)) {
                for (FieldDeclaration field : type.getFields()) {
                    if (field.isStatic() && field.isFinal()) {
                        field.getVariables().forEach(v -> v.getInitializer()
                                .filter(Expression::isStringLiteralExpr)
                                .ifPresent(init -> {
                                    String value = init.asStringLiteralExpr().getValue();
                                    constants.put(type.getNameAsString() + "." + v.getNameAsString(), value);
                                    constants.putIfAbsent(v.getNameAsString(), value);
                                }));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ fatos

    private void stores(ArrayNode stores) {
        properties.forEach((key, value) -> {
            if (key.equals("spring.datasource.url")) {
                String url = resolvePlaceholders(value);
                Matcher m = Pattern.compile("jdbc:([a-z0-9]+):").matcher(url);
                String technology = m.find() ? m.group(1) : "unknown";
                stores.addObject().put("technology", technology).put("evidence", propertyEvidence(key));
            } else if (key.startsWith("spring.data.mongodb.") && stores.findValues("technology").stream().noneMatch(v -> v.asString().equals("mongodb"))) {
                stores.addObject().put("technology", "mongodb").put("evidence", propertyEvidence(key));
            }
        });
    }

    private void entity(Parsed p, ClassOrInterfaceDeclaration type, ArrayNode entities) {
        Optional<AnnotationExpr> entity = annotation(type, "Entity").or(() -> annotation(type, "Document"));
        if (entity.isEmpty()) {
            return;
        }
        String name = type.getNameAsString();
        String table = annotation(type, "Table").flatMap(a -> attribute(a, "name")).map(this::resolve).orElse(snake(name));
        tableToEntity.put(table.toLowerCase(Locale.ROOT), name);
        entities.addObject().put("name", name).put("evidence", evidence(p, type));
    }

    private void restOperations(Parsed p, ClassOrInterfaceDeclaration type, ArrayNode operations) {
        if (annotation(type, "RestController").isEmpty() && annotation(type, "Controller").isEmpty()) {
            return;
        }
        String prefix = annotation(type, "RequestMapping").flatMap(a -> attribute(a, "value").or(() -> attribute(a, "path")))
                .map(this::resolve).orElse("");
        for (MethodDeclaration method : type.getMethods()) {
            for (AnnotationExpr a : method.getAnnotations()) {
                String simple = a.getName().getIdentifier();
                String httpMethod;
                if (MAPPINGS.contains(simple)) {
                    httpMethod = simple.replace("Mapping", "").toUpperCase(Locale.ROOT);
                } else if (simple.equals("RequestMapping")) {
                    httpMethod = attribute(a, "method").map(e -> e.toString().replaceAll(".*\\.", "")).orElse("ANY");
                } else {
                    continue;
                }
                String path = attribute(a, "value").or(() -> attribute(a, "path")).map(this::resolve).orElse("");
                operations.addObject().put("method", httpMethod).put("path", joinPath(prefix, path)).put("evidence", evidence(p, a));
            }
        }
    }

    private void httpClients(Parsed p, ClassOrInterfaceDeclaration type, ArrayNode clients) {
        boolean usesClient = type.getFields().stream().anyMatch(f -> HTTP_CLIENTS.contains(f.getElementType().asString().replaceAll("<.*", "")));
        if (!usesClient) {
            return;
        }
        String target = type.findAll(AnnotationExpr.class).stream()
                .filter(a -> a.getName().getIdentifier().equals("Value"))
                .map(a -> attribute(a, "value").map(Expression::toString).orElse(""))
                .map(v -> PLACEHOLDER.matcher(v.replace("\"", "")))
                .filter(Matcher::find)
                .map(m -> m.group(1))
                .findFirst().orElse(type.getNameAsString());
        clients.addObject().put("target", target).put("evidence", evidence(p, type));
    }

    private void kafkaListeners(Parsed p, ArrayNode consumed) {
        for (AnnotationExpr a : p.unit().findAll(AnnotationExpr.class)) {
            if (!a.getName().getIdentifier().equals("KafkaListener")) {
                continue;
            }
            String group = attribute(a, "groupId").map(this::resolve).orElse(properties.getOrDefault("spring.kafka.consumer.group-id", "unknown"));
            for (Expression topic : values(attribute(a, "topics").orElse(null))) {
                consumed.addObject().put("name", resolve(topic)).put("group", group).put("evidence", evidence(p, a));
            }
        }
    }

    private void producedTopics(Parsed p, ArrayNode produced) {
        Set<String> seen = new LinkedHashSet<>();
        for (ObjectCreationExpr creation : p.unit().findAll(ObjectCreationExpr.class)) {
            if (creation.getType().getNameAsString().equals("ProducerRecord") && !creation.getArguments().isEmpty()) {
                add(produced, seen, resolve(creation.getArgument(0)), evidence(p, creation));
            }
        }
        for (MethodCallExpr call : p.unit().findAll(MethodCallExpr.class)) {
            boolean kafkaSend = call.getNameAsString().equals("send") && call.getArguments().size() >= 2
                    && call.getScope().map(s -> s.toString().toLowerCase(Locale.ROOT).contains("kafka")).orElse(false);
            if (kafkaSend) {
                Expression first = call.getArgument(0);
                if (first.isStringLiteralExpr() || first.isNameExpr() || first.isFieldAccessExpr()) {
                    add(produced, seen, resolve(first), evidence(p, call));
                }
            }
        }
    }

    private static void add(ArrayNode produced, Set<String> seen, String topic, String evidence) {
        if (seen.add(topic)) {
            produced.addObject().put("name", topic).put("evidence", evidence);
        }
    }

    private void indexes(ArrayNode indexes) {
        Path migrations = componentDir.resolve("src/main/resources/db/migration");
        if (!Files.isDirectory(migrations)) {
            return;
        }
        try (Stream<Path> files = Files.list(migrations)) {
            for (Path f : files.filter(f -> f.toString().endsWith(".sql")).sorted().toList()) {
                List<String> lines = Files.readAllLines(f);
                String sql = String.join("\n", lines);
                Matcher m = INDEX.matcher(sql);
                while (m.find()) {
                    String table = m.group(2).replace("\"", "").replaceAll(".*\\.", "").toLowerCase(Locale.ROOT);
                    ObjectNode index = indexes.addObject();
                    index.put("entity", tableToEntity.getOrDefault(table, "table:" + table));
                    ArrayNode fields = index.putArray("fields");
                    for (String column : m.group(3).split(",")) {
                        fields.add(camel(column.strip().replace("\"", "").split("\\s+")[0]));
                    }
                    index.put("unique", m.group(1) != null);
                    int line = sql.substring(0, m.start()).split("\n", -1).length;
                    index.put("evidence", relative(f) + ":" + line);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ utilitários

    private static Optional<AnnotationExpr> annotation(ClassOrInterfaceDeclaration type, String simpleName) {
        return type.getAnnotations().stream().filter(a -> a.getName().getIdentifier().equals(simpleName)).findFirst();
    }

    private static Optional<Expression> attribute(AnnotationExpr a, String name) {
        if (a instanceof SingleMemberAnnotationExpr single) {
            return name.equals("value") ? Optional.of(single.getMemberValue()) : Optional.empty();
        }
        if (a instanceof NormalAnnotationExpr normal) {
            return normal.getPairs().stream().filter(p -> p.getNameAsString().equals(name)).map(MemberValuePair::getValue).findFirst();
        }
        return Optional.empty();
    }

    private static List<Expression> values(Expression e) {
        if (e == null) {
            return List.of();
        }
        if (e instanceof ArrayInitializerExpr array) {
            return array.getValues();
        }
        return List.of(e);
    }

    /** Resolve literal, constante ou placeholder. O que não resolve vira "unresolved:<expressão>". */
    private String resolve(Expression e) {
        if (e instanceof ArrayInitializerExpr array && array.getValues().size() == 1) {
            return resolve(array.getValues().get(0));
        }
        if (e instanceof StringLiteralExpr literal) {
            return resolvePlaceholders(literal.getValue());
        }
        if (e instanceof FieldAccessExpr access) {
            String key = access.getScope().toString().replaceAll(".*\\.", "") + "." + access.getNameAsString();
            String value = constants.get(key);
            return value != null ? resolvePlaceholders(value) : "unresolved:" + e;
        }
        if (e instanceof NameExpr name) {
            String value = constants.get(name.getNameAsString());
            return value != null ? resolvePlaceholders(value) : "unresolved:" + e;
        }
        return "unresolved:" + e;
    }

    private String resolvePlaceholders(String value) {
        Matcher m = PLACEHOLDER.matcher(value);
        var out = new StringBuilder();
        while (m.find()) {
            String resolved = properties.get(m.group(1));
            if (resolved != null && PLACEHOLDER.matcher(resolved).find()) {
                resolved = resolvePlaceholders(resolved);
            }
            if (resolved == null) {
                resolved = m.group(2) != null ? m.group(2) : "unresolved:" + m.group(0);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(resolved));
        }
        m.appendTail(out);
        return out.toString();
    }

    private String propertyEvidence(String key) {
        String leaf = key.replaceAll(".*\\.", "");
        Path resources = componentDir.resolve("src/main/resources");
        try (Stream<Path> files = Files.list(resources)) {
            for (Path f : files.filter(f -> f.getFileName().toString().startsWith("application")).sorted().toList()) {
                List<String> lines = Files.readAllLines(f);
                for (int i = 0; i < lines.size(); i++) {
                    if (lines.get(i).strip().startsWith(leaf + ":") || lines.get(i).strip().startsWith(key + "=")) {
                        return relative(f) + ":" + (i + 1);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return relative(resources);
    }

    private String evidence(Parsed p, Node node) {
        return relative(p.file()) + ":" + node.getBegin().map(b -> b.line).orElse(0);
    }

    private String relative(Path file) {
        return componentDir.relativize(file).toString().replace('\\', '/');
    }

    private static String joinPath(String prefix, String path) {
        String joined = ("/" + prefix + "/" + path).replaceAll("/+", "/");
        return joined.length() > 1 && joined.endsWith("/") ? joined.substring(0, joined.length() - 1) : joined;
    }

    static String snake(String camel) {
        return camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    static String camel(String snake) {
        var out = new StringBuilder();
        boolean upper = false;
        for (char c : snake.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }
}
