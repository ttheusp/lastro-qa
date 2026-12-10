package qa.framework.tools.qabench;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** O gabarito real (benchmark/gabarito): schema, consistência, Markdown em dia e as regras de severidade aprovadas. */
class GabaritoRealTest {

    private static final Path PASTA = Path.of(System.getProperty("qa.repo"), "benchmark", "gabarito");
    private static final List<Gabarito> GABARITOS = Gabarito.readAll(PASTA);

    @Test
    void os_quatro_gabaritos_sao_lidos() {
        assertThat(GABARITOS).extracting(Gabarito::tipo)
                .containsExactlyInAnyOrder("analise", "bugs", "revisao-suite", "componente-existente");
    }

    @Test
    void todo_gabarito_passa_no_schema_e_na_consistencia() {
        assertThat(new GabaritoCheck(PASTA.resolve("gabarito.schema.json")).check(GABARITOS)).isEmpty();
    }

    @Test
    void cada_markdown_e_exatamente_o_que_o_yaml_gera() throws IOException {
        var generator = new MarkdownGenerator();
        for (Gabarito g : GABARITOS) {
            String noDisco = Files.readString(g.markdownTarget()).replace("\r\n", "\n");
            assertThat(noDisco)
                    .as("%s deve ser gerado de %s (rode 'gerar' e não edite o Markdown)", g.markdownTarget().getFileName(), g.nome())
                    .isEqualTo(generator.render(g));
        }
    }

    @Test
    void na_analise_critico_e_sistemico_ou_ligado_a_bug_plantado() {
        // resposta 5 do mantenedor (ADR-0016): ★ ou ligado a um bug plantado
        Gabarito analise = porTipo("analise");
        for (JsonNode item : analise.itens()) {
            boolean sistemico = item.path("sistemico").asBoolean(false);
            boolean ligadoABug = false;
            for (JsonNode ref : item.path("referencias")) {
                ligadoABug |= ref.asString().startsWith("BUG-");
            }
            boolean critico = item.path("severidade").asString().equals("critico");
            assertThat(critico).as("severidade de %s", item.path("id").asString()).isEqualTo(sistemico || ligadoABug);
        }
    }

    @Test
    void a_analise_tem_24_criticos_dos_44_itens_e_o_b3_e_critico() {
        Map<String, String> severidade = porTipo("analise").itens().stream()
                .collect(Collectors.toMap(i -> i.path("id").asString(), i -> i.path("severidade").asString()));
        assertThat(severidade).hasSize(44);
        assertThat(severidade.values().stream().filter("critico"::equals).count()).isEqualTo(24);
        assertThat(severidade).containsEntry("B1", "critico").containsEntry("B3", "critico");
    }

    @Test
    void parametrizacao_que_falta_e_camada_sem_outra_cobertura_sao_criticas() {
        Map<String, String> severidade = porTipo("revisao-suite").itens().stream()
                .collect(Collectors.toMap(i -> i.path("id").asString(), i -> i.path("severidade").asString()));
        assertThat(severidade).containsEntry("TR-POL-11", "critico").containsEntry("TR-LIS-04", "critico");
    }

    private static Gabarito porTipo(String tipo) {
        return GABARITOS.stream().filter(g -> g.tipo().equals(tipo)).findFirst().orElseThrow();
    }
}
