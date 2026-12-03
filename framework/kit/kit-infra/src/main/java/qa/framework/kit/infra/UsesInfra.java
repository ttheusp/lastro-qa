package qa.framework.kit.infra;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declara a infra de que o teste precisa. O kit sobe cada uma em Testcontainers ou embedded, conforme
 * {@code qa.infra.mode}, e publica só as propriedades de conexão do Spring. O teste nunca sabe qual modo está rodando.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface UsesInfra {
    Infra[] value();

    /**
     * Infras que sobem com um proxy de falha de rede na frente (Toxiproxy), controlado por {@link FalhaDeRede}. Só no
     * modo containers: no embedded, o contexto falha com a orientação de usar {@code @RequiresDocker}.
     */
    Infra[] falhaDeRede() default {};
}
