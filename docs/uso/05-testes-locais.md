# 05. Rodar os testes na máquina

O que o dev roda antes de abrir o MR. Os comandos são os do **build do time**: o framework não traz código de teste. Os exemplos abaixo usam as camadas `test`, `integrationTest` e `functionalTest` em Gradle, como na [aplicação de referência](../../reference-app); se o projeto usa outros nomes ou Maven, valem os dele.

**Pré-requisitos:** JDK 21 e, para os testes com Testcontainers, Docker.

## 1. Os comandos

| Comando | O que roda |
|---|---|
| `.\gradlew.bat test` | Unitários (`src/test`) |
| `.\gradlew.bat integrationTest` | Integrados: componente + infra (`src/integrationTest`) |
| `.\gradlew.bat functionalTest` | Funcionais: a aplicação de pé numa porta aleatória, caixa-preta pela API e pelos eventos (`src/functionalTest`) |
| `.\gradlew.bat check` | As camadas em ordem (unitário → integrado → funcional) |
| `.\gradlew.bat test --tests "*PagamentoServiceTest"` | Uma classe só (vale também para `integrationTest` e `functionalTest`) |

No projeto `<componente>-api-test`, o comando é só `.\gradlew.bat test`, com `-Pambiente=` para escolher o ambiente ([04](04-projeto-de-teste-do-ambiente-integrado.md#2-rodar-na-máquina-ambiente-local)).

## 2. A infra dos testes integrados

O padrão do pack `java-spring`, quando o projeto ainda não tem suporte próprio, é o Testcontainers com os containers declarados uma vez e uma anotação por camada (exemplo: [apoio-de-teste/](../../reference-app/apoio-de-teste/src/main/java/com/example/payments/apoio)).

- **Sem Docker na máquina**, o comportamento é o do suporte do projeto. O recomendado, e o da aplicação de referência, é o teste **falhar** com uma mensagem clara e só ser pulado a pedido (na aplicação de referência, `-PsemDocker`). No CI, falta de Docker tem de ser erro, nunca teste pulado.
- **Projeto com infra embarcada** (ou com o qa-kit, que tem os dois modos): se passa no embarcado e falha em containers, vale o resultado dos containers. Cada pack lista as diferenças conhecidas (`pack-<pack>-divergencias-embedded.md`, nas referências das skills).

**Docker com registry da empresa:** se a máquina não alcança o Docker Hub, configure o prefixo do registry interno uma vez, em `%USERPROFILE%\.testcontainers.properties`:

```properties
hub.image.name.prefix=<registry-interno>/
```

Veja a tabela da rede em [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

## 3. Ver o resultado

O resultado de cada camada fica no relatório do Gradle e do JUnit:

```powershell
start build\reports\tests\functionalTest\index.html
```

Troque `functionalTest` por `test` ou `integrationTest`. O `@DisplayName` de cada teste aparece no relatório, por isso ele é escrito em linguagem de negócio e começa pelos IDs dos CAs (T-01, T-19).

A evidência por teste da `arquivo/v1.0.0` (`build/qa-evidences/`, com `index.html` e `evidence.json`) está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o projeto já tem uma ferramenta de evidência ou de relatório, ela continua valendo, e o agente segue o padrão dela (T-20).

## 4. Rodar o gate do plano na máquina (opcional)

O `qa:plano-aprovado` é ferramenta do framework. Dá para rodá-lo antes do push, a partir do clone do framework ([01, item 2](01-primeiro-uso.md#2-instalar)), na raiz do seu repositório:

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :evidence:run --args="gate-plano --historias $PWD\qa\historias $PWD"
```

- O `gate-plano` procura `@Tag("<CHAVE>")` nos testes e confere se `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`) está com `status: aprovado`. Sem `--ref`, ele lê o arquivo da sua cópia de trabalho; o CI passa `--ref origin/<branch de destino>` e lê da branch de destino ([referência](../referencia/ferramentas.md#toolsevidence-gate-plano)).
- O comando usa caminho **absoluto** (`$PWD`), porque roda a partir da pasta da ferramenta.

## 5. Quarentena

Teste instável que ainda não foi corrigido vai para a quarentena com `@Tag("quarentena")`, **com o motivo e o prazo no código** (RV-43). O build do time tira essa tag da execução padrão (`excludeTags("quarentena")`): o teste continua existindo, mas não derruba o MR.

Quarentena não é lixeira: a `qa-revisao-suite` aponta teste esquecido nela.

## 6. Teste de mutação no que você mudou

Se o build tem uma tarefa de mutação, rode-a só no que mudou. O [build-logic](../../reference-app/build-logic) da aplicação de referência (e o plugin do qa-kit) tem a `mutacaoAlterada`, que roda o PIT **só nas classes de produção alteradas** em relação à base (por padrão `origin/main`), inclusive o que ainda não foi commitado:

```powershell
.\gradlew.bat mutacaoAlterada
```

| Opção | Para quê |
|---|---|
| `-Pqa.mutacao.base=<branch ou sha>` | Outra base de comparação |
| `-Pqa.mutacao.classes=br.com.x.Foo,br.com.x.Bar` | Escolher as classes à mão |
| `-Pqa.mutacao.limite=60` | Falhar abaixo de 60% de mutantes mortos. **Ainda sem valor oficial:** o limite é calibrado no piloto |

O relatório fica em `build\reports\pitest\index.html`. Mutante que sobreviveu é um teste que não percebe a mudança no código: leia-o como pergunta ("que asserção falta?"), não como meta de porcentagem. Num projeto com vários módulos, rode por módulo: `.\gradlew.bat :pagamentos:mutacaoAlterada`.

## 7. Antes de abrir o MR

- [ ] `.\gradlew.bat check` verde **e sem testes pulados** por falta de Docker (um teste pulado não testou nada).
- [ ] `@DisplayName` dos testes novos legível para quem não programa, começando pelos IDs dos CAs, e `@Tag` da história nas camadas altas.
- [ ] Mutação (se o build tem a tarefa) rodada nas classes da história, e os sobreviventes lidos.
