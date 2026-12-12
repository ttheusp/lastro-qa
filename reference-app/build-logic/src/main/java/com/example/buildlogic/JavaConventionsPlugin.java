package com.example.buildlogic;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.VersionCatalogsExtension;
import org.gradle.api.flow.FlowScope;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;

import javax.inject.Inject;

/**
 * Convenções Java do pack java-spring:
 * - Java 21 (toolchain), UTF-8, -parameters;
 * - source sets test (unitário), integrationTest (integrado), functionalTest (funcional/contrato) e testFixtures;
 * - JUnit Platform em todas as tarefas de teste (TestNG roda pela engine da JUnit Platform, se o projeto usar);
 * - check roda test → integrationTest → functionalTest;
 * - -PsemDocker pula os testes que precisam de containers e avisa no fim do build (sem ele, sem Docker é falha);
 * - mutacaoAlterada: PIT só nas classes de produção alteradas no MR (MutacaoAlteradaTask).
 */
public class JavaConventionsPlugin implements Plugin<Project> {

    private final FlowScope flowScope;

    @Inject
    public JavaConventionsPlugin(FlowScope flowScope) {
        this.flowScope = flowScope;
    }

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply("java");
        project.getPluginManager().apply("java-test-fixtures");

        var java = project.getExtensions().getByType(JavaPluginExtension.class);
        java.getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(21));

        project.getTasks().withType(JavaCompile.class).configureEach(task -> {
            task.getOptions().setEncoding("UTF-8");
            task.getOptions().getCompilerArgs().add("-parameters");
        });

        var integrationTest = testLayer(project, "integrationTest",
                "Testes integrados: componente + infra (containers).", "test");
        testLayer(project, "functionalTest",
                "Testes funcionais e de contrato do produtor: caixa-preta pela API e pelos eventos.", integrationTest);

        // JUnit Platform; testes que expõem bug plantado ficam fora do
        // check por padrão e rodam com -PincluirBugsPlantados (aplicação de referência / benchmark).
        boolean incluirBugs = project.hasProperty("incluirBugsPlantados");
        boolean semDocker = project.hasProperty("semDocker");
        if (semDocker) {
            avisarNoFim(project);
        }
        project.getTasks().withType(Test.class).configureEach(t -> {
            t.useJUnitPlatform(o -> {
                if (!incluirBugs) {
                    o.excludeTags("expoe-bug-plantado");
                }
            });
            // Lida por ExigeDocker (apoio-de-teste): pular os testes com containers é sempre um pedido explícito.
            if (semDocker) {
                t.systemProperty("semDocker", "true");
            }
        });

        registerMutation(project, incluirBugs ? "" : "expoe-bug-plantado");
    }

    /** Um aviso só por build, mesmo com o plugin em vários módulos. */
    private void avisarNoFim(Project project) {
        var raiz = project.getRootProject().getExtensions().getExtraProperties();
        if (!raiz.has("qa.avisoSemDocker")) {
            raiz.set("qa.avisoSemDocker", true);
            flowScope.always(AvisoSemDocker.class, spec -> { });
        }
    }

    /** Mutação incremental (arquitetura, seção 9): PIT pela linha de comando, versões no catálogo libs. */
    private static void registerMutation(Project project, String excludedTags) {
        var libs = project.getExtensions().getByType(VersionCatalogsExtension.class).named("libs");
        var pitest = project.getConfigurations().create("pitest", c -> {
            c.setCanBeConsumed(false);
        });
        project.getDependencies().add(pitest.getName(), libs.findLibrary("pitest-command-line").orElseThrow().get());
        project.getDependencies().add(pitest.getName(), libs.findLibrary("pitest-junit5-plugin").orElseThrow().get());

        var providers = project.getProviders();
        SourceSet test = project.getExtensions().getByType(SourceSetContainer.class).getByName(SourceSet.TEST_SOURCE_SET_NAME);
        project.getTasks().register("mutacaoAlterada", MutacaoAlteradaTask.class, t -> {
            t.setGroup("verification");
            t.setDescription("PIT só nas classes de produção alteradas em relação à base git (-Pqa.mutacao.base, padrão origin/main).");
            t.dependsOn(project.getTasks().named("testClasses"));
            t.getPitClasspath().from(pitest);
            t.getTestClasspath().from(test.getRuntimeClasspath());
            t.getMainClassesDirs().from(project.getExtensions().getByType(SourceSetContainer.class)
                    .getByName(SourceSet.MAIN_SOURCE_SET_NAME).getOutput().getClassesDirs());
            t.getModuleDir().set(project.getLayout().getProjectDirectory());
            t.getReportDir().set(project.getLayout().getBuildDirectory().dir("reports/pitest"));
            t.getBase().set(providers.gradleProperty("qa.mutacao.base").filter(s -> !s.isBlank())
                    .orElse(providers.environmentVariable("CI_MERGE_REQUEST_DIFF_BASE_SHA").filter(s -> !s.isBlank()))
                    .orElse("origin/main"));
            t.getClasses().set(providers.gradleProperty("qa.mutacao.classes"));
            t.getThreshold().set(providers.gradleProperty("qa.mutacao.limite").filter(s -> !s.isBlank())
                    .map(Integer::parseInt).orElse(0));
            t.getExcludedTags().set(excludedTags);
        });
    }

    /** Cria um source set de teste por camada, com tarefa própria que roda no check depois da camada anterior. */
    private static String testLayer(Project project, String name, String description, String runsAfter) {
        var sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);
        SourceSet layer = sourceSets.create(name, ss -> {
            ss.setCompileClasspath(ss.getCompileClasspath().plus(main.getOutput()));
            ss.setRuntimeClasspath(ss.getRuntimeClasspath().plus(main.getOutput()));
        });

        var configurations = project.getConfigurations();
        configurations.getByName(layer.getImplementationConfigurationName())
                .extendsFrom(configurations.getByName("testImplementation"));
        configurations.getByName(layer.getRuntimeOnlyConfigurationName())
                .extendsFrom(configurations.getByName("testRuntimeOnly"));
        project.getDependencies().add(layer.getImplementationConfigurationName(),
                project.getDependencies().testFixtures(project));

        var task = project.getTasks().register(name, Test.class, t -> {
            t.setDescription(description);
            t.setGroup("verification");
            t.setTestClassesDirs(layer.getOutput().getClassesDirs());
            t.setClasspath(layer.getRuntimeClasspath());
            t.shouldRunAfter(project.getTasks().named(runsAfter));
        });
        project.getTasks().named("check").configure(check -> check.dependsOn(task));
        return name;
    }
}
