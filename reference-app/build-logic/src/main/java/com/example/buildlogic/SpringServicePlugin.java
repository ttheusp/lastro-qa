package com.example.buildlogic;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.VersionCatalogsExtension;

import java.util.List;

/**
 * Serviço Spring Boot: convenções Java + plugin do Spring Boot + BOM do Boot em todas as configurações
 * de dependência, mais as dependências comuns a todo componente (web MVC, actuator, validação, Jackson).
 */
public class SpringServicePlugin implements Plugin<Project> {

    private static final List<String> CONFIGURATIONS = List.of(
            "implementation", "annotationProcessor", "testImplementation",
            "testFixturesImplementation", "integrationTestImplementation", "functionalTestImplementation");

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaConventionsPlugin.class);
        project.getPluginManager().apply("org.springframework.boot");

        var libs = project.getExtensions().getByType(VersionCatalogsExtension.class).named("libs");
        var bom = libs.findLibrary("spring-boot-bom").orElseThrow();
        var deps = project.getDependencies();
        CONFIGURATIONS.forEach(conf -> deps.add(conf, deps.platform(bom.get())));

        deps.add("implementation", "org.springframework.boot:spring-boot-starter-webmvc");
        deps.add("implementation", "org.springframework.boot:spring-boot-starter-actuator");
        deps.add("implementation", "org.springframework.boot:spring-boot-starter-validation");
        deps.add("implementation", "org.springframework.boot:spring-boot-starter-jackson");
        deps.add("testImplementation", "org.springframework.boot:spring-boot-starter-test");
        deps.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher");
    }
}
