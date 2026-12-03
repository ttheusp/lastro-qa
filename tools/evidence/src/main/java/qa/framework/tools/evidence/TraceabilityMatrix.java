package qa.framework.tools.evidence;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Matriz de rastreabilidade (briefing 6.5): cruza os itens do plano (REGRA-n, CA-n, RISCO-n) com as evidências geradas
 * pelos testes. É a base factual do relatório (skill qa-relatorio): o agente escreve a narrativa, a ferramenta conta.
 */
public final class TraceabilityMatrix {

    /** Primeira célula de uma linha de tabela do plano: | REGRA-1 |, | CA-2 |, | RISCO-3 |. */
    private static final Pattern PLAN_ROW = Pattern.compile("^\\|\\s*((?:REGRA|CA|RISCO)-\\d+)\\s*\\|(.*)$");
    private static final Pattern FRONT = Pattern.compile("^(historia|status):\\s*(\\S+)", Pattern.MULTILINE);

    private final List<EvidenceFile> evidences;
    private final Map<String, Plan> plans = new TreeMap<>();
    private final Path base;

    public TraceabilityMatrix(List<EvidenceFile> evidences, List<Path> planFiles, Path base) {
        this.evidences = evidences;
        this.base = base;
        planFiles.forEach(p -> {
            Plan plan = Plan.read(p);
            plans.put(plan.story(), plan);
        });
    }

    /** Item do plano: o ID e o texto resumido (2ª coluna da tabela). */
    record PlanItem(String id, String summary) { }

    record Plan(Path file, String story, String status, Map<String, PlanItem> items) {

        static Plan read(Path file) {
            try {
                String text = Files.readString(file);
                String story = "";
                String status = "";
                Matcher fm = FRONT.matcher(text.startsWith("---") ? text.substring(0, Math.max(0, text.indexOf("\n---", 3))) : "");
                while (fm.find()) {
                    if (fm.group(1).equals("historia")) story = fm.group(2);
                    else status = fm.group(2);
                }
                var items = new LinkedHashMap<String, PlanItem>();
                for (String line : text.split("\\R")) {
                    Matcher m = PLAN_ROW.matcher(line.strip());
                    if (m.matches()) {
                        String[] cells = m.group(2).split("\\|");
                        String summary = cells.length > 0 ? cells[0].strip() : "";
                        items.putIfAbsent(m.group(1), new PlanItem(m.group(1), summary));
                    }
                }
                return new Plan(file, story, status, items);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** Situação de um item: derivada só dos resultados das evidências. */
    static String situation(List<EvidenceFile> tests) {
        if (tests.isEmpty()) return "sem evidência";
        if (tests.stream().anyMatch(t -> t.result().equals("FAILED"))) return "falhou";
        if (tests.stream().allMatch(t -> t.result().equals("PASSED"))) return "passou";
        if (tests.stream().allMatch(t -> t.result().equals("SKIPPED"))) return "pulado";
        return "parcial";
    }

    private Set<String> stories() {
        var stories = new LinkedHashSet<String>(plans.keySet());
        evidences.stream().map(EvidenceFile::story).sorted().forEach(stories::add);
        return stories;
    }

    private List<EvidenceFile> ofStory(String story) {
        return evidences.stream().filter(e -> e.story().equals(story))
                .sorted(Comparator.comparing(EvidenceFile::label)).toList();
    }

    /** IDs da história: os do plano, na ordem do plano, e depois os citados só nas evidências. */
    private List<String> ids(String story, Plan plan) {
        var ids = new LinkedHashSet<String>();
        if (plan != null) ids.addAll(plan.items().keySet());
        ofStory(story).stream().flatMap(e -> e.traceIds().stream()).sorted(TraceabilityMatrix::byId).forEach(ids::add);
        return new ArrayList<>(ids);
    }

    private static int byId(String a, String b) {
        String[] pa = a.split("-");
        String[] pb = b.split("-");
        int c = pa[0].compareTo(pb[0]);
        return c != 0 ? c : Integer.compare(Integer.parseInt(pa[1]), Integer.parseInt(pb[1]));
    }

    private String rel(Path p) {
        try {
            return base.toAbsolutePath().normalize().relativize(p.toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            return p.toString().replace('\\', '/');
        }
    }

    public String markdown() {
        var md = new StringBuilder();
        md.append("# Matriz de rastreabilidade\n\n");
        md.append("> Gerada por `tools/evidence` em ").append(Instant.now().toString(), 0, 16).append("Z a partir de ")
                .append(evidences.size()).append(" evidência(s). **Não edite à mão:** gere de novo.\n");
        for (String story : stories()) {
            Plan plan = plans.get(story);
            List<EvidenceFile> tests = ofStory(story);
            md.append("\n## ").append(story).append("\n\n");
            if (plan != null) {
                md.append("Plano: `").append(rel(plan.file())).append("` (status: `").append(plan.status()).append("`)\n\n");
            } else {
                md.append("**Sem plano informado:** a matriz mostra só o que as evidências citam. Itens da história sem teste não aparecem.\n\n");
            }
            md.append("| Item | No plano | Resumo | Testes | Situação |\n|---|---|---|---|---|\n");
            for (String id : ids(story, plan)) {
                List<EvidenceFile> covering = tests.stream().filter(t -> t.traceIds().contains(id)).toList();
                String inPlan = plan == null ? "—" : plan.items().containsKey(id) ? "sim" : "**não**";
                String summary = plan != null && plan.items().containsKey(id) ? plan.items().get(id).summary() : "";
                String testList = covering.isEmpty() ? "—" : String.join("<br>",
                        covering.stream().map(t -> "`" + t.label() + "` (" + t.layer() + ", " + t.result() + ")").toList());
                String situation = situation(covering);
                md.append("| ").append(id).append(" | ").append(inPlan).append(" | ").append(summary).append(" | ")
                        .append(testList).append(" | ").append(situation.equals("passou") ? situation : "**" + situation + "**")
                        .append(" |\n");
            }
            md.append("\n### Execuções\n\n| Teste | Camada | Técnica | Zephyr | Resultado | Passos | Estados | Evidência |\n|---|---|---|---|---|---|---|---|\n");
            for (EvidenceFile t : tests) {
                var tr = t.traceability();
                String zephyr = tr.path("testCase").isString() ? tr.path("testCase").asString() : "—";
                md.append("| `").append(t.label()).append("` | ").append(t.layer()).append(" | ")
                        .append(tr.path("technique").asString("")).append(" | ").append(zephyr).append(" | ")
                        .append(t.result()).append(" | ").append(t.json().path("steps").size()).append(" | ")
                        .append(t.stateCount()).append(" | `").append(rel(t.path())).append("` |\n");
            }
            long passed = tests.stream().filter(t -> t.result().equals("PASSED")).count();
            long failed = tests.stream().filter(t -> t.result().equals("FAILED")).count();
            md.append("\nTotal: ").append(tests.size()).append(" execução(ões), ").append(passed).append(" passaram, ")
                    .append(failed).append(" falharam, ").append(tests.size() - passed - failed).append(" puladas.\n");
        }
        return md.toString();
    }

    public ObjectNode json() {
        ObjectNode root = EvidenceFile.JSON.createObjectNode();
        root.put("generatedAt", Instant.now().toString());
        root.put("evidences", evidences.size());
        ArrayNode stories = root.putArray("stories");
        for (String story : stories()) {
            Plan plan = plans.get(story);
            List<EvidenceFile> tests = ofStory(story);
            ObjectNode s = stories.addObject();
            s.put("story", story);
            s.put("plan", plan == null ? null : rel(plan.file()));
            s.put("planStatus", plan == null ? null : plan.status());
            ArrayNode items = s.putArray("items");
            for (String id : ids(story, plan)) {
                List<EvidenceFile> covering = tests.stream().filter(t -> t.traceIds().contains(id)).toList();
                ObjectNode item = items.addObject();
                item.put("id", id);
                item.put("inPlan", plan != null && plan.items().containsKey(id));
                item.put("situation", situation(covering));
                ArrayNode refs = item.putArray("tests");
                covering.forEach(t -> refs.add(t.label()));
            }
            ArrayNode executions = s.putArray("executions");
            for (EvidenceFile t : tests) {
                ObjectNode e = executions.addObject();
                e.put("test", t.label());
                e.put("layer", t.layer());
                e.put("result", t.result());
                e.put("states", t.stateCount());
                e.put("evidence", rel(t.path()));
            }
        }
        return root;
    }
}
