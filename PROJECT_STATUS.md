# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `0becaa8` (`V66c` `c9d3e28` + скилы) + **`V67a`** (хотфикс P0-краша `GLThread`, бирюзового бага чужих планет при зуме, джетов пульсара, края звезды, нагрева Galaxy S23 и `DEBUG LOG` + «Пауза орбит»).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V67a]` — Хотфикс P0-краша `GLThread`, текстур чужих планет при зуме, пульсара/звезды, нагрева S23 и `DEBUG LOG` (`androidApp/`, `UNLOCK=StarSystemRenderer.kt,Shaders.kt`):**
  - **P0 `GLThread` (`StarSystemRenderer.kt`):** устранён `IllegalArgumentException: Cannot coerce value to an empty range` в `publishLabelProjection` (при близком зуме / у края `sx + maxShiftX < radiusPx + gap` давало `maxX < minX`); добавлен `safeCoerceIn`, проаудированы все `coerceIn(...)` и chase-камера на `NaN`/безопасные границы.
  - **P1 Чужие планеты при зуме (`StarSystemRenderer.kt`, `Shaders.kt`):** в проходе атмосферного ореола (`planet.ownerId != null`) явно включены `GL_BLEND` и `GL_CULL_FACE(GL_BACK)` — без них на планетах без облаков (`VESTA OUTPOST`, `UMBRA REACH`, `RIGEL 3`) при зуме (`axisBlend == 0`) атмосфера рисовалась непрозрачным бирюзовым шаром с зубчатой кромкой; добавлены FP16-защиты `pow`/`normalize`.
  - **P1 Пульсар и край звезды (`Shaders.kt`, `StarSystemRenderer.kt`):** в `PULSAR_JET_FRAG` убрано двойное умножение на `alpha` и усилена читаемость полярных джетов (наклон `6° <= 8°`, `highp`); в `STAR_FRAG` добавлен плавный радиальный спад яркости и альфы кромки (`smoothstep(0.0, 0.20, ndv)`) без жёсткого контура в chase-камере.
  - **P1 Нагрев Galaxy S23 (`StarSystem3DView.kt`, `Shaders.kt`, `StarSystemRenderer.kt`):** реальная пауза `GLSurfaceView.onPause()` при `GALAXY` и тяжёлых модалках с сохранённым EGL-контекстом; честный потолок 60 FPS (`ПЛАВНЫЙ`) / 30 FPS (`ЭКОНОМ`) включая `ACTION_MOVE` свайпы; `uBgDetail` в `SPACE_BG_FRAG` для облегчения GPU на `СРЕДНЕЕ`/`ЭКОНОМ`.
  - **P1 `DEBUG LOG` и «Пауза орбит (3D)» (`DevLog.kt`, `MainActivity.kt`, `DebugLogOverlay.kt`, `DevMenuDialog.kt`, `PlanetLightSettings.kt`):** добавлен `UncaughtExceptionHandler` с записью `last_crash.log`, окно `DEBUG LOG` с `КОПИРОВАТЬ`/`ОЧИСТИТЬ`/`BackHandler` и переключатель `Пауза орбит (3D)` в `DevMenuDialog`.
  - Проверки: `test --offline --rerun-tasks` — **541 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
- **`[V66c]` — Рейдовые пульсары (`Vela X-1`, `Cygni-PSR`) без колонизации и 3D-визуал всех 7 спектральных классов звёзд (`core/` + `androidApp/`, `UNLOCK=StarSystemRenderer.kt,Shaders.kt`):**
  - Пульсары в `core/`: `GalaxyGenerator.kt` переименовал пульсары в `Vela X-1` (`PIRATE_CITADEL`) и `Cygni-PSR` (`PIRATE_FRONTIER`); `Galaxy.kt` и `GameStateSeed.kt` генерируют строго 2–3 выжженных обломка (`CRYSTAL`/`VOLCANIC`/`BARREN`) на широких орбитах без живых биомов/газовых гигантов + стартовые боевые рейдовые аномалии и повышенные веса `PIRATE_AMBUSH`/`DERELICT_CRUISER`/`ASTEROID_CACHE`.
  - Запрет колонизации/захвата: `Planet.isPulsarDebris = false` (сейв-совместимый дефолт), `isColonizable`/`isCapturable` и проверки `starClass == StarClass.PULSAR` в `PlanetBuildingRules`, `FleetAndMissionHandler`, `MissionResolutionResolver`, `BuildingAndQueueHandler`, `CombatOddsRules`, `AiEmpires` отклоняют колонизацию/штурм/стройку с причиной `«Смертельный радиационный фон пульсара — колонизация невозможна»`.
  - UI-карточка (`ActionDrawerPlanet.kt`): для обломков пульсара убраны вкладки колонизации/штурма/застройки; показана компактная карточка `Пульсарный обломок · Колонизация невозможна`, пояснение про радиационный фон и рейдовую зону и быстрая кнопка `К АНОМАЛИИ СЕКТОРА`.
  - 3D-визуал звёзд (`StarSystem3DView.kt`, `StarSystemRenderer.kt`, `Shaders.kt`): `StarVisualProfile.forStarClass(StarClass)` для всех 7 классов (`G/A/K` сохранены; `M` — меньший радиус, багрово-оранжевый градиент и усиленная грануляция/пятна `uGranulation`; `F` — яркая бело-кремовая фотосфера без белого блина при зуме; `PULSAR` — компактное цианово-белое ядро с быстрой пульсацией `uPulseSpeed` и двумя мягкими аддитивными конусами полярных джетов `PULSAR_JET_FRAG` строго вдоль полярной оси с наклоном 6°; `BINARY` — пара контрастных звёзд вокруг барицентра строго внутри внутренней орбиты). Все шейдеры `highp` FP16-безопасны для Adreno/S23, `SPACE_BG_FRAG` не тронут.
  - Тесты и проверки: `PulsarRaidZoneTest` (+2 теста), обновлены `Galaxy24GeneratorTest` и `MechanicsTest`; `test --offline --rerun-tasks` — **541 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.

## Следующий шаг
- `V67b`: правки карты Галактики (`MapLayers.kt`), карточек планет (`ActionDrawerPlanet.kt`) и полевая проверка `V67a` на Galaxy S23.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
