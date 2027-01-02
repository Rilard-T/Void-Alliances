# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `cb23b55` (распил `BattleReplayHud.kt` поверх `V70a-2` `52934af` и `V70a-1` `9d8f3d8`) + `V70b` (закрыты все 4 `P1` и 3 `P2` с живого теста S23 `0.1.450-cb23b55`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 16`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V70b]` — закрытие 4 P1 и 3 P2 с живого теста `0.1.450-cb23b55` на Galaxy S23 (`androidApp/`, без `UNLOCK=`):**
  - **P1 Тосты (`VoidAlliancesApp.kt`, `VisorChipsAndWidgets.kt`):** разделён стиль `error` (`Danger` + `ОШИБКА · `) и `notice` (`Gas`/`AccentPrimary`, тёмное стекло, без префикса `ОШИБКА ·`).
  - **P1 Крылья дока и Инспектор (`HudChrome.kt` вне `@LOCKED`, `HudTunerConfig.kt`):** сброшен легаси-перекос `dockLeftWing`/`dockRightWing` (`DEFAULTS_VERSION = 16`, `iconOffsetX/Y = 0`, `textOffsetX/Y = 0`, `iconScale = 1f`); возвращено живое применение `iconOffsetY`/`textOffsetY` и `contentOffsetY`, расширен диапазон иконки до `(visibleH - 16f).coerceIn(20f, 44f)`, подписи подняты на `+4 dp` к линии `СИСТЕМА` при нулевом скачке активной полоски и строгом `.clip(DOCK_*_WING_SHAPE)`.
  - **P1 Ангар аномалии (`ActionDrawerObjects.kt`):** в режиме с флагманом `selectedFleet` считается напрямую из `flagship` + `state.flagshipLoads` без устаревшего кэша `selectedShips`; добавлен `launching`-блок с защитой от двойного клика и 1-с «призрака» `Ангар 0 / 8`.
  - **P1 Выход `ГАЛАКТИКА -> СИСТЕМА` и шторка планеты (`StarSystem3DView.kt`, `VoidAlliancesApp.kt`, `AppActionDrawerHost.kt`):** обёртка `frameTrackingRenderer` в `StarSystemGlSurfaceView` сигнализирует первый живой GL-кадр; `StarfieldBackdrop` держится до него (страховка `220 мс`), скрывая 2D-метки системы поверх чёрного кадра; смена `selectedRemotePlanetId` использует `Animatable(0f)` + `160 мс` задержку без просвечивания шторки.
  - **P2 Гиперпереход, реплей, `КРИСТАЛЛЫ` и `formatAmount` (`ActionDrawerFleet.kt`, `BattleReplayReport.kt`, `BattleReplayHud.kt`, `BattleReplayShared.kt`, `ActionDrawerBuildingSlots.kt`, `VisorStyle.kt`, `EmpireOverviewDialog.kt`):** добавлен статус `В ГИПЕРПЕРЕХОДЕ · Вход в систему через XX:XX` по `WarpJumpWindow.LEG_FRACTION`; единые `КОР.` в отчёте, сохранена правая сводка `ЦЕЛИ 0 КОР. · ПОТЕРИ N` и добавлен финальный штамп `ПОБЕДА`/`ПОРАЖЕНИЕ`/`НИЧЬЯ` в Compose (0 аллокаций в `DrawScope`); снята преждевременная обрезка `КРИСТАЛЛЫ`; `formatAmount` форматирует `1 000..9 999` с неразрывным пробелом тысяч (дубль в `EmpireOverviewDialog.kt` удалён).
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` и `python scripts/check_locks.py` OK.
- **`[Распил BattleReplayHud.kt]` (`cb23b55`, `androidApp/`, без `UNLOCK=`):**
  - `BattleReplayHud.kt` декомпозирован на сфокусированные модули (`BattleReplayShared.kt`, `BattleReplayHoloScene.kt`, `BattleReplayHoloCanvas.kt`, `BattleReplayReport.kt`, `BattleReplayOutcome.kt`) без изменения поведения.
- **`[V70a-2]` — крылья дока, коллайдер подписей Галактики, `К ФЛОТУ →`, формат `ИМПЕРИЯ` и реактивный `GL: ON/PAUSE` (`52934af`, `androidApp/`, без `UNLOCK=`):**
  - **Телеметрия GL (`PlanetLightSettings.kt`, `ThermalMonitorOverlay.kt`):** добавлен `RenderTelemetry.glActiveFlow` и подписка в `ThermalMonitorOverlay`, убравшая 2.5 с лаг отображения `GL: ON` → `GL: PAUSE`.
  - **Крылья дока (`HudChrome.kt`, вне `@LOCKED`):** активная полоска вынесена в overlay `BottomCenter`; оптический сдвиг `-5/+5 dp` внутри `.clip(DOCK_*_WING_SHAPE)`.
  - **Коллизии на Галактике (`MapLayers.kt`, `GalaxyMapOverlay.kt`, `GalaxyMapLegend.kt`, `GalaxyMapInputAndLabels.kt`, `GalaxyMapCanvasEntities.kt`):** резерв `topStartHudBoundsPx`, `prologueChipBoundsPx` и `compassBoundsPx`; `drawBackdropLabel` для `isAllianceBadge` обходит гало звёзд (0 аллокаций в `Canvas`).
  - **Аномалия и `ИМПЕРИЯ` (`ActionDrawerObjects.kt`, `AppActionDrawerHost.kt`, `VoidAlliancesApp.kt`, `EmpireOverviewDialog.kt`):** кнопка `К ФЛОТУ →`, 200 мс тик таймера и формат колоний. **563 PASSED, 0 FAILED**; `compileDebugKotlin` BUILD SUCCESSFUL.
- **`[V70a-1]` — 3D-атмосфера/облака на `MEDIUM`+, локальный `warp-out` флотов и автовыход chase-камеры (`9d8f3d8`, `androidApp/`, `UNLOCK=StarSystemRenderer.kt UNLOCK=Shaders.kt`):**
  - **P1 Облака/Fresnel (`Shaders.kt`, `StarSystemRenderer.kt`):** снято двойное умножение alpha, смягчён Fresnel, слои включены на `MEDIUM`/`HIGH` (0 `GL_ERROR`).
  - **P1 `warp-out` и chase-камера (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):** zero-alloc пул `WarpOutSlot` и автовыход chase-камеры в `Overview`. **563 PASSED, 0 FAILED**; `compileDebugKotlin` BUILD SUCCESSFUL.
- **`[Распил FleetTroopScreen.kt + QA 0.1.447-8734031]` (`8734031`, `androidApp/`, без `UNLOCK=`):**
  - `FleetTroopScreen.kt` декомпозирован на модули; живой тест на S23 подтвердил **GO** (0 крашей, 0 `GL_ERROR`).

## Следующий шаг
- Живой QA-прогон на Galaxy S23 после сборки `V70b` в GitHub Actions.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
