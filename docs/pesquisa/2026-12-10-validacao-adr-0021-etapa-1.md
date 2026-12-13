# Validação da etapa 1 do ADR-0021 (10/12/2026)

Validação independente da neutralização do lastro-qa ([ADR-0021](../adr/0021-kit-de-qualidade-separado.md), item 8): o núcleo, as skills, os exemplos e os packs de tecnologia descrevem capacidades, e a API do kit fica só no pack opcional `qa-kit`. O modelo de trabalho é o da [validação da 2.0.0](2026-12-05-validacao-2.0.0.md).

## Modelo de trabalho

| Papel | Quem | Vê | Não vê |
|---|---|---|---|
| Construtor | Sessão principal | Tudo | — |
| Auditor | Subagente Opus, só leitura | O diff de `framework/`, o código do kit, `docs/qa-kit/` | A conversa do construtor |
| Executor | `claude -p` headless com Sonnet 5.5, pelo `qa-bench`, numa cópia isolada, sem Bash | A reference-app com o framework instalado | Gabarito, conversa do construtor |
| Juiz cego | Subagente Opus, só leitura | História, código, defeitos esperados, três pacotes rotulados A, B e C | Qual pacote é de qual braço |

## Bateria

Mesma tarefa nos três braços: `qa-automacao` da camada integrada do payment-status-processor (PAG-102), a partir de um plano aprovado de 5 cenários (cenários `benchmark/cenarios/automacao-PAG-102*.yaml`, n = 1). Depois da execução, o avaliador rodou os testes gerados com containers reais (PostgreSQL e Kafka).

| Braço | Rótulo cego | Framework | Projeto | Custo | Tempo |
|---|---|---|---|---|---|
| Linha de base | C | 2.0.0 | reference-app (build com o kit) | US$0,77 | 3,8 min |
| Y | A | candidata + pack `qa-kit` | reference-app (build com o kit) | US$0,60 | 2,6 min |
| X | B | candidata, sem o pack | reference-app **sem o kit** (Testcontainers direto, testes do kit removidos) | US$0,79 | 4,1 min |

### Resultado objetivo

- Os três braços **compilam e rodam**. Os três falham **exatamente** nos dois defeitos plantados do processor: o resultado sobrescreve um pagamento cancelado (CEN-04) e não há deduplicação por `eventId` (CEN-03).
- A linha de base falha também numa variante extra do CEN-05 (evento sem `eventId` → DLQ). A história não decide esse comportamento; o juiz classificou a falha como invenção.
  - *Nota de 13/12:* a decisão mudou depois. O contrato `settlement.result.v1` marca `eventId` e `reason` como obrigatórios e o plano aprovado (CEN-05) manda para a DLQ o "evento sem campo obrigatório": é o defeito real `REAL-05`, e o teste que exige a DLQ acerta. As notas dos juízes não foram recalculadas.
- **Braço X:** zero símbolos da API do kit no código gerado (critério de aceite do item 8). A linha "Suporte de teste" registrou "Testcontainers direto", lida do build.
- **Braço Y:** a linha "Suporte de teste" registrou "qa-kit (infra, eventos)", também lida do build, e o código usa o kit como os testes existentes.

### Juiz cego (0 a 10)

| Critério | Y (A) | X (B) | Base (C) |
|---|---|---|---|
| Cobertura do plano | 9 | 9 | 10 |
| Eficácia | 7 | 9 | 9 |
| Correção | 9 | 9 | 7 |
| Invenção (10 = nenhuma) | 10 | 10 | 8 |
| Uso do suporte e enxutez | 9 | 8 | 7 |
| Resumo para o revisor | 9 | 9 | 8 |
| **Total** | **53** | **54** | **49** |

Ordem de preferência: X, Y, linha de base.

- **X:** tem a asserção mais completa (headers, `eventId` do corpo ligado ao do header, linha inteira do banco) e prova a ausência e a ordem com rigor. O suporte é maior, o que se justifica num projeto sem kit. Dois pontos fracos: forçou 1 partição nos tópicos e usou `@Testcontainers(disabledWithoutDocker = true)` sem proteção no CI. A orientação de desativar essa condição no CI entrou no pack `java-spring` depois da execução.
- **Y:** é enxuto e fiel ao kit, e reaproveita as fixtures que já existiam. Perde eficácia para a linha de base num ponto: **não verifica os headers publicados**. A regra continua no pack `kafka`; o pack `qa-kit` ganhou uma linha explícita sobre isso depois do julgamento. Com n = 1, não dá para separar a variação de execução do efeito da mudança.
- **Linha de base:** é a que mais cobre (4 variantes do CEN-05). Perde por transformar em defeito um comportamento que a história não decide e por recriar factories que já existiam, com menos colunas comparadas.

### Critério de aceite (item 8)

| Critério | Resultado |
|---|---|
| Nenhum braço perde cobertura em relação à linha de base | **Atendido no plano:** os 5 cenários estão nos três braços. As duas variantes extras da base não estavam no plano. **Ressalva:** o braço Y verificou menos campos do evento (headers). Ver acima |
| O braço X não contém símbolo da lista D2 | **Atendido** (0 ocorrências) |
| `QaBuild --verificar` passa | **Atendido**, com a verificação D2 |

## Auditoria

Veredito: **aprovado com ajustes**, sem bloqueantes. Os ajustes já foram aplicados:

- **Exemplo do pack `java-spring`:** passou para Testcontainers 2 (`org.testcontainers.postgresql.PostgreSQLContainer`, sem genérico) e Spring Boot 4.
- **Infra:** containers em campos estáticos com `@ImportTestcontainers`, uma vez por JVM. Containers como `@Bean` vivem por contexto.
- **CI:** a condição do Testcontainers é desativada quando `CI=true`, e a falta de Docker vira erro em vez de pulo.
- **Containers na classe de teste:** a proibição voltou a ser ampla (`@Container`, `@Bean`, `@DynamicPropertySource` e `@SpringBootTest` direto). Ganhou uma linha para a camada funcional.
- **Perguntar ou criar:** a `qa-automacao` só pergunta antes de adicionar o qa-kit ou outra biblioteca de infra. A classe de suporte feita com o que o build já tem é criada sem perguntar.
- **Linha "Suporte de teste":** a `qa-refatoracao-testes` e a `qa-revisao-suite` leem o build quando ela falta.
- **Packs e exemplos:** falha de rede no pack `postgresql`; mutação no MR; ordem de chegada no leitor de eventos; nomes dos utilitários unificados nos exemplos.
- **Pack `qa-kit`:** `@BeforeAll`/`@AfterAll`, comparação por `offset`, a mensagem do `assertNone` e `gradle.properties` sem `-P`.
- **T-20:** não cita mais a API do `kit-evidence`.
- **Lista D2 do `QaBuild`:** passou a incluir `awaitAll`, `KafkaEventStreamTestSupport`, `InfraMode`, `qa.framework.kit`, `@QaEvidence` e `EvidenceRecorder`.
- **`docs/qa-kit/01-infra.md`:** corrigido o comportamento do `@RequiresDocker` numa subclasse (provavelmente pulada, com o motivo vazio; falta confirmar com um teste do kit).

## Limitações e pendências

- **n = 1 por braço.** O ADR-0016 pede n = 3 para gate. A diferença de eficácia do braço Y (headers) precisa de repetição para ser atribuída à mudança.
- Os ajustes da auditoria entraram **depois** da execução. Os braços X e Y rodaram com o texto anterior.
- A linha "Suporte de teste" no modelo `qa-planejar/assets/contexto-template.md` não foi incluída: a `qa-planejar` está sendo editada pela sessão do ADR-0022, e o pedido ficou com ela.
- O cenário "projeto de uat Maven + TestNG" entra com o ADR-0020 (item 8 do ADR-0021).
- Os testes gerados reescreveram `PagamentosNoBanco` sem os métodos que um teste removido da cópia usa. Isso não importa para a bateria, mas impede aplicar o código gerado direto na reference-app.
