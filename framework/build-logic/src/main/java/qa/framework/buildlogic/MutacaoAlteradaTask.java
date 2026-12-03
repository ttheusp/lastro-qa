package qa.framework.buildlogic;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.TaskAction;
import org.gradle.process.ExecOperations;

import javax.inject.Inject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mutação incremental (briefing 7.1 e 14, arquitetura seção 9): roda o PIT pela linha de comando SÓ nas classes de
 * produção alteradas em relação a uma base git (o MR), contra os testes unitários do módulo.
 *
 * <p>Por que linha de comando e não o gradle-pitest-plugin: a única versão do plugin no Maven Central (1.15.0) não
 * aplica no Gradle 9, e as versões novas só existem no Gradle Plugin Portal, fora das fontes de download permitidas.
 *
 * <pre>
 * ./gradlew :modulo:mutacaoAlterada                                   # base: origin/main
 * ./gradlew :modulo:mutacaoAlterada -Pqa.mutacao.base=&lt;sha ou ref&gt;     # no CI: CI_MERGE_REQUEST_DIFF_BASE_SHA
 * ./gradlew :modulo:mutacaoAlterada -Pqa.mutacao.classes=com.x.Foo,com.x.Bar   # escolhe as classes à mão
 * ./gradlew :modulo:mutacaoAlterada -Pqa.mutacao.limite=60            # falha abaixo de 60% (calibrar no piloto)
 * </pre>
 * Relatório em build/reports/pitest (HTML e mutations.xml).
 */
public abstract class MutacaoAlteradaTask extends DefaultTask {

    @Inject
    protected abstract ExecOperations getExecOperations();

    /** PIT (pitest-command-line + pitest-junit5-plugin). */
    @Classpath
    public abstract ConfigurableFileCollection getPitClasspath();

    /** Classpath de execução dos testes unitários (inclui o código de produção). */
    @Classpath
    public abstract ConfigurableFileCollection getTestClasspath();

    /**
     * Pastas com as classes de produção do módulo. O PIT só muta código em pastas (não em jars), e o classpath de teste
     * pode trazer o módulo como jar (java-test-fixtures).
     */
    @Classpath
    public abstract ConfigurableFileCollection getMainClassesDirs();

    @Internal
    public abstract DirectoryProperty getModuleDir();

    @Internal
    public abstract DirectoryProperty getReportDir();

    @Input
    public abstract Property<String> getBase();

    @Input
    @Optional
    public abstract Property<String> getClasses();

    @Input
    public abstract Property<Integer> getThreshold();

    /** Tags JUnit fora da mutação, separadas por vírgula (as mesmas que o check exclui). Vazio = nenhuma. */
    @Input
    public abstract Property<String> getExcludedTags();

    @TaskAction
    public void run() {
        File module = getModuleDir().get().getAsFile();
        boolean manual = getClasses().isPresent() && !getClasses().get().isBlank();
        List<String> targets = manual ? List.of(getClasses().get().split(",")) : changedClasses(module, getBase().get());
        if (targets.isEmpty()) {
            getLogger().lifecycle("mutacaoAlterada: nenhuma classe de produção alterada em relação a {}. Nada a mutar.", getBase().get());
            return;
        }
        getLogger().lifecycle("mutacaoAlterada: {} classe(s) {}: {}", targets.size(),
                manual ? "escolhida(s) em -Pqa.mutacao.classes" : "alterada(s) em relação a " + getBase().get(), targets);

        List<String> globs = new ArrayList<>();
        targets.forEach(t -> {
            globs.add(t.strip());
            globs.add(t.strip() + "$*");
        });
        File report = getReportDir().get().getAsFile();
        // O PIT procura as próprias classes (ex.: o agente HotSwap) no classpath de análise: inclui os jars dele também.
        String classpath = getMainClassesDirs().plus(getPitClasspath()).plus(getTestClasspath()).getFiles().stream()
                .map(File::getAbsolutePath).collect(Collectors.joining(","));
        String mutable = getMainClassesDirs().getFiles().stream().map(File::getAbsolutePath).collect(Collectors.joining(","));

        getExecOperations().javaexec(spec -> {
            spec.getMainClass().set("org.pitest.mutationtest.commandline.MutationCoverageReport");
            spec.setClasspath(getMainClassesDirs().plus(getPitClasspath()).plus(getTestClasspath()));
            spec.args(
                    "--targetClasses", String.join(",", globs),
                    "--targetTests", "*Test,*Tests",
                    "--sourceDirs", new File(module, "src/main/java").getAbsolutePath(),
                    "--classPath", classpath,
                    "--mutableCodePaths", mutable,
                    "--reportDir", report.getAbsolutePath(),
                    "--outputFormats", "XML,HTML",
                    "--timestampedReports", "false",
                    "--failWhenNoMutations", "false",
                    "--mutationThreshold", String.valueOf(getThreshold().get()));
            // As mesmas tags que o check exclui: o PIT exige suíte verde, e um teste fora do check pode falhar de propósito.
            if (!getExcludedTags().get().isBlank()) {
                spec.args("--excludedGroups", getExcludedTags().get());
            }
        });
        getLogger().lifecycle("mutacaoAlterada: relatório em {}", new File(report, "index.html"));
    }

    /** Classes (FQN) dos .java de src/main/java alterados ou novos em relação à base, inclusive o que não foi commitado. */
    private List<String> changedClasses(File module, String base) {
        Set<String> files = new LinkedHashSet<>();
        files.addAll(git(module, "diff", "--name-only", "--relative", base, "--", "src/main/java"));
        files.addAll(git(module, "ls-files", "--others", "--exclude-standard", "--", "src/main/java"));
        return files.stream()
                .filter(f -> f.endsWith(".java") && !f.endsWith("package-info.java"))
                .filter(f -> new File(module, f).exists())
                .map(f -> f.substring("src/main/java/".length(), f.length() - ".java".length()).replace('/', '.'))
                .sorted()
                .toList();
    }

    private List<String> git(File dir, String... args) {
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        var result = getExecOperations().exec(spec -> {
            spec.setWorkingDir(dir);
            spec.commandLine(prepend("git", args));
            spec.setStandardOutput(out);
            spec.setErrorOutput(err);
            spec.setIgnoreExitValue(true);
        });
        if (result.getExitValue() != 0) {
            throw new GradleException("mutacaoAlterada: git " + String.join(" ", args) + " falhou: "
                    + err.toString(StandardCharsets.UTF_8).strip()
                    + ". Informe a base com -Pqa.mutacao.base=<ref> ou as classes com -Pqa.mutacao.classes=...");
        }
        return out.toString(StandardCharsets.UTF_8).lines().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    private static List<String> prepend(String first, String... rest) {
        var all = new ArrayList<String>();
        all.add(first);
        all.addAll(List.of(rest));
        return all;
    }
}
