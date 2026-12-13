## Resumo das regras: Regras para escrever, revisar e refatorar código de teste Java (JUnit 5 ou TestNG) em qualquer camada.

Aplica-se a: **/src/test/**/*.java, **/src/integrationTest/**/*.java, **/src/functionalTest/**/*.java, **/*-api-test/**/*.java, **/*-bff-test/**/*.java, **/e2e-tests/**/*.java

- T-01 O teste diz o comportamento, no nome e na descrição
- T-02 AAA / Dado-Quando-Então visível
- T-03 Massa de dados por builders e factories
- T-04 Organização por camada
- T-26 Javadoc e comentários proporcionais à complexidade
- T-05 Toda execução verifica algo que pode falhar
- T-06 Resposta grande é comparada inteira, e nenhum campo fica sem verificação
- T-24 O esperado é reutilizável e derivado dos dados do teste
- T-27 Granularidade da asserção acompanha a camada
- T-07 Exceções e erros
- T-08 Efeito, não implementação
- T-28 Teste que expõe um defeito fica no `check`
- T-09 Mock só na fronteira
- T-10 HTTP externo é WireMock, numa classe de dependências por cenário
- T-25 A expectativa da requisição fica no stub
- T-23 Não reinvente o que uma biblioteca consolidada já faz
- T-11 IDs e chaves únicos por execução
- T-12 Sem ordem nem dependência
- T-13 Limpeza
- T-14 Sem espera fixa
- T-15 Relógio controlado
- T-16 "Não aconteceu" tem janela
- T-17 Variações com o mesmo resultado esperado são parametrizadas
- T-18 Valor limite explícito
- T-19 Ligação com a história, sem código extra
- T-20 Evidência: só com a ferramenta do projeto
- T-21 Mutação
- T-22 Suíte rápida
