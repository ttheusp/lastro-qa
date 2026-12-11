# Pack qa-kit: diagnóstico de falhas do qa-kit

Use quando um teste que usa o kit falhar **antes** de chegar à asserção, ou quando o resultado mudar entre a máquina e o CI. A causa costuma ser de ambiente, não do código testado: não altere o teste para contornar (N-06).

| Mensagem ou sintoma | Causa | O que fazer |
|---|---|---|
| `Nenhum provider para KAFKA. Adicione a dependência de teste ...` | O módulo do provider falta na configuração da camada | Adicione `integrationTestImplementation("qa.kit:qa-kit-kafka:<versão>")` (ou o alias do catálogo do projeto; ou `functionalTestImplementation`). A mensagem do próprio qa-kit diz o módulo |
| `CI=true exige Testcontainers ..., mas o Docker não está disponível` | Job sem Docker | Ajuste o job (Docker-in-Docker ou socket). Não troque para embedded |
| `qa.infra.mode=containers, mas o Docker não está disponível` | Containers pedido sem Docker | Rode com `-Pqa.infra.mode=auto` ou `embedded` |
| `Falha de rede (POSTGRESQL) só existe no modo containers.` | Teste com `falhaDeRede` sem `@RequiresDocker` | `@RequiresDocker("...")` na classe concreta |
| `Sem falha de rede para POSTGRESQL. Declare @UsesInfra(...)` | Falta `falhaDeRede`, ou `FalhaDeRede.de` chamado fora do `@BeforeEach` | Declare e chame no `@BeforeEach` |
| `O kit ainda não tem falha de rede para KAFKA.` | Limitação do kit | O cenário vai para o uat, ou fica como lacuna no plano |
| `Esperava 1 evento(s) em 'X' ...; recebidos que casam: 0; total recebido no tópico: 0` | Nada chegou ao tópico | Confira o tópico e o `spring.kafka.bootstrap-servers` da aplicação e do teste |
| `... recebidos que casam: 0; total recebido no tópico: N` | Chegou evento, o filtro não casou | Confira a chave; inspecione com `drain(topico)` |
| `Nenhum evento deveria casar em 'X' na janela de ..., mas chegou: ...` | O evento que o teste diz que não sai saiu, **ou** o filtro pega o evento esperado | Confira o filtro (chave e `offset`) antes de reportar defeito |
| `Esperava exatamente 1 ... mas chegaram 2` | Duplicidade real **ou** filtro largo demais | Filtre pela chave única do teste antes de reportar defeito |
| `ConditionTimeoutException` sem a mensagem do kit, na primeira espera | O consumidor não recebeu partições (tópico inexistente, broker inacessível) | Crie o tópico no teste ou na configuração de teste |
| Falha ao subir o PostgreSQL embedded no Windows | Falta o Visual C++ 2013 Redistributable | Instale, ou rode em containers |
| `Could not resolve qa.kit:qa-kit-...` | O artefato não está no repositório que o build consulta. Enquanto não há repositório corporativo, ele só existe no `mavenLocal` de quem publicou | Publique no repositório do qa-kit (`./gradlew publishToMavenLocal`) e declare `mavenLocal { content { includeGroup("qa.kit") } }`; não copie o código do qa-kit para o projeto |
| Download da imagem falha | Registry público bloqueado | `qa.infra.postgresql.image=<registry>/postgres:<versão>` em `~/.gradle/gradle.properties` (ou `-P` na linha de comando) |
| Verde na máquina, vermelho no CI | Divergência do embedded ou timeout apertado | Rode com `-Pqa.infra.mode=containers`; aumente o timeout só até o que o requisito aceita |
| Teste não aparece como executado | `@RequiresDocker` no modo embedded (pulado) | Diga no resumo que ele só roda no CI |
| Suíte lenta | Contextos Spring diferentes (`properties`, mocks, conjunto de infra) | Unifique a configuração (T-22) |

No resumo, diga o modo em que os testes rodaram (`containers` ou `embedded`) e quais foram pulados por falta de Docker.
