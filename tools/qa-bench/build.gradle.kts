// Bateria de validação do framework (ADR-0016): gabarito em YAML, Markdown gerado e checagem de pistas.
plugins {
    application
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    implementation(platform("tools.jackson:jackson-bom:3.1.8"))
    implementation("tools.jackson.core:jackson-databind")
    implementation("tools.jackson.dataformat:jackson-dataformat-yaml")
    implementation("com.networknt:json-schema-validator:3.0.9")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.20")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "qa.framework.tools.qabench.QaBenchCli"
}

tasks.test {
    useJUnitPlatform()
    // os testes leem o gabarito real (benchmark/gabarito) para conferir schema, consistência e o Markdown gerado
    systemProperty("qa.repo", rootDir.parentFile.canonicalPath)
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir.parentFile
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
