plugins {
    id("qa.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    runtimeOnly("org.postgresql:postgresql")
}

dependencies {
    integrationTestImplementation(project(":apoio-de-teste"))
    // o schema do payments-db é do payment-initiation-service (store compartilhado): o teste aplica as migrações dele
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-flyway")
    integrationTestImplementation("org.flywaydb:flyway-database-postgresql")
}
