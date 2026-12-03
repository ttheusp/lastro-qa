# 0013 – Envio automático de evidências ao Zephyr

- **Status:** Adiado (fora do escopo inicial, briefing 15)
- **Data:** 2026-11-30
- **Origem:** briefing 6.8 e D8

## Contexto

- Hoje o HTML de evidência é baixado da pipeline e anexado à mão no Zephyr Scale. A lib interna de integração com o Zephyr ainda não sobe artefatos.
- O SmartBear MCP para Zephyr (Cloud) lê e escreve casos, ciclos e execuções, mas **não tem ferramenta de anexos** (30/11/2026).

## Opções

1. **Automatizar agora:** está fora do escopo e depende de uma lib interna e de credenciais de CI.
2. **Adiar, deixando os pontos de extensão prontos.**

## Decisão

**Opção 2.** Os pontos de extensão que já entram nas próximas fases:

- o modelo de evidência ([ADR-0011](0011-modelo-de-evidencia.md)) carrega `casoZephyr`, o ciclo e o resultado por teste;
- a saída da evidência fica num diretório previsível (`build/qa-evidences/<teste>/`), fácil de enviar;
- a porta futura `TestManagementExporter` (kit) recebe os resultados e as evidências. O adaptador do Zephyr fica no overlay interno ([ADR-0005](0005-complemento-interno-overlay.md)), sobre a lib interna ou a API do Zephyr Scale.

## Consequências

- Nada é perdido no adiamento. Quando o tema voltar, falta só o adaptador e o job de CI.
- Reavaliar depois do piloto (Fase 6) ou quando a lib interna do Zephyr passar a suportar anexos.
