dependencies {
    api(project(":kit-infra"))
    implementation("org.testcontainers:testcontainers-kafka")
    implementation("org.springframework.kafka:spring-kafka-test")
    api("org.apache.kafka:kafka-clients")
    api("org.awaitility:awaitility")
}

dependencies {
    testImplementation(project(":kit-kafka-tck"))
}

// Os mesmos testes, também no modo embedded (a tarefa `test` usa o modo auto: containers se houver Docker).
val testEmbedded = tasks.register<Test>("testEmbedded") {
    description = "Testes do kit no modo embedded (qa.infra.mode=embedded)."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    systemProperty("qa.infra.mode", "embedded")
}
tasks.named("check") { dependsOn(testEmbedded) }
