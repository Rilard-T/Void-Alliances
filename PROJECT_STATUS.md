# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `5d6f1e7` (`V68b-2`) + `V69a` (симуляция живых ИИ-альянсов на 24-системной карте в `core/`, стычки за реле, напряжённость границ и честные AI-налёты без офлайн-грифинга).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V69a]` — живые ИИ-альянсы на 24-системной карте (`core/` + 4 ветки `EmpireLogDialog.kt`, без `UNLOCK=`):**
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
- **`[V68b-1]` — аудит отображения enum/`Resources` и вёрстка под `fontScale = 1.3f` (`bb658c8`, без `UNLOCK=`):**
  - Убраны внутренние `GOFA`-термины, `Resources.formatCompact()`, динамические `+8%` доктрины, фикс предупреждения `BattleReplayHud.kt`, вёрстка под `fontScale = 1.3f`.
  - Проверки: **551 PASSED, 0 FAILED**; `compileDebugKotlin` BUILD SUCCESSFUL; `git diff --check` и `check_locks.py` OK.
- **`[Гигиена VisorStyle]` — декомпозиция `VisorStyle.kt` на 8 модулей (`ec50845`, без `UNLOCK=`):**
  - Корень `VisorStyle.kt` + 7 файлов `Visor*.kt` без изменения публичного API; **551 PASSED, 0 FAILED**.

## Следующий шаг
- UI-визуализация стычек и напряжённости границ на карте Галактики и в карточках альянсов (`V69b`).
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
