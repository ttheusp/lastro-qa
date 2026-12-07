package qa.framework.kit.evidence.simple;

import qa.framework.kit.evidence.spi.EvidenceMetadata;
import qa.framework.kit.evidence.spi.EvidenceRecorderProvider;
import qa.framework.kit.evidence.spi.EvidenceSession;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

/** Provider padrão (prioridade 0). A lib corporativa registra o seu com prioridade maior e substitui este. */
public class SimpleEvidenceRecorderProvider implements EvidenceRecorderProvider {

    /**
     * Decimais lidos como BigDecimal e sem cortar zeros: a evidência mostra {@code 150.00} como foi publicado, não
     * {@code 150.0}. A auditoria compara a evidência com o contrato, então o valor não pode mudar de forma.
     */
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    @Override
    public int priority() {
        return 0;
    }

    @Override
    public EvidenceSession open(EvidenceMetadata metadata) {
        return new SimpleEvidenceSession(metadata, MAPPER, Clock.systemUTC());
    }
}
