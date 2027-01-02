# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `c8d52ff` (`V70b`) + `V70c` (физическая доставка ресурсных трофеев аномалий в трюме возвращающегося флота и UI «ГРУЗ НА БОРТУ», `saveSchemaVersion = 2`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 16`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V70c]` — физическая доставка ресурсных трофеев аномалий на возврате и UI «ГРУЗ НА БОРТУ» (`core/` + `androidApp/`, без `UNLOCK=`):**
  - **Ядро (`MissionResolutionResolver.kt`, `saveSchemaVersion = 2`):** при завершении мирной и боевой аномалии `VC`, опыт командира и опыт флагмана по-прежнему начисляются сразу, а физические ресурсы `MTL / GAS / CRY` кладутся в `returningMission.cargo` (без ограничения вместимостью `CARGO`) и зачисляются на склад колонии строго при посадке (`RETURNING` завершён, с сохранением переполнения и фолбэком `ownedBerth` при потере дома); события `ANOMALY_SCOUTED`/`ANOMALY_RAIDED` фиксируют `НА БОРТУ`, а `FLEET_RETURNED` — `ТРОФЕИ ВЫГРУЖЕНЫ` без дублей.
  - **UI (`ActionDrawerFleet.kt`, `ActiveOperationsHud.kt`, `VoidAlliancesApp.kt`):** в карточке возвращающегося флота с непустым `mission.cargo` добавлен recessed-блок `ТРОФЕИ НА БОРТУ` / `ГРУЗ НА БОРТУ` с иконками, `formatAmount(...)` и базой доставки; в `ActiveOperationsHud` — компактная 1-строчная ellipsized-подстрока добычи на борту; тосты `notice` спокойно сообщают о добыче в пути (`ANOMALY_SCOUTED`) и выгрузке на базу (`FLEET_RETURNED`).
  - **Тесты и проверки:** обновлены `LocalAuthoritativeServerTest`, `GalaxyAndBattleTest` и добавлен `AnomalyTrophyDeliveryTest` (+4 теста); `test --offline --rerun-tasks` — **567 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` и `python scripts/check_locks.py` OK.
- **`[V70b]` — закрытие 4 P1 и 3 P2 с живого теста `0.1.450-cb23b55` на Galaxy S23 (`c8d52ff`, `androidApp/`, без `UNLOCK=`):**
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

## Следующий шаг
- Живой QA-прогон на Galaxy S23 после сборки `V70c` в GitHub Actions.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
