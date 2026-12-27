# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `2b4b2ff` + **3D Planets Phase 1–2 & CI Fix** — 22 запечённые планеты (2K `albedo` + 1K `normal` + 1K lossless `mask` WebP) + 2 бесшовные карты облаков в `ota-assets/textures/planets/` (68 файлов, 12.16 МБ), обновлённый шейдер планет с normal mapping, упакованной маской и дрейфующим 3D-слоем облаков, исправленная сборка APK в GitHub Actions (`../gradlew assembleRelease`), `435` unit-тестов `core` и `compileDebugKotlin` зелёные.
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 13`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[3D-PLANETS-P2]` — Интеграция 22 WebP-планет, облаков и фикс CI:** заменены 43 PNG в `ota-assets/textures/planets/` на 68 WebP-карт (Blender Cycles GPU пайплайн `scripts/bake_planets_blender.py` + 3D-просмотрщик `scripts/planet_viewer.html`); обновлены `PlanetTextureCatalog.kt`, `AssetDataCache.kt` (`inScaled = false`, `ARGB_8888` для `normal`/`mask`/`clouds`), `TextureProvider.kt` (анизотропия до `8×`, `CLAMP_TO_EDGE` по `T`), `Shaders.kt` (TBN normal mapping, packed RGB mask, `CLOUD_VERT`/`CLOUD_FRAG`), `StarSystemRenderer.kt` и `PlanetRenderer.kt`; исправлен `.github/workflows/build-apk.yml` (`../gradlew assembleRelease`).
- **`[AUD-07]` — Детерминированные ID событий журнала (`2b4b2ff`):** заменены все 32 вызова `UUID.randomUUID()` в `core/server/` на монотонные счётчики `eventSequence`/`entitySequence`; `435` PASSED.
- **`[AUD-06]` — Гигиена репозитория и документация (`3b46dda`):** ротация `PROJECT_STATUS.md → CHANGELOG.md`, добавлен `docs/GAME_DESIGN.md`, QA-скил в `.agents/skills/void-alliances-qa/SKILL.md`.

## Следующий шаг
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
