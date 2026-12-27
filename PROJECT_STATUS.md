# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `3b46dda` + `AUD-07` — детерминированные генераторы `eventId`/`entityId` в `core/server/` (0 `UUID.randomUUID()` в обработчиках и тике), `435` unit-тестов `core` зелёные, единый wrapper `./gradlew` `8.10.2`, UTF-8/LF и проверка кодировок в `check_locks.py`.
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 13`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[AUD-07]` — Детерминированные ID событий журнала (`core/server/`):** заменены все 32 вызова `UUID.randomUUID()` в обработчиках, резолверах и `ServerStateHelpers` на монотонные счётчики `eventSequence`/`entitySequence` в `LocalAuthoritativeServer` с защитой от коллизий после перезагрузки сейва; добавлены 2 регрессионных теста (`435` PASSED); read-only аудит `TODO/FIXME/HACK` сохранён в `qa_runs/todo_audit.md`.
- **`[AUD-06]` — Гигиена репозитория и документация (`3b46dda`):** ротация `PROJECT_STATUS.md → CHANGELOG.md`, добавлен канонический `docs/GAME_DESIGN.md`, QA-скил перенесён в `.agents/skills/void-alliances-qa/SKILL.md`, обновлён `repo-map.md`.
- **`[AUD-05]` — Финальная декомпозиция `LocalAuthoritativeServer.kt` (`57be379`):** вынесены 6 доменных обработчиков (`core/server/*Handler.kt`), `ServerContext.kt`, `ServerStateHelpers.kt`, `ServerPersistence.kt`, `ServerTickResolver.kt`, `MissionResolutionResolver.kt`; публичный API и детерминизм сохранены.

## Следующий шаг
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
