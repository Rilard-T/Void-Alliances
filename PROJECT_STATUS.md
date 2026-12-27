# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `57be379` — декомпозиция `LocalAuthoritativeServer.kt` (3 198 → ~598 строк), `433` unit-теста `core` зелёные, единый wrapper `./gradlew` `8.10.2`, UTF-8/LF и проверка кодировок в `check_locks.py`.
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 13`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[AUD-06]` — Гигиена репозитория и документация:** ротация `PROJECT_STATUS.md → CHANGELOG.md`, добавлен канонический `docs/GAME_DESIGN.md`, QA-скил перенесён в `.agents/skills/void-alliances-qa/SKILL.md`, обновлён `repo-map.md`.
- **`[AUD-05]` — Финальная декомпозиция `LocalAuthoritativeServer.kt` (`57be379`):** вынесены 6 доменных обработчиков (`core/server/*Handler.kt`), `ServerContext.kt`, `ServerStateHelpers.kt`, `ServerPersistence.kt`, `ServerTickResolver.kt`, `MissionResolutionResolver.kt`; публичный API и детерминизм сохранены.
- **`[V63h]` — Офлайн-сводка и плавные прогресс-бары:** `OfflineSummaryDialog.kt` в стиле V63, `VisorProgressBar` на `drawBehind` + `Animatable`, якорение 2D-бейджа флота и фокус камеры из `ОПЕРАЦИИ` (подробно — `CHANGELOG.md`).

## Следующий шаг
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
