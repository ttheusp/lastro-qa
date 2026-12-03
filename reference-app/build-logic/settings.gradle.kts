// Convention plugins da aplicação de referência (ADR-0014).
// Escritos em Java (java-gradle-plugin) para depender só do Maven Central, sem o Gradle Plugin Portal.
rootProject.name = "build-logic"

dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}
