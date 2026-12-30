# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `4769f62` (`V69d`) + `V69e` (локальные связные кластеры альянсов без глобальных пузырей и clip-safe вёрстка крыльев дока).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V69e]` — локальные связные территории альянсов и clip-safe крылья дока (`androidApp/`, без `UNLOCK=`):**
  - **P1 Зоны альянсов (`GalaxyMapShared.kt`, `GalaxyMapDerivedData.kt`, `GalaxyMapCanvasBackdrop.kt`, `MapLayers.kt`):** вместо одного глобального пузыря на весь альянс владения разбиваются в `remember` на локальные связные компоненты по гиперлиниям (`<= 42f`): `1` звезда → компактный ореол (`HALO`), `2` звезды → капсула вдоль гиперлинии (`CAPSULE`), `3+` без чужих/`SOL` внутри → плотный сглаженный контур (`CONTOUR`, отступ `4.6`), `3+` с чужой звездой/`SOL` внутри оболочки → звёздные ореолы + узкие коридоры по гиперлиниям (`CORRIDORS`). Метки `◆ AEGS / VESP / XYLR` привязаны к столичному или крупнейшему видимому локальному кластеру с сохранением `V69d` `safeRect` + фолбэка `drawBackdropLabel`. 0 новых аллокаций в `Canvas`, порядок слоёв `0 → 12` сохранён.
  - **P1 Крылья дока (`HudChrome.kt`, вне `@LOCKED`):** убраны `wrapContentHeight(unbounded = true)` и сдвиг `offset(y = +*BottomTrimDp.dp)` внутри обрезанного `.clip(DOCK_*_WING_SHAPE)`; контент размещён через `fillMaxSize()`, `Arrangement.spacedBy(2.dp, Alignment.CenterVertically)`, `padding(top = 2.dp, bottom = 5.dp)` с безопасной иконкой `16..26 dp` (`26 dp` на базовом масштабе) и запасом снизу `>= 5 dp` (текст `>= 8.5 dp` до клипа) при сохранении трапециевидного hit-box и выравнивания с орбом.
  - **Гигиена:** удалён `docs/MapLayers_decomposition_report.md`.
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[V69d]` — гарантированная видимость `◆ AEGS` и аудит `СТЫЧКИ` (`4769f62`, `androidApp/`, без `UNLOCK=`):**
  - **P1 `◆ AEGS` (`GalaxyMapCanvasBackdrop.kt`, `GalaxyMapInputAndLabels.kt`, `GalaxyMapDerivedData.kt`, `GalaxyMapShared.kt`, `MapLayers.kt`):** якорь каждой из 3 меток альянсов зажимается в `safeRect` (`y >= safeTop + 30.dp`, `x` в `safeLeft..safeRight`) до проверки видимости; в `АЛЬЯНСЫ` при невидимом центре зоны берётся центроид видимых систем альянса; `drawBackdropLabel` перебирает свободные позиции и гарантированно рисует метку альянса при занятости коллайдера подписями `KEPLER`/`ORION`/`SIRIUS`. 0 новых аллокаций в `Canvas`, порядок слоёв `0 → 12` сохранён.
  - **`СТЫЧКИ` (`GalaxyMapCanvasEntities.kt` секция `7a`, `GalaxyHudSection.kt`, `GalaxyMapLegend.kt`):** проверены условие `showActivity && !demoMode && aiSkirmishRoutes.isNotEmpty()`, индексы `fromIdx`/`toIdx`, прогресс `departedAtMs..resolvesAtMs` и передача `state.aiSkirmishes.size` в `СТЫЧКИ · N` — логика корректна, правки не потребовались.
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[Распил MapLayers.kt]` — декомпозиция карты Галактики (`0d61460`, `androidApp/`, без `UNLOCK=`):**
  - Выделены `GalaxyMap*.kt`, `PlanetBaseScreen.kt`, `SystemMap*.kt`, `SystemOverlays.kt`; обновлены `repo-map.md` и `docs/MapLayers_decomposition_report.md`.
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

## Следующий шаг
- Карточки ИИ-альянсов с индикацией приграничной напряжённости и QA-прогон `V69a+V69b` на эмуляторе.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
