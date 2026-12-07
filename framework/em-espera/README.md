# Em espera

Partes do framework **guardadas, fora da distribuição** (ADR-0017). O `QaBuild` não lê esta pasta: nada daqui chega aos repositórios dos times.

| O quê | Por que está em espera | Volta quando |
|---|---|---|
| `skills/qa-evidencias`, `conhecimento/evidencias.md`, `schemas/evidence.schema.json` | A coleta de evidência vai para uma biblioteca própria, fora do qa-framework | A biblioteca de evidência existir |
| `kit/kit-evidence`, `kit/kit-evidence-tck` | O gravador `EvidenceRecorder` deixava o código de teste verboso (primeiro uso, 05/12/2026) | Idem, se a biblioteca nova ainda precisar de uma porta no kit |
| `skills/qa-relatorio` | O relatório era montado a partir das evidências (`evidence.json`) | Idem |

Para reativar: mova a pasta de volta para `framework/skills/` ou `framework/kit/`, inclua o módulo em `kit/settings.gradle.kts`, rode o `QaBuild` e revogue o ADR-0017.
