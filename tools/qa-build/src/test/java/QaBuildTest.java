import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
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
    void kitVaiSemSaidasDeBuild() throws Exception {
        QaBuild build = new QaBuild(REPO);
        build.render();

        assertThat(build.out.keySet()).anyMatch(k -> k.equals("comum/kit/kit-infra/src/main/java/qa/framework/kit/infra/FalhaDeRede.java"));
        assertThat(build.out.keySet()).noneMatch(k -> k.startsWith("comum/kit/") && (k.contains("/build/") || k.contains("/.gradle/")));
        assertThat(build.out.get("comum/kit/gradle/wrapper/gradle-wrapper.jar")).isInstanceOf(byte[].class);
        assertThat(Files.exists(REPO.resolve("framework/kit/build.gradle.kts"))).isTrue();
    }
}
