package qa.framework.tools.systemmap;

/**
 * Um achado do validador, escrito para quem não conhece as regras:
 *
 * @param severity ERRO (o mapa está inconsistente e precisa ser corrigido), RISCO (risco sistêmico a analisar),
 *                 LACUNA (informação desconhecida que vira pergunta)
 * @param rule     regra MAPA-nnn (para consulta em docs/03-mapa-do-sistema.md)
 * @param subject  sobre o que é o achado (componente, entidade, jornada)
 * @param fact     o que o mapa diz, em linguagem de negócio
 * @param risk     por que isso importa (o que pode dar errado em produção), com os itens do checklist
 * @param action   o que fazer: pergunta a levar, teste a escrever ou correção no mapa
 */
public record Finding(Severity severity, String rule, String subject, String fact, String risk, String action) {

    public enum Severity { ERRO, RISCO, LACUNA }

    public static Finding erro(String rule, String subject, String fact, String action) {
        return new Finding(Severity.ERRO, rule, subject, fact, "O mapa está inconsistente e a análise de risco não pode confiar nele.", action);
    }

    public static Finding risco(String rule, String subject, String fact, String risk, String action) {
        return new Finding(Severity.RISCO, rule, subject, fact, risk, action);
    }

    public static Finding lacuna(String rule, String subject, String fact, String risk, String action) {
        return new Finding(Severity.LACUNA, rule, subject, fact, risk, action);
    }

    /** Texto completo, usado nas asserções e na busca. */
    public String message() {
        return fact + " " + risk + " " + action;
    }

    @Override
    public String toString() {
        return """
                [%s] %s · %s
                  O que o mapa diz: %s
                  Por que importa:  %s
                  O que fazer:      %s
                """.formatted(severity, subject, rule, fact, risk, action);
    }
}
