plugins {
    id("qa.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
}

dependencies {
    // testFixtures: massa (factories), validação de contrato (OpenAPI) e dependências HTTP simuladas (WireMock), usadas
    // pelo integrado e pelo funcional. WireMock e networknt ficam em implementation: o unitário não os recebe.
    testFixturesImplementation(libs.wiremock.standalone)
    testFixturesImplementation(libs.json.schema.validator)
    testFixturesImplementation("org.springframework:spring-test")
    testFixturesImplementation("org.springframework:spring-context")

    testImplementation(libs.qa.kit.evidence)
    testImplementation("org.mockito:mockito-core")

    integrationTestImplementation(libs.qa.kit.evidence)
    integrationTestImplementation(libs.qa.kit.infra)
    integrationTestImplementation(libs.qa.kit.postgresql)
    integrationTestImplementation(libs.qa.kit.kafka)
    integrationTestImplementation(libs.wiremock.standalone)
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-jdbc")

    functionalTestImplementation(libs.qa.kit.evidence)
    functionalTestImplementation(libs.qa.kit.infra)
    functionalTestImplementation(libs.qa.kit.postgresql)
    functionalTestImplementation(libs.qa.kit.kafka)
    functionalTestImplementation(libs.rest.assured)
    functionalTestImplementation(libs.jsonunit.assertj)
    functionalTestImplementation(libs.json.schema.validator)
    functionalTestImplementation(libs.wiremock.standalone)
    functionalTestImplementation("org.springframework.boot:spring-boot-starter-jdbc")
}
