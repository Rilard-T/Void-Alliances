# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `bb658c8` (`V68b-1`) + `V68b-2` (строгие границы нажатия кнопок дока, zero-regex `ObjParser` + троттлинг предзагрузки, 2 фикса GL-утечек жизненного цикла, видимость `◆ AEGS` на карте Галактики).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V68b-2]` — строгие хитбоксы дока, zero-regex `ObjParser`, GL-утечки и `◆ AEGS` (`UNLOCK=StarSystemRenderer.kt`):**
  - **A. Границы нажатия дока (`HudChrome.kt` вне `@LOCKED`):** `DockWingPart` обрезан строго по видимой трапеции крыла в `hud_bottom_dock_bg.png` (`y = 77..172`, `96/203` высоты, без прозрачной верхней половины); добавлены `DOCK_LEFT_WING_SHAPE`/`DOCK_RIGHT_WING_SHAPE` и `.clip(shape)` до `.clickable` на крыльях, `ДОМ`, `ОПЕРАЦИИ`, `🔧`, `ФЛОТ` и `HudCalmChip` — без тёмного 2× прямоугольника поверх космоса.
  - **B. Холодный старт без `SIGSEGV` (`ObjMesh.kt`, `AssetDataCache.kt`):** полностью удалён `Regex`/`split(Regex)` из `ObjParser`, переписан на потоковый индексный парсер с примитивными `FloatList`/`IntList` (0 боксинга и 0 `Matcher`); в `AssetDataCache.preloadAllAsync` параллелизм ограничен `Dispatchers.Default.limitedParallelism(2)`.
  - **C. Жизненный цикл GL-памяти (`StarSystemRenderer.kt`, `TextureProvider.kt`, `OtaAssets.kt`):** в `onSurfaceCreated` освобождаются существующие `programs`/`meshCache`/`textureProvider` перед пересозданием; `isReleased` сделан строго терминальным (`needsGlRecreate` вынесен отдельно); `TextureProvider.upload()` освобождает `ids[0]` в `catch`; `OtaAssets` вызывает `bitmap.recycle()` перед очисткой `bridgeBitmaps`.
  - **D. Видимость `◆ AEGS` (`MapLayers.kt`):** метки альянсов зажаты ниже `safeTop + 30.dp` (`minTopY` в `GalaxyBackdropLabel`) с шагом вниз при коллизии у верхнего края, 0 аллокаций в `Canvas`.
  - Проверки: `test --offline --rerun-tasks` — **551 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[V68b-1]` — аудит отображения enum/`Resources` и вёрстка под `fontScale = 1.3f` (без `UNLOCK=`):**
  - **A. Ядро (`core/`):** убраны внутренние `GOFA`-термины из пользовательских текстов; `ShipType`/`AnomalyType`/`MissionType`/`BuildingType`/`CommanderXpSource` выводятся через `displayName`; добавлен `Resources.formatCompact()` (`MTL … · GAS … · CRY …`) и применён в ошибках флота, флагмана, стройки, ремонта, технологий и событий; в текстах ошибок вместо id планеты/заказа — имена и понятные подсказки; `voidCores` → `VC (премиум-валюта)`, `stellarCredits` → `SC (кредиты)`.
  - **B. Доктрины и предупреждение:** `+6%/+7%` в профиле и подписи доктрин в стартовом диалоге считаются динамически из `FactionBonus` (`+8%`); устранено предупреждение компилятора в `BattleReplayHud.kt`; fallback названия исследования в `TechScreen.kt`; вкладка/подпись `РАСА` → `ВИД` в `DevMenuDialog.kt`.
  - **C. Вёрстка `fontScale = 1.3f`:** `ActionDrawerPlanet.kt` (кнопки/строки/ellipsis), `FleetTroopScreen.kt` (статус и причина паузы авто-маршрута), `VisorChipsAndWidgets.kt` (тост), `VisorProfileDialog.kt` (вехи), `GalaxySearchFilter.kt` (вкладки, списки, владелец), `DebugLogOverlay.kt` и `ThermalMonitorOverlay.kt` (шапка и строки телеметрии).
  - Проверки: `test --offline --rerun-tasks` — **551 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 предупреждений в `BattleReplayHud.kt`); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[Гигиена VisorStyle]` — чистая декомпозиция `VisorStyle.kt` (3307 строк) на 8 модулей `com.voidalliances.app.ui` (без `UNLOCK=`):**
  - Корень `VisorStyle.kt` (`VisorColors`, `VisorType`, палитры, `UiThemeMode`, локали, `format*`, формы) + 7 файлов: `VisorSurfacePrimitives.kt`, `VisorHeaderAndText.kt`, `VisorProfileDialog.kt`, `VisorCosmeticDialogs.kt`, `VisorPressAndButtons.kt`, `VisorChipsAndWidgets.kt`, `VisorTabStripAndLocalization.kt`.
  - Логика, тексты, цвета, сигнатуры и публичный API не менялись; `private → internal` только для `formatEchoRatePerHour`, `LocalInsideModalBackdrop`, `LocalVisorModalCompact`, `VisorPressSurface`. Обновлены `repo-map.md` и `PROJECT_STATUS.md`.
  - Проверки: `./gradlew test` — **551 PASSED, 0 FAILED**; `./gradlew -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` чисто; `python3 scripts/check_locks.py` OK.
- **`[Гигиена V66–V67]` — удаление подтверждённо мёртвого UI/кода и синхронизация `repo-map.md` (без `UNLOCK=`):**
  - Удалены 3 файла с нулём внешних вызовов: `AdaptiveHudScaffold.kt`, `hud/HudPreview.kt`, `render/PlanetLighting.kt`; из `repo-map.md` убраны их упоминания.
  - Удалены невызываемые хелперы: `BattleReplayHud.kt` (`defaultLinePoint`, `isAttackerSquad`, `holoUnitPosition`, `bezierPoint`), `ContractsScreen.kt` (`BoxDivider`, `brokerFaction`, `formatResources`), `TechScreen.kt` (`formatTechCost`, `formatTechStock`), `HudChrome.kt` вне `@LOCKED` (`TopButtonPng`, `topButtonSrcRect`, `dockIcon`), `HudChromeBits.kt` (`SystemProtectorateBadge`), `CommanderProfile.kt` (`formatMultiplier`).
  - Проверки: `test --offline --rerun-tasks`, `-p androidApp compileDebugKotlin --offline`, `git diff --check`, `python scripts/check_locks.py` — все пройдены.
## Следующий шаг
- Полевая проверка `V68b-1` + `V68b-2` на Galaxy S23 после сборки APK в GitHub Actions.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
