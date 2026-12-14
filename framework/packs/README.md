# Packs (camada N2)

Os packs são opt-in. O repositório escolhe os seus em `packs=` no `.qa/qa-framework.properties` (ADR-0002). Cada pack tem:

```text
packs/<id>/
├── pack.yaml          # manifesto (formato abaixo)
├── padroes.md         # conhecimento: vai para references/ das skills listadas
├── regras/            # opcional: regras com escopo por caminho (viram .instructions.md / .claude/rules)
└── divergencias-embedded.md   # packs de infra: o que muda entre o embedded e o real (ADR-0010)
```

`pack.yaml`:

```yaml
id: kafka                      # igual ao nome da pasta
descricao: Testes com Apache Kafka (eventos JSON).
versao: 1.0.0-rc.3                  # acompanha a versão do framework
requer: [java-spring]          # packs dos quais este depende
conhecimento: [padroes.md, divergencias-embedded.md]
regras: [regras/testes-kafka.md]
skills: [qa-planejar, qa-automacao, qa-revisao-suite]   # skills que recebem o conhecimento em references/
```

| Pack | Para quem |
|---|---|
| [java-spring](java-spring/) | Todo componente Java + Spring Boot (base dos demais) |
| [rest-api](rest-api/) | Componente que expõe ou consome API REST |
| [kafka](kafka/) | Componente que produz ou consome eventos Kafka |
| [postgresql](postgresql/) | Usa PostgreSQL |
| [mongodb](mongodb/) | Usa MongoDB |
| [redis](redis/) | Usa Redis |
| [oracle](oracle/) | Usa Oracle |
| [qa-kit](qa-kit/) | **Opcional.** Projeto cujo build usa o qa-kit (infra por anotação, porta de eventos). Sem ele, o framework segue os padrões públicos dos outros packs (ADR-0021) |

**Suposição a revisar:** as convenções de serialização (decimais, datas, `null`) estão em `rest-api/padroes.md` e valem também para os eventos (pack `kafka`).
