package qa.framework.tools.systemmap;

import qa.framework.tools.systemmap.SystemMap.Access;
import qa.framework.tools.systemmap.SystemMap.OwnedEntity;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static qa.framework.tools.systemmap.SystemMap.each;

/** Gera os diagramas Mermaid do mapa agregado: domínio, estados por entidade e sequência por jornada. */
public final class MermaidRenderer {

    private final SystemMap map;

    public MermaidRenderer(SystemMap map) {
        this.map = map;
    }

    /** Documento Markdown com todos os diagramas e os achados do validador. */
    public String markdown(List<Finding> findings) {
        var md = new StringBuilder();
        for (MapDocument domain : map.domains().values()) {
            md.append("# Mapa do domínio ").append(domain.name()).append("\n\n")
              .append("> Gerado por tools/system-map a partir dos arquivos do mapa. Não edite: altere os YAML e gere de novo.\n\n")
              .append("## Componentes, tópicos e stores\n\n```mermaid\n").append(domainFlowchart()).append("```\n\n");
            for (OwnedEntity entity : map.entities()) {
                if (!entity.stateMachine().isMissingNode()) {
                    md.append("## Estados de ").append(entity.name()).append(" (dono: ").append(entity.owner()).append(")\n\n```mermaid\n")
                      .append(stateDiagram(entity)).append("```\n\n");
                }
            }
            for (JsonNode journey : each(domain.spec().path("journeys"))) {
                md.append("## ").append(journey.path("id").asString()).append(" – ").append(journey.path("name").asString())
                  .append(journey.path("critical").asBoolean(false) ? " (crítica, E2E: `" + journey.path("e2eTag").asString() + "`)" : "")
                  .append("\n\n```mermaid\n").append(sequence(journey)).append("```\n\n");
            }
        }
        md.append("## Achados do validador\n\n");
        if (findings.isEmpty()) {
            md.append("Nenhum.\n");
            return md.toString();
        }
        long erros = count(findings, Finding.Severity.ERRO);
        long riscos = count(findings, Finding.Severity.RISCO);
        long lacunas = count(findings, Finding.Severity.LACUNA);
        md.append("| Categoria | Quantos | O que significa |\n|---|---|---|\n")
          .append("| **ERRO** | ").append(erros).append(" | O mapa está inconsistente. Corrija o YAML antes de usá-lo na análise |\n")
          .append("| **RISCO** | ").append(riscos).append(" | Risco sistêmico que a análise de risco da história precisa tratar (pergunta ao PO + teste) |\n")
          .append("| **LACUNA** | ").append(lacunas).append(" | Informação que ninguém declarou. Vira pergunta para o time; enquanto não for respondida, é tratada como risco |\n\n");
        for (Finding.Severity severity : Finding.Severity.values()) {
            var group = findings.stream().filter(f -> f.severity() == severity).toList();
            if (group.isEmpty()) {
                continue;
            }
            md.append("### ").append(severity).append("\n\n");
            for (Finding f : group) {
                md.append("#### ").append(f.subject()).append(" · ").append(f.rule()).append("\n\n")
                  .append("- **O que o mapa diz:** ").append(f.fact()).append("\n")
                  .append("- **Por que importa:** ").append(f.risk()).append("\n")
                  .append("- **O que fazer:** ").append(f.action()).append("\n\n");
            }
        }
        return md.toString();
    }

    String domainFlowchart() {
        var out = new StringBuilder("flowchart LR\n");
        Set<String> topics = new LinkedHashSet<>();
        Set<String> stores = new LinkedHashSet<>();
        map.components().forEach((name, doc) -> {
            out.append("  ").append(id(name)).append("[").append(name).append("]\n");
            each(doc.spec().path("topics").path("produces")).forEach(t -> topics.add(t.path("name").asString()));
            each(doc.spec().path("topics").path("consumes")).forEach(t -> topics.add(t.path("name").asString()));
            each(doc.spec().path("stores")).forEach(s -> stores.add(s.path("id").asString()));
        });
        topics.forEach(t -> out.append("  ").append(id("t-" + t)).append("([").append(t).append("])\n"));
        stores.forEach(s -> out.append("  ").append(id("s-" + s)).append("[(").append(s).append(")]\n"));
        map.components().forEach((name, doc) -> {
            each(doc.spec().path("topics").path("produces")).forEach(t ->
                    out.append("  ").append(id(name)).append(" -- produz --> ").append(id("t-" + t.path("name").asString())).append("\n"));
            each(doc.spec().path("topics").path("consumes")).forEach(t ->
                    out.append("  ").append(id("t-" + t.path("name").asString())).append(" --> ").append(id(name)).append("\n"));
            each(doc.spec().path("apis").path("consumes")).forEach(c ->
                    out.append("  ").append(id(name)).append(" -- \"").append(String.join(", ", SystemMap.texts(c.path("operations"))))
                       .append("\" --> ").append(id(c.path("component").asString())).append("\n"));
        });
        for (OwnedEntity entity : map.entities()) {
            String store = entity.entity().path("store").asString();
            Set<String> writers = new LinkedHashSet<>();
            map.accesses().stream().filter(a -> a.entity().equals(entity.name()) && a.writes()).map(Access::component).forEach(writers::add);
            for (String writer : writers) {
                boolean foreign = !writer.equals(entity.owner());
                out.append("  ").append(id(writer)).append(" -- \"escreve ").append(entity.name()).append(foreign ? " ⚠" : "")
                   .append("\" --> ").append(id("s-" + store)).append("\n");
            }
        }
        return out.toString();
    }

    String stateDiagram(OwnedEntity entity) {
        JsonNode sm = entity.stateMachine();
        var out = new StringBuilder("stateDiagram-v2\n");
        out.append("  [*] --> ").append(sm.path("initial").asString()).append("\n");
        for (JsonNode t : each(sm.path("transitions"))) {
            String trigger = t.path("trigger").asString();
            String channel = trigger.substring(0, trigger.indexOf(':'));
            out.append("  ").append(t.path("from").asString()).append(" --> ").append(t.path("to").asString())
               .append(": ").append(t.path("by").asString()).append(" (").append(channel).append(")\n");
        }
        for (JsonNode state : each(sm.path("states"))) {
            if (state.path("final").asBoolean(false)) {
                out.append("  ").append(state.path("name").asString()).append(" --> [*]\n");
            }
        }
        return out.toString();
    }

    String sequence(JsonNode journey) {
        var out = new StringBuilder("sequenceDiagram\n");
        Set<String> participants = new LinkedHashSet<>();
        each(journey.path("steps")).forEach(s -> participants.add(s.path("component").asString()));
        participants.forEach(p -> out.append("  participant ").append(id(p)).append(" as ").append(p).append("\n"));
        String previous = null;
        for (JsonNode step : each(journey.path("steps"))) {
            String component = step.path("component").asString();
            String label = step.path("action").asString() + (step.hasNonNull("description") ? " · " + step.path("description").asString() : "");
            String from = previous == null ? component : previous;
            out.append("  ").append(id(from)).append("->>").append(id(component)).append(": ").append(label.replace(";", ",")).append("\n");
            previous = component;
        }
        return out.toString();
    }

    private static long count(List<Finding> findings, Finding.Severity severity) {
        return findings.stream().filter(f -> f.severity() == severity).count();
    }

    private static String id(String raw) {
        return raw.replaceAll("[^A-Za-z0-9]", "_");
    }
}
