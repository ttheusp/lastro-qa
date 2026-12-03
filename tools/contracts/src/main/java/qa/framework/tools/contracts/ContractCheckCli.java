package qa.framework.tools.contracts;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Validação de contratos de eventos por JSON Schema 2020-12, com asserção de format ligada (ADR-0008).
 *
 * <pre>
 * examples &lt;schema.json&gt;...                 valida os "examples" de cada schema contra o próprio schema
 * payloads &lt;schema.json&gt; &lt;arquivo.jsonl&gt;     valida cada linha JSON do arquivo (ex.: mensagens capturadas do tópico)
 * compat --ref &lt;ref|ultima-tag&gt; &lt;arquivo|pasta&gt;...  compatibilidade dos contratos com a versão do ref git (ADR-0008, item 5)
 * compat-arquivos &lt;anterior&gt; &lt;atual&gt;          compatibilidade entre dois arquivos do mesmo contrato
 * </pre>
 * Sai com código 1 se houver qualquer violação (no compat: qualquer ERRO, ver {@link ContractCompat}).
 */
public final class ContractCheckCli {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ContractCheckCli() { }

    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.err.println("uso: examples <schema.json>... | payloads <schema.json> <arquivo.jsonl>"
                    + " | compat --ref <ref|ultima-tag> <arquivo|pasta>... | compat-arquivos <anterior> <atual>");
            System.exit(2);
        }
        if (args[0].startsWith("compat")) {
            System.exit(ContractCompatCli.run(List.of(args)));
        }
        int violations = switch (args[0]) {
            case "examples" -> examples(List.of(args).subList(1, args.length).stream().map(Path::of).toList());
            case "payloads" -> payloads(Path.of(args[1]), Path.of(args[2]));
            default -> throw new IllegalArgumentException("comando desconhecido: " + args[0]);
        };
        System.out.println(violations == 0 ? "OK" : violations + " violação(ões)");
        System.exit(violations == 0 ? 0 : 1);
    }

    static int examples(List<Path> schemas) throws IOException {
        int violations = 0;
        for (Path file : schemas) {
            JsonNode schemaNode = JSON.readTree(Files.readString(file));
            Schema schema = load(schemaNode);
            int i = 0;
            for (JsonNode example : schemaNode.path("examples")) {
                violations += report(file.getFileName() + " examples[" + i++ + "]", validate(schema, example));
            }
            if (i == 0) {
                System.out.println("AVISO " + file.getFileName() + ": sem examples");
            }
        }
        return violations;
    }

    static int payloads(Path schemaFile, Path jsonl) throws IOException {
        Schema schema = load(JSON.readTree(Files.readString(schemaFile)));
        int violations = 0;
        int line = 0;
        for (String raw : Files.readAllLines(jsonl)) {
            line++;
            if (raw.isBlank() || !raw.trim().startsWith("{")) {
                continue;
            }
            violations += report(jsonl.getFileName() + ":" + line, validate(schema, JSON.readTree(raw)));
        }
        return violations;
    }

    private static Schema load(JsonNode schemaNode) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaNode);
    }

    private static List<Error> validate(Schema schema, JsonNode instance) {
        return schema.validate(instance, ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
    }

    private static int report(String where, List<Error> errors) {
        if (errors.isEmpty()) {
            System.out.println("ok    " + where);
        }
        errors.forEach(e -> System.out.println("ERRO  " + where + "  " + e.getInstanceLocation() + " " + e.getMessage()));
        return errors.size();
    }
}
