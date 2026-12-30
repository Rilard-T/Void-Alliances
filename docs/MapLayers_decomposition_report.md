# Отчёт: декомпозиция `MapLayers.kt` → 12 модулей

## 1. Ветка и коммит

- **Ветка:** `freebuff/a4268f9c78dc2cb285e1300e`
- **Коммит разреза:** `61fea25272eb45ec8698075af69a0385ff42407d` — `refactor(ui): split MapLayers.kt into focused zero-alloc modules`
- **База:** свежий `origin/main` + `c0155f1` (фикс `◆ AEGS` `V68b-2`, оверлей стычек `V69b`, `ДЕМО 300 СИСТЕМ`)

## 2. Созданные файлы (`androidApp/src/main/kotlin/com/voidalliances/app/ui/`)

| Файл | Строк | Назначение |
|---|---:|---|
| `MapLayers.kt` | 671 | Корень: хелперы `GameState`, `GalaxyMapActions`, оркестрация `GalaxyMapLayer`, владение буферами кадра |
| `GalaxyMapShared.kt` | 677 | Общие data-классы, константы, `galaxySectorLabel`, `galaxyHomeDirectionDeg`, `isRealFactionPlanet`, `isOnScreen`, `drawSpectralStar`, `galaxyPanLimits`, `resolveGalaxyCompassCenterPx`, `missionTag`, `slotCategoryColor`, `StarfieldBackdrop` |
| `PlanetBaseScreen.kt` | 569 | `PlanetBaseScreen` целиком |
| `SystemOverlays.kt` | 433 | `BaseSlotsRegistryDialog`, `BaseSlotRegistryRow`, preview, `SystemAnomalyLayer` |
| `SystemMapLayer.kt` | 222 | Карта системы без блока подписей |
| `SystemMapLabels.kt` | 760 | Подписи планет/флотов, коллайдер, безопасная зона над доком |
| `GalaxyMapDerivedData.kt` | 492 | `remember`-производные: bounds, индексы, гиперсеть, альянсы, телеметрия, `aiSkirmishRoutes`, `aiSkirmishDashStroke`, кэш атмосферы |
| `GalaxyMapCamera.kt` | 449 | `galaxySafeRect`, `clampGalaxyPan`, `projectPoint`/`projectSystem`, маршруты/поиск/колонии, `centerOnSystem`, `LaunchedEffect` камеры |
| `GalaxyMapInputAndLabels.kt` | 334 | Pointer-обработчик pan/pinch/tap, `isScreenPointVisible`, `drawLabel`, `drawBackdropLabel` |
| `GalaxyMapCanvasBackdrop.kt` | 643 | Canvas-секции `0, 1, 2, 4, 4b, 5, 6` |
| `GalaxyMapCanvasEntities.kt` | 780 | Canvas-секции `7, 7a, 7b, 8, 8b (в цикле 8), 8c, 9, 10, 11, 12` |
| `GalaxyMapOverlay.kt` | 390 | Компас, панель навигации, демо-телеметрия FPS |

Всего: 12 файлов в пакете `com.voidalliances.app.ui`, 6420 строк.

## 3. Инварианты

- **0 новых аллокаций в `Canvas`:** все Canvas-секции вынесены как `internal fun DrawScope.drawGalaxySection...(...)` с явными non-default параметрами. Все переиспользуемые буферы (`sysScreenX`, `sysScreenY`, `systemMembraneShapes`, `allianceMembraneShapes`, `reusableLabelCollider`, `reusableBackdropLabels`, `reusableZonePath`, `reusableArcPath`, `reusableShapePath`, `compassArrowPath`, `atmosphereCache`, `textMeasurer`, `aiSkirmishDashStroke`) передаются по ссылке. Новые списки/мапы/`filter`/`map`, новые `Path`/`Brush`/`PathEffect`/`Stroke` и trailing-лямбды на границе вызова не добавлены.
- **Порядок слоёв:** в `MapLayers.kt` строго сохранён порядок `0 → 1 → 2 → 4 → 4b → 5 → 6 → 7 → 7a → 7b → 8 → 8c → 9 → 10 → 11 → 12` (секция `8b` осталась внутри цикла секции `8`; `7a` — стычки ИИ из `V69b`).
- **`◆ AEGS` (`V68b-2`):** `GalaxyBackdropLabel.minTopY` сохранён; `drawBackdropLabel` использует `effectiveMinTop = maxOf(safeTop, label.minTopY)`, поэтому подписи альянсов остаются ниже верхней HUD-полосы.
- **`ДЕМО 300 СИСТЕМ`:** `demoFpsState`, `GalaxyMapDemoOverlay` и строка `ДЕМО ... · FPS ... · ВИДНО ...` сохранены.
- Публичные сигнатуры `PlanetBaseScreen`, `BaseSlotsRegistryDialog`, `SystemMapLayer`, `SystemAnomalyLayer`, `GalaxyMapLayer`, `StarfieldBackdrop`, `GalaxyMapActions` не изменены.

## 4. Символы `private → internal`

- `GalaxyMapShared.kt`: `GalaxySystemTelemetry`, `GalaxyAllianceZone`, `GalaxyMissionRoute`, `GalaxyAiSkirmishRoute`, `GalaxyBackdropLabel`, `GALAXY_MIN_SCALE`, `GALAXY_MAX_SCALE`, `GALAXY_DEMO_MAX_SCALE`, `GALAXY_CLUSTER_PAD`, `GALAXY_SAFE_TOP_DP`, `GALAXY_SAFE_BOTTOM_DP`, `GALAXY_SAFE_SIDE_DP`, `GALAXY_OUTER_STARS`, `Offset.isOnScreen`, `drawSpectralStar`, `galaxyPanLimits`, `missionTag`, `slotCategoryColor`.
- Новые общие хелперы/точки входа между модулями: `galaxySectorLabel`, `galaxyHomeDirectionDeg`, `isRealFactionPlanet`, `resolveGalaxyCompassCenterPx` (уже `internal`), а также `GalaxyMapDerivedData`, `GalaxyMapRouteSearchData`, `galaxySafeRect`, `clampGalaxyPan`, `galaxyProjectPoint`, `projectPoint`, `projectSystem`, `galaxySafeCenter`, `targetPanForSystem`, `centerOnSystem`, `GalaxyCameraEffects`, `rememberGalaxyMapRouteSearchData`, `rememberGalaxyMapDerivedData`, `galaxyMapPointerHandler`, `isScreenPointVisible`, `drawLabel`, `drawBackdropLabel`, все `drawGalaxySection*`.

## 5. Проверки

| Проверка | Результат |
|---|---|
| `./gradlew test` | **BUILD SUCCESSFUL**, `563 PASSED, 0 FAILED` |
| `./gradlew -p androidApp compileDebugKotlin --offline` | **BUILD SUCCESSFUL** |
| `git diff --check` | **OK** (пусто) |
| `python3 scripts/check_locks.py` (без `UNLOCK=`) | **OK: regression locks passed (13 changed file(s) checked against HEAD~1)** |
| UTF-8 / BOM / `U+FFFD` | Все 12 `.kt`: **UTF-8 без BOM, `U+FFFD` отсутствует** |

Проверки Gradle запускались с локальным тулчейном (`JAVA_HOME=/tmp/tools/jdk`, `ANDROID_HOME=/tmp/tools/sdk`), `assembleDebug` не запускался. Визуальная проверка UI не выполнялась (изменение чисто структурное).
