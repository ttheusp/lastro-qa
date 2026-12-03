plugins {
    `java-gradle-plugin`
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    implementation(libs.spring.boot.gradle.plugin)
}

gradlePlugin {
    plugins {
        create("javaConventions") {
            id = "qa.java-conventions"
            implementationClass = "com.example.buildlogic.JavaConventionsPlugin"
        }
        create("springService") {
            id = "qa.spring-service"
            implementationClass = "com.example.buildlogic.SpringServicePlugin"
        }
    }
}
