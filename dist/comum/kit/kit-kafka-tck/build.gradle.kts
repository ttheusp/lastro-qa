// TCK da porta EventStreamTestSupport (ADR-0005/0009): a implementação pública e o adaptador da <lib-kafka-interna> passam.
dependencies {
    api(project(":kit-kafka"))
    api("org.junit.jupiter:junit-jupiter-api")
    api("org.assertj:assertj-core")
}
