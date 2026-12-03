// TCK da porta EvidenceRecorder (ADR-0005/0011): toda implementação (a simples do kit, a lib corporativa) precisa passar.
dependencies {
    api(project(":kit-evidence"))
    api("org.junit.jupiter:junit-jupiter-api")
    api("org.assertj:assertj-core")
    implementation("tools.jackson.core:jackson-databind")
    implementation("com.networknt:json-schema-validator:3.0.9")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.20")
}

// O schema canônico vive em framework/schemas; o TCK o empacota como recurso para validar a exportação.
val copySchema = tasks.register<Copy>("copySchema") {
    from(rootDir.resolve("../schemas/evidence.schema.json"))
    into(layout.buildDirectory.dir("generated-resources/qa-framework"))
}
sourceSets["main"].resources.srcDir(layout.buildDirectory.dir("generated-resources"))
tasks.named("processResources") { dependsOn(copySchema) }
