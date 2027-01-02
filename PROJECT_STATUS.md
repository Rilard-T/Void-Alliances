# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `623d7da` (`V71b`, `saveSchemaVersion = 2`) + `V71c` (14-дневный детерминированный стенд-симулятор баланса на 3 профиля `CASUAL / STANDARD / HARDCORE` и точечная калибровка коэффициентов `V71`, без `UNLOCK=`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 16`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V71c]` — 14-дневный стенд-симулятор баланса (3 профиля) и точечная калибровка коэффициентов `V71` (`core/`, без `UNLOCK=`):**
  - **Стенд-симулятор (`Balance14DaySimulationTest.kt`):** 100% детерминированный прогон `14` игровых дней поверх реального `LocalAuthoritativeServer` для `CASUAL / STANDARD / HARDCORE` (~`2.65 с` на все 3 профиля, `4.53 с` с повтором детерминизма): стройка, техи (`LOGISTICS_1..3` и др.), верфь, авто-маршруты `A ↔ B`, контракты, мирные/боевые аномалии (`salvageHold`, топливо `GAS`), цитадели, варп-маяки, захваты и длинные офлайн-перезапуски с честным ИИ.
  - **Точечная калибровка (`BalanceConfig.kt`, `WorldDifficulty.kt`, `ServerStateHelpers.kt`, `V71aEconomyAndSalvageTest.kt`):** `CostCurveRules.midLateUpgradeGrowth` `1.72 -> 1.95` (снизило хроническое 100% переполнение складов после дня 3 до `59.1%` / `45.8%` при сохранении лимита `ResourceCaps`), `InterSystemFuelRules.gasPerWeightPer10Units` `4.0 -> 9.5` и `minInterSystemGas` `15 -> 25` (`3.9–11.4%` часовой добычи `GAS` на прыжок и ощутимая экономия `-25%` от двух маяков), `RewardScalingRules` (`combatAnomalyHours 1.0 -> 0.80`, `dailyTaskHours 0.9 -> 0.65`, `dailySeriesHours 1.6 -> 1.20`, кап `15k/11k/5.5k`) + мягкий кап наград Кольца 1 (`0.70×`, `<= 2× hq1Floor`), привязка `WorldDifficulty.typicalPlayerFleetPower` к реальной ёмкости ангара `MK1/MK2/MK3` (открыла Кольцо 3 для подготовленного `MK3` при сохранении недоступности для голого `MK1`).
  - **Тесты и проверки:** `test --offline --rerun-tasks` — **582 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline --rerun-tasks` — **BUILD SUCCESSFUL, 0 предупреждений**; `git diff --check` и `python scripts/check_locks.py` OK.
- **`[V71b]` — 3-слойная сложность мира, одновременные вылеты, честный офлайн ИИ/захваты, «Избегать боя» и Push-уведомления (`623d7da`, `core/` + `androidApp/`, без `UNLOCK=`):**
  - 3 кольца сложности (`WorldDifficulty.kt`) и маркеры риска аномалий (0 аллокаций в `DrawScope`), правила одновременных вылетов (`MissionResolutionResolver.kt`), честный офлайн ИИ с 5 предохранителями (`AiWorldOps.kt`, `OfflineProgress.kt`), `avoidCombat` для флагмана и локальные Android-уведомления об атаках (`AlarmManager`). **580 PASSED, 0 FAILED**.
- **`[V71a]` — системный ребаланс экономики/боя и 4 P2-фикса QA `0.1.454-afb03f3` (`6ef7f7a`, `core/` + `androidApp/`, без `UNLOCK=`):**
  - Явные трюмы `CARGO` и трофейный отсек (`QA-12`: `cargoCapacity(CARRIER) == 0`), межзвёздное топливо `GAS`, анти-инфляция наград и кривая цен `1.72×` с ур. 4+, контр-матрица `×1.45`, `30 FPS` в покое на `БАЗЕ`, тост `ТРОФЕИ`. **572 PASSED, 0 FAILED**.

## Следующий шаг
- Живой QA-прогон `V71b + V71c` (проверить маркеры риска аномалий в `СИСТЕМЕ`, «Избегать боя», уведомления об атаках, офлайн-сводку ИИ и обновлённые коэффициенты `V71c`).
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
