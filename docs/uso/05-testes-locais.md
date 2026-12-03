# 05. Rodar os testes na máquina

O que o dev roda antes de abrir o MR, com o kit e as convenções ligados ([02, níveis 1 e 2](02-componente-existente.md#3-ligar-o-kit-e-as-convenções-opcional-em-níveis) ou [03](03-componente-novo.md)). Num módulo no nível 0, valem os comandos de teste que o time já usa.

**Pré-requisitos:** JDK 21. Docker é **opcional**: sem ele, os testes integrados rodam com a infra embedded.

## 1. Os comandos

| Comando | O que roda |
|---|---|
| `.\gradlew.bat test` | Unitários (`src/test`) |
| `.\gradlew.bat integrationTest` | Integrados: componente + infra (`src/integrationTest`) |
| `.\gradlew.bat functionalTest` | Funcionais: a aplicação de pé numa porta aleatória, caixa-preta pela API e pelos eventos (`src/functionalTest`) |
| `.\gradlew.bat check` | As três camadas em ordem (unitário → integrado → funcional), sem a quarentena. **É o que o `qa:testes` roda no CI** |
| `.\gradlew.bat test --tests "*PagamentoServiceTest"` | Uma classe só (vale também para `integrationTest` e `functionalTest`) |

No projeto `<componente>-api-test`, o comando é só `.\gradlew.bat test`, com `-Pambiente=` para escolher o ambiente ([04](04-projeto-de-teste-do-ambiente-integrado.md#2-rodar-na-máquina-ambiente-local)).

## 2. A infra dos testes integrados: containers ou embedded

O teste declara **o que** usa, nunca **como** a infra sobe:

```java
@IntegrationTest
@UsesInfra({Infra.POSTGRESQL, Infra.KAFKA})
class PagamentoRepositoryIntegrationTest { ... }
```

O kit escolhe o modo pela propriedade `qa.infra.mode`:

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
- **O modo efetivo vai para a evidência** (`qa.infra.mode.resolved`): quem lê sabe com que infra o teste rodou.

**Docker com registry da empresa:** se a máquina não alcança o Docker Hub, configure o prefixo do registry interno uma vez, em `%USERPROFILE%\.testcontainers.properties`:

```properties
hub.image.name.prefix=<registry-interno>/
```

Ou troque imagem a imagem: `-Pqa.infra.postgresql.image=...`, `-Pqa.infra.kafka.image=...`, `-Pqa.infra.toxiproxy.image=...`. Veja a tabela da rede em [00, item 4](00-levar-para-a-empresa.md#4-conferir-a-rede-da-empresa).

## 3. Ver a evidência

Cada teste com `@QaEvidence` grava em `build/qa-evidences/<Classe>/<metodo>/`:

- `index.html`: abra no navegador. É a leitura de negócio: entrada, cada passo com o estado depois dele, o que foi verificado e o estado final.
- `evidence.json`: o modelo canônico, que o CI valida.

```powershell
start build\qa-evidences\PagamentoCancelamentoFunctionalTest\deveCancelarPagamentoPendente\index.html
```

Credenciais são mascaradas sozinhas (`qa.evidence.redact-keys`). O ambiente gravado vem de `qa.environment` (padrão `local`).

## 4. Rodar os gates do CI na máquina (opcional)

Os gates `qa:lint-testes` e `qa:evidencias` são ferramentas do framework. Dá para rodá-las antes do push, a partir do clone do framework ([01, item 2](01-primeiro-uso.md#2-instalar)), na raiz do seu repositório:

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :test-lint:run --args="check --excecoes $PWD\.qa\local\excecoes.md $PWD"
```

```powershell
& ..\qa-framework\tools\gradlew.bat -p ..\qa-framework\tools -q :evidence:run --args="check $PWD"
```

- O lint lista cada ocorrência como **ERRO** (proibido pela seção 6.9: bloqueia no CI) ou **AVISO** (confira). Ele ignora o código do framework em `.qa/`.
- O `evidence check` lê as evidências de `build/qa-evidences`. Então rode os testes antes. Ele aponta, por exemplo, EV-06 (passo sem estado intermediário) e EV-09 (título que parece o nome do método, sem linguagem de negócio: use `@DisplayName`).
- Os dois comandos usam caminho **absoluto** (`$PWD`), porque rodam a partir da pasta do framework.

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
- [ ] Evidências dos testes novos abertas no navegador e legíveis para quem não programa.
- [ ] `mutacaoAlterada` rodado nas classes da história, e os sobreviventes lidos.
