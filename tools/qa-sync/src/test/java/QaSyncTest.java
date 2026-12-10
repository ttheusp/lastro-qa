import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Testa a CLI contra o dist/ versionado do próprio framework (gerado pelo QaBuild). */
class QaSyncTest {

    static final Path FRAMEWORK = Path.of(System.getProperty("qa.repo"));
    static final String VERSAO = read(FRAMEWORK.resolve("dist/VERSAO")).strip();

    @TempDir
    Path repo;

    String saida;

    int sync(String... args) {
        List<String> all = new ArrayList<>(List.of(args));
        all.add("--repo");
        all.add(repo.toString());
        var buffer = new ByteArrayOutputStream();
        int code = QaSync.run(all.toArray(String[]::new), new PrintStream(buffer, true, StandardCharsets.UTF_8));
        saida = buffer.toString(StandardCharsets.UTF_8);
        return code;
    }

    int init(String alvos, String packs, String... extra) {
        List<String> args = new ArrayList<>(List.of("init", "--fonte", FRAMEWORK.toString(), "--versao", VERSAO, "--alvos", alvos, "--packs", packs));
        args.addAll(List.of(extra));
        return sync(args.toArray(String[]::new));
    }

    @Test
    void initInstalaOsFormatosDosAlvosEOCheckFicaLimpo() {
        assertThat(init("copilot,claude", "java-spring,rest-api,kafka")).as(saida).isZero();

        assertThat(read(repo.resolve("AGENTS.md"))).contains(QaSync.BEGIN).contains("qa-framework v" + VERSAO);
        assertThat(read(repo.resolve("CLAUDE.md"))).contains("@AGENTS.md");
        assertThat(repo.resolve(".claude/skills/qa-automacao/SKILL.md")).exists();
        assertThat(repo.resolve(".github/skills")).as("cobertura mínima: o Copilot lê .claude/skills").doesNotExist();
        assertThat(repo.resolve(".github/instructions/qa-codigo-de-teste-java.instructions.md")).exists();
        assertThat(repo.resolve(".claude/rules/qa-codigo-de-teste-java.md")).exists();
        assertThat(repo.resolve(".qa/kit/kit-infra/build.gradle.kts")).exists();
        assertThat(repo.resolve(".qa/bin/QaSync.java")).exists();
        assertThat(repo.resolve(".qa/bin/QaInventario.java")).exists();
        assertThat(repo.resolve(".qa/local/regras.md")).exists();
        assertThat(read(repo.resolve(".qa/qa-framework.properties"))).contains("versao=" + VERSAO).contains("alvos=copilot,claude");

        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void skillListaSoAsReferenciasDosPacksDoManifesto() {
        assertThat(init("claude", "java-spring,rest-api,kafka")).as(saida).isZero();

        String skill = read(repo.resolve(".claude/skills/qa-automacao/SKILL.md"));
        assertThat(skill).contains("`references/pack-kafka-padroes.md`").doesNotContain("pack-postgresql").doesNotContain(QaSync.PACKS_PLACEHOLDER);
        assertThat(repo.resolve(".claude/skills/qa-automacao/references/pack-postgresql-padroes.md")).doesNotExist();
    }

    @Test
    void codexRecebeAgentsSkillsEOResumoDasRegrasNoBloco() {
        assertThat(init("codex", "java-spring")).as(saida).isZero();

        assertThat(repo.resolve(".agents/skills/qa-revisao-suite/SKILL.md")).exists();
        assertThat(repo.resolve("CLAUDE.md")).doesNotExist();
        assertThat(repo.resolve(".claude")).doesNotExist();
        assertThat(read(repo.resolve("AGENTS.md"))).contains("- T-14 Sem espera fixa");
    }

    @Test
    void conteudoDoTimeForaDoBlocoEACamadaLocalSobrevivemAoUpdate() throws Exception {
        Files.writeString(repo.resolve("AGENTS.md"), "# AGENTS.md\n\nRegra do time: build com ./gradlew.\n");
        assertThat(init("copilot", "java-spring")).as(saida).isZero();
        Files.writeString(repo.resolve(".qa/local/regras.md"), "minha regra\n");

        assertThat(sync("update")).as(saida).isZero();

        assertThat(read(repo.resolve("AGENTS.md"))).startsWith("# AGENTS.md\n\nRegra do time: build com ./gradlew.").contains(QaSync.BEGIN);
        assertThat(read(repo.resolve(".qa/local/regras.md"))).isEqualTo("minha regra\n");
        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void edicaoAMaoEDriftNoCheckEOUpdateRecusaSemForcar() throws Exception {
        assertThat(init("claude", "java-spring")).as(saida).isZero();
        Path skill = repo.resolve(".claude/skills/qa-automacao/SKILL.md");
        Files.writeString(skill, read(skill) + "\nlinha do time\n");
        String agents = read(repo.resolve("AGENTS.md")).replace("<!-- qa-framework:end -->", "editado no bloco\n<!-- qa-framework:end -->");
        Files.writeString(repo.resolve("AGENTS.md"), agents);

        assertThat(sync("check")).isEqualTo(1);
        assertThat(saida).contains("alterado:   .claude/skills/qa-automacao/SKILL.md").contains("AGENTS.md#bloco");

        assertThat(sync("update")).isEqualTo(1);
        assertThat(saida).contains("Nada foi gravado").contains("alterado à mão");
        assertThat(read(skill)).contains("linha do time");

        assertThat(sync("update", "--forcar")).as(saida).isZero();
        assertThat(read(skill)).doesNotContain("linha do time");
        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void arquivoDoTimeNoCaminhoGerenciadoBloqueiaOInitSemGravarNada() throws Exception {
        Files.createDirectories(repo.resolve(".claude/rules"));
        Files.writeString(repo.resolve(".claude/rules/qa-codigo-de-teste-java.md"), "do time\n");

        assertThat(init("claude", "java-spring")).isEqualTo(1);

        assertThat(saida).contains("arquivo do time no caminho de um arquivo gerenciado");
        assertThat(repo.resolve(".qa/qa-framework.properties")).doesNotExist();
        assertThat(repo.resolve("AGENTS.md")).doesNotExist();
    }

    @Test
    void packSemAsDependenciasEErro() {
        assertThat(init("copilot", "kafka")).isEqualTo(1);
        assertThat(saida).contains("kafka requer java-spring").contains("kafka requer rest-api");
    }

    @Test
    void tirarUmPackRemoveOsArquivosDeleEAtualizaASkill() throws Exception {
        assertThat(init("claude", "java-spring,rest-api,kafka")).as(saida).isZero();
        Path manifest = repo.resolve(".qa/qa-framework.properties");
        Files.writeString(manifest, read(manifest).replace("packs=java-spring,rest-api,kafka", "packs=java-spring,rest-api"));

        assertThat(sync("update")).as(saida).isZero();

        assertThat(saida).contains("removido");
        assertThat(repo.resolve(".claude/skills/qa-automacao/references/pack-kafka-padroes.md")).doesNotExist();
        assertThat(read(repo.resolve(".claude/skills/qa-automacao/SKILL.md"))).doesNotContain("pack-kafka");
        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void trocarDeAlvoTiraOBlocoDoClaudeMdEPreservaOResto() throws Exception {
        assertThat(init("copilot,claude", "java-spring")).as(saida).isZero();
        Files.writeString(repo.resolve("CLAUDE.md"), "Nota do time.\n\n" + read(repo.resolve("CLAUDE.md")));
        Path manifest = repo.resolve(".qa/qa-framework.properties");
        Files.writeString(manifest, read(manifest).replace("alvos=copilot,claude", "alvos=copilot"));

        assertThat(sync("update")).as(saida).isZero();

        assertThat(read(repo.resolve("CLAUDE.md"))).contains("Nota do time.").doesNotContain(QaSync.BEGIN);
        assertThat(repo.resolve(".claude/skills")).doesNotExist();
        assertThat(repo.resolve(".github/skills/qa-automacao/SKILL.md")).exists();
    }

    @Test
    void diffNaoGrava() throws Exception {
        assertThat(init("claude", "java-spring")).as(saida).isZero();
        Path manifest = repo.resolve(".qa/qa-framework.properties");
        Files.writeString(manifest, read(manifest).replace("packs=java-spring", "packs=java-spring,rest-api"));

        assertThat(sync("diff")).as(saida).isZero();

        assertThat(saida).contains("novo").contains("pack-rest-api-padroes.md");
        assertThat(repo.resolve(".claude/skills/qa-automacao/references/pack-rest-api-padroes.md")).doesNotExist();
    }

    @Test
    void versaoDiferenteDaFonteLocalEErro() {
        assertThat(sync("init", "--fonte", FRAMEWORK.toString(), "--versao", "9.9.9", "--alvos", "copilot", "--packs", "java-spring")).isEqualTo(1);
        assertThat(saida).contains("está na versão " + VERSAO);
    }

    @Test
    void fonteGitPorUrlClonaATagDaVersao(@TempDir Path fonte) throws Exception {
        // Um repositório git só com o dist/, com a tag v<versão>: o mesmo caminho do GitLab da empresa, por URL.
        try (var arquivos = Files.walk(FRAMEWORK.resolve("dist"))) {
            for (Path origem : arquivos.toList()) {
                Path destino = fonte.resolve("dist").resolve(FRAMEWORK.resolve("dist").relativize(origem).toString());
                if (Files.isDirectory(origem)) Files.createDirectories(destino);
                else Files.copy(origem, destino);
            }
        }
        Files.copy(FRAMEWORK.resolve(".gitattributes"), fonte.resolve(".gitattributes"));
        for (String[] git : List.of(new String[] {"init", "-q"}, new String[] {"add", "-A"},
                new String[] {"-c", "user.name=qa", "-c", "user.email=qa@example.com", "commit", "-q", "-m", "dist"},
                new String[] {"tag", "v" + VERSAO})) {
            List<String> cmd = new ArrayList<>(List.of("git", "-C", fonte.toString()));
            cmd.addAll(List.of(git));
            assertThat(new ProcessBuilder(cmd).inheritIO().start().waitFor()).as(String.join(" ", cmd)).isZero();
        }
        String url = fonte.toUri().toString();   // file:///C:/... no Windows: não pode ser tratado como caminho

        assertThat(sync("init", "--fonte", url, "--versao", VERSAO, "--alvos", "copilot", "--packs", "java-spring")).as(saida).isZero();
        assertThat(read(repo.resolve(".qa/qa-framework.properties"))).contains("fonte.publico=" + url);
        assertThat(sync("check")).as(saida).isZero();
    }

    // ------------------------------------------------------------------ extras (ADR-0003, item 5)

    @Test
    void porPadraoInstalaSoOAgentRevisorEmCadaAlvo() {
        assertThat(init("copilot,claude,codex", "java-spring")).as(saida).isZero();

        assertThat(read(repo.resolve(".github/agents/qa-revisor.agent.md"))).contains("tools: ['read', 'search']");
        assertThat(read(repo.resolve(".claude/agents/qa-revisor.md"))).contains("tools: Read, Glob, Grep");
        assertThat(read(repo.resolve(".codex/agents/qa-revisor.toml"))).contains("name = \"qa_revisor\"").contains("developer_instructions");
        assertThat(repo.resolve(".qa/bin/QaGuard.java")).doesNotExist();
        assertThat(repo.resolve(".github/hooks")).doesNotExist();
    }

    @Test
    void hooksGerenciamOArquivoProprioECriamOsDoTimeSoSeNaoExistirem() throws Exception {
        Files.createDirectories(repo.resolve(".claude"));
        Files.writeString(repo.resolve(".claude/settings.json"), "{ \"permissions\": {} }\n");

        assertThat(init("copilot,claude,codex", "java-spring", "--extras", "agentes,hooks")).as(saida).isZero();

        assertThat(repo.resolve(".qa/bin/QaGuard.java")).exists();
        assertThat(read(repo.resolve(".github/hooks/qa-framework.json"))).contains("QaGuard.java --formato copilot");
        assertThat(read(repo.resolve(".codex/hooks.json"))).contains("apply_patch").contains("--formato codex");
        assertThat(read(repo.resolve(".claude/settings.json"))).isEqualTo("{ \"permissions\": {} }\n");
        assertThat(read(repo.resolve(".qa/qa-framework.properties"))).contains("extras=agentes,hooks");

        assertThat(sync("check")).as(saida).isZero();
        assertThat(saida).contains("AVISO: .claude/settings.json é do time e não chama o guarda");
    }

    @Test
    void extraDesconhecidoEErro() {
        assertThat(init("claude", "java-spring", "--extras", "plugins")).isEqualTo(1);
        assertThat(saida).contains("extra desconhecido: plugins");
    }

    // ------------------------------------------------------------------ perfis do init (F5.3)

    @Test
    void perfilApiCriaOEsqueletoComBuildLogicEKitGerenciados() throws Exception {
        assertThat(init("claude", "java-spring,rest-api", "--perfil", "api", "--componente", "conta-digital", "--pacote", "br.com.exemplo.conta"))
                .as(saida).isZero();

        assertThat(read(repo.resolve("settings.gradle.kts"))).contains("rootProject.name = \"conta-digital\"")
                .contains("includeBuild(\".qa/build-logic\")").contains("includeBuild(\".qa/kit\")");
        assertThat(read(repo.resolve("build.gradle.kts"))).contains("id(\"qa.spring-service\")").contains("group = \"br.com.exemplo.conta\"");
        assertThat(read(repo.resolve("src/main/java/br/com/exemplo/conta/Aplicacao.java"))).contains("package br.com.exemplo.conta;");
        assertThat(repo.resolve("gradlew")).exists();
        assertThat(repo.resolve("gradle/wrapper/gradle-wrapper.jar")).exists();
        assertThat(repo.resolve(".qa/build-logic/build.gradle.kts")).exists();
        assertThat(repo.resolve(".qa/qa.versions.toml")).exists();
        assertThat(read(repo.resolve(".qa/qa-framework.properties"))).contains("perfil=api");
        assertThat(read(repo.resolve(".qa/qa-framework.lock"))).contains(".qa/build-logic/build.gradle.kts").doesNotContainPattern("(?m)\\s(settings|build)\\.gradle\\.kts$");

        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void esqueletoEDoTimeDepoisDoInitEOUpdateNaoMexeNele() throws Exception {
        assertThat(init("claude", "java-spring", "--perfil", "projeto-de-teste", "--componente", "conta-digital", "--pacote", "br.com.exemplo.conta"))
                .as(saida).isZero();
        assertThat(read(repo.resolve("settings.gradle.kts"))).contains("conta-digital-api-test");
        assertThat(repo.resolve("src/test/resources/application-uat.yml")).exists();

        Files.writeString(repo.resolve("settings.gradle.kts"), "// editado pelo time\n");
        assertThat(sync("update")).as(saida).isZero();
        assertThat(read(repo.resolve("settings.gradle.kts"))).isEqualTo("// editado pelo time\n");
        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void repositorioComBuildNaoGanhaEsqueletoENadaDoBuildMuda() throws Exception {
        Files.writeString(repo.resolve("pom.xml"), "<project/>\n");

        assertThat(init("claude", "java-spring", "--perfil", "projeto-de-teste", "--componente", "conta-digital", "--pacote", "br.com.exemplo.conta"))
                .as(saida).isZero();

        assertThat(saida).contains("AVISO: o repositório já tem build (pom.xml): o esqueleto do perfil projeto-de-teste não foi criado");
        assertThat(read(repo.resolve("pom.xml"))).isEqualTo("<project/>\n");
        assertThat(repo.resolve("settings.gradle.kts")).doesNotExist();
        assertThat(repo.resolve("gradlew")).doesNotExist();
        assertThat(repo.resolve("AGENTS.md")).exists();
    }

    @Test
    void perfilValidaComponentePacoteEKit() {
        assertThat(init("claude", "java-spring", "--perfil", "api", "--componente", "Conta", "--pacote", "br.com.x")).isEqualTo(1);
        assertThat(saida).contains("--componente em kebab-case");
        assertThat(init("claude", "java-spring", "--perfil", "api", "--componente", "conta", "--pacote", "br.com.1x")).isEqualTo(1);
        assertThat(saida).contains("--pacote inválido");
        assertThat(init("claude", "java-spring", "--perfil", "api", "--componente", "conta", "--pacote", "br.com.x", "--sem-kit")).isEqualTo(1);
        assertThat(saida).contains("o perfil precisa do kit");
        assertThat(init("claude", "java-spring", "--perfil", "web", "--componente", "conta", "--pacote", "br.com.x")).isEqualTo(1);
        assertThat(saida).contains("perfil desconhecido: web");
    }

    // ------------------------------------------------------------------ overlay interno (ADR-0005)

    Path overlay(String requer) throws Exception {
        Path dist = repo.getParent().resolve(repo.getFileName() + "-overlay/dist");
        Files.createDirectories(dist.resolve("comum/packs"));
        Files.writeString(dist.resolve("VERSAO"), "1.0.0\n");
        Files.writeString(dist.resolve("overlay.properties"), "requer-publico=" + requer + "\n");
        Files.writeString(dist.resolve("comum/packs/lib-eventos.properties"), "requer=kafka\n");
        Path skill = dist.resolve("claude/packs/lib-eventos/.claude/skills/qa-automacao/references");
        Files.createDirectories(skill);
        Files.writeString(skill.resolve("pack-lib-eventos-padroes.md"), "# Lib de eventos interna\n");
        return dist.getParent();
    }

    @Test
    void overlayAdicionaPackEEntraNaListaDaSkill() throws Exception {
        Path interno = overlay("^" + VERSAO);

        assertThat(init("claude", "java-spring,rest-api,kafka,lib-eventos", "--fonte-interna", interno.toString(), "--versao-interna", "1.0.0"))
                .as(saida).isZero();

        assertThat(read(repo.resolve(".claude/skills/qa-automacao/SKILL.md"))).contains("`references/pack-lib-eventos-padroes.md`");
        assertThat(sync("check")).as(saida).isZero();
    }

    @Test
    void overlayPodeEspecializarUmPackMasNaoONucleo() throws Exception {
        Path interno = overlay("^" + VERSAO);
        Path especializado = interno.resolve("dist/claude/packs/kafka/.claude/skills/qa-automacao/references/pack-kafka-padroes.md");
        Files.createDirectories(especializado.getParent());
        Files.writeString(especializado, "# Kafka com a lib interna\n");

        assertThat(init("claude", "java-spring,rest-api,kafka", "--fonte-interna", interno.toString(), "--versao-interna", "1.0.0")).as(saida).isZero();
        assertThat(read(repo.resolve(".claude/skills/qa-automacao/references/pack-kafka-padroes.md"))).isEqualTo("# Kafka com a lib interna\n");

        Path nucleo = interno.resolve("dist/claude/base/.claude/rules/qa-codigo-de-teste-java.md");
        Files.createDirectories(nucleo.getParent());
        Files.writeString(nucleo, "inegociável alterado\n");
        assertThat(sync("update")).isEqualTo(1);
        assertThat(saida).contains("não pode ter claude/base");
    }

    @Test
    void overlayIncompativelComAVersaoPublicaEErro() throws Exception {
        Path interno = overlay("^99.0");

        assertThat(init("claude", "java-spring", "--fonte-interna", interno.toString(), "--versao-interna", "1.0.0")).isEqualTo(1);
        assertThat(saida).contains("requer o público ^99.0");
    }

    @Test
    void faixaCaretAceitaSoAMesmaMajorAPartirDaMinima() {
        assertThat(QaSync.caretAccepts("^1.2", "1.2.0")).isTrue();
        assertThat(QaSync.caretAccepts("^1.2", "1.9.3")).isTrue();
        assertThat(QaSync.caretAccepts("^1.2", "1.1.9")).isFalse();
        assertThat(QaSync.caretAccepts("^1.2", "2.0.0")).isFalse();
    }

    // ------------------------------------------------------------------ pré-release (ADR-0024)

    @Test
    void precedenciaDoSemverComPreRelease() {
        List<String> ordem = List.of("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta", "1.0.0-beta.2",
                "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0-rc.2", "1.0.0-rc.10", "1.0.0", "1.0.1", "1.1.0-rc.1", "1.1.0", "2.0.0-rc.1");
        for (int i = 0; i < ordem.size() - 1; i++) {
            assertThat(QaSync.compare(ordem.get(i), ordem.get(i + 1))).as(ordem.get(i) + " < " + ordem.get(i + 1)).isNegative();
            assertThat(QaSync.compare(ordem.get(i + 1), ordem.get(i))).as(ordem.get(i + 1) + " > " + ordem.get(i)).isPositive();
        }
        assertThat(QaSync.compare("1.0.0-rc.1", "1.0.0-rc.1")).isZero();
    }

    @Test
    void faixaCaretSoAceitaAPreReleaseExataEAsEstaveisDaMesmaMajor() {
        assertThat(QaSync.caretAccepts("^1.0.0-rc.1", "1.0.0-rc.1")).isTrue();
        assertThat(QaSync.caretAccepts("^1.0.0-rc.1", "1.0.0")).isTrue();
        assertThat(QaSync.caretAccepts("^1.0.0-rc.1", "1.4.0")).isTrue();
        assertThat(QaSync.caretAccepts("^1.0.0-rc.1", "1.0.0-rc.2")).as("entre RCs pode haver quebra").isFalse();
        assertThat(QaSync.caretAccepts("^1.0.0-rc.2", "1.0.0-rc.1")).isFalse();
        assertThat(QaSync.caretAccepts("^1.0.0-rc.1", "2.0.0")).isFalse();
        assertThat(QaSync.caretAccepts("^1.2", "1.2.0-rc.1")).isFalse();
        assertThat(QaSync.caretAccepts("^1.2", "1.3.0-rc.1")).isFalse();
    }

    @Test
    void faixaForaDoFormatoOuComMajorZeroERecusada() {
        for (String faixa : List.of("~1.2", "^v1", "^1.2.3.4", "1.2", "^0.3", "^0.3.1")) {
            assertThatThrownBy(() -> QaSync.caretAccepts(faixa, "1.2.0")).as(faixa).isInstanceOf(QaSync.SyncException.class);
        }
        assertThatThrownBy(() -> QaSync.caretAccepts("^0.3", "0.4.0")).hasMessageContaining("^0.x não é suportada");
    }

    @Test
    void preReleaseComHifenENumeroGrande() {
        assertThat(QaSync.compare("1.0.0-x-y.1", "1.0.0-x-y.2")).isNegative();
        assertThat(QaSync.compare("1.0.0-rc.99999999999999999999", "1.0.0-rc.100000000000000000000")).isNegative();
        assertThat(QaSync.compare("1.0.0-rc.1", "1.0.0-rc-1")).as("numérico < alfanumérico").isNegative();
    }

    @Test
    void versaoForaDoFormatoERecusadaComMensagemClara() {
        for (String invalida : List.of("v1.0.0", "1.0.0+build.1", "1.0", "1.0.0-rc.01", "1.0.0-", "01.0.0", "1.0.0-rc..1")) {
            assertThatThrownBy(() -> QaSync.compare(invalida, "1.0.0")).as(invalida)
                    .isInstanceOf(QaSync.SyncException.class).hasMessageContaining("versão inválida");
        }
        assertThat(sync("init", "--fonte", FRAMEWORK.toString(), "--versao", "v" + VERSAO, "--alvos", "claude", "--packs", "java-spring")).isEqualTo(1);
        assertThat(saida).contains("versão inválida").contains("sem 'v' na frente");
    }

    @Test
    void versaoComVERecusadaAntesDeClonarAFonteGit(@TempDir Path fonte) throws Exception {
        String url = fonte.toUri().toString();   // fonte git que não existe: se clonasse, o erro seria do git

        assertThat(sync("init", "--fonte", url, "--versao", "v" + VERSAO, "--alvos", "claude", "--packs", "java-spring")).isEqualTo(1);
        assertThat(saida).contains("sem 'v' na frente").doesNotContain("clone");
    }

    @Test
    void avisoDeVersaoNovaSoOferecePreReleaseAQuemEstaNumaPreRelease(@TempDir Path fonte) throws Exception {
        Files.writeString(fonte.resolve("VERSAO"), "x\n");
        List<String[]> comandos = new ArrayList<>(List.of(new String[] {"init", "-q"}, new String[] {"add", "-A"},
                new String[] {"-c", "user.name=qa", "-c", "user.email=qa@example.com", "commit", "-q", "-m", "tags"}));
        for (String tag : List.of("v1.0.0-rc.2", "v1.0.0-rc.10", "v1.0.0", "v1.1.0-rc.1", "arquivo/v2.0.0", "v3.0.0-rc.01")) {
            comandos.add(new String[] {"tag", tag});
        }
        for (String[] git : comandos) {
            List<String> cmd = new ArrayList<>(List.of("git", "-C", fonte.toString()));
            cmd.addAll(List.of(git));
            assertThat(new ProcessBuilder(cmd).inheritIO().start().waitFor()).as(String.join(" ", cmd)).isZero();
        }
        QaSync sync = new QaSync(repo, new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        QaSync.Manifest m = new QaSync.Manifest();
        m.source = fonte.toUri().toString();

        m.version = "1.0.0-rc.1";
        assertThat(sync.newerVersion(m)).as("com estável nova, ela vem antes de qualquer RC").contains("1.0.0");
        m.version = "1.1.0-rc.0";
        assertThat(sync.newerVersion(m)).as("sem estável nova, RC recebe a RC mais nova").contains("1.1.0-rc.1");
        m.version = "1.0.0";
        assertThat(sync.newerVersion(m)).as("estável nunca recebe RC; arquivo/* e rc.01 não entram").isEmpty();
        m.version = "0.9.0";
        assertThat(sync.newerVersion(m)).contains("1.0.0");
        m.version = "v1.0.0";
        assertThat(sync.newerVersion(m)).as("versão do manifesto inválida: só aviso").isEmpty();
    }

    static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
