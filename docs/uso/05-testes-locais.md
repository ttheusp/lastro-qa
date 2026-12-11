# 05. Rodar os testes na máquina

O que o dev roda antes de abrir o MR, com o qa-kit e as convenções ligados ([02, níveis 1 e 2](02-componente-existente.md#3-ligar-o-qa-kit-e-as-convenções-opcional-em-níveis) ou [03](03-componente-novo.md)). O qa-kit é um projeto à parte; o que o dev roda aqui são os comandos de Gradle que as convenções dele criam. Num módulo no nível 0, valem os comandos de teste que o time já usa.

**Pré-requisitos:** JDK 21. Docker é **opcional**: sem ele, os testes integrados rodam com a infra embedded.

## 1. Os comandos

| Comando | O que roda |
|---|---|
| `.\gradlew.bat test` | Unitários (`src/test`) |
| `.\gradlew.bat integrationTest` | Integrados: componente + infra (`src/integrationTest`) |
| `.\gradlew.bat functionalTest` | Funcionais: a aplicação de pé numa porta aleatória, caixa-preta pela API e pelos eventos (`src/functionalTest`) |
| `.\gradlew.bat check` | As três camadas em ordem (unitário → integrado → funcional), sem a quarentena. **É o que o `qa:testes` do template de CI do qa-kit roda** |
| `.\gradlew.bat test --tests "*PagamentoServiceTest"` | Uma classe só (vale também para `integrationTest` e `functionalTest`) |

No projeto `<componente>-api-test`, o comando é só `.\gradlew.bat test`, com `-Pambiente=` para escolher o ambiente ([04](04-projeto-de-teste-do-ambiente-integrado.md#2-rodar-na-máquina-ambiente-local)).

## 2. A infra dos testes integrados: containers ou embedded

O teste declara **o que** usa, nunca **como** a infra sobe:

```java
@IntegrationTest
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class PagamentoRepositoryIntegrationTest { ... }
```

O qa-kit escolhe o modo pela propriedade `qa.infra.mode`:

| Modo | Quando | Como pedir |
|---|---|---|
| `auto` (padrão) | Containers se houver Docker; senão, embedded | Nada |
| `containers` | Força Testcontainers. Sem Docker, falha | `-Pqa.infra.mode=containers` |
| `embedded` | Força a infra em memória: PostgreSQL embarcado (zonky) e Kafka embarcado (KRaft) | `-Pqa.infra.mode=embedded` |

```powershell
.\gradlew.bat integrationTest -Pqa.infra.mode=embedded
```

- **No CI, `CI=true` força containers** e falha sem Docker. Nunca há troca silenciosa para embedded no pipeline.
- **Teste que só faz sentido com a infra real** (falha de rede com Toxiproxy, recurso do banco que o embedded não tem) leva `@RequiresDocker("motivo")`. No modo embedded, ele é **pulado com o motivo no relatório**. No CI, roda.
- **O embedded não é igual ao real.** Cada pack lista as diferenças conhecidas (`pack-<pack>-divergencias-embedded.md`, nas referências das skills). Se o teste passa no embedded e falha em containers, a verdade é a dos containers.
- **O modo efetivo fica numa propriedade de sistema** (`qa.infra.mode.resolved`), publicada pelo qa-kit. Ela alimentava a evidência, que está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)).

**Docker com registry da empresa:** se a máquina não alcança o Docker Hub, configure o prefixo do registry interno uma vez, em `%USERPROFILE%\.testcontainers.properties`:

```properties
hub.image.name.prefix=<registry-interno>/
```

Ou troque imagem a imagem: `-Pqa.infra.postgresql.image=...`, `-Pqa.infra.kafka.image=...`, `-Pqa.infra.toxiproxy.image=...`. Veja a tabela da rede em [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

## 3. Ver o resultado

O resultado de cada camada fica no relatório do Gradle e do JUnit:

```powershell
start build\reports\tests\functionalTest\index.html
```

Troque `functionalTest` por `test` ou `integrationTest`. O `@DisplayName` de cada teste aparece no relatório, por isso ele é escrito em linguagem de negócio e começa pelos IDs dos CAs (T-01, T-19).

A evidência por teste da `arquivo/v1.0.0` (`build/qa-evidences/`, com `index.html` e `evidence.json`) está em espera ([ADR-0017](../adr/0017-evidencia-em-espera.md)). Se o projeto já tem uma ferramenta de evidência ou de relatório, ela continua valendo, e o agente segue o padrão dela (T-20).

## 4. Rodar os gates do CI na máquina (opcional)

O `qa:plano-aprovado` é ferramenta do framework. O `qa:lint-testes` é do **qa-kit** (CLI `:lint:run`, no repositório dele). Dá para rodar os dois antes do push, a partir dos clones do framework e do qa-kit ([01, item 2](01-primeiro-uso.md#2-instalar)), na raiz do seu repositório:

```powershell
& ..\qa-kit\gradlew.bat -p ..\qa-kit -q :lint:run --args="check --excecoes $PWD\.qa\local\excecoes.md $PWD"
```

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :evidence:run --args="gate-plano --historias $PWD\qa\historias $PWD"
```

- O lint lista cada ocorrência como **ERRO** (proibido pela seção 6.9: bloqueia no CI) ou **AVISO** (confira). Ele ignora o código do framework em `.qa/`.
- O `gate-plano` procura `@Tag("<CHAVE>")` nos testes e confere se `qa/historias/<CHAVE>.md` (ou `qa/historias/<CHAVE>/plano.md`) está com `status: aprovado`. Sem `--ref`, ele lê o arquivo da sua cópia de trabalho; o CI passa `--ref origin/<branch de destino>` e lê da branch de destino ([referência](../referencia/ferramentas.md#toolsevidence-gate-plano)).
- Os dois comandos usam caminho **absoluto** (`$PWD`), porque rodam a partir da pasta da ferramenta.

## 5. Quarentena

Teste instável que ainda não foi corrigido vai para a quarentena com `@Tag("quarentena")`, **com o motivo e o prazo no código** (RV-43). Ele sai do `check` (e do CI), mas continua existindo.

| Quero | Comando |
|---|---|
| Rodar como o CI (sem a quarentena) | `.\gradlew.bat check` |
| Rodar **todos**, inclusive a quarentena | `.\gradlew.bat check "-Pqa.testes.excluirTags="` |
| Excluir outras tags | `.\gradlew.bat check -Pqa.testes.excluirTags=quarentena,lento` |

Quarentena não é lixeira: a `qa-revisao-suite` aponta teste esquecido nela.

## 6. Teste de mutação no que você mudou

O `mutacaoAlterada` roda o PIT **só nas classes de produção alteradas** em relação à base (por padrão `origin/main`), inclusive o que ainda não foi commitado:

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

- [ ] `.\gradlew.bat check` verde.
- [ ] Lint sem ERRO.
- [ ] `@DisplayName` dos testes novos legível para quem não programa, começando pelos IDs dos CAs, e `@Tag` da história nas camadas altas.
- [ ] `mutacaoAlterada` rodado nas classes da história, e os sobreviventes lidos.
