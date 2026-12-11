import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QaBuildTest {

    static final Path REPO = Path.of(System.getProperty("qa.repo"));

    @Test
    void distVersionadoEstaAtualizado() throws Exception {
        QaBuild build = new QaBuild(REPO);
        build.render();

        assertThat(build.diff(REPO.resolve("dist")))
                .as("dist/ desatualizado: rode java tools/qa-build/QaBuild.java")
                .isEmpty();
    }

    @Test
    void geracaoEDeterministica(@TempDir Path tmp) throws Exception {
        QaBuild first = new QaBuild(REPO);
        first.render();
        first.write(tmp.resolve("a"));
        QaBuild second = new QaBuild(REPO);
        second.render();

        assertThat(second.diff(tmp.resolve("a"))).isEmpty();
    }

    @Test
    void cadaAlvoRecebeOsSeusFormatos() throws Exception {
        QaBuild build = new QaBuild(REPO);
        build.render();

        assertThat(build.out).containsKeys(
                "copilot/base/.github/instructions/qa-codigo-de-teste-java.instructions.md",
                "copilot/base/.github/skills/qa-automacao/SKILL.md",
                "claude/base/.claude/rules/qa-codigo-de-teste-java.md",
                "claude/base/.claude/skills/qa-automacao/SKILL.md",
                "claude/nucleo/CLAUDE.bloco.md",
                "codex/base/.agents/skills/qa-automacao/SKILL.md",
                "codex/nucleo/AGENTS.resumo-de-regras.md",
                "comum/nucleo/AGENTS.bloco.md",
                "comum/bin/QaSync.java");
        assertThat(build.out.keySet()).noneMatch(k -> k.startsWith("codex/") && k.contains("/rules/"));
        assertThat((String) build.out.get("copilot/base/.github/instructions/qa-codigo-de-teste-java.instructions.md"))
                .contains("applyTo: \"**/src/test/**/*.java");
        assertThat((String) build.out.get("codex/nucleo/AGENTS.resumo-de-regras.md"))
                .contains("- T-14 Sem espera fixa");
    }

    @Test
    void conhecimentoDePackFicaSeparadoDoNucleoDaSkill() throws Exception {
        QaBuild build = new QaBuild(REPO);
        build.render();

        assertThat(build.out).containsKey("claude/packs/kafka/.claude/skills/qa-automacao/references/pack-kafka-padroes.md");
        assertThat(build.out.keySet()).noneMatch(k -> k.contains("/base/") && k.contains("/references/pack-"));
        assertThat((String) build.out.get("claude/base/.claude/skills/qa-automacao/SKILL.md")).contains(QaBuild.BEGIN_PACKS);
    }

    @Test
    void apiDoKitSoApareceNoPackQaKit(@TempDir Path tmp) throws Exception {
        Path fw = tmp.resolve("framework");
        Files.createDirectories(fw.resolve("nucleo"));
        Files.createDirectories(fw.resolve("packs/qa-kit"));
        Files.createDirectories(fw.resolve("packs/kafka"));
        Files.writeString(fw.resolve("nucleo/nucleo.md"), "linha neutra\nUse @UsesInfra(POSTGRESQL) e events.awaitOne(...)\nnew KafkaEventStreamTestSupport(bootstrap)\n");
        Files.writeString(fw.resolve("packs/kafka/padroes.md"), "@IntegrationTestBase não é a API; CotacaoIntegrationTest também não\n");
        Files.writeString(fw.resolve("packs/qa-kit/padroes.md"), "@UsesInfra é permitido aqui\n");

        assertThat(QaBuild.kitApiOutsidePack(fw))
                .containsExactly("nucleo/nucleo.md:2: @UsesInfra", "nucleo/nucleo.md:2: awaitOne",
                        "nucleo/nucleo.md:3: KafkaEventStreamTestSupport");
    }

    @Test
    void frameworkVersionadoNaoCitaAApiDoKitForaDoPack() throws Exception {
        assertThat(QaBuild.kitApiOutsidePack(REPO.resolve("framework"))).isEmpty();
    }

    @Test
    void distNaoCarregaMaisOKitNemOsPerfis() throws Exception {
        QaBuild build = new QaBuild(REPO);
        build.render();

        // ADR-0021, etapa 3: kit, build-logic, catálogo e perfis moram no qa-kit; o dist/ só leva o que é do lastro-qa.
        assertThat(build.out.keySet()).noneMatch(k -> k.startsWith("comum/kit/") || k.startsWith("comum/build-logic/")
                || k.startsWith("comum/perfis/") || k.equals("comum/qa.versions.toml"));
        assertThat(build.out).containsKeys("comum/bin/QaSync.java", "comum/bin/QaInventario.java", "comum/nucleo/AGENTS.bloco.md");
        for (String removido : List.of("framework/kit", "framework/build-logic", "framework/perfis", "tools/test-lint", "tools/contracts")) {
            assertThat(Files.exists(REPO.resolve(removido))).as(removido).isFalse();
        }
    }
}
