plugins {
    id("qa.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
}

dependencies {
    integrationTestImplementation(project(":apoio-de-teste"))
    integrationTestImplementation(libs.jsonunit.assertj)
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-jdbc")
}
