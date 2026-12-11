package qa.framework.tools.qabench;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PistasCheckTest {

    @TempDir
    Path repo;

    private Path gabarito;
    private Path framework;
    private Path permitidas;

    @BeforeEach
    void setUp() throws IOException {
        gabarito = Files.createDirectories(repo.resolve("benchmark/gabarito"));
        framework = Files.createDirectories(repo.resolve("framework/skills/qa-x"));
        permitidas = repo.resolve("benchmark/pistas-permitidas.yaml");
        Files.writeString(gabarito.resolve("analise.yaml"), """
                versao: 1
                tipo: analise
                gera: a.md
                titulo: T
                introducao: I
                secoes: [{id: S, titulo: S}]
                itens:
                  - id: A1
                    secao: S
                    categoria: ambiguidade
                    item: janela
                    termos: ["5 minutos"]
                """);
        Path classe = Files.createDirectories(repo.resolve("reference-app/components/consent-service/src/main/java/x"));
        Files.writeString(classe.resolve("ConsentClient.java"), "class ConsentClient { String t = \"payments.status-changed.v1\"; }");
        Files.writeString(classe.resolve("Consent.java"), "class Consent { }");
    }

    private List<PistasCheck.Pista> scan(String conteudo) throws IOException {
        Files.writeString(framework.resolve("SKILL.md"), conteudo);
        return PistasCheck.of(Gabarito.readAll(gabarito), permitidas, repo.resolve("reference-app")).scan(repo, repo.resolve("framework"));
    }

    @Test
    void termo_do_item_id_de_bug_e_a_palavra_gabarito_sao_erro() throws IOException {
        List<PistasCheck.Pista> pistas = scan("""
                Exemplo: autorizar só nos 5 Minutos.
                Ver BUG-10 no gabarito.
                """);

        assertThat(pistas).filteredOn(p -> p.nivel() == PistasCheck.Nivel.ERRO)
                .extracting(PistasCheck.Pista::linha, PistasCheck.Pista::trecho, PistasCheck.Pista::origem)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(1, "5 Minutos", "termo do item A1"),
                        org.assertj.core.groups.Tuple.tuple(2, "BUG-10", "ID de bug do gabarito"),
                        org.assertj.core.groups.Tuple.tuple(2, "gabarito", "a palavra \"gabarito\""));
        assertThat(pistas.getFirst().arquivo()).isEqualTo("framework/skills/qa-x/SKILL.md");
    }

    @Test
    void dominio_da_referencia_e_so_aviso_e_classe_de_nome_simples_nao_conta() throws IOException {
        List<PistasCheck.Pista> pistas = scan("Use o ConsentClient, o Consent e o tópico payments.status-changed.v1 da PAG-101.");

        assertThat(pistas).allMatch(p -> p.nivel() == PistasCheck.Nivel.AVISO)
                .extracting(PistasCheck.Pista::trecho)
                .containsExactlyInAnyOrder("ConsentClient", "payments.status-changed.v1", "PAG-101");
    }

    @Test
    void excecao_aprovada_tira_o_erro_so_no_arquivo_indicado() throws IOException {
        Files.writeString(permitidas, """
                versao: 1
                permitidas:
                  - arquivo: framework/skills/qa-x/SKILL.md
                    termo: 5 minutos
                    justificativa: exemplo do briefing
                    aprovado_por: mantenedor
                """);
        Files.writeString(repo.resolve("framework/outro.md"), "5 minutos");

        List<PistasCheck.Pista> pistas = scan("5 minutos");

        assertThat(pistas).extracting(PistasCheck.Pista::arquivo).containsExactly("framework/outro.md");
    }

    @Test
    void excecao_sem_aprovacao_e_recusada() throws IOException {
        Files.writeString(permitidas, """
                permitidas:
                  - {arquivo: "framework/**", termo: x, justificativa: y}
                """);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> PistasCheck.lerPermitidas(permitidas))
                .hasMessageContaining("aprovado_por");
    }

    @Test
    void pasta_build_e_ignorada() throws IOException {
        Path build = Files.createDirectories(repo.resolve("framework/pasta-qualquer/build"));
        Files.writeString(build.resolve("gerado.md"), "BUG-01");

        assertThat(scan("nada")).isEmpty();
    }
}
