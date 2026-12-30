# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `8734031` (распил `FleetTroopScreen.kt`, живой QA на Galaxy S23 `0.1.447-8734031` — **GO**) + `V70a-1` (3D-атмосфера/облака на `MEDIUM`/`HIGH`, локальный `warp-out` флотов и автовыход chase-камеры).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V70a-1]` — 3D-атмосфера/облака на `MEDIUM`+, локальный `warp-out` флотов и автовыход chase-камеры (`androidApp/`, `UNLOCK=StarSystemRenderer.kt UNLOCK=Shaders.kt`):**
  - **P1 Облака и Fresnel-ореол (`Shaders.kt`, `StarSystemRenderer.kt`):** в `CLOUD_FRAG` снято двойное умножение premultiplied alpha (`BitmapFactory` RGBA WebP × `GL_SRC_ALPHA`), в `ATMOSPHERE_FRAG` смягчён Fresnel (`pow(..., 2.35)`) и убрано возведение `lightMod` в квадрат; в `StarSystemRenderer.kt` оба слоя включены на `MEDIUM` и `HIGH` (`graphicsQuality >= 1`, экономия GPU на `LOW`), добавлены биом-оттенки атмосферы для нейтральных атмосферных миров и лёгкий дрейфующий облачный слой для `GAS_GIANT` при сохранении явного `GL_BLEND` + `GL_CULL_FACE` из `V67a` (0 `GL_ERROR`, без бирюзовых шаров).
  - **P1 `warp-out` и автовыход chase-камеры (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):** добавлен фиксированный zero-alloc пул `WarpOutSlot` (~1.85 с: разворот от объекта → вспышка `spawnWarpEffect` → продольное вытяжение `lengthStretch` и рывок с ярким факелом/шлейфом) при уходе видимого в системе флота в межзвёздный `RETURNING` (в т.ч. после зачистки аномалии в `VELA X-1`); по завершении `warp-out` или исчезновении отслеживаемой цели chase-камера автоматически плавно возвращается в `CameraGoal.Overview` и уведомляет `StarSystem3DView` (`onReleaseChase` / сброс выбора).
  - **Проверки:** `test --offline --rerun-tasks` — **563 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 новых предупреждений); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[Распил FleetTroopScreen.kt + QA 0.1.447-8734031]` (`8734031`, `androidApp/`, без `UNLOCK=`):**
  - `FleetTroopScreen.kt` декомпозирован на сфокусированные модули без изменения поведения. Живой тест сборки `0.1.447-8734031` на Galaxy S23 подтвердил **GO** (0 крашей, 0 `GL_ERROR`, джеты пульсаров `VELA X-1`/`Cygni-PSR` и чистые текстуры планет в норме); выявленные P1-дефекты 3D-атмосферы и ухода флота закрыты в `V70a-1`.
- **`[V69e]` — локальные связные территории альянсов и clip-safe крылья дока (`faa7646`, `androidApp/`, без `UNLOCK=`):**
  - **P1 Зоны альянсов (`GalaxyMapShared.kt`, `GalaxyMapDerivedData.kt`, `GalaxyMapCanvasBackdrop.kt`, `MapLayers.kt`):** разбиение владений в `remember` на локальные связные компоненты (`HALO`/`CAPSULE`/`CONTOUR`/`CORRIDORS`) без глобальных пузырей; метки `◆ AEGS / VESP / XYLR` с `safeRect` и фолбэком `drawBackdropLabel`. 0 новых аллокаций в `Canvas`.
  - **P1 Крылья дока (`HudChrome.kt`, вне `@LOCKED`):** clip-safe вёрстка внутри трапециевидного `.clip(DOCK_*_WING_SHAPE)` с запасом снизу `>= 5 dp`.
  - **Проверки:** **563 PASSED, 0 FAILED**; `compileDebugKotlin` BUILD SUCCESSFUL; `git diff --check` и `check_locks.py` OK.
- **`[V69d]` — гарантированная видимость `◆ AEGS` и аудит `СТЫЧКИ` (`4769f62`, `androidApp/`, без `UNLOCK=`):**
  - **P1 `◆ AEGS`:** якоря меток альянсов зажаты в `safeRect` с фолбэком на центроид видимых систем; проверена логика `СТЫЧКИ · N`. **563 PASSED, 0 FAILED**; `compileDebugKotlin` BUILD SUCCESSFUL.

## Следующий шаг
- Следующий агент (`V70a-2`): правки HUD и 2D-карты по итогам живого теста `0.1.447-8734031`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
