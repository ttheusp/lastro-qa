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
    implementation("com.github.javaparser:javaparser-core:3.28.2")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.20")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "qa.framework.tools.systemmap.SystemMapCli"
}

tasks.test {
    useJUnitPlatform()
    // o schema canônico fica em framework/schemas; os testes o leem de lá
    systemProperty("qa.schema", rootDir.resolve("../framework/schemas/system-map.schema.json").canonicalPath)
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir.parentFile
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
