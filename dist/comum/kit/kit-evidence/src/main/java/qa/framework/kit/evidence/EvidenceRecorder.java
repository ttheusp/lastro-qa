package qa.framework.kit.evidence;

import java.nio.file.Path;

/**
 * Porta de registro de evidência (ADR-0011). É o que o código de teste usa; nunca a API de uma biblioteca específica.
 *
 * <p>Conteúdos ({@code Object content}): uma String com JSON vira JSON; outra String vira texto; qualquer outro objeto é
 * serializado para JSON. Credenciais e segredos são mascarados conforme a configuração (S-02); dados de negócio não.
 */
public interface EvidenceRecorder {

    /** Dado de entrada relevante para a história (massa criada, requisição enviada). */
    EvidenceRecorder input(String name, Object content);

    /** Abre um passo descritivo (Dado/Quando/Então). Fecha o passo anterior. */
    Step step(String description);

    /**
     * Abre um passo e executa a ação dentro dele. Se a ação falhar, o passo é registrado como FAILED e a exceção
     * original é relançada, sem alteração.
     */
    Step step(String description, ThrowingRunnable action);

    /** Verificação feita no passo corrente (o que foi comparado e passou). */
    EvidenceRecorder verified(String description);

    /** Estado final de uma entidade envolvida (resultado da história). */
    EvidenceRecorder finalState(String source, Object content);

    /** Arquivo anexo (payload grande, log), copiado para junto da evidência. */
    EvidenceRecorder attach(String name, Path file, String contentType);

    /** Passo aberto: recebe os estados intermediários capturados depois dele. */
    interface Step {

        /** Estado intermediário (ex.: source = "payments-db: payment", content = registro em JSON). */
        Step state(String source, Object content);

        /** Verificação ligada a este passo. */
        Step verified(String description);
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Throwable;
    }
}
