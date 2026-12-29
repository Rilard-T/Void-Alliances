# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `bb0bfc8` (`V65f`) + **`V65h-1`** (фикс 3D-фона `SPACE_BG_FRAG` на Adreno FP16, полосы `X=50%`, двойного отскока `[X]`, вспышки звезды/соседних планет на входе в БАЗУ, 1-кадрового пробоя 3D на ГАЛАКТИКЕ и пересвета звезды при близком зуме; синхронный атомарный автосейв `onPause`/`onStop` + ключевых мутаций; видимость `ИМПЕРИИ` на БАЗЕ и в карточках; фикс `+5ч` часов в `ОПЕРАЦИЯХ`). Ранее: `de7c125` (`V65d-1`), `037ae14` (`V65e`), `bb0b89e` (`V65d-2`), `1612c9b` (`V65c`), `7de090f` (`V65b`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V65h-1]` — Срочный фикс 3D-регрессий S23/Adreno, автосейва, `ИМПЕРИИ` на БАЗЕ и часов `+5ч` (`androidApp/`, 11 файлов, `UNLOCK=StarSystemRenderer.kt UNLOCK=Shaders.kt`, `core/` не тронут):**
  - 3D-фон `SPACE_BG_FRAG` (`Shaders.kt`, `StarSystemRenderer.kt`, `GlProgram.kt`): переведён с `mediump` на `highp` (на Adreno FP16 `uTime > 65504` уходил в `Inf` -> `sin(Inf) = NaN` и обнулял весь фон), `uTime` ограничен `3600 с`, добавлен `clamp(color, 0.0, 1.0)` и логирование `glGetShaderInfoLog`/`glGetProgramInfoLog` в `DevLog.error`.
  - 3D и навигация (`StarSystemRenderer.kt`, `Shaders.kt`, `StarSystem3DView.kt`, `VoidAlliancesApp.kt`): убрана ось вращения `drawBeam` при `baseIdx >= 0 || baseBlend > 0.02f` (источник вертикальной пунктирной полосы `X = 50%`); добавлен токен `approachRequestId` + гард `baseLeaving` и блок тапов на `planetDepartureActive` (устранён двойной отскок по `[X]`); `BASE_STAR_FADE_END = 0.38f` + раннее скрытие соседних планет (`baseBlend > 0.25f` / `pendingBaseSnap`) убрали вспышку звезды на `XYLAR 1` и чужих сфер на входе в БАЗУ; `surfaceHidden = scale == MapScale.GALAXY` (`View.INVISIBLE`) исключил однокадровый пробой 3D-слоя поверх ГАЛАКТИКИ; добавлены угловой кап короны (`starCamDist * 0.32f`), затухание при близком зуме и shoulder-rolloff в `STAR_FRAG`/`GLOW_FRAG` (убран белый «блин» звезды).
  - Автосейв (`MainActivity.kt`): сервер и `storageFile` вынесены на уровень `Activity`; добавлены синхронный `flushSaveSync()` (`getPlayerState` с таймаутом + атомарная запись `.tmp` + `fd.sync()` + rename) в `onPause()`/`onStop()`/`onDestroy()` и независимый `saveScope`-коллектор на изменения флотов и `battleReports`.
  - HUD и часы (`BaseHudSection.kt`, `SystemHudSection.kt`, `GalaxyHudSection.kt`, `AppActionDrawerHost.kt`, `ActiveOperationsHud.kt`): `hideRightWing = false` + нижний зазор панелей над доком вернули кнопку `ИМПЕРИЯ` на БАЗЕ и в карточках; `ActiveOperationsHud.kt` форматирует `Готово в HH:mm` от локального `System.currentTimeMillis()`, убрав сдвиг `+5ч`.
  - Проверки: `test --offline --rerun-tasks` (**504 PASSED, 0 FAILED**), `compileDebugKotlin --offline` (BUILD SUCCESSFUL), `git diff --check` чисто, `check_locks.py` OK.
- **`[V65f]` — Финальная полировка волны V65 (`bb0bfc8`, `androidApp/`, 6 файлов, `UNLOCK=StarSystemRenderer.kt UNLOCK=Shaders.kt`, `core/` не тронут):**
  - 3D-звезда и корона (`StarSystemRenderer.kt`, `Shaders.kt`, `StarSystem3DView.kt`): детерминированный `StarVisualProfile.forSystem(systemId, worldSeed, isHome)` синхронизирован с картой Галактики (`SOL` -> `CLASS_G_SOL`, `VEGA DRIFT` -> `CLASS_A_BLUE`, `KEPLER REACH`/`ORION SPUR` -> `CLASS_K_ORANGE`); исправлен транспонированный базис камеры (`viewMatrix[0,4,8]` / `[1,5,9]`) в `drawGlowBillboard`/варпе/голо-маркерах; смягчён пылевой провал в `SPACE_BG_FRAG`.
  - Плавный отлёт по `[X]` (`StarSystem3DView.kt`, `StarSystemRenderer.kt`), фиксированный слот `1.5.dp` в нижнем доке (`HudChrome.kt`, вне `@LOCKED`), аудит текстурной памяти (`AssetDataCache.kt` 16 МБ, `TextureProvider.kt` LRU `MAX_PLANET_TEXTURES = 30`).
  - Проверки: `test --offline --rerun-tasks` (**504 PASSED, 0 FAILED**), `compileDebugKotlin --offline` (BUILD SUCCESSFUL), `git diff --check` чисто, `check_locks.py` OK.
## Следующий шаг
- `V66`: спектральные классы звёзд (`StarVisualProfile` уже готов в `StarSystemRenderer.kt`) и полевая проверка `V65b` на S23 (тепловыделение, облака/отражения, масштаб `SABLE 4`/`BELLONA 2`, плавность камеры, корона и туманность).
- `V65d`: масштабный рефакторинг плотности/вёрстки экранов и визуальная приёмка `V65c` (газовые гиганты, биомы, лимиты) на устройстве или эмуляторе.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
