// Convention plugins do qa-framework (F5.3). Nos repositórios dos times, chegam em .qa/build-logic pelo sync e são
// gerenciados por ele: personalize no build.gradle.kts do componente, não aqui.
// Escritos em Java (java-gradle-plugin) para depender só do Maven Central, sem o Gradle Plugin Portal.
rootProject.name = "qa-build-logic"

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
    versionCatalogs {
        create("qa") { from(files("../qa.versions.toml")) }
    }
}
