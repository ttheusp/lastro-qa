# 05. Rodar os testes na máquina

O que o dev roda antes de abrir o MR. Os comandos são os do **build do time**: o framework não traz código de teste. Os exemplos abaixo usam as camadas `test`, `integrationTest` e `functionalTest` em Gradle, como na [aplicação de referência](../../reference-app); se o projeto usa outros nomes ou Maven, valem os dele.

**Pré-requisitos:** JDK 21. Docker é o preferido para os testes integrados; sem ele, o suporte do projeto usa infra embedded.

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

Os mesmos testes rodam com **Testcontainers** (preferido) ou com **embedded** (para quem não tem Docker), e quem troca é o suporte do projeto, não o teste:

| Situação | Infra |
|---|---|
| Máquina com Docker | Containers |
| Máquina sem Docker | Embedded, com aviso no console |
| CI | **Sempre containers**; sem Docker, o build falha |

O pack `java-spring` ensina o agente a criar esse suporte quando o projeto não tem; a [aplicação de referência](../../reference-app/README.md#com-ou-sem-docker) é o exemplo ([`apoio-de-teste`](../../reference-app/apoio-de-teste)). O embedded usa o Kafka do `spring-kafka-test` e o PostgreSQL do zonky, **nunca H2** ([ADR-0010](../adr/0010-testcontainers-e-embedded.md)). O qa-kit, opcional, tem os mesmos dois modos.

**Como forçar um modo.** No exemplo da referência, `-Pinfra=` escolhe; sem ele vale `auto` (Docker disponível: containers; senão embedded):

```powershell
.\gradlew.bat integrationTest -Pinfra=embedded     # mesmo com Docker
.\gradlew.bat integrationTest -Pinfra=containers   # falha se não houver Docker
```

**No CI:** `CI=true` (o GitLab define) força `containers`, ignora o `-Pinfra` e falha se o runner não tiver Docker. Nunca há troca silenciosa para o embedded. O nome do parâmetro é do suporte do projeto: confira no do seu.

- **O que o embedded não reproduz** (ex.: falha de rede) é pulado com aviso nesse modo e roda no CI. As diferenças de cada infra estão no `divergencias-embedded.md` do pack ([postgresql](../../framework/packs/postgresql/divergencias-embedded.md), [kafka](../../framework/packs/kafka/divergencias-embedded.md), [mongodb](../../framework/packs/mongodb/divergencias-embedded.md), [redis](../../framework/packs/redis/divergencias-embedded.md)); no repositório do time o arquivo se chama `pack-<pack>-divergencias-embedded.md`, nas referências das skills. Se passa no embedded e falha em containers, vale o resultado dos containers.
- **Sem embedded fiel** (Oracle): só containers; sem Docker, o teste é pulado com aviso.
- **Projeto com suporte sem embedded:** o agente não reescreve o suporte por causa de uma história. Sem Docker, esses testes ficam para o CI, e o agente registra a lacuna no resumo.
- **Windows:** o PostgreSQL embedded (zonky) pode exigir o **Visual C++ 2013 Redistributable**, que pede admin para instalar. Sem ele o embedded não sobe: instale ou use Docker. Na validação da rc.2 ele subiu sem instalar nada, mas só numa máquina Windows.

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

A evidência por teste está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o projeto já tem uma ferramenta de evidência ou de relatório, ela continua valendo, e o agente segue o padrão dela (T-20).

## 4. Rodar as verificações na máquina (opcional)

O framework não traz gates de CI ([ADR-0026](../adr/0026-sem-templates-de-ci.md)). As mesmas verificações rodam na máquina, antes do push. Os comandos abaixo partem da raiz do seu repositório, com o clone do framework em `..\qa-framework` ([01, item 2](01-primeiro-uso.md#2-instalar)). Troque o caminho se ele estiver em outro lugar.

**Arquivos do framework sem drift:**

```powershell
java .qa/bin/QaSync.java check
```

**Plano aprovado para cada teste de história** (N-01):

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :evidence:run --args="gate-plano --historias $PWD\qa\historias $PWD"
```

- O `gate-plano` procura `@Tag("<CHAVE>")` nos testes e confere se `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`, ou um diagnóstico aprovado em `qa/diagnosticos/` que liste a chave) está com `status: aprovado` e com a aprovação registrada. Sem `--ref`, ele lê a sua cópia de trabalho; com `--ref origin/<branch>`, lê o arquivo naquela branch ([referência](../referencia/ferramentas.md#toolsevidence-gate-plano)).

**Mapa do sistema válido e em dia com o código** (MAPA-008), se o componente tem `.qa/system-map/`:

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :system-map:run --args="extract --out $PWD\.qa\system-map\component.generated.yaml $PWD"
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :system-map:run --args="validate $PWD\.qa\system-map"
```

- Os comandos usam caminho **absoluto** (`$PWD`), porque rodam a partir da pasta da ferramenta. O caminho não pode ter espaços: o `--args` os separaria em argumentos diferentes.
- O `component.generated.yaml` é gerado: não o edite nem o versione à mão.

## 5. Quarentena

Teste instável que ainda não foi corrigido vai para a quarentena com `@Tag("quarentena")`, **com o motivo e o prazo no código** (RV-43). O build do time tira essa tag da execução padrão (`excludeTags("quarentena")`): o teste continua existindo, mas não derruba o MR.

Quarentena não é lixeira: a `qa-revisao-suite` aponta teste esquecido nela.

## 6. Teste de mutação no que você mudou

Se o build tem uma tarefa de mutação, rode-a só no que mudou. O [build-logic](../../reference-app/build-logic) da aplicação de referência (e o plugin do qa-kit, opcional) tem a `mutacaoAlterada`, que roda o PIT **só nas classes de produção alteradas** em relação à base (por padrão `origin/main`), inclusive o que ainda não foi commitado:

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

- [ ] `.\gradlew.bat check` verde, a não ser pelos testes que expõem um defeito já reportado: eles continuam no `check`, falhando, até o time decidir (T-28). Testes pulados por falta de Docker não testaram nada: confira que o CI os roda.
- [ ] `@DisplayName` dos testes novos legível para quem não programa, começando pelos IDs dos CAs, e `@Tag` da história nas camadas altas.
- [ ] Mutação (se o build tem a tarefa) rodada nas classes da história, e os sobreviventes lidos.
