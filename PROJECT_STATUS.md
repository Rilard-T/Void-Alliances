# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `8bff471` + **Проход 2 декомпозиции `VoidAlliancesApp.kt` + патч `V63i`** — `VoidAlliancesApp.kt` сокращён с `4127` до `2021` строк (вынесены `SystemHudSection.kt`, `BaseHudSection.kt`, `GalaxyHudSection.kt`, `AppActionDrawerHost.kt`), закрыт слив `VC` на пустых/активных/просроченных контрактах (`Contracts.canSpeedUp` + pre-advance/post-check гарды в `EconomyAndLogisticsHandler.speedUpContractRefresh`) и устранён рассинхрон/рывок камеры `UMBRA REACH` (`SystemCameraController`, `StarSystemRenderer`, `VoidAlliancesApp`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 13`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V63i + DECOMP-P2]` — Проход 2 декомпозиции `VoidAlliancesApp.kt` и патч `V63i`:** вынесены 4 секции (`SystemHudSection.kt`, `BaseHudSection.kt`, `GalaxyHudSection.kt`, `AppActionDrawerHost.kt`) 1-в-1 без смены `BackHandler`/`zIndex`; закрыт P0-слив `VC` в пустых/занятых/открытых контрактах + unit-тесты в `ContractsTest`; закрыт P1-рассинхрон камеры `UMBRA REACH` (живой трекинг орбитальной цели на подлёте, снятие 1-кадрового скачка `pitch`, очистка `followTarget`/`baseExiting` при выходе) + unit-тест в `SystemCameraControllerTest`.
- **`[3D-PLANETS-P2]` — Интеграция 22 WebP-планет, облаков и фикс CI (`8bff471`):** заменены 43 PNG в `ota-assets/textures/planets/` на 68 WebP-карт; обновлены `PlanetTextureCatalog.kt`, `AssetDataCache.kt`, `TextureProvider.kt`, `Shaders.kt`, `StarSystemRenderer.kt`, `PlanetRenderer.kt`; исправлен `.github/workflows/build-apk.yml` (`../gradlew assembleRelease`). *Примечание:* `ota/ota-manifest.json` от `8bff471` ещё ссылается на удалённые PNG (`OtaManifestGeneratedTest`).
- **`[AUD-07]` — Детерминированные ID событий журнала (`2b4b2ff`):** заменены все 32 вызова `UUID.randomUUID()` в `core/server/` на монотонные счётчики `eventSequence`/`entitySequence`.

## Следующий шаг
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
