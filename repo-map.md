# Void Alliances: Starlight — Repository Map

## Обзор
- Два Gradle-модуля: `core` (серверная часть и модели) и `androidApp` (Android-клиент, Compose, GlSurfaceView-рендеринг планет/систем).
- Контракты: `ServerTransport` / `GameServer` / `LocalAuthoritativeServer`. Не разрывать.
- Модели помечены `@Serializable` с безопасными дефолтами.

## buildGradle и корневые файлы
- `build.gradle.kts` (modules core + androidApp), `settings.gradle.kts`, `gradle.properties`, `local.properties`, `androidApp/build.gradle.kts`, `androidApp/settings.gradle.kts` — сборка/зависимости/плагины.
- `PROJECT_STATUS.md` — дневник задач/статус (обновлять после больших правок).
- `OtaManifest.json`, `androidApp/ui/visor/...` — UI-стейл-ресурсы (не код ядра).

## core — модели (model)
- `GameState.kt` — корень состояния: планеты, флоты, аномалии, отчёты, события империи, казна, профиль игрока, кулдауны, временные метки. Поле `lastPassiveEventAt` — кулдаун пассивного спавна, `lastPirateRaidAt` — кулдаун пиратских налётов.
- `Planet.kt` — планета: владелец, HQ уровень, гарнизон, орбита, ресурсы, стационарный флот, сканер, слоты, `stationedFleet` (Map<ShipType,Int>).
- `Fleet.kt` — флот, миссии; добавили `FleetMission.targetName` (название аномалии после удаления).
- `EmpireEvent.kt` — журнал событий империи; `EmpireEventKind` с `PIRATE_RAID` (`НАЛЁТ ПИРАТОВ`).
- `Resources.kt` — MTL/GAS/CRY, `Resources()` с дефолтами.
- `Ship.kt` — типы кораблей, статы, классы (халл), ангары, грузоподьём, численность.
- `Troop.kt` — типы десанта, веса, загрузка.
- `Building.kt`, `Cosmetic.kt`, `Aliance.kt`, `Faction.kt`, `SpyReport.kt`, `Production.kt`, `PlayerProfile.kt` — вспомогательные модели.
- `OrbitalMotion.kt`, `StarSystem.kt` — системы, орбиты, расстояния.
- `GameException.kt` — доменные исключения.
- `BalanceConfig.kt`, `ServerRuntimeConfig.kt`, `GameStateSeed.kt` — баланс/настройки/seed.

## core — сервер (server)
- `GameServer.kt` — контракт сервера.
- `LocalGameServer.kt`, `LocalAuthoritativeServer.kt` — локальный авторитативный сервер, immutable-style мутации через `mutate`.
- `GameProtocol.kt` — команды/протокол.
- Команды запуска/возврата флотов, построек, найма, разведки, захвата, отмены миссий, смены косметики, пиратских налётов (`pirateRaid` и алиасы).
- `maybePirateRaid` в `advance` — периодический пиратский налёт на колонию игрока.

## core — транспорт (transport)
- `ServerTransport.kt` — абстрактный транспорт (initializeProfile, resetSession, pirateRaid и т.д.).
- `LocalServerTransport.kt`, `RemoteServerTransport.kt` — реализации.
- `LocalServerTransport.initializeProfile` теперь делегирует сервер; `resetSession` сохраняет seed.

## core — сеть (net)
- `GameApiService.kt` — публичные методы API: `initializeProfile`, `resetSession`, `pirateRaid` и т.д.

## core — боевая механика (combat)
- `CombatEngine.kt`, `CombatTypes.kt` — расчёт боя, фаз, флагманы, порядок.
- `BattleModels.kt`, `BattleVisualEvent.kt`, `BattleSandbox.kt` — модели/визуальные события/песочница.
- Тесты в `CombatEngineTest.kt`, `GalaxyAndBattleTest.kt` и др.

## core — экономика (economy)
- `Economy.kt` — дистанции, время полёта, разведка, перемещение, ограничения.
- `BuildingEffects.kt` — локальные эффекты построек.
- `CommanderProfile.kt`, `DropStepper.kt`, `EventSpawnRules.kt` — профиль, степпер десанта, правила спавна событий.

## core — OTA (ota)
- `OtaStartup.kt`, `OtaManifest.kt`, `OtaAssetCache.kt`, `Sha256.kt` — обновление, кэш, хеши.

## core — тесты
- `MechanicsTest.kt`, `StarlightMechanicsTest.kt`, `LocalAuthoritativeServerTest.kt`, `LocalGameServerTest.kt`, `ProfileSessionFixTest.kt`, `CombatEngineTest.kt`, `GalaxyAndBattleTest.kt` и т.д.
- Тесты старта/сброса профиля: `ProfileSessionFixTest`.

## androidApp — UI (ui)
- `VoidAlliancesApp.kt` — главный экран: навигация по системам, планета, отдалённые планеты, аномалии, журнал событий, HUD правый верхний угол, `TopTelemetryBar`.
- `ActionDrawer.kt` — экран вылета: выбор источника миссии, композиция флота, десант, груз; `RemotePlanetActionContent`, `AnomalyActionContent`.
- `ActiveOperationsHud.kt` — карточки активных операций с `targetName`.
- `Planet3DView.kt`, `StarSystem3DView.kt`, `MapLayers.kt`, `LeftOrbitalArc.kt`, `VisorStyle.kt`, `BattleReplayHud.kt`, `DebugLogOverlay.kt`, `DevMenuDialog.kt`, `OtaLoadingOverlay.kt` — вспомогательные экраны/рендер/перегрузки.

## androidApp — рендеринг (render)
- `StarSystemRenderer.kt`, `PlanetRenderer.kt`, `PlanetLightSettings.kt`, `PlanetLighting.kt`, `SceneLayout.kt`, `Shaders.kt`, `GlProgram.kt`, `MaterialProvider.kt`, `MeshProvider.kt`, `ObjMesh.kt`, `PlanetTextureCatalog.kt`, `PlanetLightSettings.kt`, `ShipAssets.kt`, `TextureProvider.kt`, `AssetDataCache.kt` — OpenGL-ресурсы планет/кораблей/сцены.

## androidApp — OTA на клиенте
- `OtaAssets.kt`, `OtaDownloader.kt` — скачивание/кэш OTA.

## androidApp — точка входа
- `MainActivity.kt`, `AndroidManifest.xml`.

## Инструменты (предоставляются средой)
- `.tools/jdk-17.0.13+11`, `.tools/gradle-8.10.2`, `.tools/android-sdk`. Использовать `JAVA_HOME`/`ANDROID_HOME` и путь к Gradle при запуске `gradle`.

## Типичные задачи для агента
- Фичи в `core/server` (команды, боевые/экономические расчёты, события) и `androidApp/ui` (HUD, экран миссий, логику выбора источника).
- Тесты: добавлять/обновлять в `src/test/...` и проверять `gradle clean test --offline` + `gradle -p androidApp clean assembleDebug --offline` (зеленые перед коммитом).
- Коммитить изменения, не ломая контракты и обратную совместимость `@Serializable`.

## Важные примечания
- Не резать `.kt` на `.chunks`.
- Не ломать `ServerTransport` / `GameServer` / `LocalAuthoritativeServer`.
- Сохранять совместимость `@Serializable` с дефолтами при изменении моделей.
- Обновлять `PROJECT_STATUS.md` после каждой большой задачи/пакета правок.
