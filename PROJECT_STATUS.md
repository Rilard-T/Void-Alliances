# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `c0155f1` (`V69b`) + `V69c` (хотфикс P0 чёрного 3D-экрана системы и P1 съехавших крыльев дока `ГАЛАКТИКА`/`ИМПЕРИЯ`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V69c]` — срочный хотфикс P0 3D-рендера и P1 крыльев дока (`androidApp/`, `UNLOCK=StarSystemRenderer.kt`):**
  - **P0 Чёрный 3D-экран (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):** жизненный цикл рендерера привязан к живому окну (`attach()` в `onAttachedToWindow`/`syncGlPauseState`, `detach()` в `onDetachedFromWindow`/`onDispose`); `isReleased` больше не блокирует живой приаттаченный `GLSurfaceView` (`if (isReleased && !isAttached) return`), `release()` не убивает приаттаченный view, `onDrawFrame()` после успешного пересоздания `programs` сразу рисует кадр без пропуска; добавлены разовые логи смен состояния в `DevLog` (0 аллокаций в кадре).
  - **P1 Крылья дока (`HudChrome.kt` вне `@LOCKED`):** `Column` внутри `DockWingPart` переведена на `wrapContentHeight(align = Alignment.Bottom, unbounded = true)` + `offset(y = bottomTrimDp)` — иконки и подписи `ГАЛАКТИКА`/`ИМПЕРИЯ` возвращены на точную Y-позицию из `bb658c8`/`d6e0686` (`y = 1030..1055` на 2400×1080) при сохранении строгого трапециевидного hit-box и `.clip(DOCK_*_WING_SHAPE)`. `MapLayers.kt` не затронут.
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[V69b]` — минимальный UI живых ИИ-альянсов (`c0155f1`, `androidApp/`, без `UNLOCK=`):**
  - **A. Журнал и тревоги (`EmpireLogDialog.kt`, `VoidAlliancesApp.kt`):** доведены иконки (`HudIcons.Bolt`/`Target`), акценты (`RivalAccent`/`Warning`/`Danger`), очистка дублирующего префикса и явная danger-подсветка строк `AI_RAID_WARNING`/`AI_RAID`; `hasRaidUnread` учитывает `AI_RAID_WARNING` и `AI_RAID` наравне с пиратскими.
  - **B. Стычки ИИ на 2D-карте Галактики (`MapLayers.kt`, `GalaxyHudSection.kt`, `GalaxyMapLegend.kt`):** предвычисленный `aiSkirmishRoutes` и переиспользуемый `aiSkirmishDashStroke` в `remember` (0 аллокаций в `Canvas`), пунктирные линии + шеврон прогресса и подписи `РЕЛЕ`/`СТЫЧКА`/`РЕЙД` на не-`MACRO` зуме в слое `Активность` (не в `ДЕМО 300`, `◆ AEGS` не затронут); счётчик `СТЫЧКИ · N` в легенде активности (`maxLines = 1`, `Ellipsis`).
  - **C. Источник налёта `attackerLabel` (`ActiveOperationsHud.kt`, `SystemHudSection.kt`, `GalaxyHudSection.kt`, `ActionDrawerPlanet.kt`):** для `RaidAttackerKind.AI_ALLIANCE` выводится `attackerLabel` (пиратские тексты 100% без изменений; ленивый `ActiveOperationsHud` из `V67d` сохранён).
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[Гигиена ActionDrawerPlanet]` — распил `ActionDrawerPlanet.kt` на сфокусированные модули (`c4ae1b3`, без `UNLOCK=`):**
  - Выделены `BaseSlotChrome.kt`, `BaseSlotRow.kt`, `PlanetActionDetails.kt`, `PlanetBaseHeaderAndSlotDetail.kt`, `PlanetBaseSplitPanel.kt`, `RemotePlanetActionContent.kt`, `RemotePlanetCombatSections.kt`, `RemotePlanetFleetSections.kt`, `RemotePlanetTargetInfo.kt`, `RemotePlanetTransportFooter.kt`; обновлён `repo-map.md`.
- **`[V69a]` — живые ИИ-альянсы на 24-системной карте (`ff229c0`, `core/` + `EmpireLogDialog.kt`, без `UNLOCK=`):**
  - **Модели и конфиг (`schemaVersion = 2`, без новых полей в `Planet.kt`):** добавлены `AiSkirmish.kt`, поля `aiWorldStartedAt`/`aiSkirmishes`/`lastAiPlayerRaidAt` в `GameState.kt`, `aiBorderTension`/`aiLastRaidAtMs`/`aiLastCaptureAtMs` в `Alliance.kt`, `RaidAttackerKind` + `attackerAllianceId`/`attackerLabel` в `ActiveRaid.kt` и `RaidIntel.kt`, 4 события (`AI_SKIRMISH`, `AI_PIRATE_CLASH`, `AI_RAID_WARNING`, `AI_RAID`) в `EmpireEvent.kt` (+ ветки `EmpireLogDialog.kt`) и `BalanceConfig.AiEmpireRules` с санитизацией.
  - **Симуляция (`AiWorldOps.kt`, `AiEmpires.kt`, `GameStateSeed.kt`):** 30-мин мировой пульс с быстрым возвратом `===` на не-пульсовых секундных тиках; фазы 1..3 и монотонные тиры баз (`FRONTIER`/`STRONGHOLD`/`CAPITAL` строго для `capitalFaction != null`); анти-снежный ком (`<= 10` баз, выравнивание отстающего, запрет захвата столиц); стычки `RELAY_CONTEST`/`PIRATE_RAID`/`BORDER_RAID` с отбытием/возвратом отряда, `CaptureDamage` и 2ч кулдауном захвата; напряжённость границ `aiBorderTension` (0..100), репутационный порог и честные AI-налёты (только внешние колонии, склад, `RaidShield`, 0 офлайн-грифинга).
  - **Сервер и офлайн (`ServerTickResolver.kt`, `LocalAuthoritativeServer.kt`, `CombatAndRaidHandler.kt`, `MissionResolutionResolver.kt`, `EconomyAndLogisticsHandler.kt`):** `aiEmpirePaused` в офлайн-чанках + `settleOfflineAi` (`<= 2` раунда роста, `<= 1` захват, `0` новых AI-налётов, отмена pending); хуки напряжённости на разведку/атаку/захват/контракты; `hasSignificantStateChange` игнорирует пустой `lastAiEmpireTickAt`.
  - **Тесты и проверки:** добавлены `AiWorldSimulationV69Test`, `AiPlayerFairnessV69Test`, `AiOfflineSettlementV69Test` (+12 тестов); `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[V68b-2]` — строгие хитбоксы дока, zero-regex `ObjParser`, GL-утечки и `◆ AEGS` (`5d6f1e7`, `UNLOCK=StarSystemRenderer.kt`):**
  - **A. Границы нажатия дока (`HudChrome.kt` вне `@LOCKED`):** `DockWingPart` обрезан по видимой трапеции крыла (`96/203` высоты); добавлены `DOCK_LEFT_WING_SHAPE`/`DOCK_RIGHT_WING_SHAPE` и `.clip(shape)` до `.clickable`.
  - **B. Холодный старт без `SIGSEGV` (`ObjMesh.kt`, `AssetDataCache.kt`):** zero-regex индексный `ObjParser` с `FloatList`/`IntList`; `AssetDataCache.preloadAllAsync` ограничен `limitedParallelism(2)`.
  - **C. Жизненный цикл GL-памяти (`StarSystemRenderer.kt`, `TextureProvider.kt`, `OtaAssets.kt`):** очистка GL-ресурсов в `onSurfaceCreated`, терминальный `isReleased`, освобождение `ids[0]` в `catch`, `bitmap.recycle()` в `OtaAssets`.
  - **D. Видимость `◆ AEGS` (`MapLayers.kt`):** метки альянсов зажаты ниже `safeTop + 30.dp` без аллокаций в `Canvas`.
  - Проверки: `test --offline --rerun-tasks` — **551 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `python scripts/check_locks.py` OK.

## Следующий шаг
- Карточки ИИ-альянсов с индикацией приграничной напряжённости и QA-прогон `V69a+V69b` на эмуляторе.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
