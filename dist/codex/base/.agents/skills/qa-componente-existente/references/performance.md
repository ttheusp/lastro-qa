---
id: checklist-performance
camada: nucleo
descricao: Checklist de atenção a performance (briefing 6.7), aplicado na análise e no code review, sem teste de performance dedicado.
---
# Checklist de atenção a performance

**Uso:** na análise de requisitos, na análise de risco e no code review do código de produção alterado.

O framework **não** faz teste de performance: isso é do centro especializado. O objetivo aqui é **não deixar passar** o que é óbvio e **sinalizar** quando é preciso envolver o centro.

| ID | Verificação | Como checar | Sinal de alerta |
|---|---|---|---|
| **PF-01** | **Índices** para as consultas novas ou alteradas | Ler os métodos de repositório e as queries. Comparar com as migrações (Flyway/Liquibase) ou com `@Indexed` | Filtro ou ordenação por campo sem índice. Índice composto na ordem errada |
| **PF-02** | **Tempo de resposta** da API | Contar as chamadas síncronas a dependências no caminho da requisição, e os timeouts | Mais de uma chamada síncrona em série. Timeout maior que o SLA do chamador |
| **PF-03** | **Consultas N+1** | Procurar lazy loading em loop, chamadas a repositório ou HTTP dentro de `for` ou `stream` | Uma consulta por item da lista |
| **PF-04** | **Paginação** | Endpoints e consultas de listagem | Listagem sem limite. `findAll()` em tabela que cresce |
| **PF-05** | **Tamanho de payload** | Respostas e eventos com coleções ou campos grandes | Coleção sem limite no JSON. Evento carregando a entidade inteira sem necessidade |
| **PF-06** | **Volume e ordenação** | Consultas com `ORDER BY` e agregações sobre um volume crescente | Ordenação em memória. Agregação sem filtro temporal |
| **PF-07** | **Uso de cache** | Leituras repetidas de dados estáveis. Invalidação em escritas | Ausência de cache em leitura quente. Cache sem TTL ou sem invalidação (dado velho) |
| **PF-08** | **Consumidor Kafka** | Processamento por mensagem, commits, concorrência do listener | Chamada síncrona lenta por mensagem sem paralelismo. Retry bloqueante longo |
| **PF-09** | **Transações longas e locks** | Escopo de `@Transactional`, chamadas externas dentro da transação | HTTP ou Kafka dentro da transação do banco. Lock pessimista mantido durante a chamada externa |

## Quando sinalizar o centro de performance

Sinalize (como `RISCO-n` com a recomendação "envolver o centro de performance") quando:

- a funcionalidade está num **caminho de alto volume** (ex.: consulta de status muito chamada), **e**
- existe pelo menos um alerta de PF-01, PF-03, PF-04, PF-06 ou PF-09 que não pode ser resolvido no MR, **ou**
- a história tem um requisito explícito de tempo de resposta ou de vazão, **ou**
- há mudança de modelo de dados numa tabela ou coleção grande.

## Performance da própria suíte de testes

Isso está na revisão da suíte (RV-30 e seguintes, em `revisao-suite.md`), não aqui.
