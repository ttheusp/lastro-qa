package qa.framework.kit.evidence.spi;

import qa.framework.kit.evidence.EvidenceRecorder;
import tools.jackson.databind.JsonNode;

/**
 * A evidência de UMA execução de teste. Implementada pela biblioteca de evidência (a simples do kit ou a corporativa).
 * A integração com o framework de teste (JUnit/TestNG) abre a sessão, entrega o {@link EvidenceRecorder} ao teste e a
 * fecha com o resultado.
 */
public interface EvidenceSession extends EvidenceRecorder {

    /** Fecha a sessão com o resultado do teste e persiste/apresenta a evidência como a biblioteca preferir. */
    void finish(Outcome outcome);

    /**
     * Exporta a evidência no formato canônico (framework/schemas/evidence.schema.json). Obrigatório para toda
     * implementação: é o que o TCK verifica e o que relatório, auditoria e o futuro envio ao Zephyr consomem.
     */
    JsonNode export();
}
