// Porta EvidenceRecorder, anotação @QaEvidence, integração JUnit 5 e TestNG e a implementação simples (JSON + HTML).
// JUnit e TestNG são compileOnly: o projeto usa o framework de teste que já tem; o kit não impõe nenhum dos dois.
dependencies {
    implementation("tools.jackson.core:jackson-databind")
    compileOnly("org.junit.jupiter:junit-jupiter-api")
    compileOnly("org.testng:testng:7.12.0")

    testImplementation(project(":kit-evidence-tck"))
    testImplementation("org.junit.platform:junit-platform-testkit")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.testng:testng:7.12.0")
}
