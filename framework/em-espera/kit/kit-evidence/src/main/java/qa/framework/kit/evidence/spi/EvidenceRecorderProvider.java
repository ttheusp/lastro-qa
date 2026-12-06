package qa.framework.kit.evidence.spi;

/**
 * Ponto de extensão para bibliotecas de evidência (ADR-0005/0011). Registrado por
 * {@code META-INF/services/qa.framework.kit.evidence.spi.EvidenceRecorderProvider}.
 *
 * <p>Quando há mais de um provider no classpath, vence o de maior {@link #priority()}. A implementação simples do kit
 * tem prioridade 0; a lib corporativa deve usar um valor maior para substituí-la sem mudar nenhum teste.
 */
public interface EvidenceRecorderProvider {

    int priority();

    EvidenceSession open(EvidenceMetadata metadata);
}
