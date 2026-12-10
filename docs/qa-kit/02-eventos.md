# 02 – Eventos: `EventStreamTestSupport` e o TCK

[← qa-kit](README.md)

Código: [EventStreamTestSupport](../../framework/kit/kit-kafka/src/main/java/qa/framework/kit/kafka/EventStreamTestSupport.java), [KafkaEventStreamTestSupport](../../framework/kit/kit-kafka/src/main/java/qa/framework/kit/kafka/KafkaEventStreamTestSupport.java), [EventStreamTestSupportContract](../../framework/kit/kit-kafka-tck/src/main/java/qa/framework/kit/kafka/tck/EventStreamTestSupportContract.java). Decisões: [ADR-0009](../adr/0009-kafka-em-testes.md), [ADR-0005](../adr/0005-complemento-interno-overlay.md).

## O problema

Teste com Kafka escrito "na mão" costuma ter um destes defeitos:

| Defeito | Consequência |
|---|---|
| `Thread.sleep(3000)` antes de ler o tópico | Lento quando sobra tempo, *flaky* quando falta |
| Consumidor com o mesmo *group id* da aplicação | O teste rouba mensagens do componente, ou o contrário |
| Consumidor criado depois da publicação, com `auto.offset.reset=latest` | O evento já passou e o teste espera para sempre |
| `poll()` uma vez e `assertEquals` | Passa ou falha conforme o momento em que o evento chegou |
| "Não publicou duplicado" verificado com uma leitura só | Verde sem ter provado nada |
| Cada time com a própria lib de Kafka nos testes | Padrão nenhum, e troca de lib reescreve a suíte |

## A abstração: uma porta com cinco verbos

```java
public interface EventStreamTestSupport extends AutoCloseable {
    void publish(String topic, String key, String payload, Map<String, String> headers);
    ReceivedEvent awaitOne(String topic, Predicate<ReceivedEvent> match, Duration timeout);
    List<ReceivedEvent> awaitAll(String topic, Predicate<ReceivedEvent> match, int expected, Duration timeout);
    void assertNone(String topic, Predicate<ReceivedEvent> match, Duration window);
    List<ReceivedEvent> drain(String topic);
    void close();
}
record ReceivedEvent(String topic, int partition, long offset, String key,
                     Map<String, String> headers, String payload, Instant timestamp) { }
```

| Verbo | Pergunta de teste que responde |
|---|---|
| `publish` | "Dado que este evento chegou ao tópico…" (espera o *ack* do broker) |
| `awaitOne` | "O componente publicou o evento X?" |
| `awaitAll` | "Publicou exatamente N?" (duplicidade) |
| `assertNone` | "**Não** publicou nada durante a janela?" (T-16) |
| `drain` | "Em que ordem chegaram?" (ordem por chave) |

O teste não vê `KafkaConsumer`, *group id*, *offset* nem *polling*. Isso deixa trocar a implementação (lib interna, outro broker) sem reescrever a suíte, desde que a implementação nova passe no TCK.

## Como a implementação pública funciona

```mermaid
sequenceDiagram
    autonumber
    participant T as Teste
    participant S as KafkaEventStreamTestSupport
    participant C as Capture (1 por tópico)
    participant K as Broker
    T->>S: awaitOne("pagamentos.status.v1", e -> key == id, 10s)
    S->>C: capture(topic): cria na 1ª vez
    C->>K: KafkaConsumer, group "qa-kit-<UUID>", earliest, subscribe
    C-->>S: espera a atribuição de partições (até 30s)
    loop thread daemon "qa-kit-capture-<tópico>"
        C->>K: poll(100ms)
        K-->>C: registros
        C->>C: acumula em CopyOnWriteArrayList
    end
    S->>S: Awaitility: atMost(10s), poll 100ms, até casar ≥ 1
    alt casou
        S-->>T: ReceivedEvent
    else timeout
        S-->>T: AssertionError com casados e total recebido no tópico
    end
```

### Decisões e o porquê

| Decisão | Por quê | Custo |
|---|---|---|
| **Um consumidor por tópico observado**, criado sob demanda | Só lê o que o teste observa | A primeira observação de um tópico espera a atribuição de partições |
| ***Group id* único** (`qa-kit-<UUID>`) | Não disputa partições com a aplicação nem com outros testes | Cada instância relê o tópico inteiro |
| **`auto.offset.reset=earliest`** | Não perde o evento publicado antes de a observação começar | Recebe também eventos de outros testes e de execuções anteriores na mesma JVM: **filtre sempre pela chave** |
| **Acumular tudo** e filtrar no predicado | Várias perguntas sobre o mesmo tópico, sem reler | Memória proporcional ao tópico durante a vida da instância |
| **Awaitility** com *poll* de 100 ms, nunca `sleep` | T-14: termina assim que a condição é verdadeira | — |
| `publish` com `acks=all` e `send(...).get()` | Quando volta, o evento está no broker | Uma ida e volta por publicação |
| Chave e payload como `String` UTF-8 | Os eventos da empresa são JSON (briefing 3) | Avro e Protobuf ficam de fora (seria outro adaptador) |
| Mensagem de timeout com "casam" e "total no tópico" | Distingue "o evento não veio" de "veio, mas o predicado não casou" | — |

### Semântica exata de cada verbo

- **`awaitAll(topic, match, expected, timeout)`:** espera até haver **pelo menos** `expected` eventos que casam. Nesse instante, se houver **mais** que `expected`, falha ("Esperava exatamente N…"). Um duplicado que chega **depois** desse instante não é visto.
- **`awaitOne`** é `awaitAll(..., 1, ...)`: falha também se, no instante em que o primeiro casa, já houver dois.
- **`assertNone(topic, match, window)`:** `await().during(window).atMost(window + 2s)`: a condição "nenhum casa" precisa ficar verdadeira durante a janela inteira. Custa a janela inteira em tempo de suíte.
- **`drain`:** cópia de tudo o que chegou até agora, na ordem de chegada. A ordem é garantida **por partição**, não entre partições.
- **Cabeçalhos:** os de valor nulo são descartados; `ReceivedEvent` guarda uma cópia imutável.

**Provar "sem duplicata" de verdade:** `awaitOne` seguido de `assertNone(e -> mesma chave && e.offset() != primeiro.offset(), janela)`. Compare pelo `offset`, não pela referência: um adaptador que copie o `ReceivedEvent` faria `e != primeiro` sempre verdadeiro.

## O TCK

`EventStreamTestSupportContract` é uma classe JUnit 5 abstrata. Uma implementação passa no contrato se:

| Caso do TCK | O que garante |
|---|---|
| `devePublicarEReceberComChaveHeadersEPayload` | Chave, cabeçalhos e payload chegam inteiros; há `timestamp` |
| `deveIgnorarEventosDeOutrasChaves` | O predicado isola o teste num tópico compartilhado |
| `deveContarDuplicados` | `awaitAll` conta duplicados e falha com "exatamente N" quando chegam mais |
| `deveFalharComMensagemClaraNoTimeout` | `AssertionError` com o nome do tópico |
| `deveProvarAusenciaNaJanela` | `assertNone` passa sem eventos e falha quando um aparece |
| `devePreservarOrdemPorChave` | Mesma chave → mesma ordem de publicação |

Cada caso usa um tópico novo (`qa-kit-tck-<UUID>`) e chaves aleatórias.

### Escrever o adaptador da lib interna

```java
class LibInternaEventStreamTestSupport implements EventStreamTestSupport {
    // traduz os cinco verbos para a <lib-kafka-interna>; mesma semântica do quadro acima
}

class LibInternaEventStreamTestSupportContractTest extends EventStreamTestSupportContract {
    @Override protected EventStreamTestSupport create() {
        return new LibInternaEventStreamTestSupport(/* conexão do broker do teste */);
    }
}
```

1. O adaptador mora no **overlay interno** (ADR-0005), nunca no projeto público.
2. Rode o TCK nos dois modos (copie a tarefa `testEmbedded` de `kit-kafka/build.gradle.kts`).
3. **Passou no TCK = pode substituir a pública.** Comportamento extra da lib (serialização própria, cabeçalhos obrigatórios) entra como caso novo no TCK **do overlay**, não no público.

## Limitações e dívidas

| # | Limitação | Impacto |
|---|---|---|
| E1 | Duplicata tardia passa despercebida no `awaitAll` | Use `awaitOne` + `assertNone` com janela |
| E2 | Primeira observação espera até 30 s pela atribuição; se o tópico não existir nem for criado, estoura o timeout do Awaitility (`ConditionTimeoutException`), **sem** a mensagem do kit | Mensagem confusa no suporte |
| E3 | Instâncias novas relêem o tópico inteiro | Suíte fica mais lenta à medida que o tópico cresce. Prefira uma instância por classe |
| E4 | Sem `close()`, as *threads* de captura continuam rodando | Vazamento até o fim da JVM. Use `try-with-resources` ou feche no `@AfterAll` |
| E5 | Só texto | Avro e Protobuf precisam de outro adaptador da porta |
| E6 | Porta e implementação Kafka no mesmo módulo | Quem escreve o adaptador da lib interna arrasta o `kafka-clients` público. O ADR-0021 separa em `qa-kit-events` e `qa-kit-events-kafka` |
| E7 | O `bootstrapServers` vem do teste (normalmente `@Value("${spring.kafka.bootstrap-servers}")`) | Não há integração automática com `@UsesInfra`; o teste monta a instância |

## Suporte

| Sintoma | Causa | O que fazer |
|---|---|---|
| `Esperava 1 evento(s) em 'X' em até 10s; recebidos que casam: 0; total recebido no tópico: 0` | Nada chegou ao tópico: o componente não publicou, publicou em outro tópico, ou o broker do teste é outro | Confira o nome do tópico e o `spring.kafka.bootstrap-servers` usado pela aplicação e pelo teste |
| `... recebidos que casam: 0; total recebido no tópico: 7` | Chegou evento, mas o predicado não casou (chave diferente, chave nula, tipo errado) | Inspecione com `drain(topic)` no depurador |
| `Esperava exatamente 1 evento(s) ..., mas chegaram 2` | Duplicidade real **ou** predicado largo demais (casou o evento de outro teste) | Filtre pela chave única do teste antes de concluir que é defeito |
| `ConditionTimeoutException` sem a mensagem do kit, logo no início | E2: a atribuição de partições não aconteceu | Tópico inexistente com criação automática desligada, ou broker inacessível |
| Teste verde local e vermelho no CI | No embedded, o broker roda no mesmo processo, com latência menor; o timeout está apertado | Aumente o timeout para o que o requisito aceita (não para "passar"); veja `packs/kafka/divergencias-embedded.md` |
| Suíte de eventos cada vez mais lenta | E3 ou E4 | Uma instância por classe, fechada no fim |
| `assertNone` deixa a suíte lenta | Janela grande | A menor janela que o risco justifica (RV-34), escrita e justificada no teste |
