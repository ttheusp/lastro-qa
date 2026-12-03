package qa.framework.tools.qabench;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GabaritoCheckTest {

    private static final Path SCHEMA = Path.of(System.getProperty("qa.repo"), "benchmark", "gabarito", "gabarito.schema.json");

    @TempDir
    Path dir;

    private List<String> check(String... yamls) throws IOException {
        for (int i = 0; i < yamls.length; i++) {
            Files.writeString(dir.resolve("g" + i + ".yaml"), yamls[i]);
        }
        return new GabaritoCheck(SCHEMA).check(Gabarito.readAll(dir));
    }

    private static String analise(String itens) {
        return """
                versao: 1
                tipo: analise
                gera: exemplo.md
                titulo: Exemplo
                introducao: Texto.
                secoes:
                  - {id: S1, titulo: Seção}
                itens:
                """ + itens;
    }

    private static final String ITEM_VALIDO = """
              - id: A1
                secao: S1
                historia: PAG-100
                etapa: [qa-analise-requisitos]
                categoria: lacuna
                severidade: importante
                item: Um item
                juiz: A saída pergunta sobre o item de exemplo.
            """;

    @Test
    void item_valido_passa() throws IOException {
        assertThat(check(analise(ITEM_VALIDO))).isEmpty();
    }

    @Test
    void item_de_analise_sem_criterio_do_juiz_e_recusado() throws IOException {
        assertThat(check(analise(ITEM_VALIDO.replace("    juiz: A saída pergunta sobre o item de exemplo.\n", ""))))
                .anySatisfy(e -> assertThat(e).contains("formato inválido").contains("juiz"));
    }

    @Test
    void severidade_fora_da_lista_e_recusada() throws IOException {
        assertThat(check(analise(ITEM_VALIDO.replace("importante", "alta")))).anySatisfy(e -> assertThat(e).contains("formato inválido"));
    }

    @Test
    void id_repetido_entre_arquivos_e_recusado() throws IOException {
        assertThat(check(analise(ITEM_VALIDO), analise(ITEM_VALIDO))).anySatisfy(e -> assertThat(e).contains("ID A1 repetido"));
    }

    @Test
    void secao_inexistente_e_recusada() throws IOException {
        assertThat(check(analise(ITEM_VALIDO.replace("secao: S1", "secao: S9")))).anySatisfy(e -> assertThat(e).contains("'S9'"));
    }

    @Test
    void referencia_a_item_inexistente_e_recusada_mas_RS_e_historia_sao_livres() throws IOException {
        String comRefs = ITEM_VALIDO + "    referencias: [BUG-99, RS-01, PAG-104]\n";
        assertThat(check(analise(comRefs))).containsExactly("g0.yaml: A1 referencia BUG-99, que não existe no gabarito");
    }
}
