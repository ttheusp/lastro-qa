# 0009 – Kafka em testes e encapsulamento da `<lib-kafka-interna>`

- **Status:** Proposto
- **Data:** 2026-11-30
- **Origem:** briefing 7.3

## Contexto

- Os eventos Kafka são JSON. Os riscos típicos (6.6) são ordem, duplicidade, reprocessamento e DLQ.
- O briefing prefere **Testcontainers Kafka**, com **embedded (spring-kafka-test)** como alternativa ([ADR-0010](0010-testcontainers-e-embedded.md)).
- A lib interna `<lib-kafka-interna>` é usada pelos times, mas não pode aparecer aqui e não conheço a API dela ([ADR-0005](0005-complemento-interno-overlay.md)).
- Fatos de 30/11/2026:
  - Testcontainers 2.0.5 tem `org.testcontainers.kafka.KafkaContainer` (imagens `apache/kafka` ou `apache/kafka-native`), e a classe antiga está deprecated;
  - Spring Kafka 4.2 tem `@EmbeddedKafka` **só com KRaft**, e o `spring.kafka.bootstrap-servers` é preenchido automaticamente;
  - o Spring Boot 4.2 tem `@ServiceConnection`.

## Opções

1. **Teste usa o client Kafka ou a `<lib-kafka-interna>` diretamente.** Cada time escreve de um jeito, e os exemplos do framework não serviriam para quem usa `<lib-kafka-interna>`.
2. **Porta própria no kit (`EventStreamTestSupport`), com implementação pública e adaptador interno**, todos validados pelo mesmo TCK.

## Decisão

**Opção 2.**

- **Broker:**
  - em `containers`, `KafkaContainer` com `apache/kafka-native` (sobe mais rápido) ou `apache/kafka` e `@ServiceConnection`;
  - em `embedded`, `@EmbeddedKafka` (KRaft);
  - quem escolhe é o `qa.infra.mode`, e o teste não sabe qual dos dois está rodando.
- **Porta `EventStreamTestSupport`.** O contrato final sai na Fase 3. Este é o esboço das operações:

  ```java
  public interface EventStreamTestSupport {
      void publish(String topic, String key, String jsonPayload, Map<String, String> headers);
      ReceivedEvent awaitOne(String topic, Predicate<ReceivedEvent> match, Duration timeout);
      List<ReceivedEvent> awaitAll(String topic, Predicate<ReceivedEvent> match, int expected, Duration timeout);
      void assertNone(String topic, Predicate<ReceivedEvent> match, Duration window); // ex.: duplicado não republicado
      List<ReceivedEvent> drain(String topic);                                        // ex.: verificar ordem por chave
  }
  // ReceivedEvent: topic, partition, offset, key, headers, payload (JSON bruto), timestamp
  ```

- **Implementação pública:** `kafka-clients` com um consumer group único por teste, mais Awaitility. Nenhum `Thread.sleep` (6.9).
- **Adaptador `<lib-kafka-interna>`:** no overlay interno, produzido pelo workflow do ADR-0005 e aprovado no TCK `EventStreamTestSupportContract`.
- **Padrões, detalhados no pack `kafka` na Fase 2:**
  - chaves e IDs únicos por execução (6.9: dados que não colidem);
  - **asserção do payload JSON inteiro** com JsonUnit;
  - testes explícitos de duplicado, fora de ordem, reprocessamento e DLQ;
  - consumo assíncrono verificado pelo efeito: o estado no banco via Awaitility, mais a evidência do estado intermediário.
- A imagem do broker é fixada no version catalog e alinhada à versão de Kafka de produção.

## Consequências

- Os exemplos da aplicação de referência valem para todos os times, com ou sem `<lib-kafka-interna>`.
- O TCK documenta, em código executável, o comportamento esperado de qualquer cliente de teste Kafka.
- A porta é mais uma abstração para manter. Ela fica pequena e muda por MINOR.

> **Nota de 11/12/2026 (etapa 3 do [ADR-0021](0021-kit-de-qualidade-separado.md), lastro-qa 1.0.0-rc.2):** a porta de eventos (`EventStreamTestSupport`), o TCK e o `kit-kafka` **moram no qa-kit** (projeto à parte), não mais neste repositório. A decisão sobre o que a porta cobre segue valendo; o código e a documentação técnica estão no qa-kit ([ADR-0021](0021-kit-de-qualidade-separado.md), [docs/referencia/kit.md](../referencia/kit.md)).

## Suposições e pendências

- A versão de Kafka usada em produção é desconhecida. A imagem padrão será a mais recente estável, e o time pode sobrescrever (N3).
- A primeira execução do workflow interno pode mostrar que a `<lib-kafka-interna>` oferece algo que a porta não cobre. Isso será avaliado como MINOR.
