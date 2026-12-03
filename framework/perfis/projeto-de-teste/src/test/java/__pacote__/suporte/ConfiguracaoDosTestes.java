package {{pacote}}.suporte;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** Contexto Spring dos testes: só configuração e clientes. A aplicação testada roda no ambiente, não aqui. */
@SpringBootConfiguration
@EnableConfigurationProperties(Ambiente.class)
public class ConfiguracaoDosTestes {

    /** Requisição base para a API do componente no ambiente escolhido. */
    @Bean
    RequestSpecification api(Ambiente ambiente) {
        return new RequestSpecBuilder().setBaseUri(ambiente.apiBaseUrl()).setContentType(ContentType.JSON).build();
    }
}
