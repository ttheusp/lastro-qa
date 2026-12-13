// Apoio dos testes da aplicação: o banco e o Kafka das camadas integrada e funcional (containers ou embedded) e a leitura de tópicos.
// Só dependências públicas (Spring Boot, Testcontainers, spring-kafka-test, zonky, cliente Kafka).
plugins {
    `java-library`
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

dependencies {
    api(platform(libs.spring.boot.bom))
    api("org.springframework.boot:spring-boot-test")
    api("org.springframework:spring-test")
    api("org.junit.jupiter:junit-jupiter-api")
    api("org.apache.kafka:kafka-clients")

    // modo containers
    implementation("org.testcontainers:testcontainers-postgresql")
    implementation("org.testcontainers:testcontainers-kafka")

    // modo embedded (sem Docker)
    implementation("org.springframework.kafka:spring-kafka-test")
    implementation(platform(libs.embedded.postgres.binaries.bom))
    implementation(libs.embedded.postgres)
}
