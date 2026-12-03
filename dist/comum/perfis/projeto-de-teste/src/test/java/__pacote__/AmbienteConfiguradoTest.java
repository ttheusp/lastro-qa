package {{pacote}};

import static org.assertj.core.api.Assertions.assertThat;

import {{pacote}}.suporte.Ambiente;
import {{pacote}}.suporte.TesteDoAmbiente;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Confere a configuração do ambiente escolhido antes de qualquer cenário. Não chama o ambiente: só garante que o
 * endereço da API está definido. Os cenários vêm do plano aprovado da história, no repositório do componente, pela
 * skill qa-automacao.
 */
@TesteDoAmbiente
class AmbienteConfiguradoTest {

    @Autowired
    Ambiente ambiente;

    @Test
    void oAmbienteEscolhidoDefineOEnderecoDaApi() {
        assertThat(ambiente.apiBaseUrl())
                .as("ambiente.api-base-url em application-%s.yml", ambiente.nome())
                .startsWith("http");
    }
}
