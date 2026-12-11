// Aplicação de referência fictícia: domínio "pagamentos com consentimento" (briefing seção 10).
rootProject.name = "payments-reference-app"

pluginManagement {
    includeBuild("build-logic")
    repositories { mavenCentral() }
}

dependencyResolutionManagement {
    repositories {
        // qa-kit 1.0.0-rc.N: só no mavenLocal (rode `./gradlew publishToMavenLocal` no repositório do qa-kit antes)
        mavenLocal { content { includeGroup("qa.kit") } }
        mavenCentral()
    }
}

include(
    "components:consent-service",
    "components:payment-initiation-service",
    "components:payment-status-processor",
    "components:settlement-simulator",
    "testes-ruins",
    // E2E do domínio (ADR-0012): fora do check, roda com :e2e-pagamentos:e2eTest e o ambiente integrado de pé
    "e2e-pagamentos",
)

// Validação da skill qa-refatoracao-testes (benchmark): a CÓPIA refatorada dos testes ruins fica fora desta pasta,
// para que testes-ruins/ continue intacta. Só entra no build com -PvalidacaoRefatoracao.
if (providers.gradleProperty("validacaoRefatoracao").isPresent) {
    include("testes-ruins-refatorados")
    project(":testes-ruins-refatorados").projectDir = file("../benchmark/validacoes/refatoracao/testes-ruins")
}
