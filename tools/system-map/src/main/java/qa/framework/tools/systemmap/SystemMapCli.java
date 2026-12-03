package qa.framework.tools.systemmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * CLI do mapa do sistema (ADR-0007).
 *
 * <pre>
 * validate [--schema arquivo] caminho...            valida schema + regras; sai com 1 se houver ERRO
 * render   [--schema arquivo] --out arquivo.md caminho...  gera Markdown com os diagramas Mermaid e os achados
 * extract  [--name componente] [--out arquivo.yaml] pasta-do-componente
 *          extrai os fatos do código (ComponentFacts, ADR-0007). Padrão: --out &lt;pasta&gt;/.qa/system-map/component.generated.yaml
 *          e --name lido do component.yaml da pasta (ou o nome da pasta). Com o fato ao lado do component.yaml, o
 *          validate aplica a regra MAPA-008 (drift entre o código e o mapa).
 * jornadas --componente nome caminho...
 *          imprime as tags E2E (e2eTag) das jornadas em que o componente aparece, separadas por vírgula: o pipeline do
 *          componente passa essa lista ao projeto E2E do domínio depois do deploy em uat (ADR-0012)
 * </pre>
 */
public final class SystemMapCli {

    private SystemMapCli() { }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("uso: validate|render [--schema arquivo] [--out arquivo.md] caminho...");
            System.exit(2);
        }
        String command = args[0];
        if (command.equals("jornadas")) {
            System.out.println(journeyTags(List.of(args).subList(1, args.length)));
            return;
        }
        if (command.equals("extract")) {
            extract(List.of(args).subList(1, args.length));
            return;
        }
        Path schema = Path.of("framework/schemas/system-map.schema.json");
        Path out = null;
        List<Path> inputs = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--schema" -> schema = Path.of(args[++i]);
                case "--out" -> out = Path.of(args[++i]);
                default -> inputs.add(Path.of(args[i]));
            }
        }

        List<MapDocument> docs = new MapLoader().load(inputs);
        List<Finding> findings = validate(docs, schema);
        findings.forEach(System.out::println);
        long errors = findings.stream().filter(f -> f.severity() == Finding.Severity.ERRO).count();
        long risks = findings.stream().filter(f -> f.severity() == Finding.Severity.RISCO).count();
        System.out.printf("%n%d documento(s) lidos: %d ERRO (corrigir o mapa), %d RISCO (tratar na análise), %d LACUNA (perguntar ao time)%n",
                docs.size(), errors, risks, findings.size() - errors - risks);

        if (command.equals("render")) {
            if (out == null) {
                System.err.println("render exige --out");
                System.exit(2);
            }
            Files.createDirectories(out.toAbsolutePath().getParent());
            Files.writeString(out, new MermaidRenderer(new SystemMap(docs)).markdown(findings));
            System.out.println("gerado: " + out);
        }
        System.exit(errors > 0 ? 1 : 0);
    }

    private static void extract(List<String> args) throws IOException {
        String name = null;
        Path out = null;
        Path dir = null;
        for (int i = 0; i < args.size(); i++) {
            switch (args.get(i)) {
                case "--name" -> name = args.get(++i);
                case "--out" -> out = Path.of(args.get(++i));
                default -> dir = Path.of(args.get(i));
            }
        }
        if (dir == null) {
            System.err.println("uso: extract [--name componente] [--out arquivo.yaml] pasta-do-componente");
            System.exit(2);
        }
        Path declared = dir.resolve(".qa/system-map/component.yaml");
        if (name == null) {
            name = Files.exists(declared) ? new MapLoader().load(List.of(declared)).get(0).name() : dir.toAbsolutePath().normalize().getFileName().toString();
        }
        if (out == null) {
            out = dir.resolve(".qa/system-map/component.generated.yaml");
        }
        var doc = new FactsExtractor(dir).extract(name);
        FactsExtractor.write(doc, out);
        var spec = doc.path("spec");
        System.out.printf("%s: %d entidade(s), %d índice(s), %d operação(ões) REST, %d cliente(s) HTTP, %d tópico(s) produzido(s), %d consumido(s)%n",
                name, spec.path("entities").size(), spec.path("indexes").size(), spec.path("apiOperations").size(),
                spec.path("httpClients").size(), spec.path("topicsProduced").size(), spec.path("topicsConsumed").size());
        System.out.println("gerado: " + out);
    }

    static String journeyTags(List<String> args) {
        String component = null;
        var inputs = new ArrayList<Path>();
        for (int i = 0; i < args.size(); i++) {
            if (args.get(i).equals("--componente")) {
                component = args.get(++i);
            } else {
                inputs.add(Path.of(args.get(i)));
            }
        }
        if (component == null) {
            throw new IllegalArgumentException("uso: jornadas --componente nome caminho...");
        }
        var tags = new java.util.LinkedHashSet<String>();
        for (MapDocument domain : new SystemMap(new MapLoader().load(inputs)).domains().values()) {
            for (var journey : SystemMap.each(domain.spec().path("journeys"))) {
                String name = component;
                boolean passes = SystemMap.each(journey.path("steps")).stream()
                        .anyMatch(step -> step.path("component").asString().equals(name));
                String tag = journey.path("e2eTag").asString("");
                if (passes && !tag.isBlank()) {
                    tags.add(tag);
                }
            }
        }
        return String.join(",", tags);
    }

    public static List<Finding> validate(List<MapDocument> docs, Path schemaFile) {
        var findings = new ArrayList<Finding>();
        var schema = new SchemaCheck(schemaFile);
        docs.forEach(doc -> findings.addAll(schema.check(doc)));
        if (findings.isEmpty()) {
            findings.addAll(new MapRules(new SystemMap(docs)).check());
        }
        return findings;
    }
}
