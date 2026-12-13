# Pack kafka: padrões de teste com eventos

> Base: ADR-0009. As convenções de serialização do JSON são as do pack `rest-api`.

## Regras

- **Toda interação de teste com Kafka passa por um leitor de eventos**, uma classe de suporte só (em `testFixtures`, ou a da lib que o projeto já usa, ver `qa/contexto.md`). Ele publica, aguarda, captura e prova a ausência; o teste não chama `KafkaConsumer` nem `poll()`. Sem suporte no projeto, crie-o **uma vez**, com:
  - consumer group **único** por instância e `auto.offset.reset=earliest`, para não perder o que saiu antes da assinatura;
  - espera de **um** evento pela chave do teste (Awaitility, `atMost`), falhando com o que chegou no tópico;
  - consulta do que já chegou pela chave (`recebidos`), **na ordem de chegada** (por partição), para contar duplicatas e verificar a ordem (RS-05);
  - **ausência** numa janela (Awaitility `during(janela)`, T-16);
  - `close()` no fim da classe.
- **Chave e IDs únicos por teste** (T-11). O `eventId` vai no header, e é novo a cada publicação, **exceto** quando o teste simula a reentrega de propósito.
- **Filtre sempre pela chave** do teste ao aguardar (`e -> e.key().equals(id)`). O tópico é compartilhado com outros testes.
- **Payload inteiro** com JsonUnit (T-06) e headers verificados.
- **Consumo assíncrono:** verifique o **efeito** (banco, evento de saída) com Awaitility. Para afirmar que algo não aconteceu, confirme antes que o evento foi consumido, e então verifique (`06-riscos-sistemicos.md`).

O leitor e os testes são os mesmos com Testcontainers ou com o broker embedded: só o endereço do broker muda, e quem o entrega é o suporte do projeto (pack `java-spring`).

## Cenários obrigatórios por consumidor (checklist RS)

| Cenário | Regra | Camada |
|---|---|---|
| Evento válido → efeito esperado + estado intermediário na evidência | — | integrado |
| Evento **duplicado** (mesmo `eventId`) → um efeito | RS-04 | integrado |
| Evento **fora de ordem** → sem regressão | RS-05, RS-08 | integrado |
| Evento **antigo reprocessado** (replay) → sem efeito indevido | RS-06 | integrado |
| Evento **malformado** (JSON inválido, campo obrigatório ausente, enum desconhecido) → DLQ, e o consumidor segue | RS-07 | integrado |
| Entidade em estado que **não aceita** a transição → tratado (descartado, registrado, DLQ: conforme a regra) | RS-08 | integrado |
| Dependência do processamento fora (banco, HTTP) → retry com limite, sem duplicar efeito | RS-09 | integrado |

## Cenários obrigatórios por produtor

| Cenário | Camada |
|---|---|
| Payload real × JSON Schema estrito + comparação inteira com o exemplo (`07-contrato-no-produtor.md`) | contrato |
| Chave de partição correta (o que garante a ordem por entidade) | integrado |
| Evento publicado **só depois do commit** (ou via outbox). Falha ao publicar não deixa estado inconsistente (RS-10) | integrado |
| Headers obrigatórios (`eventId`, `eventType`, `eventVersion`) | contrato |

## Topologia nos testes

- Os tópicos são criados pelo próprio teste ou pela configuração de teste (`NewTopic`), com o **mesmo número de partições relevante** para o teste de ordem.
- Consumer group do teste: **único por classe**, para não roubar mensagens de outra classe.
- **DLQ:** o nome segue a convenção do componente (ex.: `<tópico>.dlq`) e é verificado pelo leitor de eventos (espera de um evento no tópico da DLQ).

## Anti-padrões

| Anti-padrão | Faça assim |
|---|---|
| `Thread.sleep` esperando o consumidor | Awaitility no efeito (T-14) |
| `consumer.poll()` manual no teste | O leitor de eventos do projeto (espera de um evento pela chave) |
| Asserção com `contains` na string do payload | JsonUnit no documento inteiro |
| Mesmo `eventId` em todos os testes | Novo por publicação, exceto na reentrega intencional |
| Verificar só o "caminho feliz" do consumidor | Tabela de cenários acima |
