package qa.framework.kit.evidence.spi;

import java.util.List;

/**
 * Metadados de rastreabilidade e execução de uma evidência (seções traceability, execution e narrative do schema).
 *
 * @param testCase  chave do Zephyr ou null
 * @param parameters parâmetros da execução parametrizada ou null
 * @param objective objetivo em linguagem de negócio ou null
 * @param commit    commit do CI ou null
 * @param pipeline  URL/id do job do CI ou null
 */
public record EvidenceMetadata(
        String story,
        List<String> rules,
        List<String> acceptanceCriteria,
        List<String> risks,
        String technique,
        String testCase,
        String className,
        String methodName,
        String displayName,
        String parameters,
        String layer,
        String objective,
        String environment,
        String infraMode,
        String commit,
        String pipeline) {

    public EvidenceMetadata {
        rules = List.copyOf(rules);
        acceptanceCriteria = List.copyOf(acceptanceCriteria);
        risks = List.copyOf(risks);
    }
}
