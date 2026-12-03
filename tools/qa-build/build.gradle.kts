// QaBuild é um arquivo único (java tools/qa-build/QaBuild.java). Este build só existe para testá-lo.
plugins {
    java
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

sourceSets {
    main {
        java.setSrcDirs(listOf("."))
        java.include("QaBuild.java")
    }
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("qa.repo", rootDir.parentFile.canonicalPath)
}
