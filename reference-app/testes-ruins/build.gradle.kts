plugins {
    id("qa.java-conventions")
}

dependencies {
    val bom = platform(libs.spring.boot.bom)
    testImplementation(bom)
    testImplementation(project(":components:payment-initiation-service"))
    testImplementation(project(":components:consent-service"))
    testImplementation(project(":components:payment-status-processor"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.boot:spring-boot-starter-kafka")
    testImplementation("org.springframework.boot:spring-boot-starter-restclient")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
