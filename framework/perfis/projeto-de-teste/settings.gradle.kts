// Gerado pelo QaSync (perfil projeto-de-teste) na criação do repositório. A partir daqui, o arquivo é do time.
// Projeto de testes do ambiente integrado do componente {{componente}}: integração entre sistemas e funcional em uat.
rootProject.name = "{{componente}}-api-test"

includeBuild(".qa/kit")                       // kit do qa-framework como fonte (ADR-0004)

dependencyResolutionManagement {
    // Maven Central, ou o repositório da empresa com qaMavenUrl (e, se pedir login, qaMavenUsuario e qaMavenSenha)
    // em ~/.gradle/gradle.properties ou nas variáveis ORG_GRADLE_PROJECT_qaMavenUrl... do CI. Veja docs/uso.
    repositories {
        val qaMavenUrl = providers.gradleProperty("qaMavenUrl").orNull
        if (qaMavenUrl == null) mavenCentral() else maven(qaMavenUrl) {
            providers.gradleProperty("qaMavenUsuario").orNull?.let { usuario ->
                credentials { username = usuario; password = providers.gradleProperty("qaMavenSenha").orNull }
            }
        }
    }
    versionCatalogs {
        create("qa") { from(files(".qa/qa.versions.toml")) }   // versões das libs de teste (gerenciado)
    }
}
