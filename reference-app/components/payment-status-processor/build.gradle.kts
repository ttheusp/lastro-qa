plugins {
    id("qa.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    runtimeOnly("org.postgresql:postgresql")
}

dependencies {
    integrationTestImplementation(libs.qa.kit.evidence)
    integrationTestImplementation(libs.qa.kit.infra)
    integrationTestImplementation(libs.qa.kit.postgresql)
    integrationTestImplementation(libs.qa.kit.kafka)
    // o schema do payments-db é do payment-initiation-service (store compartilhado): o teste aplica as migrações dele
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-flyway")
    integrationTestImplementation("org.flywaydb:flyway-database-postgresql")
}
