// Gerado pelo QaSync (perfil projeto-de-teste). Testes de caixa-preta contra um ambiente em que o componente roda:
//   ./gradlew test                     # ambiente local: o componente rodando na máquina ou no docker compose
//   ./gradlew test -Pambiente=uat      # ambiente integrado (no CI, depois do deploy em uat)
// O ambiente vira o perfil do Spring: src/test/resources/application-<ambiente>.yml.
// Tags fora da execução: -Pqa.testes.excluirTags (padrão "quarentena").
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
    testImplementation(platform(qa.spring.boot.bom))
    testImplementation("org.springframework.boot:spring-boot-starter-test")   // Spring (configuração por ambiente), JUnit 5, AssertJ, Mockito
    testImplementation("org.awaitility:awaitility")     // nada de espera fixa (T-14)
    testImplementation(qa.rest.assured)
    testImplementation(qa.jsonunit.assertj)              // compara o JSON inteiro, ignorando só os campos dinâmicos
    testImplementation(qa.json.schema.validator)
    testImplementation(qa.kit.evidence)                  // evidência dos passos e estados intermediários (ADR-0011)
    testImplementation(qa.kit.kafka)                     // EventStreamTestSupport para os eventos (ADR-0009)
    // Consul, Vault e bancos da empresa: pelo pack interno do complemento (ADR-0005), não aqui.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    val ambiente = (findProperty("ambiente") ?: "local").toString()
    val excluir = (findProperty("qa.testes.excluirTags") ?: "quarentena").toString()
    useJUnitPlatform { excluir.split(",").filter { it.isNotBlank() }.forEach { excludeTags(it.trim()) } }
    systemProperty("spring.profiles.active", ambiente)
    systemProperty("qa.environment", ambiente)           // o ambiente entra em cada evidência (ADR-0011)
    systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
    outputs.upToDateWhen { false }                       // o ambiente muda por fora do build: sempre roda
}
