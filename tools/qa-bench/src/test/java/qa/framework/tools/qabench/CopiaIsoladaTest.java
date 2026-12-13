package qa.framework.tools.qabench;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CopiaIsoladaTest {

    @TempDir
    Path tmp;

    @Test
    void copia_sem_build_remove_o_cenario_neutraliza_e_aponta_contaminacao() throws IOException {
        Path origem = tmp.resolve("ref");
        Files.createDirectories(origem.resolve("comp/build"));
        Files.createDirectories(origem.resolve("qa"));
        Files.createDirectories(origem.resolve("src"));
        Files.writeString(origem.resolve("comp/build/x.txt"), "gerado");
        Files.writeString(origem.resolve("qa/analise.md"), "resposta anterior");
        Files.writeString(origem.resolve("src/ExpoeTest.java"), "@Tag(\"expoe-bug-plantado\") void t() {}");
        Files.writeString(origem.resolve("src/OutroTest.java"), "excludeTags(\"expoe-bug-plantado\") // implantado no ambiente");
        Files.writeString(origem.resolve("README.md"), "linha 1\n- servir de benchmark dos agentes.\nlinha 3\n");
        Path copia = tmp.resolve("copia");

        CopiaIsolada.copiar(origem, copia);
        List<String> removidos = CopiaIsolada.remover(copia, List.of("qa/", "tag:expoe-bug-plantado"));
        List<String> neutralizados = CopiaIsolada.substituir(copia, List.of(
                new Cenario.Substituicao(Pattern.compile("expoe-bug-plantado"), "fora-do-check"),
                new Cenario.Substituicao(Pattern.compile("(?m)^.*benchmark dos agentes.*\\R"), "")));

        assertThat(copia.resolve("comp/build")).doesNotExist();
        assertThat(removidos).containsExactly("qa/", "src/ExpoeTest.java");
        assertThat(neutralizados).containsExactlyInAnyOrder("README.md", "src/OutroTest.java");
        assertThat(Files.readString(copia.resolve("README.md"))).isEqualTo("linha 1\nlinha 3\n");
        assertThat(origem.resolve("qa/analise.md")).exists();

        // "implantado" não é pista: o marcador começa em fronteira de palavra
        assertThat(CopiaIsolada.contaminacao(copia, List.of(Pattern.compile("(?i)\\bplantad"), Pattern.compile("BUG-\\d{2}")))).isEmpty();
        Files.writeString(copia.resolve("src/Novo.java"), "// ver BUG-03");
        assertThat(CopiaIsolada.contaminacao(copia, List.of(Pattern.compile("BUG-\\d{2}")))).containsExactly("src/Novo.java:1: BUG-03");
    }

    @Test
    void o_cenario_do_spike_e_lido() {
        Cenario c = Cenario.read(Path.of(System.getProperty("qa.repo"), "benchmark", "cenarios", "planejamento-PAG-102.yaml"));

        assertThat(c.id()).isEqualTo("planejamento-PAG-102");
        assertThat(c.etapas()).extracting(Cenario.Etapa::skill).containsExactly("qa-planejar");
        assertThat(c.ferramentas()).doesNotContain("Bash", "WebFetch");
        assertThat(c.marcadoresProibidos()).isNotEmpty();
    }

    @Test
    void todo_cenario_real_e_lido_e_chama_a_skill_da_etapa() throws IOException {
        try (var arquivos = Files.list(Path.of(System.getProperty("qa.repo"), "benchmark", "cenarios"))) {
            List<Path> cenarios = arquivos.filter(p -> p.toString().endsWith(".yaml")).toList();
            assertThat(cenarios).isNotEmpty();
            cenarios.forEach(Cenario::read);
        }
    }

    @Test
    void comando_com_pontuacao_colada_ou_de_outra_skill_e_recusado() {
        Path f = Path.of("x.yaml");
        Cenario.validarComando(f, "qa-planejar", "/qa-planejar As respostas estão em respostas.md.");
        Cenario.validarComando(f, "qa-planejar", "Sem comando no início.");
        assertThatThrownBy(() -> Cenario.validarComando(f, "qa-planejar", "/qa-planejar: as respostas"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("/qa-planejar ");
        assertThatThrownBy(() -> Cenario.validarComando(f, "qa-planejar", "/qa-automacao PAG-102"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
