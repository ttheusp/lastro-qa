package qa.framework.kit.evidence.simple;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import qa.framework.kit.evidence.spi.EvidenceRecorderProvider;
import qa.framework.kit.evidence.tck.EvidenceRecorderContract;

import java.nio.file.Path;

/** A implementação simples do kit passa no TCK (a mesma suíte que a lib corporativa vai rodar). */
class SimpleEvidenceRecorderContractTest extends EvidenceRecorderContract {

    @TempDir
    static Path dir;

    @BeforeAll
    static void evidenciasNoDiretorioTemporario() {
        System.setProperty("qa.evidence.dir", dir.toString());
    }

    @Override
    protected EvidenceRecorderProvider provider() {
        return new SimpleEvidenceRecorderProvider();
    }
}
