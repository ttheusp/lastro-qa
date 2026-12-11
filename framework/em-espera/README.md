# Em espera

Partes do framework **guardadas, fora da distribuição** (ADR-0017). O `QaBuild` não lê esta pasta: nada daqui chega aos repositórios dos times.

| O quê | Por que está em espera | Volta quando |
|---|---|---|
| `skills/qa-evidencias`, `conhecimento/evidencias.md`, `schemas/evidence.schema.json` | A coleta de evidência vai para uma biblioteca própria, fora do qa-framework | A biblioteca de evidência existir |
| `kit/kit-evidence`, `kit/kit-evidence-tck` | O gravador `EvidenceRecorder` deixava o código de teste verboso (primeiro uso, 05/12/2026) | Idem, se a biblioteca nova ainda precisar de uma porta no qa-kit. O código guardado aqui é o do `kit` do lastro-qa 1.0.0-rc.1 (pacotes `qa.framework.kit.evidence`); o qa-kit não o recebeu na extração (ADR-0021, etapa 3) |
| `skills/qa-relatorio` | O relatório era montado a partir das evidências (`evidence.json`) | Idem |

Para reativar as skills: mova a pasta de volta para `framework/skills/`, rode o `QaBuild` e revogue o ADR-0017. O código de `kit/` não volta para este repositório: ele vira módulo do qa-kit (`qa-kit-evidence`, ADR-0021).
