// Projeto E2E do domínio de pagamentos (ADR-0012): as jornadas críticas do mapa do sistema (Domain.spec.journeys),
// rodando contra os componentes reais num ambiente integrado (uat; aqui, o docker compose da aplicação de referência).
//
// Num time, este é um repositório próprio do domínio (e2e-pagamentos). Aqui ele mora na aplicação de referência para
// rodar com o mesmo Gradle. Ele NÃO entra no check: só roda com a tarefa e2eTest, com o ambiente de pé.
//
//   ./gradlew :e2e-pagamentos:e2eTest                                  # todas as jornadas, ambiente local
//   ./gradlew :e2e-pagamentos:e2eTest -Pjornadas=jornada-pagamento-consentimento-unico -Pe2e.ambiente=uat
plugins {
    java
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

dependencies {
    val bom = platform(libs.spring.boot.bom)
    testImplementation(bom)
    testImplementation(libs.qa.kit.evidence)
    testImplementation(libs.qa.kit.kafka)
    testImplementation(libs.rest.assured)
    testImplementation(libs.jsonunit.assertj)
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.awaitility:awaitility")
    testImplementation("org.apache.kafka:kafka-clients")
    testImplementation("tools.jackson.core:jackson-databind")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// O test padrão fica desligado: o E2E precisa do ambiente integrado de pé e não pode quebrar o check do build.
tasks.named<Test>("test") {
    enabled = false
}

val e2eTest by tasks.registering(Test::class) {
    description = "Jornadas E2E do domínio contra o ambiente integrado (-Pe2e.ambiente=local|uat, -Pjornadas=tag1,tag2)."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    val jornadas = providers.gradleProperty("jornadas").map { it.split(",").map(String::trim).filter(String::isNotEmpty) }.orElse(emptyList())
    val incluirBugs = providers.gradleProperty("incluirBugsPlantados").isPresent
    val incluirQuarentena = providers.gradleProperty("incluirQuarentena").isPresent
    useJUnitPlatform {
        // seleção por jornada (tag jornada-<id>, ADR-0012): o pipeline do componente passa só as jornadas em que ele aparece
        if (jornadas.get().isNotEmpty()) includeTags(*jornadas.get().toTypedArray())
        if (!incluirBugs) excludeTags("expoe-bug-plantado")
        // quarentena explícita com prazo (ADR-0012), nunca @Disabled silencioso
        if (!incluirQuarentena) excludeTags("quarentena")
    }
    systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
    systemProperty("e2e.ambiente", providers.gradleProperty("e2e.ambiente").getOrElse("local"))
    // o resultado depende do ambiente: nunca reaproveitar do cache do Gradle
    outputs.upToDateWhen { false }
}
