dependencies {
    api(project(":kit-infra"))
    implementation("org.testcontainers:testcontainers-postgresql")
    // falha de rede (latência, indisponibilidade) entre o componente e o banco: só no modo containers (ADR-0010)
    implementation("org.testcontainers:testcontainers-toxiproxy")
    implementation("io.zonky.test:embedded-postgres:2.2.2")
    runtimeOnly("org.postgresql:postgresql")
}

dependencies {
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.awaitility:awaitility")
}

val testEmbedded = tasks.register<Test>("testEmbedded") {
    description = "Testes do kit no modo embedded (qa.infra.mode=embedded)."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    systemProperty("qa.infra.mode", "embedded")
}
tasks.named("check") { dependsOn(testEmbedded) }
