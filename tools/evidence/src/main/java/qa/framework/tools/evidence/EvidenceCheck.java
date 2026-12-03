package qa.framework.tools.evidence;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Regras de qualidade da evidência (ADR-0011, princípio "evidencias" e briefing 6.5/6.8). O schema garante a estrutura;
 * estas regras garantem que a evidência conta a história e liga o teste à história.
 *
 * <pre>
 * EV-01 ERRO   inválida contra o schema canônico
 * EV-02 ERRO   camada não informada
 * EV-03 ERRO   fora do unitário, não cita nenhuma REGRA, CA ou RISCO (rastreabilidade 6.5)
 * EV-04 AVISO  técnica de design não informada
 * EV-05 ERRO   fora do unitário, nenhum passo registrado
 * EV-06 ERRO   integrado, funcional, integração entre sistemas ou E2E sem nenhum estado intermediário (6.8)
 * EV-07 AVISO  fora do unitário, sem dado de entrada
 * EV-08 AVISO  integrado/funcional/integração/E2E que passou sem estado final (finalState)
 * EV-09 AVISO  título sem linguagem de negócio (parece o nome do método)
 * EV-10 AVISO  teste que passou sem nenhuma verificação registrada (verified)
 * EV-11 AVISO  integrado/funcional/integração/E2E com passo de ação ("Quando…") sem estado registrado depois dele
 * </pre>
 */
public final class EvidenceCheck {

    static final Set<String> LAYERS_WITH_STATES = Set.of("integrado", "funcional", "integracao-sistemas", "e2e");

    private final Schema schema;

    public EvidenceCheck(Path schemaFile) {
        try {
            JsonNode schemaNode = EvidenceFile.JSON.readTree(Files.readString(schemaFile));
            this.schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaNode);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public List<Finding> check(EvidenceFile evidence) {
        var findings = new ArrayList<Finding>();
        String where = evidence.label();

        List<Error> errors = schema.validate(evidence.json(),
                ctx -> ctx.executionConfig(cfg -> cfg.formatAssertionsEnabled(true)));
        if (!errors.isEmpty()) {
            errors.forEach(e -> findings.add(Finding.erro("EV-01", where,
                    "inválida contra o schema: " + e.getInstanceLocation() + " " + e.getMessage())));
            return findings;
        }

        String layer = evidence.layer();
        boolean unit = layer.equals("unitario");
        if (layer.isEmpty()) {
            findings.add(Finding.erro("EV-02", where, "camada não informada (atributo camada da @QaEvidence)"));
        }
        if (!unit && evidence.traceIds().isEmpty()) {
            findings.add(Finding.erro("EV-03", where,
                    "não liga o teste a nenhuma REGRA, CA ou RISCO da história (rastreabilidade 6.5)"));
        }
        if (evidence.traceability().path("technique").asString("").isEmpty()) {
            findings.add(Finding.aviso("EV-04", where, "técnica de design não informada (atributo tecnica)"));
        }

        JsonNode steps = evidence.json().path("steps");
        if (!unit && steps.isEmpty()) {
            findings.add(Finding.erro("EV-05", where, "nenhum passo registrado (evidence.step)"));
        } else if (LAYERS_WITH_STATES.contains(layer) && evidence.stateCount() == 0) {
            findings.add(Finding.erro("EV-06", where,
                    "nenhum estado intermediário registrado (step(...).state(...)): a evidência não mostra o banco nem o evento depois dos passos"));
        }
        if (!unit && evidence.json().path("inputs").isEmpty()) {
            findings.add(Finding.aviso("EV-07", where, "sem dado de entrada (evidence.input)"));
        }

        boolean passed = evidence.result().equals("PASSED");
        if (passed && LAYERS_WITH_STATES.contains(layer) && evidence.json().path("outcome").path("states").isEmpty()) {
            findings.add(Finding.aviso("EV-08", where, "sem estado final (evidence.finalState)"));
        }
        String title = evidence.json().path("narrative").path("title").asString("");
        if (!title.isBlank() && !title.strip().contains(" ")) {
            findings.add(Finding.aviso("EV-09", where,
                    "o título \"" + title + "\" não está em linguagem de negócio (use @DisplayName com a frase do cenário)"));
        }
        if (LAYERS_WITH_STATES.contains(layer)) {
            for (JsonNode step : steps) {
                String description = step.path("description").asString("").strip();
                if (description.regionMatches(true, 0, "Quando", 0, 6) && step.path("states").isEmpty()
                        && step.path("status").asString("").equals("PASSED")) {
                    findings.add(Finding.aviso("EV-11", where, "o passo \"" + description
                            + "\" muda o estado, mas não registra o estado depois dele (step(...).state(...)): a evidência não mostra o efeito da ação"));
                }
            }
        }
        if (passed && !hasVerification(evidence.json())) {
            findings.add(Finding.aviso("EV-10", where,
                    "nenhuma verificação registrada (verified): a evidência não diz o que foi comparado"));
        }
        return findings;
    }

    private static boolean hasVerification(JsonNode json) {
        for (JsonNode step : json.path("steps")) {
            if (!step.path("verifications").isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Achado de uma regra EV-nn. */
    public record Finding(Severity severity, String rule, String where, String message) {

        public enum Severity { ERRO, AVISO }

        static Finding erro(String rule, String where, String message) {
            return new Finding(Severity.ERRO, rule, where, message);
        }

        static Finding aviso(String rule, String where, String message) {
            return new Finding(Severity.AVISO, rule, where, message);
        }

        @Override
        public String toString() {
            return "[" + severity + "] " + rule + " " + where + ": " + message;
        }
    }
}
