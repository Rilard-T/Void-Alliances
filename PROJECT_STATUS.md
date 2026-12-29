# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `8345094` (поверх `7b8a1f3` `V66a-2` и `ff151e9` `V66a-1`) + **`V66b-1`** (3-уровневый Zoom-LOD карты Галактики на 24/300 систем, визуал чокпоинтов/`StarClass`/3 смешанных ИИ-альянсов, слой двусторонних автомаршрутов `A ↔ B`, безопасный краевой указатель `св.г` и поиск с фильтрами).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V66b-1]` — Апгрейд карты Галактики под 24/300 систем: 3-уровневый Zoom-LOD, `A ↔ B` автомаршруты, чокпоинты, `StarClass`, безопасный `св.г` и фильтры поиска (`androidApp/`, без `UNLOCK`, `core/` и файлы `V66b-2` не тронуты):**
  - `GalaxyZoomLod.kt` + `GalaxyMapAtmosphere.kt` + `MapLayers.kt`: 3-уровневый LOD (`MACRO` / `SECTOR` / `TACTICAL`) с адаптивными порогами для 24 систем (`0.95 / 1.60`) и плотной карты `ДЕМО 300 СИСТЕМ` (`1.45 / 3.00`), 0 аллокаций в `Canvas` (`GalaxyLodProfile`-константы, плоский `GalaxyLabelCollider` на `FloatArray`, предвычисленные кисти всех 7 `StarClass` и 3 ИИ-альянсов), лёгкие нити гиперсети `state.hyperlanes` и компактные узлы в `MACRO`, строгий viewport culling и жёсткий бюджет подписей без «белого супа».
  - Чокпоинты, альянсы и `StarClass`: тактические маркеры `WARP_RELAY` (`Kepler Reach`, `Vega Drift`) и `PIRATE_CITADEL` (`Deneb Expanse`) на всех зумах; индивидуальные органические мембраны для 3 смешанных ИИ-альянсов (`Vespera Compact`, `Aegis Accord`, `Xylar Vanguard`), пираты без альянсовой мембраны с пунктирным маркером фронтира; визуальное различие `G / A / K / M / F / PULSAR / BINARY`.
  - `GalaxyAutoRouteOverlay.kt`: анимированные дуги `A → B` и двойные встречные трассы `A ↔ B` в `АКТИВНОСТЬ` (и `КОСМОС` на `SECTOR`/`TACTICAL`), приглушённый янтарно-красный пунктир с иконкой паузы `‖` для `paused == true`.
  - `resolveGalaxyCompassCenterSafePx`: безопасный отвод краевого указателя `св.г` (к выбранной системе / `SOL`) от `TopTelemetryBar`, верхних правых кнопок, панели режимов карты, карточки `ПРОЛОГ` и нижнего дока.
  - `GalaxySearchFilter.kt`: вынесенная панель навигации с чипами `ВСЕ · МОИ · АЛЬЯНСЫ · ПИРАТЫ · УЗЛЫ · ГАЗ`, выводом сетки/координат/`StarClass`/принадлежности и плавным центрированием (`@Preview` `800×360` `1.0×/1.3×`).
  - Проверки: `test --offline --rerun-tasks` — **539 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
- **`[V66a-2]` — Уровень Командира, тактическая разведка GOFA и двусторонние автомаршруты A ↔ B (`core/` + тесты + доки, без `UNLOCK`, лимиты сейвов сохранены):**
  - `progression/CommanderProgression.kt`: кривая уровня 1..20+ (`XP(level)=50·level·(level−1)`), русские титулы, `CommanderXpSource` (стройка, ремонт трофейных зданий, исследование, дневные/фракционные контракты, бои/аномалии, разведка), вехи `CommanderMilestone` с разовым пакетом `MTL/GAS/CRY` на столицу и записью в Журнал; лимиты `maxColoniesForLevel` (4→12), `maxFlagshipsForLevel` (1→5, согласовано с `FlagshipLimitRules.combinedLimitFor`), `maxAutoRoutesForLevel` (2→10). Анти-P2W: `VC_SPEEDUP_XP_BONUS = 0`, ускорение за VC даёт ровно базовый XP события. Колонизация сверх лимита отклоняется сообщением `Достигнут лимит колоний (X/Y) — повысьте Уровень Командира`.
  - `model/PlanetIntelReport.kt`: `PlanetIntelReport`, `ScoutFreshness` (`NONE`/`FRESH` <12ч/`AGING` 12..24ч/`STALE` >24ч), `resolvePlanetIntelView(state, planetId, nowMs)` — свои/союзные планеты видны полностью, вражеские/пиратские скрывают флот/гарнизон/турели до разведки; `CombatOddsRules.applyScoutIntel` и `scoutFreshness` в `estimatePlanetAssault` явно требуют разведку при `NONE`.
  - `CargoAutoRoute`: безопасные поля `returnMetalAmount/returnGasAmount/returnCrystalAmount`, `reservePercent` (0..50, резерв = % от вместимости склада), `returnCargo`/`paused`. `CargoRouteOps`: обратная загрузка `B→A` после выгрузки, резерв на обеих точках, безопасный авторазворот при захвате цели/домашней точки с сохранённым грузом, паузой маршрута и записью `АВТОРАЗВОРОТ` в Журнал; `GameApiService.createBidirectionalCargoAutoRoute`.
  - Тесты: `CommanderProgressionTest`, `TacticalReconIntelTest`, `BidirectionalAutoRouteTest`, round-trip новых полей в `SerializationRoundTripTest`. Проверки: `./gradlew test --rerun-tasks` — **539 PASSED, 0 FAILED**; `./gradlew -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
## Следующий шаг
- `V66b-2`: UI профиля Командира, меток разведки GOFA и двусторонних маршрутов в карточках и модалках.
- Полевая проверка 24-системной Галактики и `V66b` на S23.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
