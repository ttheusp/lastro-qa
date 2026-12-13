package qa.framework.tools.qabench;

import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Um cenário da bateria (benchmark/cenarios/*.yaml, ADR-0016 seção 2). */
public record Cenario(
        String id,
        int n,
        double tetoUsdPorEtapa,
        List<String> ferramentas,
        List<Etapa> etapas,
        List<String> removerDaCopia,
        List<Substituicao> substituirNaCopia,
        List<Pattern> marcadoresProibidos,
        List<String> packsAdicionais,
        List<String> semIa) {

    /**
     * Uma etapa. {@code entradas} são arquivos do repositório copiados para a cópia só antes desta etapa (ex.: as
     * respostas simuladas do desenvolvedor, que a etapa anterior não pode ver).
     */
    public record Etapa(String skill, String prompt, List<String> saidas, List<Entrada> entradas) {
        public Etapa(String skill, String prompt, List<String> saidas) {
            this(skill, prompt, saidas, List.of());
        }
    }

    /** Arquivo {@code de} (relativo ao repositório) copiado para {@code para} (relativo à cópia). */
    public record Entrada(String de, String para) { }

    public record Substituicao(Pattern regex, String por) { }

    public static Cenario read(Path file) {
        try {
            JsonNode root = YAMLMapper.builder().build().readTree(Files.readString(file));
            var etapas = new ArrayList<Etapa>();
            for (JsonNode e : root.path("etapas")) {
                var entradas = new ArrayList<Entrada>();
                for (JsonNode en : e.path("entradas")) {
                    entradas.add(new Entrada(en.path("de").asString(), en.path("para").asString()));
                }
                String skill = e.path("skill").asString();
                String prompt = e.path("prompt").asString().strip();
                validarComando(file, skill, prompt);
                etapas.add(new Etapa(skill, prompt, texts(e.path("saidas")), entradas));
            }
            var subs = new ArrayList<Substituicao>();
            for (JsonNode s : root.path("substituir_na_copia")) {
                subs.add(new Substituicao(Pattern.compile(s.path("regex").asString()), s.path("por").asString("")));
            }
            var marcadores = new ArrayList<Pattern>();
            for (String m : texts(root.path("marcadores_proibidos"))) {
                marcadores.add(Pattern.compile(m));
            }
            if (etapas.isEmpty()) {
                throw new IllegalArgumentException(file + ": o cenário não tem etapas");
            }
            return new Cenario(root.path("id").asString(), root.path("n").asInt(3), root.path("teto_usd_por_etapa").asDouble(3.0),
                    texts(root.path("ferramentas")), etapas, texts(root.path("remover_da_copia")), subs, marcadores,
                    texts(root.path("packs_adicionais")), texts(root.path("sem_ia")));
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o cenário " + file, e);
        }
    }

    private static final Pattern COMANDO = Pattern.compile("^/([A-Za-z0-9_-]+)(?:\\s|$)");

    /**
     * Um prompt que começa com "/" precisa ser exatamente "/<skill da etapa>" seguido de espaço: "/qa-planejar:"
     * não é reconhecido como comando, e a etapa roda sem a skill e sem aviso.
     */
    static void validarComando(Path file, String skill, String prompt) {
        if (!prompt.startsWith("/")) {
            return;
        }
        var m = COMANDO.matcher(prompt);
        if (!m.find() || !m.group(1).equals(skill)) {
            throw new IllegalArgumentException(file + ": o prompt da etapa " + skill + " precisa começar com \"/" + skill
                    + " \" (sem pontuação colada ao nome), senão a skill não é carregada: "
                    + prompt.substring(0, Math.min(60, prompt.length())));
        }
    }

    private static List<String> texts(JsonNode array) {
        var list = new ArrayList<String>();
        array.forEach(n -> list.add(n.asString()));
        return list;
    }
}
