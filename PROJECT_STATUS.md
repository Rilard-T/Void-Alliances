# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `afb03f3` (`V70e`, QA **GO** `0.1.454-afb03f3`) + `V71a` (первый блок системного ребаланса + 4 P2-фикса QA, `saveSchemaVersion = 2`, без `UNLOCK=`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 16`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V71a]` — системный ребаланс экономики/боя и 4 P2-фикса QA `0.1.454-afb03f3` (`core/` + `androidApp/`, без `UNLOCK=`):**
  - **A. Трюм `CARGO` и трофейный отсек (`BalanceConfig.SalvageHoldRules`, `Ship.kt`, `TechTree.kt`, `FleetLoadout.kt`, `MissionResolutionResolver.kt`, `ActionDrawerObjects.kt`):** жёсткий инвариант `QA-12` (`cargoCapacity == 0` у `CARRIER` и боевого эскорта); явные трюмы `CARGO` `3000 / 7500 / 15000` и трофейные отсеки `CARRIER 1200/3000/6000`, `FIGHTER 350/800/1600`, `INTERCEPTOR 250/550/1100`, `BOMBER 150/350/750` + технология «Логистика I–III» (`+15%/ур.`); пропорциональная обрезка трофеев (`ОТСЕК ЗАПОЛНЕН`) при 100% `VC`/XP; `CARGO` разрешён на мирных аномалиях; строка `Трофейный отсек: до X` в карточке вылета.
  - **B. Топливо `GAS` (`Economy.interSystemFuelCost`, `FleetAndMissionHandler.kt`, `CombatAndRaidHandler.kt`, `ActionDrawerObjects.kt`, `RemotePlanet*.kt`):** внутри системы/возврат/аварийный варп = `0 GAS`; межзвёздный вылет списывает `GAS` с планеты отправления (`−25%` при двух варп-маяках, возврат `50%` при отмене до варп-прыжка, отказ при нехватке `GAS`); строка `Топливо: X GAS` и красная блокировка в UI.
  - **C. Анти-инфляция и кривая цен (`BalanceConfig`, `Economy.kt`, `DailyContracts.kt`, `ServerStateHelpers.kt`, `GameStateSeed.kt`, `PirateCitadels.kt`, `CommanderProgression.kt`):** награды аномалий/цитаделей/дейликов привязаны к часовой выработке с полом `HQ 1` (`~0.4 ч / ~1.0 ч / ~2.0 ч`), Пролог и вехи урезаны на `~27–28%`; старт `HQ 1–3 / MK1 / Тех 1–2` сохранён, а для `ур. 4+` включён шаг `1.72×`, усилены `MK2 (×3.0) / MK3 (×7.8)` и `Тех 3+`.
  - **D. Контр-матрица `×1.45` и разведка (`CombatTypes.kt`, `CombatOddsRules.kt`, `ActionDrawerObjects.kt`, `RemotePlanetTransportFooter.kt`):** пиковые контры снижены с `1.8` до `1.45` (`×0.75` на невыгодных матчапах); добавлена краткая тактическая подсказка строго без спойлеров при отсутствии разведки.
  - **E. 4 P2-фикса QA `0.1.454-afb03f3`:** стабильный `basePlanetVisualKey` в `StarSystem3DView.kt` (убрал 1-Гц сброс `baseInteractionUntilMs` → честные `30 FPS` в покое на `БАЗЕ` вместо `52 FPS`); закрытие `hudOpsExpanded` в `dismissTopLayer()` до диалога выхода; чип `PrologueHudChip` показывает `N/7 · ЗАБРАТЬ ★` по `doneCount`; слайдер `Иконка Y` крыльев дока ограничен `-16..+16 dp`, тост выгрузки трофеев усилен (`4.5 с`, префикс `ТРОФЕИ`, `bottom = 62 dp`).
  - **Тесты и проверки:** обновлены затронутые тесты и добавлен `V71aEconomyAndSalvageTest`; `test --offline --rerun-tasks` — **572 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline --rerun-tasks` — **BUILD SUCCESSFUL, 0 предупреждений**; `git diff --check` и `python scripts/check_locks.py` OK.
- **`[V70e]` — структурная декомпозиция `VoidAlliancesApp.kt` + QA **GO** `0.1.454-afb03f3` (`afb03f3`, `androidApp/`, без `UNLOCK=`):**
  - Монолит `VoidAlliancesApp.kt` (`2 179` строк) разбит на 6 модулей (`VoidAlliancesApp.kt`, `VoidAlliancesAppState.kt`, `VoidAlliancesAppEffects.kt`, `VoidAlliancesSceneLayer.kt`, `VoidAlliancesHudLayer.kt`, `VoidAlliancesOverlays.kt`) без изменения поведения; живой QA-прогон `0.1.454-afb03f3` подтвердил **GO** (0 крашей, 0 `GL_ERROR`).
- **`[V70d]` — энергооптимизация 2D-экранов, idle `30 FPS` и 0 warning'ов Kotlin (`aa79791`, `androidApp/`, без `UNLOCK=`):**
  - Добавлен idle `30 FPS` на статичной `БАЗЕ`, изолирован 2D-реплей (0 аллокаций в `DrawScope`), снижена фоновая нагрузка 2D-Галактики, устранены все warning'и Kotlin.

## Следующий шаг
- Живой QA-прогон сборки `V71a` (проверить `30 FPS` в покое на `БАЗЕ`, `Трофейный отсек`, топливо `GAS`, `BackHandler` для `ОПЕРАЦИИ`, чип `ПРОЛОГ · ЗАБРАТЬ ★` и тост `ТРОФЕИ`).
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
