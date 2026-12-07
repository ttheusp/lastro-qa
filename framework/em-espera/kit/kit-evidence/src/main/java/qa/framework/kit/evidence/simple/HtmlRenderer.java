package qa.framework.kit.evidence.simple;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Página HTML legível por negócio e auditoria, gerada a partir do JSON canônico (sem dependências externas). */
final class HtmlRenderer {

    private HtmlRenderer() { }

    static String render(JsonNode e, JsonMapper mapper) {
        JsonNode t = e.path("traceability");
        JsonNode x = e.path("execution");
        String result = x.path("result").asString();
        var html = new StringBuilder("""
                <!doctype html><html lang="pt-BR"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Evidência – %s</title>
                <style>
                body{font-family:system-ui,sans-serif;max-width:980px;margin:24px auto;padding:0 16px;color:#1f2328;background:#fff}
                h1{font-size:1.4rem}h2{font-size:1.1rem;margin-top:28px;border-bottom:1px solid #d0d7de;padding-bottom:4px}
                table{border-collapse:collapse;width:100%%}td,th{border:1px solid #d0d7de;padding:6px 8px;text-align:left;vertical-align:top}
                th{background:#f6f8fa;width:28%%}pre{background:#f6f8fa;padding:10px;overflow:auto;font-size:.85rem}
                .PASSED{color:#1a7f37;font-weight:600}.FAILED{color:#cf222e;font-weight:600}.SKIPPED{color:#9a6700;font-weight:600}
                .step{border:1px solid #d0d7de;border-radius:6px;padding:10px 14px;margin:12px 0}
                </style></head><body>
                """.formatted(esc(e.path("narrative").path("title").asString())));
        html.append("<h1>").append(esc(e.path("narrative").path("title").asString())).append("</h1>");
        html.append("<p>Resultado: <span class=\"").append(result).append("\">").append(result).append("</span></p>");
        if (!e.path("narrative").path("objective").isNull()) {
            html.append("<p>").append(esc(e.path("narrative").path("objective").asString())).append("</p>");
        }

        html.append("<h2>Rastreabilidade</h2><table>")
            .append(row("História", t.path("story").asString()))
            .append(row("Regras", join(t.path("rules"))))
            .append(row("Critérios de aceite", join(t.path("acceptanceCriteria"))))
            .append(row("Riscos", join(t.path("risks"))))
            .append(row("Técnica", t.path("technique").asString()))
            .append(row("Caso no Zephyr", t.path("testCase").isNull() ? "—" : t.path("testCase").asString()))
            .append(row("Camada", t.path("layer").asString()))
            .append(row("Teste", t.path("test").path("className").asString() + "#" + t.path("test").path("methodName").asString()
                    + (t.path("test").path("parameters").isNull() ? "" : " [" + t.path("test").path("parameters").asString() + "]")))
            .append("</table>");

        html.append("<h2>Execução</h2><table>")
            .append(row("Ambiente", x.path("environment").asString()))
            .append(row("Modo de infra", x.path("infraMode").asString()))
            .append(row("Commit", x.path("commit").isNull() ? "—" : x.path("commit").asString()))
            .append(row("Pipeline", x.path("pipeline").isNull() ? "—" : x.path("pipeline").asString()))
            .append(row("Início", x.path("startedAt").asString()))
            .append(row("Fim", x.path("finishedAt").asString()));
        if (!x.path("failure").isNull()) {
            html.append(row("Falha", x.path("failure").path("type").asString() + ": " + x.path("failure").path("message").asString()));
        }
        html.append("</table>");

        if (!e.path("inputs").isEmpty()) {
            html.append("<h2>Entradas</h2>");
            e.path("inputs").forEach(i -> html.append("<h3>").append(esc(i.path("name").asString())).append("</h3>")
                    .append(pre(i.path("content"), mapper)));
        }

        html.append("<h2>Passos</h2>");
        for (JsonNode s : e.path("steps")) {
            html.append("<div class=\"step\"><strong>").append(s.path("order").asInt()).append(". ")
                .append(esc(s.path("description").asString())).append("</strong> <span class=\"")
                .append(s.path("status").asString()).append("\">").append(s.path("status").asString()).append("</span>");
            if (!s.path("error").isNull()) {
                html.append("<p class=\"FAILED\">").append(esc(s.path("error").asString())).append("</p>");
            }
            for (JsonNode st : s.path("states")) {
                html.append("<p>Estado: <em>").append(esc(st.path("source").asString())).append("</em> (")
                    .append(esc(st.path("capturedAt").asString())).append(")</p>").append(pre(st.path("content"), mapper));
            }
            for (JsonNode v : s.path("verifications")) {
                html.append("<p>✔ ").append(esc(v.path("description").asString())).append("</p>");
            }
            html.append("</div>");
        }

        if (!e.path("outcome").path("states").isEmpty()) {
            html.append("<h2>Resultado final</h2>");
            for (JsonNode st : e.path("outcome").path("states")) {
                html.append("<h3>").append(esc(st.path("source").asString())).append("</h3>").append(pre(st.path("content"), mapper));
            }
        }
        if (!e.path("redactions").isEmpty()) {
            html.append("<p><small>Credenciais mascaradas: ").append(esc(join(e.path("redactions")))).append("</small></p>");
        }
        return html.append("</body></html>\n").toString();
    }

    private static String row(String label, String value) {
        return "<tr><th>" + esc(label) + "</th><td>" + esc(value) + "</td></tr>";
    }

    private static String pre(JsonNode content, JsonMapper mapper) {
        String text = content.isString() ? content.asString() : mapper.writerWithDefaultPrettyPrinter().writeValueAsString(content);
        return "<pre>" + esc(text) + "</pre>";
    }

    private static String join(JsonNode array) {
        var values = new java.util.ArrayList<String>();
        array.forEach(v -> values.add(v.asString()));
        return values.isEmpty() ? "—" : String.join(", ", values);
    }

    private static String esc(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
