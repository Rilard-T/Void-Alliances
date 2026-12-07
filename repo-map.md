# Void Alliances: Starlight — Repository Map

## Обзор
- Два Gradle-модуля: `core` (игровая логика, модели и серверная часть) и `androidApp` (Android-клиент, Compose, 2D-карта/орбиты и рендеринг планет/систем).
- Канонические фракции: **Aegis Union**, **Vespera Pact**, **Kryos Dominion**.
- Контракты: `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` — не разрывать.
- Модели помечены `@Serializable` с безопасными дефолтами для обратной совместимости.

## Корневые файлы и сборка
- `build.gradle.kts` (модули `core` + `androidApp`), `settings.gradle.kts`, `gradle.properties`, `local.properties`, `androidApp/build.gradle.kts`, `androidApp/settings.gradle.kts` — сборка, зависимости и плагины.
- `PROJECT_STATUS.md` — дневник задач и текущий статус (обновлять после крупных правок).
- `OtaManifest.json`, `androidApp/ui/visor/...` — UI-стейл-ресурсы и OTA-манифест.

## core — модели (model)
- `GameState.kt` — корень состояния: планеты, флоты, аномалии, отчёты, события империи, казна, профиль игрока, кулдауны, временные метки (`lastPassiveEventAt`, `lastPirateRaidAt`).
- `Planet.kt` — планета: владелец, уровень HQ, гарнизон, орбита, ресурсы, сканер, слоты, `stationedFleet` (`Map<ShipType, Int>`).
- `Fleet.kt` — флот, миссии, `FleetMission.targetName`.
- `EmpireEvent.kt` — журнал событий империи; `EmpireEventKind` (включая `PIRATE_RAID` / `НАЛЁТ ПИРАТОВ`).
- `Resources.kt` — `MTL` / `GAS` / `CRY`, `Resources()` с дефолтами.
- `Ship.kt` — типы кораблей, статы, классы корпуса, ангары, грузоподъёмность, численность.
- `Troop.kt` — типы десанта, веса, загрузка.
- `Building.kt`, `Cosmetic.kt`, `Aliance.kt`, `Faction.kt`, `SpyReport.kt`, `Production.kt`, `PlayerProfile.kt` — модели построек, скинов планет/звёзд, альянсов, фракций, разведки, производства и профиля.
- `OrbitalMotion.kt`, `StarSystem.kt` — системы, орбиты, расстояния.
- `GameException.kt` — доменные исключения.
- `BalanceConfig.kt`, `ServerRuntimeConfig.kt`, `GameStateSeed.kt` — баланс (включая стратегические тайминги перелётов и процедур 120–300 с), настройки и детерминированный `seed`.

## core — технологии (tech)
- `tech/TechTree.kt` — дерево технологий: `Technology`, `TechTreeState`, `TechEffect`, требования/стоимость/пререквизиты, исследование, завершение, эффекты, совместимость старых сейвов.

## core — сервер (server)
- `GameServer.kt` — контракт сервера.
- `LocalGameServer.kt`, `LocalAuthoritativeServer.kt` — локальный авторитативный сервер, immutable-мутации через `mutate`.
- `GameProtocol.kt` — команды и протокол (запуск/возврат флотов, постройки, найм, разведка, захват, отмена миссий, смена скинов планет/звёзд, `pirateRaid` и алиасы, `maybePirateRaid` в `advance`).

## core — транспорт и сеть (transport, net)
- `ServerTransport.kt`, `LocalServerTransport.kt`, `RemoteServerTransport.kt` — транспортный слой (`initializeProfile`, `resetSession` с сохранением `seed`, `pirateRaid` и др.).
- `GameApiService.kt` — публичные методы API.

## core — боевая механика и экономика (combat, economy)
- `CombatEngine.kt`, `CombatTypes.kt`, `BattleModels.kt`, `BattleVisualEvent.kt` — расчёт боя, фаз, флагманов, порядок и просмотр реплея из отчёта (`report.toReplay()`).
- `Economy.kt`, `BuildingEffects.kt`, `CommanderProfile.kt`, `DropStepper.kt`, `FleetLoadout.kt`, `EventSpawnRules.kt` — дистанции и стратегические тайминги полётов/миссий, эффекты построек, профиль, пошаговый набор/нормализация состава и десанта (`FleetLoadout.normalize`, `FleetLoadout.planForMission`), спавн событий.

## core — OTA и тесты (ota, test)
- `OtaStartup.kt`, `OtaManifest.kt`, `OtaAssetCache.kt`, `Sha256.kt` — обновление, кэш и хеши.
- Тесты в `src/test/...`: `MechanicsTest.kt`, `StarlightMechanicsTest.kt`, `LocalAuthoritativeServerTest.kt`, `LocalGameServerTest.kt`, `FleetLoadoutTest.kt`, `ProfileSessionFixTest.kt`, `CombatEngineTest.kt`, `GalaxyAndBattleTest.kt` и др.

## androidApp — UI (ui)
- `VoidAlliancesApp.kt` — главный экран: навигация по системам и планетам, альянс/чат, журнал событий, HUD, `TopTelemetryBar`.
- `ActionDrawer.kt` — шторка/окно вылета и действий: выбор планеты-источника, состав флота, десант, груз, связка с планом загрузки (`RemotePlanetActionContent`, `AnomalyActionContent`).
- `FleetTroopScreen.kt` — экран «Флот и десант» (план загрузки кораблей и десанта для планеты).
- `TechScreen.kt` — панель «ТЕХНОЛОГИИ» (исследования, требования, стоимость, прогресс).
- `ActiveOperationsHud.kt` — список активных операций (`ACTIVE OPS` с `targetName`).
- `Planet3DView.kt`, `StarSystem3DView.kt`, `MapLayers.kt`, `LeftOrbitalArc.kt`, `VisorStyle.kt`, `BattleReplayHud.kt`, `DebugLogOverlay.kt`, `DevMenuDialog.kt`, `OtaLoadingOverlay.kt` — слои карты, экраны реплея, отладки и OTA.

## androidApp — рендеринг, OTA и точка входа (render, ota, app)
- `StarSystemRenderer.kt`, `PlanetRenderer.kt`, `PlanetLightSettings.kt`, `PlanetLighting.kt`, `SceneLayout.kt`, `Shaders.kt`, `GlProgram.kt`, `MaterialProvider.kt`, `MeshProvider.kt`, `ObjMesh.kt`, `PlanetTextureCatalog.kt`, `TextureProvider.kt`, `AssetDataCache.kt` — рендеринг планет, звёздных систем, атмосфер/колец/корон и визуальных эффектов.
- `OtaAssets.kt`, `OtaDownloader.kt` — загрузка и кэширование OTA-ресурсов.
- `MainActivity.kt`, `AndroidManifest.xml` — точка входа приложения.

## Инструменты окружения
- `.tools/jdk-17.0.13+11`, `.tools/gradle-8.10.2`, `.tools/android-sdk`. При запуске сборки/тестов задавать `JAVA_HOME`, `ANDROID_HOME` и путь к Gradle.
- Обязательные проверки перед коммитом/пушем: `gradle clean test --offline` и `gradle -p androidApp clean assembleDebug --offline`.

## Жёсткие инварианты
- Не дробить `.kt`-файлы на `.chunks`.
- Не возвращать 3D-рендер боя и кокпиты; в профиле использовать скины планет и звёзд вместо косметики кораблей.
- Сохранять детерминизм по `seed`, контракты `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` и совместимость `@Serializable`.
- Обновлять `PROJECT_STATUS.md` после крупных изменений.