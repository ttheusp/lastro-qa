// Kit do qa-framework (ADR-0009/0010; o kit de evidência está em espera, ADR-0017): código de suporte a testes distribuído como fonte (included build).
// Nos repositórios dos times ele chega em .qa/kit pelo sync (ADR-0004); aqui é incluído pela aplicação de referência.
rootProject.name = "qa-framework-kit"

dependencyResolutionManagement {
    // Maven Central, ou o repositório da empresa com qaMavenUrl (e qaMavenUsuario/qaMavenSenha) em ~/.gradle/gradle.properties.
    repositories {
        val qaMavenUrl = providers.gradleProperty("qaMavenUrl").orNull
        if (qaMavenUrl == null) mavenCentral() else maven(qaMavenUrl) {
            providers.gradleProperty("qaMavenUsuario").orNull?.let { usuario ->
                credentials { username = usuario; password = providers.gradleProperty("qaMavenSenha").orNull }
            }
        }
    }
}

include("kit-infra", "kit-postgresql", "kit-kafka", "kit-kafka-tck")
