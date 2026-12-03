package qa.framework.tools.systemmap;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SystemMapValidationTest {

    private static final Path SCHEMA = Path.of(System.getProperty("qa.schema"));
    private static final Path REPO = SCHEMA.getParent().getParent().getParent();

    @TempDir
    Path dir;

    @Test
    void deveValidarSemErrosOMapaDaAplicacaoDeReferencia() {
        var docs = new MapLoader().load(List.of(REPO.resolve("reference-app/system-map"), REPO.resolve("reference-app/components")));

        var findings = SystemMapCli.validate(docs, SCHEMA);

        assertThat(docs).hasSize(5);
        assertThat(findings).filteredOn(f -> f.severity() == Finding.Severity.ERRO).isEmpty();
        assertThat(findings).extracting(Finding::rule).contains("MAPA-005", "MAPA-007", "MAPA-011");
    }

    @Nested
    class Schema {

        @Test
        void deveRejeitarCampoDesconhecido() throws IOException {
            var findings = validar(componente("initiation", """
                      responsibilities: [x]
                      campoInventado: true
                    """));

            assertThat(findings).singleElement().satisfies(f -> {
                assertThat(f.rule()).isEqualTo("MAPA-000");
                assertThat(f.message()).contains("campoInventado");
            });
        }

        @Test
        void deveExigirE2eTagEmJornadaCritica() throws IOException {
            var findings = validar(dominio("""
                      journeys:
                        - id: JOR-001
                          name: Jornada
                          critical: true
                          owner: time
                          steps:
                            - { component: initiation, action: "api:POST /payments" }
                    """), componente("initiation", "  responsibilities: [x]\n"));

            assertThat(findings).extracting(Finding::rule).containsExactly("MAPA-000");
            assertThat(findings.getFirst().message()).contains("e2eTag");
        }
    }

    @Nested
    class Regras {

        @Test
        void deveApontarMultiplosEscritoresComTransicoesConcorrentes() throws IOException {
            var findings = validar(dominioSimples(), donoDoPagamento(), processadorQueEscreve("PENDING->SETTLED"));

            assertThat(findings).filteredOn(f -> f.rule().equals("MAPA-005")).singleElement()
                    .extracting(Finding::message).asString()
                    .contains("alterado por 2 componentes")
                    .contains("A partir de PENDING, podem acontecer ao mesmo tempo")
                    .contains("CANCELLED, por initiation pela API")
                    .contains("SETTLED, por processor pelo Kafka")
                    .contains("Nenhum controle de concorrência está declarado");
        }

        @Test
        void deveApontarTransicaoDaMaquinaNaoDeclaradaPeloEscritor() throws IOException {
            var findings = validar(dominioSimples(), donoDoPagamento(), processadorQueEscreve(null));

            assertThat(findings).filteredOn(f -> f.rule().equals("MAPA-006"))
                    .extracting(Finding::message).anyMatch(m -> m.contains("diz que processor faz a transição PENDING → SETTLED"));
        }

        @Test
        void deveApontarTopicoConsumidoSemProdutor() throws IOException {
            var findings = validar(dominioSimples(), donoDoPagamento(), componente("processor", """
                      responsibilities: [x]
                      topics:
                        consumes:
                          - { name: topico.orfao.v1, group: g, idempotency: natural, assumesOrdering: "no" }
                    """));

            assertThat(findings).filteredOn(f -> f.rule().equals("MAPA-002")).singleElement()
                    .extracting(Finding::message).asString().contains("topico.orfao.v1");
        }

        @Test
        void deveApontarRegressaoDeEstado() throws IOException {
            var findings = validar(dominioSimples(), componente("initiation", """
                      responsibilities: [x]
                      stores: [{ id: db, technology: postgresql }]
                      entities:
                        - name: Payment
                          store: db
                          identity: id
                          concurrencyControl: optimistic-version
                          stateMachine:
                            field: status
                            initial: PENDING
                            states: [{ name: PENDING }, { name: SETTLED }]
                            transitions:
                              - { from: PENDING, to: SETTLED, by: initiation, trigger: "api:POST /x" }
                              - { from: SETTLED, to: PENDING, by: initiation, trigger: "api:POST /y" }
                      entityAccess:
                        - { entity: Payment, mode: write, transitions: ["PENDING->SETTLED"], via: "api:POST /x" }
                        - { entity: Payment, mode: write, transitions: ["SETTLED->PENDING"], via: "api:POST /y" }
                    """), componente("processor", "  responsibilities: [x]\n"));

            assertThat(findings).filteredOn(f -> f.rule().equals("MAPA-004")).singleElement()
                    .extracting(Finding::message).asString().contains("SETTLED → PENDING");
        }
    }

    // ---- fixtures ----------------------------------------------------------

    private List<Finding> validar(Path... files) {
        return SystemMapCli.validate(new MapLoader().load(List.of(files)), SCHEMA);
    }

    private Path dominioSimples() throws IOException {
        return dominio("  journeys: []\n");
    }

    private Path dominio(String specExtra) throws IOException {
        return write("domain.yaml", """
                apiVersion: qa-framework/system-map/v1
                kind: Domain
                metadata: { name: pay, description: d, owner: time }
                spec:
                  components: [initiation, processor]
                """ + specExtra);
    }

    private Path donoDoPagamento() throws IOException {
        return componente("initiation", """
                  responsibilities: [x]
                  stores: [{ id: db, technology: postgresql }]
                  entities:
                    - name: Payment
                      store: db
                      identity: id
                      concurrencyControl: unknown
                      stateMachine:
                        field: status
                        initial: PENDING
                        states: [{ name: PENDING }, { name: SETTLED, final: true }, { name: CANCELLED, final: true }]
                        transitions:
                          - { from: PENDING, to: CANCELLED, by: initiation, trigger: "api:POST /payments/{id}/cancel" }
                          - { from: PENDING, to: SETTLED, by: processor, trigger: "topic:result.v1" }
                  entityAccess:
                    - { entity: Payment, mode: read-write, transitions: ["PENDING->CANCELLED"], via: "api:POST /payments/{id}/cancel" }
                  topics:
                    produces:
                      - { name: result.v1, key: id, ordering: per-key, delivery: at-least-once }
                """);
    }

    private Path processadorQueEscreve(String transition) throws IOException {
        String transitions = transition == null ? "" : ", transitions: [\"" + transition + "\"]";
        return componente("processor", """
                  responsibilities: [x]
                  entityAccess:
                    - { entity: Payment, mode: write%s, via: "topic:result.v1" }
                  topics:
                    consumes:
                      - { name: result.v1, group: processor, idempotency: unknown, assumesOrdering: unknown }
                """.formatted(transitions));
    }

    private Path componente(String name, String spec) throws IOException {
        return write(name + "/component.yaml", """
                apiVersion: qa-framework/system-map/v1
                kind: Component
                metadata: { name: %s, domain: pay, team: time, description: d }
                spec:
                  type: service
                """.formatted(name) + spec);
    }

    private Path write(String relative, String content) throws IOException {
        Path file = dir.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }
}
