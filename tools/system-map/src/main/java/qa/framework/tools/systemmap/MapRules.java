package qa.framework.tools.systemmap;

import qa.framework.tools.systemmap.SystemMap.Access;
import qa.framework.tools.systemmap.SystemMap.OwnedEntity;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static qa.framework.tools.systemmap.SystemMap.each;
import static qa.framework.tools.systemmap.SystemMap.texts;

/**
 * Regras semânticas MAPA-001..MAPA-011 (a MAPA-008 fica em {@link DriftCheck}) sobre o mapa agregado (docs/03-mapa-do-sistema.md, seção 4).
 * As mensagens são escritas para quem não conhece as regras: o que o mapa diz, por que importa, o que fazer.
 */
public final class MapRules {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final SystemMap map;
    private final List<Finding> findings = new ArrayList<>();

    public MapRules(SystemMap map) {
        this.map = map;
    }

    public List<Finding> check() {
        references();                // MAPA-001
        topicProducers();            // MAPA-002
        stateMachines();             // MAPA-003, MAPA-004
        multipleWriters();           // MAPA-005
        transitionOwnership();       // MAPA-006
        unknowns();                  // MAPA-007
        findings.addAll(new DriftCheck(map).check()); // MAPA-008
        journeys();                  // MAPA-009, MAPA-010
        listingsWithoutPagination(); // MAPA-011
        return List.copyOf(findings);
    }

    // MAPA-001: referências ----------------------------------------------------
    private void references() {
        map.domains().forEach((domainName, domain) -> {
            for (String component : texts(domain.spec().path("components"))) {
                var doc = map.components().get(component);
                if (doc == null) {
                    findings.add(Finding.erro("MAPA-001", "Domínio " + domainName,
                            "O domínio lista o componente '%s', mas não há component.yaml para ele.".formatted(component),
                            "Crie o component.yaml do componente ou remova-o da lista do domínio."));
                } else if (!doc.node().path("metadata").path("domain").asString().equals(domainName)) {
                    findings.add(Finding.erro("MAPA-001", "Componente " + component,
                            "O componente diz pertencer a outro domínio, diferente de '%s'.".formatted(domainName),
                            "Acerte metadata.domain no component.yaml."));
                }
            }
        });
        map.components().forEach((name, doc) -> {
            Set<String> stores = each(doc.spec().path("stores")).stream().map(s -> s.path("id").asString()).collect(Collectors.toSet());
            for (JsonNode entity : each(doc.spec().path("entities"))) {
                String store = entity.path("store").asString();
                if (!stores.contains(store)) {
                    findings.add(Finding.erro("MAPA-001", "Componente " + name,
                            "A entidade %s diz ficar no banco '%s', que não está na lista de stores do componente.".formatted(entity.path("name").asString(), store),
                            "Declare o store em spec.stores ou corrija o nome."));
                }
            }
            for (JsonNode consumed : each(doc.spec().path("apis").path("consumes"))) {
                String provider = consumed.path("component").asString();
                String apiId = consumed.path("api").asString();
                var api = map.providedApi(provider, apiId);
                if (api.isEmpty()) {
                    findings.add(Finding.erro("MAPA-001", "Componente " + name,
                            "O componente chama a API '%s' de '%s', mas ela não está declarada no mapa do produtor.".formatted(apiId, provider),
                            "Declare a API no component.yaml do produtor ou corrija a referência."));
                    continue;
                }
                Set<String> ops = each(api.get().path("operations")).stream().map(o -> o.path("id").asString()).collect(Collectors.toSet());
                for (String op : texts(consumed.path("operations"))) {
                    if (!ops.contains(op)) {
                        findings.add(Finding.erro("MAPA-001", "Componente " + name,
                                "O componente usa a operação '%s' de %s/%s, que o produtor não declara.".formatted(op, provider, apiId),
                                "Corrija o nome da operação ou declare-a no produtor."));
                    }
                }
            }
        });
        for (Access access : map.accesses()) {
            if (map.entity(access.entity()).isEmpty()) {
                findings.add(Finding.erro("MAPA-001", "Componente " + access.component(),
                        "O componente acessa a entidade %s, mas nenhum componente se declara dono dela.".formatted(access.entity()),
                        "Declare a entidade em spec.entities do componente dono."));
            }
        }
    }

    // MAPA-002: tópico sem produtor ----------------------------------------------
    private void topicProducers() {
        Set<String> externalTopics = new TreeSet<>();
        map.domains().values().forEach(d -> each(d.spec().path("externalSystems")).forEach(ext -> externalTopics.addAll(texts(ext.path("topics")))));
        map.components().forEach((name, doc) -> {
            for (JsonNode consumed : each(doc.spec().path("topics").path("consumes"))) {
                String topic = consumed.path("name").asString();
                if (map.producersOf(topic).isEmpty() && !externalTopics.contains(topic)) {
                    findings.add(Finding.erro("MAPA-002", "Componente " + name,
                            "O componente consome o tópico '%s', mas ninguém no mapa o publica.".formatted(topic),
                            "Declare o produtor (outro componente ou externalSystems do domínio) ou corrija o nome do tópico."));
                }
            }
        });
    }

    // MAPA-003 / MAPA-004: máquina de estados ---------------------------------------
    private void stateMachines() {
        for (OwnedEntity entity : map.entities()) {
            JsonNode sm = entity.stateMachine();
            if (sm.isMissingNode()) {
                continue;
            }
            String subject = "Entidade " + entity.name();
            List<String> states = each(sm.path("states")).stream().map(s -> s.path("name").asString()).toList();
            Set<String> finals = each(sm.path("states")).stream().filter(s -> s.path("final").asBoolean(false)).map(s -> s.path("name").asString()).collect(Collectors.toSet());
            if (!states.contains(sm.path("initial").asString())) {
                findings.add(Finding.erro("MAPA-003", subject, "O estado inicial '%s' não está na lista de estados.".formatted(sm.path("initial").asString()),
                        "Corrija stateMachine.initial ou a lista de estados."));
            }
            Set<String> reachable = new LinkedHashSet<>(List.of(sm.path("initial").asString()));
            for (JsonNode t : each(sm.path("transitions"))) {
                String from = t.path("from").asString();
                String to = t.path("to").asString();
                if (!states.contains(from) || !states.contains(to)) {
                    findings.add(Finding.erro("MAPA-003", subject, "A transição %s → %s usa um estado que não existe.".formatted(from, to),
                            "Corrija o nome do estado."));
                    continue;
                }
                if (finals.contains(from)) {
                    findings.add(Finding.erro("MAPA-003", subject,
                            "%s é um estado final, mas tem uma transição de saída para %s.".formatted(from, to),
                            "Ou o estado não é final, ou a transição não deveria existir: confirme com o time."));
                }
                if (!map.components().containsKey(t.path("by").asString())) {
                    findings.add(Finding.erro("MAPA-003", subject,
                            "A transição %s → %s é feita por '%s', que não existe no mapa.".formatted(from, to, t.path("by").asString()),
                            "Corrija o campo 'by' da transição."));
                }
                if (states.indexOf(to) < states.indexOf(from) && !t.path("allowedRegression").asBoolean(false)) {
                    findings.add(Finding.risco("MAPA-004", subject,
                            "Existe a transição %s → %s, que volta a um estado anterior do fluxo.".formatted(from, to),
                            "Voltar no fluxo (regressão de estado) costuma ser defeito: pode reabrir algo já concluído. Checklist RS-08.",
                            "Confirme com o PO se a volta é permitida. Se for, marque allowedRegression: true. Se não for, remova a transição e teste que ela é recusada."));
                }
                reachable.add(to);
            }
            for (String state : states) {
                if (!reachable.contains(state)) {
                    findings.add(Finding.erro("MAPA-003", subject, "Nenhuma transição leva ao estado %s.".formatted(state),
                            "Declare a transição que leva a ele ou remova o estado."));
                }
            }
        }
    }

    // MAPA-005: mais de um escritor ----------------------------------------------------
    private void multipleWriters() {
        Map<String, List<Access>> writesByEntity = new LinkedHashMap<>();
        for (Access access : map.accesses()) {
            if (access.writes() && !access.transitions().isEmpty()) {
                writesByEntity.computeIfAbsent(access.entity(), k -> new ArrayList<>()).add(access);
            }
        }
        writesByEntity.forEach((entity, writes) -> {
            Set<String> writers = writes.stream().map(Access::component).collect(Collectors.toCollection(TreeSet::new));
            Set<String> channels = writes.stream().map(a -> channel(a.via())).collect(Collectors.toCollection(TreeSet::new));
            if (writers.size() < 2 && channels.size() < 2) {
                return;
            }
            String concurrency = map.entity(entity).map(e -> e.entity().path("concurrencyControl").asString("unknown")).orElse("unknown");
            String who = writers.size() > 1
                    ? "%d componentes".formatted(writers.size())
                    : "%s, por %d caminhos independentes".formatted(writers.iterator().next(), channels.size());
            String paths = writes.stream()
                    .map(a -> "%s %s (%s)".formatted(a.component(), describeVia(a.via()), String.join(", ", a.transitions()).replace("->", "→")))
                    .collect(Collectors.joining("; "));
            String conflicts = concurrentOrigins(writes);
            String control = concurrency.equals("unknown") || concurrency.equals("none")
                    ? " Nenhum controle de concorrência está declarado."
                    : " Controle de concorrência declarado: " + concurrency + ".";
            String detail = conflicts.isEmpty() ? ": " + paths + "." : "." + conflicts;

            findings.add(Finding.risco("MAPA-005", "Entidade " + entity,
                    "O status de %s é alterado por %s%s%s".formatted(entity, who, detail, control),
                    "Se duas dessas mudanças acontecerem quase ao mesmo tempo, a última a gravar vence: uma pode desfazer a outra "
                            + "(ex.: um registro cancelado ou revogado mudar para outro estado final). Sobrescrita, concorrência e regressão de estado: RS-01, RS-02, RS-08.",
                    "Pergunte ao PO qual deve ser o estado final em cada combinação. Planeje um teste integrado com as escritas em paralelo. "
                            + "Declare no mapa como a concorrência é controlada (concurrencyControl)."));
        });
    }

    /** " A partir de X, podem acontecer ao mesmo tempo: Y, por A pela API (…); ou Z/W, por B pelo Kafka (…)." */
    private String concurrentOrigins(List<Access> writes) {
        Map<String, Map<String, Set<String>>> byOrigin = new LinkedHashMap<>(); // origem -> escritor+caminho -> destinos
        for (Access access : writes) {
            String writer = access.component() + " " + describeVia(access.via());
            for (String transition : access.transitions()) {
                String[] parts = transition.split("->");
                byOrigin.computeIfAbsent(parts[0], k -> new LinkedHashMap<>())
                        .computeIfAbsent(writer, k -> new LinkedHashSet<>()).add(parts[1]);
            }
        }
        return byOrigin.entrySet().stream()
                .filter(e -> e.getValue().size() > 1)
                .map(e -> " A partir de %s, podem acontecer ao mesmo tempo: %s.".formatted(e.getKey(),
                        e.getValue().entrySet().stream()
                                .map(w -> String.join("/", w.getValue()) + ", por " + w.getKey())
                                .collect(Collectors.joining("; ou "))))
                .collect(Collectors.joining());
    }

    // MAPA-006: máquina × quem escreve ---------------------------------------------------
    private void transitionOwnership() {
        for (OwnedEntity entity : map.entities()) {
            Set<String> declaredInMachine = new TreeSet<>();
            for (JsonNode t : each(entity.stateMachine().path("transitions"))) {
                String transition = t.path("from").asString() + "->" + t.path("to").asString();
                String by = t.path("by").asString();
                declaredInMachine.add(by + "|" + transition);
                boolean declaredByWriter = map.accesses().stream()
                        .anyMatch(a -> a.component().equals(by) && a.entity().equals(entity.name()) && a.transitions().contains(transition));
                if (!declaredByWriter) {
                    findings.add(Finding.erro("MAPA-006", "Entidade " + entity.name(),
                            "O dono (%s) diz que %s faz a transição %s, mas %s não declara essa escrita no seu component.yaml."
                                    .formatted(entity.owner(), by, transition.replace("->", " → "), by),
                            "Os dois times precisam concordar: declare a escrita em entityAccess de %s ou corrija a máquina de estados.".formatted(by)));
                }
            }
            for (Access access : map.accesses()) {
                if (!access.entity().equals(entity.name())) {
                    continue;
                }
                for (String transition : access.transitions()) {
                    if (!declaredInMachine.contains(access.component() + "|" + transition)) {
                        findings.add(Finding.erro("MAPA-006", "Entidade " + entity.name(),
                                "%s diz que faz a transição %s, mas a máquina de estados do dono (%s) não a prevê para ele."
                                        .formatted(access.component(), transition.replace("->", " → "), entity.owner()),
                                "Os dois times precisam concordar: inclua a transição na máquina do dono ou remova-a de %s.".formatted(access.component())));
                    }
                }
            }
        }
    }

    // MAPA-007: lacunas ---------------------------------------------------------------
    private void unknowns() {
        map.components().forEach((name, doc) -> {
            JsonNode spec = doc.spec();
            String subject = "Componente " + name;
            each(spec.path("entities")).forEach(e -> {
                if (isUnknown(e.path("concurrencyControl"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não está declarado como %s evita que duas atualizações simultâneas se sobrescrevam.".formatted(e.path("name").asString()),
                            "Sem essa informação não dá para avaliar lost update e sobrescrita (RS-02).",
                            "Pergunte ao time de dev: lock otimista (@Version), lock pessimista, update condicional ou nada? Registre em concurrencyControl."));
                }
            });
            each(spec.path("apis").path("provides")).forEach(api -> each(api.path("operations")).forEach(op -> {
                if (WRITE_METHODS.contains(op.path("method").asString()) && isUnknown(op.path("idempotency"))) {
                    String endpoint = op.path("method").asString() + " " + op.path("path").asString();
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não se sabe o que acontece se %s for chamado duas vezes (retry do cliente depois de um timeout, por exemplo).".formatted(endpoint),
                            "Uma chamada repetida pode gerar efeito duplicado ou erro inesperado (RS-03).",
                            "Pergunte qual é a resposta e o efeito esperados na repetição. Inclua o cenário de requisição repetida no plano."));
                }
            }));
            each(spec.path("apis").path("consumes")).forEach(c -> {
                String target = c.path("component").asString();
                if (isUnknown(c.path("timeout"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não está declarado o tempo máximo de espera (timeout) das chamadas para %s.".formatted(target),
                            "Se %s ficar lento ou fora do ar, as requisições podem ficar presas e derrubar o tempo de resposta (RS-09, PF-02).".formatted(target),
                            "Pergunte o timeout configurado e o SLA esperado. Planeje um teste com a dependência lenta (WireMock com atraso)."));
                }
                if (isUnknown(c.path("retries"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não se sabe se as chamadas para %s são repetidas em caso de falha.".formatted(target),
                            "Retry sem idempotência no destino pode duplicar efeitos. Sem retry, uma falha momentânea vira erro para o usuário (RS-09).",
                            "Pergunte a política de retry. Teste a falha momentânea da dependência."));
                }
            });
            each(spec.path("topics").path("produces")).forEach(t -> {
                if (isUnknown(t.path("ordering")) || isUnknown(t.path("delivery"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não estão declaradas as garantias de ordem ou de entrega do tópico %s.".formatted(t.path("name").asString()),
                            "Os consumidores não sabem se podem receber eventos duplicados ou fora de ordem (RS-04, RS-05).",
                            "Declare a chave de partição, a ordem (por chave?) e a entrega (at-least-once?)."));
                }
            });
            each(spec.path("topics").path("consumes")).forEach(t -> {
                String topic = t.path("name").asString();
                if (isUnknown(t.path("idempotency"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não se sabe se %s trata evento repetido do tópico %s.".formatted(name, topic),
                            "O Kafka pode reentregar o mesmo evento. Sem tratamento, o efeito acontece duas vezes (RS-04).",
                            "Pergunte como a duplicidade é tratada (ex.: deduplicação por eventId). Planeje um teste com o mesmo evento publicado duas vezes."));
                }
                if (isUnknown(t.path("assumesOrdering"))) {
                    findings.add(Finding.lacuna("MAPA-007", subject,
                            "Não se sabe se %s depende da ordem dos eventos do tópico %s.".formatted(name, topic),
                            "Eventos fora de ordem podem levar a entidade a um estado antigo (RS-05, RS-08).",
                            "Pergunte se a ordem importa e como ela é garantida. Planeje um teste com eventos fora de ordem."));
                }
            });
        });
    }

    private static boolean isUnknown(JsonNode value) {
        return value.isMissingNode() || "unknown".equals(value.asString());
    }

    // MAPA-009 / MAPA-010: jornadas ----------------------------------------------------
    private void journeys() {
        map.domains().forEach((domainName, domain) -> {
            List<String> components = texts(domain.spec().path("components"));
            for (JsonNode journey : each(domain.spec().path("journeys"))) {
                String id = journey.path("id").asString() + " (" + journey.path("name").asString() + ")";
                if (journey.path("critical").asBoolean(false) && journey.path("e2eTag").asString("").isBlank()) {
                    findings.add(Finding.erro("MAPA-010", "Jornada " + id,
                            "A jornada é crítica, mas não indica a tag dos testes E2E que a cobrem.",
                            "Toda jornada crítica precisa de E2E (N-03). Informe e2eTag e crie os testes."));
                }
                for (JsonNode step : each(journey.path("steps"))) {
                    String component = step.path("component").asString();
                    String action = step.path("action").asString();
                    if (!components.contains(component) || !map.components().containsKey(component)) {
                        findings.add(Finding.erro("MAPA-009", "Jornada " + id,
                                "Um passo usa o componente '%s', que não está no domínio.".formatted(component),
                                "Corrija o passo ou declare o componente."));
                    } else if (!actionExists(component, action)) {
                        findings.add(Finding.erro("MAPA-009", "Jornada " + id,
                                "O passo '%s' não existe em %s (nenhuma API ou tópico correspondente).".formatted(action, component),
                                "Corrija o passo ou declare a operação ou o tópico no component.yaml."));
                    }
                }
            }
        });
    }

    private boolean actionExists(String component, String action) {
        JsonNode spec = map.components().get(component).spec();
        if (action.startsWith("api:")) {
            String[] parts = action.substring(4).trim().split("\\s+", 2);
            return each(spec.path("apis").path("provides")).stream()
                    .flatMap(api -> each(api.path("operations")).stream())
                    .anyMatch(op -> op.path("method").asString().equals(parts[0]) && parts.length > 1 && op.path("path").asString().equals(parts[1]));
        }
        if (action.startsWith("topic:")) {
            String topic = action.substring(6);
            return map.producersOf(topic).contains(component) || map.consumersOf(topic).contains(component);
        }
        return true; // job: e manual: não são verificáveis no mapa v1
    }

    // MAPA-011: listagem sem paginação ---------------------------------------------------
    private void listingsWithoutPagination() {
        map.components().forEach((name, doc) -> each(doc.spec().path("apis").path("provides")).forEach(api -> each(api.path("operations")).forEach(op -> {
            boolean listing = op.path("method").asString().equals("GET") && !op.path("path").asString().contains("{");
            String pagination = op.path("pagination").asString("unknown");
            if (listing && (pagination.equals("none") || pagination.equals("unknown"))) {
                String endpoint = op.path("method").asString() + " " + op.path("path").asString();
                findings.add(Finding.risco("MAPA-011", "Componente " + name,
                        "%s devolve uma lista %s.".formatted(endpoint, pagination.equals("none") ? "sem paginação" : "sem paginação declarada"),
                        "Com volume alto, a resposta fica grande e lenta, e a consulta precisa de índice no banco (PF-01, PF-04).",
                        "Pergunte o volume esperado e o limite por página. Confira o índice na migração. Se o volume for alto, sinalize o centro de performance."));
            }
        })));
    }

    // ---- apoio -------------------------------------------------------------------------

    private static String channel(String via) {
        return via.substring(0, via.indexOf(':'));
    }

    /** "api:POST /x" → "pela API (POST /x)"; "topic:t" → "pelo Kafka (tópico t)"; "job:j" → "por job agendado (j)". */
    static String describeVia(String via) {
        String target = via.substring(via.indexOf(':') + 1);
        return switch (channel(via)) {
            case "api" -> "pela API (" + target + ")";
            case "topic" -> "pelo Kafka (tópico " + target + ")";
            case "job" -> "por job agendado (" + target + ")";
            default -> "manualmente (" + target + ")";
        };
    }
}
