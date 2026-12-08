---
name: ponytail
description: Minimal-diff coding discipline and anti-overengineering rules for everyday tasks. Use on bugfixes, UI tweaks, and incremental features to trace callers first, reuse existing helpers, and avoid bloated or unrelated edits.
disable-model-invocation: true
---
# Ponytail — Minimal-Diff Discipline
Keep every change as small, direct, and readable as possible without sacrificing correctness or safety.
## Modes
- **`full` (default):** use for bugfixes, logic fixes, and targeted UI edits. Strictly minimal diff, zero speculative abstractions.
- **`lite`:** use for brand-new screens or multi-part features. Build all requested functionality cleanly without cutting features, while banning unrelated refactors.
## Rules
1. **Trace Callers First:** grep/inspect callers and reuse existing helpers in `core`, `VisorStyle.kt`, `LocalAuthoritativeServer.kt`, `ActionDrawer.kt`.
2. **Smallest Working Diff:** edit only lines directly required by the task; do not reformat untouched blocks.
3. **No Speculative Abstractions:** no single-use interfaces, factories, or wrapper composables.
4. **Protected Boundaries:** never strip server/UI validation (`GameException`), `@Serializable` defaults, or explicit prompt requirements.
5. **Concise Execution:** brief factual report with files changed and verification output.
