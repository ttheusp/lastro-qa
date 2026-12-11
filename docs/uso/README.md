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

## Roteiro do piloto

Ordem sugerida. Cada passo aponta o guia e o que conferir antes de seguir.

| # | Passo | Guia | Pronto quando |
|---|---|---|---|
| 1 | Hospedar o framework no GitLab da empresa, com a tag `v1.0.0-rc.2` | [00](00-levar-para-a-empresa.md) | O `git clone --branch v1.0.0-rc.2` funciona a partir da máquina da empresa |
| 2 | Conferir a rede: Maven, distribuição do Gradle e imagens Docker | [00](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa) | Um projeto criado com o perfil `api` do qa-kit roda `./gradlew check` na máquina da empresa |
| 3 | Instalar num componente real do time, num MR | [01](01-primeiro-uso.md) e [02](02-componente-existente.md) | O MR "Adota qa-framework 1.0.0-rc.2" foi aceito (ou, se já estava na `arquivo/v1.0.0`, o MR de atualização, [07](07-manter-e-atualizar.md#vindo-de-antes-da-10)) |
| 4 | Conferir no IntelliJ que o Copilot segue o framework | [01](01-primeiro-uso.md#3-conferir-na-ide) | A pergunta de sanidade cita o qa-framework, e `/qa-` lista as skills |
| 5 | Ligar os gates de CI, primeiro sem bloquear | [02](02-componente-existente.md#5-ligar-os-gates-de-ci) | O pipeline do MR roda os jobs `qa:*` |
| 6 | Escrever o fragmento do mapa do sistema do componente | [02](02-componente-existente.md#4-mapa-do-sistema) | `.qa/system-map/component.yaml` aprovado em MR |
| 7 | Rodar o ciclo completo numa história real do sprint, uma conversa por etapa | [Guia rápido](00-guia-rapido.md) e [06](06-ciclo-da-historia.md) | MR de plano aprovado, testes no MR de código, revisão da suíte e `qa/contexto.md` criado |
| 8 | Criar ou adotar o `<componente>-api-test` e ligar o disparo depois do deploy em uat | [04](04-projeto-de-teste-do-ambiente-integrado.md) | Um deploy em uat dispara a suíte, e o relatório do JUnit sai como artefato |
| 9 | Registrar o que travou e o que o agente errou | [07](07-manter-e-atualizar.md#registrar-o-que-acontece-no-piloto) | As notas existem para a Fase 6 (medição) |

**O que o piloto ainda vai provar pela primeira vez** (a Fase 5 não conseguiu testar):

- as skills rodando no Copilot (até agora rodaram só no Claude Code);
- os templates de CI num GitLab real;
- o `QaSync` clonando de um GitLab real.

Trate cada um como teste: anote o que funcionou e o que não funcionou.

## O que o dev precisa saber

- **Comandos:** `/qa-...` no chat do Copilot, em modo agente. Sem skills, pedir em linguagem natural também funciona.
- **Uma conversa nova por etapa:** planejar → automatizar (uma camada por conversa) → revisar ([guia rápido](00-guia-rapido.md#conversas-uma-por-etapa)).
- **Três aprovações humanas:**
  - **A1:** plano;
  - **A2:** casos (os dois no mesmo MR de plano);
  - **A3:** code review da suíte.
- **Onde ficam os artefatos:** `qa/historias/<CHAVE>.md` (um arquivo por história) e `qa/contexto.md` (o contexto do componente), no repositório do componente. O formato antigo da `arquivo/v1.0.0`, `qa/historias/<CHAVE>/plano.md`, continua aceito.
- **O que não editar:** arquivos gerenciados pelo framework (o CI acusa). Convenção do time vai em `.qa/local/regras.md`.

Não precisa decorar regras, técnicas nem checklists. O agente aplica e cita os IDs (`T-14`, `RS-02`...), e o dev aprende lendo as justificativas.
