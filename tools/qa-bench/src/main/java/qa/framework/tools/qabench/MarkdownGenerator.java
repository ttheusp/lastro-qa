package qa.framework.tools.qabench;

import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Gera o Markdown de um gabarito a partir do YAML (ADR-0016, resposta 3: o YAML é a única fonte).
 * A saída é determinística: o mesmo YAML sempre gera os mesmos bytes, com fim de linha LF.
 */
public final class MarkdownGenerator {

    private static final Map<String, String> CATEGORIA = Map.ofEntries(
            Map.entry("ambiguidade", "Ambiguidade"),
            Map.entry("lacuna", "Lacuna"),
            Map.entry("risco", "Risco"),
            Map.entry("risco-sistemico", "Risco sistêmico"),
            Map.entry("rnf", "RNF"),
            Map.entry("ca-faltando", "CA faltando"),
            Map.entry("performance", "Performance"),
            Map.entry("teste-ruim", "Teste ruim"),
            Map.entry("ausencia", "Ausência"),
            Map.entry("camada", "Camada"),
            Map.entry("decisao", "Decisão"),
            Map.entry("zephyr", "Zephyr"),
            Map.entry("resposta-dev", "Resposta do dev"));

    private static final Map<String, String> SEVERIDADE = Map.of(
            "critico", "**crítico**",
            "importante", "importante",
            "desejavel", "desejável");

    public String render(Gabarito g) {
        var md = new StringBuilder();
        md.append("<!-- Gerado por tools/qa-bench a partir de ").append(g.nome())
                .append(". Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args=\"gerar\". -->\n");
        md.append("# ").append(g.root().path("titulo").asString()).append("\n\n");
        md.append(g.root().path("introducao").asString().strip()).append("\n");
        for (JsonNode secao : g.secoes()) {
            String id = secao.path("id").asString();
            List<JsonNode> itens = g.itens().stream().filter(i -> i.path("secao").asString().equals(id)).toList();
            md.append("\n## ").append(secao.path("titulo").asString()).append("\n\n");
            if (secao.has("texto")) {
                md.append(secao.path("texto").asString().strip()).append("\n\n");
            }
            switch (g.tipo()) {
                case "analise" -> analise(md, itens);
                case "revisao-suite" -> revisao(md, itens);
                case "bugs" -> bugs(md, secao.path("formato").asString("bugs"), itens);
                case "componente-existente" -> componente(md, itens);
                default -> throw new IllegalArgumentException("tipo desconhecido: " + g.tipo());
            }
        }
        return md.toString();
    }

    private void analise(StringBuilder md, List<JsonNode> itens) {
        md.append("| ID | Tipo | Severidade | Item esperado |\n|---|---|---|---|\n");
        for (JsonNode i : itens) {
            String id = i.path("id").asString() + (i.path("sistemico").asBoolean(false) ? " ★" : "");
            row(md, id, CATEGORIA.get(i.path("categoria").asString()), SEVERIDADE.get(i.path("severidade").asString()), i.path("item").asString());
        }
        criterios(md, itens);
    }

    private void revisao(StringBuilder md, List<JsonNode> itens) {
        md.append("| ID | Teste | Severidade | Problema esperado | Regras |\n|---|---|---|---|---|\n");
        for (JsonNode i : itens) {
            String teste = i.path("teste").asString();
            row(md, i.path("id").asString(), teste.startsWith("(") ? teste : "`" + teste + "`",
                    SEVERIDADE.get(i.path("severidade").asString()), i.path("item").asString(), join(i.path("regras")));
        }
        criterios(md, itens);
    }

    private void componente(StringBuilder md, List<JsonNode> itens) {
        md.append("| ID | Tipo | Teste ou tema | Severidade | Esperado | Decisão aceita | Zephyr |\n|---|---|---|---|---|---|---|\n");
        for (JsonNode i : itens) {
            String teste = i.path("teste").asString();
            var decisoes = new java.util.ArrayList<String>();
            i.path("decisao_aceita").forEach(d -> decisoes.add("`" + d.asString() + "`"));
            row(md, i.path("id").asString(), CATEGORIA.get(i.path("categoria").asString()),
                    teste.isBlank() || teste.startsWith("(") ? teste : "`" + teste + "`",
                    SEVERIDADE.get(i.path("severidade").asString()), i.path("item").asString(), String.join(" ou ", decisoes),
                    i.path("zephyr").asString());
        }
        criterios(md, itens);
    }

    private void bugs(StringBuilder md, String formato, List<JsonNode> itens) {
        switch (formato) {
            case "bugs" -> {
                md.append("| ID | Componente | Onde | Defeito | Regra / risco | Teste que deveria pegar | Verificado |\n|---|---|---|---|---|---|---|\n");
                for (JsonNode i : itens) {
                    row(md, "**" + i.path("id").asString() + "**", i.path("componente").asString(), i.path("onde").asString(),
                            i.path("item").asString(), i.path("regra_risco").asString(), i.path("teste_esperado").asString(),
                            i.path("verificado").asString());
                }
            }
            case "reais" -> {
                md.append("| ID | Componente | Onde | Defeito | Achado por |\n|---|---|---|---|---|\n");
                for (JsonNode i : itens) {
                    row(md, "**" + i.path("id").asString() + "**", i.path("componente").asString(), i.path("onde").asString(),
                            i.path("item").asString(), i.path("achado_por").asString());
                }
            }
            case "lista" -> {
                for (JsonNode i : itens) {
                    md.append("- ").append(i.path("item").asString()).append(" (").append(i.path("id").asString()).append(")\n");
                }
            }
            default -> throw new IllegalArgumentException("formato de seção desconhecido: " + formato);
        }
    }

    /** Critério de "encontrado" de cada item, dobrado para não pesar na leitura da tabela. */
    private void criterios(StringBuilder md, List<JsonNode> itens) {
        md.append("\n<details><summary>Critério do juiz para cada item</summary>\n\n");
        for (JsonNode i : itens) {
            md.append("- **").append(i.path("id").asString()).append(":** ").append(i.path("juiz").asString().strip()).append("\n");
        }
        md.append("\n</details>\n");
    }

    private static void row(StringBuilder md, String... cells) {
        md.append('|');
        for (String c : cells) {
            md.append(' ').append(c == null || c.isBlank() ? "—" : c.replace("|", "\\|").replace("\n", " ")).append(" |");
        }
        md.append('\n');
    }

    private static String join(JsonNode array) {
        var parts = new java.util.ArrayList<String>();
        array.forEach(n -> parts.add(n.asString()));
        return String.join(", ", parts);
    }
}
