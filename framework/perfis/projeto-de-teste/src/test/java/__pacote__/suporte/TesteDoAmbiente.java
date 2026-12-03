package {{pacote}}.suporte;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Marca um teste do ambiente integrado: sobe só a configuração dos testes (ConfiguracaoDosTestes), nunca a aplicação.
 * O ambiente vem de -Pambiente, que vira o perfil do Spring.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(classes = ConfiguracaoDosTestes.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
public @interface TesteDoAmbiente {
}
