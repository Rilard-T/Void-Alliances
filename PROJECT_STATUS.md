# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла `<= 75` строк контролируется `scripts/check_locks.py`: при добавлении нового прохода переносить старые записи в `CHANGELOG.md`.

## Текущее состояние (`main`)
- **Последний проход:** `[V63b]` (`verify.sh`: `check_locks.py OK`, `gradle test --offline: 413 PASSED`, `compileDebugKotlin --offline: OK`).
- **Активный HUD:** гибридный Visor HUD + 7 PNG-модалок (`NineSliceImage`, инсеты в `androidApp/NINE_SLICE_INSETS.txt`), `HudTunerConfig DEFAULTS_VERSION = 11` (`TUNER` сохранён), постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ` (`currentSystemId`).
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt` (`bottom-dock-orb`, `top-right-buttons`).

## `[V63b]` — контент модалок, карточки вылета, тупики, журнал, `ruPlural`, сплэш
- Починен `matchParentSize()` в `VisorPressSurface`, восстановлены `КОНТРАКТЫ`, `ТЕХНОЛОГИИ`, `ФЛОТ`, `АСТЕРОИДНЫЙ ТАЙНИК`, `ИСТОЧНИК ВЫЛЕТА` и `ECHO`.
- Добавлены кнопки выхода из тупиков, фильтр 0-мин спама и чипы в `ЖУРНАЛЕ`, шторка `БАЗЫ`, `ruPlural` и компактная полоса сплэша.

## `[V63a]` — 9-slice PNG, фиксированный док, `SciFiTopBar`, замки
- 7 новых PNG через `NineSliceImage`; разделены полноэкранные меню и компактные диалоги, заголовки `13.5 sp` без `|`, выход в `НАСТРОЙКАХ`.
- Фиксированный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ` + `currentSystemId` + карусели `<`/`>`, адаптивный `SciFiTopBar` + 3-сек тултип, `scripts/check_locks.py`.

## `[V62c]` — чистка Visor HUD и 9-slice кэш
- Удалён старый слой `VisorSideBrackets`, исправлен клип круга дока, добавлен кэшируемый `NineSliceImage`.

## Следующий шаг (`[V63c]`)
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
