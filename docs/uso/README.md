# Guia de uso do qa-framework

Este é o manual para **usar** o framework num time: instalar, rodar o ciclo de uma história e manter. Quem constrói o framework lê o [CLAUDE.md](../../CLAUDE.md) e a [arquitetura](../01-arquitetura.md).

Os exemplos usam nomes fictícios (`conta-digital`, `br.com.exemplo.conta`, `<grupo>`). Troque pelos do seu time.

**Primeira vez com o framework?** Leia o **[guia rápido](00-guia-rapido.md)**: o que ele faz por você, o ciclo de uma história com os prompts, como usar as conversas para gastar menos créditos e as perguntas frequentes. O detalhe técnico de cada peça está na [referência técnica](../referencia/README.md).

## Por onde começar

| Sua situação | Guia |
|---|---|
| Vou usar o framework pela primeira vez (dev ou QA) | [Guia rápido](00-guia-rapido.md) |
| O framework ainda não está no GitLab da empresa | [00. Levar o framework para a empresa](00-levar-para-a-empresa.md) |
| Primeira vez num repositório: instalar e conferir na IDE | [01. Primeiro uso](01-primeiro-uso.md) |
| Componente que já existe (com código, testes, TestNG ou Maven) | [02. Componente existente](02-componente-existente.md) |
| Componente que vai nascer (repositório vazio) | [03. Componente novo](03-componente-novo.md) |
| Projeto de testes do ambiente integrado (`<componente>-api-test`), rodando em uat e na máquina | [04. Projeto de teste do ambiente integrado](04-projeto-de-teste-do-ambiente-integrado.md) |
| Rodar os testes do componente na máquina (unitário, integrado, funcional), com ou sem Docker | [05. Testes locais](05-testes-locais.md) |
| Uma história do começo ao fim, com as skills, as conversas e as aprovações | [06. Ciclo da história](06-ciclo-da-historia.md) |
| Atualizar a versão, registrar convenções e exceções do time | [07. Manter e atualizar](07-manter-e-atualizar.md) |
| Algo deu errado | [08. Problemas comuns](08-problemas-comuns.md) |
| Componente com a maior parte dos testes no uat: redistribuir entre as camadas, cobrir lacunas, confirmar comportamentos | [09. Tratar o passivo de testes](09-passivo-de-testes.md) |

## Recomendações para começar

Vêm do que os guias e as validações do repositório mostraram. Cada item diz o porquê e onde ler mais.

1. **Num componente que já existe, comece pela `qa-componente-existente` num escopo pequeno.** Ela diagnostica o que há (testes, camadas, riscos) sem mexer em nada, e o diagnóstico mostra se o framework entende o componente antes de você pedir código. [02](02-componente-existente.md#5-testes-que-já-existem) e [09](09-passivo-de-testes.md).
2. **Responda às perguntas do agente, mesmo com "não sei".** Ele pergunta uma vez só, e "não sei" ou "é com o PO" viram perguntas com destinatário. Resposta sua vira regra confirmada, com seu nome e a data. [09, item 3](09-passivo-de-testes.md) e [06, item 1](06-ciclo-da-historia.md#1-planejar).
3. **Leia o diagnóstico ou o plano inteiro antes de dizer "aprovo".** A aprovação é sua (A1 e A2): o `gate-plano` só confere se ela foi registrada, e nada no CI barra um teste sem plano. Na validação do planejamento, um cenário saiu com o resultado técnico fixado sem a marca "a confirmar", às vezes em choque com uma pergunta aberta do próprio plano ([ADR-0022](../adr/0022-aprovacao-local-do-plano.md)). [06](06-ciclo-da-historia.md#a-aprovação-do-plano-a1-e-a2).
4. **Revise o `qa/contexto.md` depois de cada história.** Ele é lido no início de toda tarefa, então o que entra nele, como estados, índices e timeouts, vale para as próximas histórias. Deve ter só o que foi confirmado, com nome e data; apague o que ninguém confirmou. Na validação, a `qa-componente-existente` ainda gravou fato não confirmado no contexto em parte das execuções ([ADR-0018](../adr/0018-planejamento-em-uma-skill-e-contexto-vivo.md), [ADR-0020](../adr/0020-redistribuicao-de-testes-entre-camadas.md#correção-do-replanejamento-13122026-entra-na-100-rc3)). [06](06-ciclo-da-historia.md#1-planejar).
5. **Não tire do `check` um teste que expõe um defeito (T-28).** O `check` vermelho é o defeito à vista. Se o time decidir adiar a correção, a saída é uma exceção aprovada por uma pessoa e registrada em `.qa/local/excecoes.md`. [06](06-ciclo-da-historia.md#teste-que-expõe-um-defeito-t-28).
6. **Use Docker quando puder e o embedded quando não puder.** Os mesmos testes rodam nos dois modos, mas o embedded não reproduz tudo (falha de rede, por exemplo): o que ele pula roda no CI. Se passa no embedded e falha em containers, vale o containers. [05](05-testes-locais.md#2-a-infra-dos-testes-integrados).
7. **No CI, sempre containers.** `CI=true` força Testcontainers e falha sem Docker, para o embedded nunca esconder um erro. Garanta um runner com Docker antes de ligar o job de testes. [08](08-problemas-comuns.md#ci-e-verificações).
8. **Mantenha o framework atualizado pelo `QaSync`.** Arquivo gerenciado editado à mão faz o `check` acusar drift; a convenção do time vai em `.qa/local/`. [07](07-manter-e-atualizar.md).
9. **Uma conversa nova por etapa.** O que passa de uma etapa para a outra é o arquivo da história. Conversa longa fica lenta e custa mais. [Guia rápido](00-guia-rapido.md#conversas-uma-por-etapa).
10. **Saiba o que ainda não foi validado, e anote o que acontecer.** O `QaSync` nunca clonou de um GitLab real, e o embedded só foi testado no Windows (Linux e macOS não). O PostgreSQL embedded no Windows pode exigir o Visual C++ 2013 Redistributable. [07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto) e [CHANGELOG](../../CHANGELOG.md#100-rc2---2026-12-12).

## Roteiro do piloto

Ordem sugerida. Cada passo aponta o guia e o que conferir antes de seguir.

| # | Passo | Guia | Pronto quando |
|---|---|---|---|
| 1 | Hospedar o framework no GitLab da empresa, com a tag `v1.0.0-rc.4` | [00](00-levar-para-a-empresa.md) | O `git clone --branch v1.0.0-rc.4` funciona a partir da máquina da empresa |
| 2 | Conferir a rede: Maven, distribuição do Gradle e imagens Docker | [00](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa) | Um projeto do time roda `./gradlew check` (ou o equivalente) na máquina da empresa |
| 3 | Instalar num componente real do time, num MR | [01](01-primeiro-uso.md) e [02](02-componente-existente.md) | O MR "Adota qa-framework 1.0.0-rc.4" foi aceito |
| 4 | Conferir no IntelliJ que o Copilot segue o framework | [01](01-primeiro-uso.md#3-conferir-na-ide) | A pergunta de sanidade cita o qa-framework, e `/qa-` lista as skills |
| 5 | Rodar as verificações na máquina: drift do framework, plano aprovado e mapa | [05, item 4](05-testes-locais.md#4-rodar-as-verificações-na-máquina-opcional) | Os três comandos rodam sem erro antes do push |
| 6 | Escrever o fragmento do mapa do sistema do componente | [02](02-componente-existente.md#4-mapa-do-sistema) | `.qa/system-map/component.yaml` aprovado em MR |
| 7 | Rodar o ciclo completo numa história real do sprint, uma conversa por etapa | [Guia rápido](00-guia-rapido.md) e [06](06-ciclo-da-historia.md) | MR de plano aprovado, testes no MR de código, revisão da suíte e `qa/contexto.md` criado |
| 8 | Criar ou adotar o `<componente>-api-test` e ligar o disparo depois do deploy em uat | [04](04-projeto-de-teste-do-ambiente-integrado.md) | Um deploy em uat dispara a suíte, e o relatório do JUnit sai como artefato |
| 9 | Registrar o que travou e o que o agente errou | [07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto) | As notas existem para a Fase 6 (medição) |

**O que o piloto ainda vai provar pela primeira vez** (a Fase 5 não conseguiu testar):

- as skills rodando no Copilot (até agora rodaram só no Claude Code);
- o `QaSync` clonando de um GitLab real.

Trate cada um como teste: anote o que funcionou e o que não funcionou.

## O que o dev precisa saber

- **Comandos:** `/qa-...` no chat do Copilot, em modo agente. Sem skills, pedir em linguagem natural também funciona.
- **Uma conversa nova por etapa:** planejar → automatizar (uma camada por conversa) → revisar ([guia rápido](00-guia-rapido.md#conversas-uma-por-etapa)).
- **Três aprovações humanas:**
  - **A1:** plano;
  - **A2:** casos (os dois no mesmo MR de plano);
  - **A3:** code review da suíte.
- **Onde ficam os artefatos:** `qa/historias/<CHAVE>.md` (um arquivo por história) e `qa/contexto.md` (o contexto do componente), no repositório do componente. O formato `qa/historias/<CHAVE>/plano.md` também é aceito.
- **O que não editar:** arquivos gerenciados pelo framework (o `QaSync check` acusa). Convenção do time vai em `.qa/local/regras.md`.

Não precisa decorar regras, técnicas nem checklists. O agente aplica e cita os IDs (`T-14`, `RS-02`...), e o dev aprende lendo as justificativas.
