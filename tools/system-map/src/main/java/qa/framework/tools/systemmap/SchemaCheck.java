package qa.framework.tools.systemmap;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Validação estrutural (MAPA-000) contra framework/schemas/system-map.schema.json, com asserção de format ligada. */
public final class SchemaCheck {

    private final Schema schema;

    public SchemaCheck(Path schemaFile) {
        try (InputStream in = Files.newInputStream(schemaFile)) {
            this.schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o schema " + schemaFile, e);
        }
    }

    public List<Finding> check(MapDocument doc) {
        return schema.validate(doc.node(), ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)))
                .stream()
                .map(error -> Finding.erro("MAPA-000", doc.source().toString().replace('\\', '/'),
                        "Formato inválido em '" + error.getInstanceLocation() + "': " + error.getMessage() + ".",
                        "Corrija o YAML conforme docs/03-mapa-do-sistema.md (o schema está em framework/schemas/system-map.schema.json)."))
                .toList();
    }
}
