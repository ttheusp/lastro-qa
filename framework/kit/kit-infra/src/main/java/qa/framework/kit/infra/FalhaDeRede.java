package qa.framework.kit.infra;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * Falha de rede entre o componente e uma infra (ADR-0010): latência e indisponibilidade, para testar timeout, retry,
 * falha parcial e "a falha não se perde em silêncio" (checklist RS-09, PF-02).
 *
 * <p>Peça com {@code @UsesInfra(value = POSTGRESQL, falhaDeRede = POSTGRESQL)} e obtenha com
 * {@code FalhaDeRede.de(Infra.POSTGRESQL)} num {@code @BeforeEach} (o proxy sobe com o contexto Spring, depois de a
 * instância do teste ser criada). Só existe no modo containers (Toxiproxy entre o componente e a infra):
 * marque o teste com {@code @RequiresDocker}, que o pula no embedded com motivo visível.
 *
 * <p>Cada teste começa com a rede normal: chame {@link #restaurar()} no {@code @AfterEach} (o proxy é compartilhado
 * pela JVM, como a infra, T-22).
 */
public interface FalhaDeRede {

    /** Atraso em cada resposta da infra para o componente. */
    void latencia(Duration atraso);

    /** A infra fica inacessível: conexões novas e as abertas falham. */
    void indisponivel();

    /** Volta à rede normal: sem latência e acessível. */
    void restaurar();

    /** A falha de rede da infra pedida em {@code @UsesInfra(falhaDeRede = ...)}. */
    static FalhaDeRede de(Infra infra) {
        FalhaDeRede falha = Registro.FALHAS.get(infra);
        if (falha == null) {
            throw new IllegalStateException("Sem falha de rede para " + infra + ". Declare @UsesInfra(value = " + infra
                    + ", falhaDeRede = " + infra + ") na classe de teste e rode no modo containers (@RequiresDocker).");
        }
        return falha;
    }

    /** Uso dos providers do kit: registra a falha de rede da infra que subiu com proxy. */
    static void registrar(Infra infra, FalhaDeRede falha) {
        Registro.FALHAS.put(infra, falha);
    }

    /** Registro por JVM (a infra também é única por JVM). */
    final class Registro {
        private static final Map<Infra, FalhaDeRede> FALHAS = new EnumMap<>(Infra.class);

        private Registro() { }
    }
}
