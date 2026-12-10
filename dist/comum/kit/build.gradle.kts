subprojects {
    apply(plugin = "java-library")
    group = "qa.framework.kit"
    version = "1.0.0-rc.1"

    extensions.configure<JavaPluginExtension> {
        toolchain { languageVersion = JavaLanguageVersion.of(21) }
    }

    dependencies {
        // versões alinhadas ao Spring Boot usado pelos times (ADR-0014); só o BOM, nenhuma dependência do Spring
        "api"(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
        "testImplementation"(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testImplementation"("org.assertj:assertj-core")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-parameters")
    }

    tasks.withType<Test>().configureEach {
        // classes de exemplo usadas pelos testes das integrações rodam só via EngineTestKit
        useJUnitPlatform { excludeTags("exemplo") }
        systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
    }
}
