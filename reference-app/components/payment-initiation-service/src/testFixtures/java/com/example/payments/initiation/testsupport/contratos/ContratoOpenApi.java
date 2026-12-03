package com.example.payments.initiation.testsupport.contratos;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Valida um JSON contra um schema de um contrato OpenAPI 3.1 (JSON Schema 2020-12), apontado por JSON Pointer
 * (ex.: {@code /components/schemas/Payment}), com a asserção de {@code format} ligada (pack rest-api, seção 4).
 * Usado para o payload real da API (contrato do produtor) e para os corpos dos stubs do WireMock (T-10, ADR-0008).
 */
public final class ContratoOpenApi {

    private static final YAMLMapper YAML = YAMLMapper.builder().build();

    private final Path arquivo;
    private final JsonNode documento;
    private final Map<String, Schema> schemas = new ConcurrentHashMap<>();

    private ContratoOpenApi(Path arquivo) {
        this.arquivo = arquivo;
        try {
            this.documento = YAML.readTree(Files.readString(arquivo));
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler o contrato " + arquivo.toAbsolutePath(), e);
        }
    }

    public static ContratoOpenApi de(Path arquivo) {
        return new ContratoOpenApi(arquivo);
    }

    public Path arquivo() {
        return arquivo;
    }

    /** Violações do JSON contra o schema apontado (lista vazia = válido). */
    public List<String> violacoes(String ponteiro, String json) {
        return schemas.computeIfAbsent(ponteiro, this::schema)
                .validate(json, InputFormat.JSON, ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)))
                .stream()
                .map(e -> e.getInstanceLocation() + " " + e.getMessage())
                .toList();
    }

    /** Falha (AssertionError) se o JSON não for válido contra o schema apontado. */
    public void exigeValido(String ponteiro, String json, String oQue) {
        List<String> violacoes = violacoes(ponteiro, json);
        if (!violacoes.isEmpty()) {
            throw new AssertionError("%s não é válido contra %s#%s: %s".formatted(oQue, arquivo, ponteiro, violacoes));
        }
    }

    /** O schema apontado, dentro do próprio documento (os $ref internos continuam resolvendo). */
    private Schema schema(String ponteiro) {
        ObjectNode raiz = (ObjectNode) documento.deepCopy();
        raiz.put("$schema", "https://json-schema.org/draft/2020-12/schema");
        raiz.put("$ref", "#" + ponteiro);
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(raiz);
    }
}
