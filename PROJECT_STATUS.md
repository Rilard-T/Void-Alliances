# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `2264614` (`V65a`) + **`V65b`** (3D-фикс планет, камеры, атмосферы системы и перегрева S23: облака/отражения, терминатор и масштаб `SABLE 4`/`QIRIL 1`/`HELIOS PRIME` + 1.42× газовые гиганты, плавный подлёт и зум к кораблям, объёмная туманность и корона `StarVisualProfile`, frame pacing 60/30/15 FPS) + **`V65c`** (фикс ложного `-2.5K CRY` в офлайн-сводке, честные таймеры полёта от дистанции и скорости, газовые гиганты как орбитальная платформа 3 слота без HQ и десанта, специализация биомов и честный `PlanetRatingRules`, лимиты слотов 5/6/8/3 и уникальность построек с зеркалом в `BusyQueueInterceptRules`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V65d-2]` — Редизайн настроек Visor, умный выбор транспортов, компактные UX техдерева/империи/журнала/операций (`androidApp/`, без `UNLOCK`, `core/` не тронут):** `HudChrome.kt` (`HudCalmChip`, вне `@LOCKED`), `TopTelemetryBar.kt`, `FleetTroopScreen.kt` (подбор транспортов), `TechScreen.kt`, `EmpireOverviewDialog.kt`, `EmpireLogDialog.kt` (группировка событий, убран warning), `ContractsScreen.kt`, `ActiveOperationsHud.kt` (`SafeFleetRecallControl` — двухшаговый отзыв). Проверки поверх `1612c9b`: `test --offline --rerun-tasks` — **498 PASSED, 0 FAILED**; `compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
- **`[V65c]` — Офлайн-сводка, честные таймеры, газовые гиганты, биомы и лимиты слотов (`core/` + минимальный UI, без `UNLOCK`):**
  - Офлайн: `Resources.accrued` сохраняет склад выше капа без среза вниз (`delta = 0`), `OfflineProgress.summarize` показывает потери только при реальных `PIRATE_RAID`.
  - Таймеры: `MIN_TRAVEL_SECONDS` и `minTravelSeconds` = `12 с`; `Economy.anomalyTravelSeconds` использует ту же честную формулу от дистанции и скорости самого медленного корабля без потолка `90 с`.
  - Газовые гиганты: `MTL = 0★`, `CRY = 0★`, `GAS = 5★`; 3 орбитальных слота `10..12`; разрешены только `Газовый экстрактор`, `Склад`, `Орбитальная оборона`; потолок уровня `orbitalPlatformMaxLevel = 8` без HQ; захват только космическим боем на орбите (`BattleReport.orbitalCapture`), колонизация и наземный десант запрещены; старые сейвы сохраняют постройки/гарнизон.
  - Биомы: `TERRAN` — сбалансированный, `VOLCANIC/BARREN` — металл, `TOXIC/GAS_GIANT` — газ, `ICE/DESERT/CRYSTAL` — кристаллы; множители `1.35 / 0.70 / 1.05`, `biomeAffinityMultiplier` (`1.15 / 1.075 / 0.85`); `HELIOS PRIME` `3★/3★/3★`; `Сложный биом` всегда с отрицательным `-X%`, `Оптимальный` — с `+X%`.
  - Лимиты: `PlanetSize { SMALL(5), MEDIUM(6), LARGE(8) }` + орбитальный слот 10, газовый гигант — 3; уникальные здания (`HQ`, `SHIPYARD`, `STORAGE`, `TECH_LAB`, `BARRACKS`, `ORBITAL_DEFENSE`) — макс. 1; шахты одного ресурса — макс. 2 (газ — 1); правила в `PlanetBuildingRules.kt`, `BuildingAndQueueHandler` и `BusyQueueInterceptRules`; апгрейд старых построек сверх лимита разрешён.
  - UI: `ActionDrawerBuildingSlots.kt`, `ActionDrawerPlanet.kt`, `BattleReplayHud.kt` — фильтр доступных построек, потолок платформы, вкладка `ЗАХВАТ ОРБИТЫ` без наземного десанта и без наземной фазы в отчёте.
  - Проверки: `./gradlew test` — **498 PASSED, 0 FAILED**; `compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` — чисто; `check_locks.py` — OK.
- **`[V65b]` — 3D-фикс планет/камеры с реального устройства (S23), атмосфера системы + `StarVisualProfile` и аудит перегрева (разрешённые правки `StarSystemRenderer.kt` и `Shaders.kt`):** `Shaders.kt`, `StarSystemRenderer.kt` (корона, облака, масштаб, зум, аномалии), `StarSystem3DView.kt` (frame pacing 60/30/15 FPS), `VoidAlliancesApp.kt` (пауза GL на сплэше). Проверки: `test --offline --rerun-tasks` (481 PASSED, 0 FAILED), `compileDebugKotlin --offline` (BUILD SUCCESSFUL), `git diff --check` чисто, `check_locks.py` OK.
- **`[V65a]` — Атмосфера карты `ГАЛАКТИКИ` уровня Visor HUD Concept, органические мембраны, затухающая сетка и viewport culling (`2264614`, `androidApp/`, без `UNLOCK`):** `GalaxyMapAtmosphere.kt` + `MapLayers.kt` (объёмный диагональный рукав туманности, трёхслойное звёздное поле, органические мембраны на C¹ сплайне, затухающая сетка `A1..P24`, 0 покадровых аллокаций в `DrawScope` и полный viewport culling).

## Следующий шаг
- `V66`: спектральные классы звёзд (`StarVisualProfile` уже готов в `StarSystemRenderer.kt`) и полевая проверка `V65b` на S23 (тепловыделение, облака/отражения, масштаб `SABLE 4`/`BELLONA 2`, плавность камеры, корона и туманность).
- `V65d`: масштабный рефакторинг плотности/вёрстки экранов и визуальная приёмка `V65c` (газовые гиганты, биомы, лимиты) на устройстве или эмуляторе.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
