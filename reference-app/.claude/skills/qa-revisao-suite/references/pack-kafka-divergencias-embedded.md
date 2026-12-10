# Kafka: divergências do embedded (`@EmbeddedKafka`) em relação ao real

> Base: ADR-0010. No CI, sempre Testcontainers. Estas divergências explicam um "passou local, falhou no CI".

| Tema | Testcontainers (`apache/kafka`) | `@EmbeddedKafka` (KRaft, no JVM do teste) | Impacto |
|---|---|---|---|
| Versão do broker | A da imagem fixada no catálogo | A da dependência `kafka` trazida pelo spring-kafka-test | Comportamento de broker recente pode divergir |
| Processo | Separado (rede real, localhost mapeado) | Mesmo JVM | Latência menor no embedded: esconde timeouts apertados |
| Brokers | 1 (padrão) | 1 (padrão) | Nenhum dos dois testa failover de líder |
| Falha de rede (Toxiproxy) | Possível | **Não** | Teste de falha de rede só com Docker |
| Configuração do broker | Via variáveis de ambiente da imagem | Via `brokerProperties` | Mantenha as duas configurações alinhadas no suporte de teste |
| Criação automática de tópico | Conforme a imagem | Conforme as `brokerProperties` | Crie os tópicos explicitamente nos testes |

**Regra:** um teste que depende de algo marcado **Não** só roda com Docker: sem ele, é pulado com aviso visível (`@Testcontainers(disabledWithoutDocker = true)` ou o equivalente do suporte do projeto).
