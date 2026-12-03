package qa.framework.tools.contracts;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ContractCompatTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final YAMLMapper YAML = YAMLMapper.builder().build();

    private static final String EVENTO = """
            {
              "$schema": "https://json-schema.org/draft/2020-12/schema",
              "type": "object",
              "additionalProperties": false,
              "required": ["eventId", "payment"],
              "properties": {
                "eventId": { "type": "string", "format": "uuid" },
                "payment": {
                  "type": "object",
                  "additionalProperties": false,
                  "required": ["status", "amount"],
                  "properties": {
                    "status": { "enum": ["PENDING", "SETTLED"] },
                    "amount": { "type": "string", "pattern": "^\\\\d+\\\\.\\\\d{2}$" },
                    "reason": { "type": ["string", "null"], "maxLength": 100 }
                  }
                }
              }
            }
            """;

    @Test
    void naoApontaNadaQuandoOContratoNaoMuda() {
        assertThat(ContractCompat.compare("e.json", json(EVENTO), json(EVENTO))).isEmpty();
    }

    @Test
    void apontaAsQuatroQuebrasDoAdr0008NoEvento() {
        String novo = EVENTO
                .replace("\"reason\": { \"type\": [\"string\", \"null\"], \"maxLength\": 100 }", "\"reason\": { \"type\": \"string\", \"maxLength\": 50 }, \"channel\": { \"type\": \"string\" }")
                .replace("\"required\": [\"status\", \"amount\"]", "\"required\": [\"status\", \"amount\", \"channel\"]")
                .replace("[\"PENDING\", \"SETTLED\"]", "[\"PENDING\", \"SETTLED\", \"CANCELLED\"]")
                .replace(",\n        \"eventId\": { \"type\": \"string\", \"format\": \"uuid\" }", "")
                .replace("\"eventId\": { \"type\": \"string\", \"format\": \"uuid\" },", "");

        var findings = ContractCompat.compare("e.json", json(EVENTO), json(novo));

        assertThat(findings).filteredOn(ContractCompat.Finding::error).extracting(f -> f.rule() + " " + f.where())
                .contains("CC-01 #.eventId", "CC-02 #.payment.reason", "CC-03 #.payment.channel", "CC-04 #.payment.status");
        assertThat(findings).filteredOn(f -> f.rule().equals("CC-02")).extracting(ContractCompat.Finding::message)
                .anyMatch(m -> m.contains("null deixou de ser aceito"))
                .anyMatch(m -> m.contains("maxLength mais restrito"));
    }

    @Test
    void ampliacaoEAvisoECampoOpcionalNovoNoObjetoFechadoEErro() {
        String novo = EVENTO
                .replace("\"required\": [\"status\", \"amount\"]", "\"required\": [\"status\"]")
                .replace("\"amount\": { \"type\": \"string\",", "\"amount\": { \"type\": [\"string\", \"null\"],")
                .replace("\"reason\":", "\"channel\": { \"type\": \"string\" }, \"reason\":");

        var findings = ContractCompat.compare("e.json", json(EVENTO), json(novo));

        assertThat(findings).extracting(f -> (f.error() ? "ERRO " : "AVISO ") + f.rule() + " " + f.where())
                .containsExactlyInAnyOrder("AVISO CC-09 #.payment.amount", "AVISO CC-09 #.payment.amount", "ERRO CC-10 #.payment.channel");
    }

    @Test
    void openApiResolveReferenciasEApontaOperacaoParametroECampo() throws IOException {
        String antigo = """
                openapi: 3.1.0
                info: { title: x, version: 1.2.0 }
                paths:
                  /payments:
                    post:
                      parameters:
                        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
                      requestBody:
                        required: true
                        content:
                          application/json:
                            schema: { $ref: '#/components/schemas/Req' }
                      responses:
                        '201':
                          content:
                            application/json:
                              schema: { $ref: '#/components/schemas/Payment' }
                        '422': { description: erro }
                  /payments/{id}:
                    get:
                      responses:
                        '200': { description: ok }
                components:
                  schemas:
                    Req:
                      type: object
                      required: [amount]
                      properties:
                        amount: { type: string }
                    Payment:
                      type: object
                      required: [paymentId, status]
                      properties:
                        paymentId: { type: string }
                        status: { $ref: '#/components/schemas/Status' }
                    Status:
                      enum: [PENDING, SETTLED]
                """;
        String novo = antigo
                .replace("  /payments/{id}:\n    get:\n      responses:\n        '200': { description: ok }\n", "")
                .replace("required: true, schema: { type: string } }", "required: true, schema: { type: string } }\n        - { name: X-Channel, in: header, required: true, schema: { type: string } }")
                .replace("        '422': { description: erro }\n", "")
                .replace("required: [paymentId, status]\n      properties:\n        paymentId: { type: string }\n", "required: [status]\n      properties:\n")
                .replace("enum: [PENDING, SETTLED]", "enum: [PENDING, SETTLED, CANCELLED]");

        var findings = ContractCompat.compare("api.yaml", yaml(antigo), yaml(novo));

        assertThat(findings).extracting(f -> (f.error() ? "ERRO " : "AVISO ") + f.rule() + " " + f.where())
                .contains("ERRO CC-05 GET /payments/{id}",
                        "ERRO CC-03 POST /payments parâmetro header:X-Channel",
                        "AVISO CC-06 POST /payments 422",
                        "ERRO CC-01 POST /payments 201 application/json.paymentId",
                        "ERRO CC-04 POST /payments 201 application/json.status");
    }

    @Test
    void majorNovaDoOpenApiAceitaAQuebraComoAviso() {
        String antigo = "openapi: 3.1.0\ninfo: { title: x, version: 1.4.0 }\npaths:\n  /a:\n    get: { responses: { '200': { description: ok } } }\n";
        String novo = "openapi: 3.1.0\ninfo: { title: x, version: 2.0.0 }\npaths: {}\n";

        var findings = ContractCompat.compare("api.yaml", yaml(antigo), yaml(novo));

        assertThat(findings).singleElement().satisfies(f -> {
            assertThat(f.error()).isFalse();
            assertThat(f.message()).contains("aceito: MAJOR 1 → 2");
        });
    }

    @Test
    void comparaComOsContratosDaUltimaTagDoGit(@TempDir Path repo) throws IOException {
        Path events = repo.resolve("contracts/events");
        Files.createDirectories(events);
        Files.writeString(events.resolve("payments.v1.schema.json"), EVENTO);
        Files.writeString(events.resolve("antigo.v1.schema.json"), EVENTO);
        git(repo, "init", "-q");
        git(repo, "-c", "user.name=qa", "-c", "user.email=qa@example.com", "commit", "-q", "--allow-empty", "-m", "base");
        git(repo, "add", ".");
        git(repo, "-c", "user.name=qa", "-c", "user.email=qa@example.com", "commit", "-q", "-m", "v1");
        git(repo, "tag", "v1.0.0");
        Files.writeString(events.resolve("payments.v1.schema.json"), EVENTO.replace("\"SETTLED\"", "\"LIQUIDADO\""));
        Files.delete(events.resolve("antigo.v1.schema.json"));
        Files.writeString(events.resolve("payments.v2.schema.json"), EVENTO);

        int exit = ContractCompatCli.run(List.of("compat", "--ref", "ultima-tag", repo.resolve("contracts").toString()));
        var findings = ContractCompatCli.compareWithRef(repo.toRealPath(), repo.toRealPath().resolve("contracts"), "v1.0.0");

        assertThat(exit).isEqualTo(1);
        assertThat(findings).extracting(f -> f.rule() + " " + f.file())
                .containsExactlyInAnyOrder("CC-05 contracts/events/antigo.v1.schema.json", "CC-04 contracts/events/payments.v1.schema.json");
    }

    private static void git(Path dir, String... args) {
        ContractCompatCli.git(dir, args);
    }

    private static JsonNode json(String content) {
        return JSON.readTree(content);
    }

    private static JsonNode yaml(String content) {
        return YAML.readTree(content);
    }
}
