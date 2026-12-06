---
id: escolha-de-camada
camada: nucleo
descricao: Como escolher a camada de cada cenário (shift-left com exceção) e como justificar a escolha no plano.
---
# Escolha da camada

## Regra

1. Identifique **o risco** que o cenário elimina, e não só o comportamento.
2. Encontre a **camada mais baixa em que esse risco aparece**. É lá que o teste deve ficar (shift-left).
3. **Exceção:** se o esforço de escrever **e manter** o teste for **parecido** em duas camadas, escolha a **mais alta**, porque ela também exercita a integração.
4. Cenário **crítico para o negócio** também tem E2E (N-03), mesmo que as variações dele estejam em camadas mais baixas.
5. Escreva a justificativa no plano: `camada: integrado — risco de mapeamento JSONB só aparece com o banco real`.

## Onde cada risco aparece primeiro

| Risco | Camada mais baixa | Por quê |
|---|---|---|
| Cálculo, validação de regra, transição de estado em memória | Unitário | Não precisa de infra |
| Mapeamento JPA/Mongo, consulta, índice único, constraint | Integrado | Só com o banco real |
| Serialização ou desserialização de evento Kafka, consumo, DLQ | Integrado | Só com o broker e o `JsonMapper` reais |
| Concorrência entre duas escritas (*lost update*, lock otimista) | Integrado | Precisa de transações reais no banco |
| Status HTTP, corpo de erro, validação de entrada da API | Funcional (local) | Caixa-preta, pelo contrato público |
| Formato do contrato (datas, `null` × ausente, enums, decimais) | Contrato (produtor, local) | Payload serializado real × schema |
| Configuração real (Consul, Vault), rede, permissões, rotas | Integração entre sistemas (uat) | Só no ambiente deployado |
| Jornada de negócio entre componentes | E2E (uat) | Envolve vários componentes reais |

## Exemplos com o domínio de referência

**1. "Pagamento acima do limite do consentimento é rejeitado".** A regra de valor limite fica em `PaymentPolicy`.
- As variações de limite (limite − 0,01, limite, limite + 0,01) vão no **unitário**, parametrizado, porque é barato e o risco está na comparação.
- Um único cenário **funcional** prova que a API devolve 422 com o corpo de erro do contrato.
- Não há E2E para as variações.

**2. "Consumidor de resultado da liquidação atualiza o status".** O risco é a desserialização do evento e a atualização no banco.
- Fica no **integrado**, com o broker e o banco.
- Um unitário com mock do repositório não pegaria o erro de mapeamento.

**3. "Cancelamento concorrente com a liquidação".** O risco é a sobrescrita de estado (o exemplo da seção 4 do briefing).
- Fica no **integrado**: duas escritas reais em paralelo, com a verificação de que o estado final é válido e de que a regressão não aconteceu.
- Também cabe no **funcional local**, disparando a API e o evento. Pela exceção (esforço parecido), prefira o **funcional**, que exercita o fluxo real.

**4. "Pagamento imediato com consentimento autorizado" (jornada crítica).**
- As variações já estão cobertas abaixo.
- **Um E2E** do caminho feliz, mais um do risco principal (rejeição pelo arranjo), no projeto E2E do domínio.

## Erros comuns que a revisão deve apontar

- **Tudo no integrado (uat).** Custo alto e flakiness (dores 2 e 5). Pergunte: "esse risco aparece numa camada mais baixa?".
- **Tudo no unitário com mock.** O teste confirma o mock, não o sistema. Riscos de mapeamento e de serialização passam.
- **Funcional só com os CAs literais.** O funcional **vai além** dos critérios: casos negativos, limites e erros de dependência.
- **E2E para cada variação.** O E2E é para a jornada. As variações ficam embaixo.
