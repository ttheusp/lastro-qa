package qa.framework.tools.systemmap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FactsExtractorTest {

    private static final Path SCHEMA = Path.of(System.getProperty("qa.schema"));
    private static final Path REPO = SCHEMA.getParent().getParent().getParent();

    @TempDir
    Path dir;

    @Test
    void extraiOsFatosDoConsentServiceComEvidencia() {
        var doc = new FactsExtractor(REPO.resolve("reference-app/components/consent-service")).extract("consent-service");
        var spec = doc.path("spec");

        assertThat(spec.path("entities").get(0).path("name").asString()).isEqualTo("Consent");
        assertThat(spec.path("indexes").get(0).path("fields").toString()).isEqualTo("[\"status\",\"createdAt\"]");
        assertThat(spec.path("indexes").get(0).path("evidence").asString()).isEqualTo("src/main/resources/db/migration/V1__create_consent.sql:11");
        assertThat(spec.path("apiOperations")).extracting(o -> o.path("method").asString() + " " + o.path("path").asString())
                .containsExactly("POST /consents", "GET /consents/{id}", "POST /consents/{id}/authorise", "POST /consents/{id}/reject", "POST /consents/{id}/revoke");
        assertThat(spec.path("topicsConsumed").get(0).path("group").asString()).isEqualTo("consent-service");
        assertThat(spec.path("stores").get(0).path("technology").asString()).isEqualTo("postgresql");
    }

    @Test
    void resolveConstanteDeOutraClasseEPlaceholderNoNomeDoTopico() throws IOException {
        write("src/main/resources/application.yml", """
                app:
                  topics:
                    saida: ${TOPICO_SAIDA:pedidos.criados.v1}
                """);
        write("src/main/java/x/Topicos.java", "package x; public class Topicos { public static final String ENTRADA = \"pedidos.recebidos.v1\"; }");
        write("src/main/java/x/Fluxo.java", """
                package x;
                class Fluxo {
                    @KafkaListener(topics = {Topicos.ENTRADA}, groupId = "${app.grupo:fluxo}")
                    void on(String msg) { kafkaTemplate.send("${app.topics.saida}", "k", msg); }
                }
                """);

        var spec = new FactsExtractor(dir).extract("fluxo").path("spec");

        assertThat(spec.path("topicsConsumed").get(0).path("name").asString()).isEqualTo("pedidos.recebidos.v1");
        assertThat(spec.path("topicsConsumed").get(0).path("group").asString()).isEqualTo("fluxo");
        assertThat(spec.path("topicsProduced").get(0).path("name").asString()).isEqualTo("pedidos.criados.v1");
        assertThat(spec.path("topicsProduced").get(0).path("evidence").asString()).isEqualTo("src/main/java/x/Fluxo.java:4");
    }

    @Test
    void apontaDriftNosDoisSentidos() throws IOException {
        write("src/main/java/x/Api.java", """
                package x;
                @RestController @RequestMapping("/pedidos")
                class Api {
                    @PostMapping void criar() {}
                    @GetMapping("/{pedidoId}") void obter() {}
                    @DeleteMapping("/{id}") void apagar() {}
                }
                """);
        write("src/main/java/x/Pedido.java", "package x; @Entity class Pedido {}");
        write("src/main/resources/db/migration/V1__pedido.sql", "CREATE TABLE pedido (id text);\nCREATE UNIQUE INDEX ux_pedido_chave ON pedido (chave_idempotencia);\n");
        Path facts = dir.resolve(".qa/system-map/component.generated.yaml");
        FactsExtractor.write(new FactsExtractor(dir).extract("pedidos"), facts);
        Path declared = write(".qa/system-map/component.yaml", """
                apiVersion: qa-framework/system-map/v1
                kind: Component
                metadata: { name: pedidos, domain: vendas, team: t, description: d }
                spec:
                  type: service
                  responsibilities: [x]
                  stores: [ { id: db, technology: postgresql } ]
                  entities:
                    - { name: Pedido, store: db, identity: id, concurrencyControl: none, indexes: [ { fields: [status] } ] }
                  apis:
                    provides:
                      - id: pedidos-api
                        type: rest
                        operations:
                          - { id: criar, method: POST, path: /pedidos, idempotency: none }
                          - { id: obter, method: GET, path: "/pedidos/{id}" }
                          - { id: listar, method: GET, path: /pedidos, pagination: none }
                  topics:
                    produces: [ { name: pedidos.v1, key: id, ordering: per-key, delivery: at-least-once } ]
                """);

        var findings = SystemMapCli.validate(new MapLoader().load(List.of(declared, facts)), SCHEMA);

        assertThat(findings).filteredOn(f -> f.rule().equals("MAPA-008")).extracting(Finding::fact)
                .anyMatch(f -> f.contains("O código expõe DELETE /pedidos/{}"))
                .anyMatch(f -> f.contains("O mapa declara GET /pedidos,"))
                .anyMatch(f -> f.contains("índice Pedido [chaveIdempotencia]") && f.contains("V1__pedido.sql:2"))
                .anyMatch(f -> f.contains("O mapa declara o índice Pedido [status]"))
                .anyMatch(f -> f.contains("publica em pedidos.v1"))
                .hasSize(5);
    }

    @Test
    void listaAsTagsE2eDasJornadasEmQueOComponenteAparece() {
        String mapa = REPO.resolve("reference-app/system-map").toString();

        assertThat(SystemMapCli.journeyTags(List.of("--componente", "payment-status-processor", mapa)))
                .isEqualTo("jornada-pagamento-consentimento-unico,jornada-cancelamento-pagamento");
        assertThat(SystemMapCli.journeyTags(List.of("--componente", "componente-fora-das-jornadas", mapa))).isEmpty();
    }

    private Path write(String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }
}
