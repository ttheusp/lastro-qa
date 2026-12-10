// Ferramentas do qa-framework (ADR-0001, ADR-0007). Build independente da aplicação de referência.
rootProject.name = "qa-framework-tools"

dependencyResolutionManagement {
    // Maven Central, ou o repositório da empresa com qaMavenUrl (e qaMavenUsuario/qaMavenSenha): no CI, pelas variáveis
    // ORG_GRADLE_PROJECT_qaMavenUrl... do grupo; na máquina, em ~/.gradle/gradle.properties.
    repositories {
        val qaMavenUrl = providers.gradleProperty("qaMavenUrl").orNull
        if (qaMavenUrl == null) mavenCentral() else maven(qaMavenUrl) {
            providers.gradleProperty("qaMavenUsuario").orNull?.let { usuario ->
                credentials { username = usuario; password = providers.gradleProperty("qaMavenSenha").orNull }
            }
        }
    }
}

include("system-map", "contracts", "evidence", "test-lint", "qa-build", "qa-sync", "qa-bench", "qa-inventario")
