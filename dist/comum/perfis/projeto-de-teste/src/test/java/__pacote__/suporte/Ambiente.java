package {{pacote}}.suporte;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Endereços do ambiente em que os testes rodam (application-&lt;ambiente&gt;.yml). Acrescente aqui o que o componente
 * precisar: outras APIs, tópicos, a leitura dos estados intermediários.
 */
@ConfigurationProperties("ambiente")
public record Ambiente(String nome, String apiBaseUrl, String kafkaBootstrapServers) {
}
