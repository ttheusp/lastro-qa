// Gerado pelo QaSync (perfil api). O plugin qa.spring-service traz:
// - Java 21 e o Spring Boot;
// - os source sets test (unitário), integrationTest (integrado), functionalTest (funcional e contrato) e testFixtures;
// - o check rodando as três camadas em ordem, e a tarefa mutacaoAlterada (PIT só no que mudou).
plugins {
    id("qa.spring-service")
}

group = "{{pacote}}"

dependencies {
    // Dependências do componente aqui (ex.: spring-boot-starter-data-jpa, spring-boot-starter-kafka).

    testImplementation(qa.kit.evidence)
    testImplementation("org.mockito:mockito-core")

    integrationTestImplementation(qa.kit.evidence)
    integrationTestImplementation(qa.kit.infra)
    // integrationTestImplementation(qa.kit.postgresql)   // @UsesInfra(Infra.POSTGRESQL)
    // integrationTestImplementation(qa.kit.kafka)        // @UsesInfra(Infra.KAFKA) e EventStreamTestSupport

    functionalTestImplementation(qa.kit.evidence)
    functionalTestImplementation(qa.kit.infra)
    functionalTestImplementation(qa.rest.assured)
    functionalTestImplementation(qa.jsonunit.assertj)
    functionalTestImplementation(qa.json.schema.validator)   // respostas validadas contra o contrato
    functionalTestImplementation(qa.wiremock.standalone)     // dependências HTTP simuladas (T-10)
}
