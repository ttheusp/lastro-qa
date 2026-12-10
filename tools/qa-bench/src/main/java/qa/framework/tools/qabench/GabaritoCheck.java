package qa.framework.tools.qabench;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validação do gabarito: schema (gabarito.schema.json) e consistência entre os arquivos, que o schema não
 * consegue expressar (IDs únicos em todos os arquivos, seção existente, referência a item que existe).
 */
public final class GabaritoCheck {

    /** Referências com este formato apontam para itens do gabarito e precisam existir. */
    private static final Pattern ITEM_ID = Pattern.compile("^([A-F][0-9]{1,2}|TR-[A-Z]{3,4}-[0-9]{2}|BUG-[0-9]{2}|REAL-[0-9]{2}|RD-[0-9]{2}|CE-[0-9]{2})$");

    private final Schema schema;

    public GabaritoCheck(Path schemaFile) {
        try (InputStream in = Files.newInputStream(schemaFile)) {
            this.schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o schema " + schemaFile, e);
        }
    }

    public List<String> check(List<Gabarito> gabaritos) {
        var erros = new ArrayList<String>();
        Map<String, String> donoDoId = new HashMap<>();
        for (Gabarito g : gabaritos) {
            schema.validate(g.root(), ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)))
                    .forEach(e -> erros.add(g.nome() + ": formato inválido em '" + e.getInstanceLocation() + "': " + e.getMessage()));
            Set<String> secoes = new HashSet<>();
            g.secoes().forEach(s -> secoes.add(s.path("id").asString()));
            for (JsonNode item : g.itens()) {
                String id = item.path("id").asString();
                String anterior = donoDoId.putIfAbsent(id, g.nome());
                if (anterior != null) {
                    erros.add(g.nome() + ": ID " + id + " repetido (já existe em " + anterior + ")");
                }
                String secao = item.path("secao").asString();
                if (!secoes.contains(secao)) {
                    erros.add(g.nome() + ": " + id + " aponta para a seção '" + secao + "', que não existe em secoes");
                }
            }
        }
        for (Gabarito g : gabaritos) {
            for (JsonNode item : g.itens()) {
                for (JsonNode ref : item.path("referencias")) {
                    String r = ref.asString();
                    if (ITEM_ID.matcher(r).matches() && !donoDoId.containsKey(r)) {
                        erros.add(g.nome() + ": " + item.path("id").asString() + " referencia " + r + ", que não existe no gabarito");
                    }
                }
            }
        }
        return erros;
    }
}
