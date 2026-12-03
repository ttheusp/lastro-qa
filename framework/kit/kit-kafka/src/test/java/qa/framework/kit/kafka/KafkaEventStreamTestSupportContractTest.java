package qa.framework.kit.kafka;

import qa.framework.kit.infra.InfraMode;
import qa.framework.kit.kafka.tck.EventStreamTestSupportContract;

/** A implementação pública passa no TCK, no modo containers (tarefa test, com Docker) e no embedded (testEmbedded). */
class KafkaEventStreamTestSupportContractTest extends EventStreamTestSupportContract {

    @Override
    protected EventStreamTestSupport create() {
        String bootstrap = (String) new KafkaInfraProvider().start(InfraMode.resolve()).get("spring.kafka.bootstrap-servers");
        return new KafkaEventStreamTestSupport(bootstrap);
    }
}
