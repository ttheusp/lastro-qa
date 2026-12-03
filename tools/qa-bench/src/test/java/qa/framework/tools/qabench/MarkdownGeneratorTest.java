package qa.framework.tools.qabench;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownGeneratorTest {

    @TempDir
    Path dir;

    @Test
    void gera_tabela_com_estrela_severidade_e_criterio_do_juiz_escapando_a_barra_vertical() throws IOException {
        Path yaml = dir.resolve("analise.yaml");
        Files.writeString(yaml, """
                versao: 1
                tipo: analise
                gera: saida.md
                titulo: Título
                introducao: |-
                  > Aviso.
                secoes:
                  - {id: S1, titulo: "S1: seção"}
                itens:
                  - id: A1
                    secao: S1
                    historia: PAG-100
                    etapa: [qa-analise-requisitos]
                    categoria: risco-sistemico
                    severidade: critico
                    sistemico: true
                    item: "a | b"
                    juiz: A saída aponta o item de exemplo.
                """);

        String md = new MarkdownGenerator().render(Gabarito.read(yaml));

        assertThat(md).isEqualTo("""
                <!-- Gerado por tools/qa-bench a partir de analise.yaml. Não edite à mão: altere o YAML e rode tools/gradlew -p tools :qa-bench:run --args="gerar". -->
                # Título

                > Aviso.

                ## S1: seção

                | ID | Tipo | Severidade | Item esperado |
                |---|---|---|---|
                | A1 ★ | Risco sistêmico | **crítico** | a \\| b |

                <details><summary>Critério do juiz para cada item</summary>

                - **A1:** A saída aponta o item de exemplo.

                </details>
                """);
    }
}
