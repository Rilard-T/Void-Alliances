# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `f81a706` + **патч `V63j`** — закрыты 6 `P2`-дефектов UI/L10n и 2 технические шероховатости в `androidApp/` по итогам QA-прогона `f81a706` (без изменения игровой логики в `core/`): сдвиг и внутренний padding панели `ПОИСК` на `ГАЛАКТИКЕ`, единое форматирование ресурсов (`formatAmount`) в HUD и `БАЗА → ИНФО`, плюрализация раундов и чистая иерархия заголовков в `ОТЧЁТ БОЯ`, компактный футер `НАСТРОЕК`, снятие тавтологии в журнале налёта при `Сканере 0`, разводка подписей планет от маркеров аномалий в `СИСТЕМЕ`, подавление `FileNotFoundException`-спама при первичном `OtaSync` и нижний градиент-индикатор прокрутки в `БАЗА → ФЛОТ`.
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 13`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V63j]` — Полировка UI/L10n и технических шероховатостей по итогам QA `f81a706`:** `MapLayers.kt` (безопасный сдвиг и padding панели `ПОИСК`, разводка подписей планет от ромбов аномалий), `TopTelemetryBar.kt` + `ActionDrawerPlanet.kt` (единый `formatAmount`, компактный футер `СБОРКА ${VERSION_NAME}`, нижний fade-индикатор прокрутки в `БАЗА → ФЛОТ`), `BattleReplayHud.kt` (плюрализация `РАУНД/РАУНДА/РАУНДОВ`, снятие тройного повтора `БОЙ У АНОМАЛИИ`), `EmpireLogDialog.kt` (снятие дубля `УГРОЗА ОБНАРУЖЕНА` при `Сканере 0`), `AssetDataCache.kt` + `OtaAssets.kt` (подавление `FileNotFoundException`-спама при первичном OTA). Проверки: `test --offline --rerun-tasks` (0 FAILED), `compileDebugKotlin --offline` (BUILD SUCCESSFUL), `check_locks.py` OK.
- **`[V63i + DECOMP-P2]` — Проход 2 декомпозиции `VoidAlliancesApp.kt` и патч `V63i` (`623fcfc` / `f81a706`):** вынесены 4 секции (`SystemHudSection.kt`, `BaseHudSection.kt`, `GalaxyHudSection.kt`, `AppActionDrawerHost.kt`) 1-в-1 без смены `BackHandler`/`zIndex`; закрыт P0-слив `VC` в контрактах, P1-рассинхрон камеры `UMBRA REACH`, и пересобран `ota-manifest.json` под 68 WebP-текстур.
- **`[3D-PLANETS-P2]` — Интеграция 22 WebP-планет, облаков и фикс CI (`8bff471`):** заменены 43 PNG в `ota-assets/textures/planets/` на 68 WebP-карт; обновлены `PlanetTextureCatalog.kt`, `AssetDataCache.kt`, `TextureProvider.kt`, `Shaders.kt`, `StarSystemRenderer.kt`, `PlanetRenderer.kt`; исправлен `.github/workflows/build-apk.yml`.

## Следующий шаг
- 3D-проход: облака по биомам, мягкие френелевские атмосферы, контраст `RHEA 2`, корона звезды, `VEGA DRIFT`, `KRIOS 1`, туманности и зоны альянсов `ГАЛАКТИКИ`.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
