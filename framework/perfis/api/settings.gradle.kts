// Gerado pelo QaSync (perfil api) na criação do repositório. A partir daqui, o arquivo é do time.
rootProject.name = "{{componente}}"

pluginManagement {
    includeBuild(".qa/build-logic")          // convention plugins do qa-framework (gerenciados pelo sync)
    // Maven Central, ou o repositório da empresa com qaMavenUrl (e qaMavenUsuario/qaMavenSenha) em ~/.gradle/gradle.properties.
    repositories {
        val qaMavenUrl = settings.providers.gradleProperty("qaMavenUrl").orNull
        if (qaMavenUrl == null) mavenCentral() else maven(qaMavenUrl) {
            settings.providers.gradleProperty("qaMavenUsuario").orNull?.let { usuario ->
                credentials { username = usuario; password = settings.providers.gradleProperty("qaMavenSenha").orNull }
            }
        }
    }
}

includeBuild(".qa/kit")                       // kit do qa-framework como fonte (ADR-0004)

dependencyResolutionManagement {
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
