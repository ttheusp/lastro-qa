plugins {
    `java-gradle-plugin`
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    implementation(qa.spring.boot.gradle.plugin)
}

gradlePlugin {
    plugins {
        create("javaConventions") {
            id = "qa.java-conventions"
            implementationClass = "qa.framework.buildlogic.JavaConventionsPlugin"
        }
        create("springService") {
            id = "qa.spring-service"
            implementationClass = "qa.framework.buildlogic.SpringServicePlugin"
        }
    }
}
