package qa.framework.kit.evidence.simple;

import qa.framework.kit.evidence.EvidenceRecorder;
import qa.framework.kit.evidence.spi.EvidenceMetadata;
import qa.framework.kit.evidence.spi.EvidenceSession;
import qa.framework.kit.evidence.spi.Outcome;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Implementação simples da porta: guarda a evidência em memória e, ao final, grava
 * {@code <qa.evidence.dir>/<Classe>/<metodo>[-parametros]/evidence.json} e {@code index.html}.
 * Diretório padrão: {@code build/qa-evidences}.
 */
public class SimpleEvidenceSession implements EvidenceSession {

    private final EvidenceMetadata metadata;
    private final JsonMapper mapper;
    private final Clock clock;
    private final Content content;
    private final Instant startedAt;
    private final List<ObjectNode> inputs = new ArrayList<>();
    private final List<StepData> steps = new ArrayList<>();
    private final List<ObjectNode> finalStates = new ArrayList<>();
    private final List<ObjectNode> attachments = new ArrayList<>();
    private final List<Path> attachmentFiles = new ArrayList<>();
    private StepData open;
    private Outcome outcome;
    private Instant finishedAt;

    public SimpleEvidenceSession(EvidenceMetadata metadata, JsonMapper mapper, Clock clock) {
        this.metadata = metadata;
        this.mapper = mapper;
        this.clock = clock;
        this.content = new Content(mapper);
        this.startedAt = clock.instant();
    }

    // ---- porta --------------------------------------------------------------------------------

    @Override
    public EvidenceRecorder input(String name, Object value) {
        inputs.add(contentNode(name, value, "name"));
        return this;
    }

    @Override
    public Step step(String description) {
        closeOpenStep(null);
        open = new StepData(steps.size() + 1, description, clock.instant());
        steps.add(open);
        return open;
    }

    @Override
    public Step step(String description, ThrowingRunnable action) {
        StepData step = (StepData) step(description);
        try {
            action.run();
        } catch (Throwable error) {
            closeOpenStep(error);
            throw sneaky(error);
        }
        return step;
    }

    @Override
    public EvidenceRecorder verified(String description) {
        if (open == null) {
            step("Verificações");
        }
        open.verified(description);
        return this;
    }

    @Override
    public EvidenceRecorder finalState(String source, Object value) {
        finalStates.add(stateNode(source, value));
        return this;
    }

    @Override
    public EvidenceRecorder attach(String name, Path file, String contentType) {
        ObjectNode node = mapper.createObjectNode();
        node.put("name", name);
        node.put("path", "anexos/" + file.getFileName());
        node.put("contentType", contentType);
        attachments.add(node);
        attachmentFiles.add(file);
        return this;
    }

    // ---- ciclo de vida -----------------------------------------------------------------------

    @Override
    public void finish(Outcome result) {
        if (open != null && result.result() == Outcome.Result.FAILED) {
            open.fail(result.failureMessage());
        }
        closeOpenStep(null);
        this.outcome = result;
        this.finishedAt = clock.instant();
        write();
    }

    @Override
    public JsonNode export() {
        ObjectNode root = mapper.createObjectNode();
        root.put("schemaVersion", "1.0");

        ObjectNode traceability = root.putObject("traceability");
        traceability.put("story", metadata.story());
        strings(traceability.putArray("rules"), metadata.rules());
        strings(traceability.putArray("acceptanceCriteria"), metadata.acceptanceCriteria());
        strings(traceability.putArray("risks"), metadata.risks());
        traceability.put("technique", metadata.technique());
        traceability.put("testCase", metadata.testCase());
        ObjectNode test = traceability.putObject("test");
        test.put("className", metadata.className());
        test.put("methodName", metadata.methodName());
        test.put("displayName", metadata.displayName());
        test.put("parameters", metadata.parameters());
        traceability.put("layer", metadata.layer());

        ObjectNode execution = root.putObject("execution");
        execution.put("environment", metadata.environment());
        execution.put("infraMode", metadata.infraMode());
        execution.put("commit", metadata.commit());
        execution.put("pipeline", metadata.pipeline());
        execution.put("startedAt", startedAt.toString());
        execution.put("finishedAt", (finishedAt == null ? clock.instant() : finishedAt).toString());
        Outcome result = outcome == null ? Outcome.passed() : outcome;
        execution.put("result", result.result().name());
        if (result.result() == Outcome.Result.FAILED) {
            ObjectNode failure = execution.putObject("failure");
            failure.put("type", result.failureType());
            failure.put("message", result.failureMessage());
        } else {
            execution.putNull("failure");
        }

        ObjectNode narrative = root.putObject("narrative");
        narrative.put("title", metadata.displayName());
        narrative.put("objective", metadata.objective());

        ArrayNode inputArray = root.putArray("inputs");
        inputs.forEach(inputArray::add);
        ArrayNode stepArray = root.putArray("steps");
        steps.forEach(step -> stepArray.add(step.toJson()));
        ArrayNode finalArray = root.putObject("outcome").putArray("states");
        finalStates.forEach(finalArray::add);
        ArrayNode attachmentArray = root.putArray("attachments");
        attachments.forEach(attachmentArray::add);
        strings(root.putArray("redactions"), List.copyOf(content.redacted()));
        return root;
    }

    // ---- persistência -----------------------------------------------------------------------

    /** Diretório desta evidência. */
    public Path directory() {
        String base = System.getProperty("qa.evidence.dir", "build/qa-evidences");
        String className = metadata.className();
        String simpleClass = className.substring(Math.max(className.lastIndexOf('.'), className.lastIndexOf('$')) + 1);
        String name = metadata.methodName() + (metadata.parameters() == null ? "" : "-" + sanitize(metadata.parameters()));
        return Path.of(base, simpleClass, name);
    }

    private void write() {
        try {
            Path dir = directory();
            Files.createDirectories(dir);
            JsonNode json = export();
            Files.writeString(dir.resolve("evidence.json"), mapper.writerWithDefaultPrettyPrinter().writeValueAsString(json), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("index.html"), HtmlRenderer.render(json, mapper), StandardCharsets.UTF_8);
            if (!attachmentFiles.isEmpty()) {
                Path annexes = Files.createDirectories(dir.resolve("anexos"));
                for (Path file : attachmentFiles) {
                    Files.copy(file, annexes.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar a evidência em " + directory(), e);
        }
    }

    // ---- apoio --------------------------------------------------------------------------------

    private void closeOpenStep(Throwable error) {
        if (open != null) {
            if (error != null) {
                open.fail(error.getMessage() == null ? error.getClass().getName() : error.getMessage());
            }
            open.close(clock.instant());
            open = null;
        }
    }

    private ObjectNode contentNode(String label, Object value, String labelField) {
        Content.Converted converted = content.convert(value);
        ObjectNode node = mapper.createObjectNode();
        node.put(labelField, label);
        node.put("contentType", converted.contentType());
        node.set("content", converted.content());
        return node;
    }

    private ObjectNode stateNode(String source, Object value) {
        Content.Converted converted = content.convert(value);
        ObjectNode node = mapper.createObjectNode();
        node.put("source", source);
        node.put("capturedAt", clock.instant().toString());
        node.put("contentType", converted.contentType());
        node.set("content", converted.content());
        return node;
    }

    private static void strings(ArrayNode array, List<String> values) {
        values.forEach(array::add);
    }

    private static String sanitize(String text) {
        String cleaned = text.replaceAll("[^A-Za-z0-9._-]+", "_");
        return cleaned.length() > 60 ? cleaned.substring(0, 60) : cleaned;
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> RuntimeException sneaky(Throwable error) throws E {
        throw (E) error;
    }

    private final class StepData implements Step {
        final int order;
        final String description;
        final Instant startedAtStep;
        Instant finishedAtStep;
        String status = "PASSED";
        String errorMessage;
        final List<ObjectNode> states = new ArrayList<>();
        final List<String> verifications = new ArrayList<>();

        StepData(int order, String description, Instant startedAt) {
            this.order = order;
            this.description = description;
            this.startedAtStep = startedAt;
        }

        @Override
        public Step state(String source, Object value) {
            states.add(stateNode(source, value));
            return this;
        }

        @Override
        public Step verified(String verification) {
            verifications.add(verification);
            return this;
        }

        void fail(String message) {
            status = "FAILED";
            errorMessage = message;
        }

        void close(Instant at) {
            if (finishedAtStep == null) {
                finishedAtStep = at;
            }
        }

        ObjectNode toJson() {
            ObjectNode node = mapper.createObjectNode();
            node.put("order", order);
            node.put("description", description);
            node.put("startedAt", startedAtStep.toString());
            node.put("finishedAt", (finishedAtStep == null ? clock.instant() : finishedAtStep).toString());
            node.put("status", status);
            node.put("error", errorMessage);
            ArrayNode stateArray = node.putArray("states");
            states.forEach(stateArray::add);
            ArrayNode verificationArray = node.putArray("verifications");
            for (String v : verifications) {
                ObjectNode item = verificationArray.addObject();
                item.put("description", v);
                item.put("result", "PASSED");
            }
            return node;
        }
    }
}
