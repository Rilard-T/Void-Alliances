# Void Alliances: Starlight — Repository Map

> Канонические архитектурные инварианты и правила работы — [`AGENTS.md`](AGENTS.md). Краткий вводный контекст и приоритеты — [`ForAgents.md`](ForAgents.md).

## Обзор
- Два Gradle-модуля: `core` (чистая игровая логика, модели, экономика, технологии, контракты, сервер и транспорт) и `androidApp` (Android-клиент на Jetpack Compose, тактический 2D/голографический HUD в `sensorLandscape` и 3D-рендеринг планет, звёзд и кораблей без 3D-боя и кокпитов).
- Канонические фракции: **Aegis Union** (`AEGIS`), **Vespera Pact** (`VESPERA`), **Xylar Hive** (`XYLAR`).
- Экономика и рамки: ресурсы строго `MTL`, `GAS`, `CRY` и премиум-валюта `VC` (без `PWR` и без условий победы / финала партии); хранение ресурсов на локальных складах конкретных планет.
- Контракты: `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` / `GameApiService` — не разрывать.
- Все поля `@Serializable` моделей обязаны иметь безопасные дефолты для обратной совместимости сейвов.

## Корневые файлы и сборка
- `build.gradle.kts` (модули `core` + `androidApp`), `settings.gradle.kts`, `androidApp/build.gradle.kts`, `androidApp/gradle.properties`, `androidApp/settings.gradle.kts`, `gradlew` / `gradlew.bat` (Gradle `8.10.2`) — сборка, зависимости и плагины.
- `PROJECT_STATUS.md` — компактный срез текущего состояния (`<= 75` строк и `<= 10 240` байт); полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
- `docs/GAME_DESIGN.md` — каноническая сводка реализованных игровых правил из `core/` (экономика, фракции, флагманы, логистика, бой/защита, контракты, технологии, ускорения).
- `.agents/skills/` — проектные скилы (`starlight-core-rules`, `starlight-compose-hud`, `starlight-verify-and-push`, `starlight-gl-adreno-3d`, `starlight-surgical-edit`, `starlight-repo-hygiene`, `void-alliances-qa`, `ponytail`); артефакты QA-прогонов складываются в `qa_runs/` (в `.gitignore`).
- `ota/ota-manifest.json`, `androidApp/src/main/res/drawable-nodpi/`, `androidApp/NINE_SLICE_INSETS.txt` — UI-стейл-ресурсы и OTA-манифест.

## core — модели (model)
- `GameState.kt` — корень состояния: планеты, флоты, аномалии, отчёты, события империи, казна (`VC`), дерево технологий, контракты, профиль игрока, кулдауны, временные метки (`lastPassiveEventAt`, `lastPirateRaidAt`), гиперсеть (`hyperlanes`), версия схемы сейва (`saveSchemaVersion`, `CURRENT_SAVE_SCHEMA_VERSION = 2`), `lastAiEmpireTickAt`, `aiWorldStartedAt`, `aiSkirmishes`, `lastAiPlayerRaidAt`.
- `AiSkirmish.kt` — активные локальные стычки ИИ-альянсов (`AiSkirmish`, `AiSkirmishKind`: `RELAY_CONTEST`, `PIRATE_RAID`, `BORDER_RAID`).
- `Planet.kt` — планета: владелец, уровень HQ, гарнизон, орбита, размер (`PlanetSize` 5/6/8 слотов), биом и ресурсный профиль (`BiomeYield`: сбалансированный, металл, газ, кристаллы; `GAS_GIANT` — 0 MTL/CRY и сильный GAS), локальный склад ресурсов (`MTL`, `GAS`, `CRY`), сканер, слоты, `stationedFleet` (`Map<ShipType, Int>`).
- `Fleet.kt`, `Flagship.kt` — флот, миссии (`FleetMission.targetName`), мобильный флагман/авианосец и его тиры (`MK1 -> MK2 -> MK3`).
- `EmpireEvent.kt` — журнал событий империи; `EmpireEventKind` (включая `PIRATE_RAID` / `НАЛЁТ ПИРАТОВ`).
- `Resources.kt` — строго `MTL`, `GAS`, `CRY` (`Resources()` с безопасными дефолтами; без `PWR`). Премиум-валюта — `VC` (в `GameState` / `PlayerProfile`).
- `Ship.kt` — типы кораблей, статы, классы корпуса (`ShipClass.CARRIER`, `ShipClass.CARGO` исключён из боевого строя), ангары, грузоподъёмность, численность.
- `Troop.kt` — типы десанта, веса, загрузка (перевозка только на `ShipClass.CARRIER`).
- `Building.kt`, `Cosmetic.kt`, `Alliance.kt`, `Faction.kt`, `SpyReport.kt`, `PlanetIntelReport.kt` (`PlanetIntelReport`, `ScoutFreshness`, `resolvePlanetIntelView` — GOFA-разведка с меткой свежести), `Production.kt`, `PlayerProfile.kt` (`commanderXp`, `claimedCommanderMilestones`), `DailyContracts.kt` — модели построек, косметики **только планет и звёзд** (без косметики кораблей), альянсов, фракций, разведки, производства (`summarizeShipyardQueue`, `summarizeBarracksQueue` / `BarracksQueueGroup`), профиля и ежедневных контрактов (`DailyTaskKind`, `DailyTask`, `DailyContractBoard`).
- `CargoRoutes.kt` — `CargoAutoRoute` с двусторонним грузом `returnCargo`, резервом `reservePercent` (0..50% от вместимости склада) и признаками паузы.
- `OrbitalMotion.kt`, `StarSystem.kt`, `OrbitalDefenseNetwork.kt`, `WarpJumpWindow.kt` — системы (`starClass`, `gridCode`, `checkpoint`), статичные орбиты, расстояния, сеть орбитальных платформ (`MAX_PLATFORMS = 6`), единая константа варп-окна (`WarpJumpWindow.LEG_FRACTION`).
- `Galaxy.kt` — `StarClass` (Вариант A: `G`, `A`, `K`, `M`, `F`, `PULSAR`, `BINARY`), `HyperCheckpoint` (`WARP_RELAY`, `PIRATE_CITADEL`), `Hyperlane`, `GalaxyRules` (биомы/аномалии по классу звезды), `GalaxyGraph` (связность, достижимость, бонус варп-реле) и `AllianceRules` (пираты вне альянсов).
- `GameException.kt` — доменные исключения.
- `balance/BalanceConfig.kt`, `server/ServerRuntimeConfig.kt`, `server/GameStateSeed.kt` — баланс (потолки уровней `LevelRules`, лимиты `FlagshipRules`, стратегические тайминги перелётов и процедур 120–300 с), настройки и детерминированный `seed` 24-системной Галактики со смешанными ИИ-альянсами и пиратским фронтиром.

## core — прогрессия Командира (progression)
- `progression/CommanderProgression.kt` (`src/main/kotlin/com/voidalliances/core/progression/CommanderProgression.kt`) — Уровень Командира 1..20+ (кривая XP, титулы, `CommanderXpSource`, вехи `CommanderMilestone` с наградами `MTL/GAS/CRY` на столицу), лимиты колоний/Флагманов/автомаршрутов, анти-P2W-инвариант `VC_SPEEDUP_XP_BONUS = 0`.

## core — технологии и контракты (tech, contracts)
- `com.voidalliances.core.tech.TechTree.kt` (`src/main/kotlin/com/voidalliances/core/tech/TechTree.kt`) — дерево технологий: `Technology`, `TechTreeState`, `TechEffect`, требования/стоимость/пререквизиты, исследование, завершение, эффекты, совместимость старых сейвов.
- `com.voidalliances.core.contracts` (`src/main/kotlin/com/voidalliances/core/contracts/Contracts.kt`) — детерминированные от `seed` NPC-контракты: генерация/обновление доски, принятие, прогресс, завершение и награды (`MTL`, `GAS`, `CRY`, `VC`), масштабируемые от часового дохода империи (`hourlyIncome`) с инвариантом `NpcContract.isEconomicallyProfitable()`; без условий победы, с безопасными `@Serializable`-дефолтами.

## core — сервер (server)
- `GameServer.kt` — контракт сервера; `GameStateSeed.kt`, `GalaxyGenerator.kt` (24 системы, гиперсеть, чокпоинты, кластеры альянсов), `ServerRuntimeConfig.kt` — стартовый сид и конфиг рантайма.
- `alliance/AiEmpires.kt`, `alliance/AiWorldOps.kt` — детерминированная симуляция живых ИИ-альянсов (`AiEmpireExpansion.tick`/`settleOffline`, 30-мин пульс, фазы и тиры баз `FRONTIER`/`STRONGHOLD`/`CAPITAL`, анти-снежный ком, стычки `AiSkirmish`, напряжённость границ `aiBorderTension`, честные AI-налёты, `===` на не-пульсовых тиках).
- `LocalGameServer.kt` — протокольная обёртка (`GameProtocol.kt`: команды запуска/возврата флотов, постройки, найм, разведка, захват, отмена миссий, скины планет/звёзд, `pirateRaid`).
- `LocalAuthoritativeServer.kt` — тонкий фасад `GameApiService` (~600 строк): владеет `Mutex`, `StateFlow`, `lastRealNow`, `timeScale`, `mutate(...)` и делегирует команды доменным обработчикам.
- `ServerContext.kt`, `ServerStateHelpers.kt`, `ServerPersistence.kt` — тонкий мост в доменные обработчики, чистые state-хелперы (`chargeCores`, `payPlanetCost`, `ownedBerth`, `battleSeed`, `rookieShieldActive`, `buildAnomaly`, `transportCompletedDetail`) и JSON-персистентность/миграции (`loadOrSeed`, `persist`, `clientState`).
- Доменные обработчики (`core/server/`): `AdminQaHandler.kt`, `ProfileAndAllianceHandler.kt`, `BuildingAndQueueHandler.kt`, `EconomyAndLogisticsHandler.kt`, `FleetAndMissionHandler.kt`, `CombatAndRaidHandler.kt`.
- Детерминированный движок тика (`core/server/`): `ServerTickResolver.kt` (`advance`, `advancePlanet`, `completeProduction`, пассивные события, `applyOfflineSummary`, `alignClockAfterOffline` после 24ч-капа оффлайна) и `MissionResolutionResolver.kt` (фазы `IN_TRANSIT`/`ARRIVED`/`RETURNING`, `DEPLOY`, `COLONIZE`, `SPY`, `TRANSPORT`, аномалии, цитадели и PvP-штурм).

## core — транспорт и сеть (transport, net)
- `ServerTransport.kt`, `LocalServerTransport.kt`, `RemoteServerTransport.kt` — транспортный слой (`initializeProfile`, `resetSession` с сохранением `seed`, `pirateRaid` и др.).
- `GameApiService.kt` — публичные методы API.

## core — боевая механика, экономика, налёты и офлайн (combat, economy, fleet, raid, offline)
- `CombatEngine.kt`, `CombatTypes.kt`, `BattleModels.kt`, `BattleVisualEvent.kt` — детерминированный от `seed` расчёт боя, фаз, флагманов, порядок и просмотр тактического 2D/голографического реплея из отчёта (`report.toReplay()`).
- `fleet/CargoRoutes.kt` — `CargoRouteOps`: двусторонние рейсы `A ↔ B` с обратным грузом, резервом склада (`capacityReserve`/`loadReturnFor`), безопасным авторазворотом (`PAUSE_TARGET_CAPTURED`) и лимитом от Уровня Командира.
- `combat/CombatOddsRules.kt` — чистый детерминированный калькулятор шансов боя до вылета: `CombatOddsEstimate`, `CombatOddsVerdict` (`ПРЕВОСХОДСТВО`..`КРИТИЧЕСКИЙ РИСК`), `estimateSpaceBattle`, `estimateAnomalyBattle`, `estimatePlanetAssault` (турели, гарнизон, фракции, технологии, газовый гигант без десанта).
- `Economy.kt`, `DailyContracts.kt` (масштаб наград от дохода империи), `model/Production.kt` (`ShipyardQueueGroup`, `summarizeShipyardQueue`), `BuildingEffects.kt`, `CommanderProfile.kt`, `DropStepper.kt`, `EventSpawnRules.kt`, `PlanetRatingRules.kt` (5-звёздочная оценка богатства `MTL/GAS/CRY` и согласованная биомная эффективность фракции: `Оптимальный` `+X%`, `Нейтральный` около 0%, `Сложный` `-X%`), `PlanetBuildingRules.kt` (единые правила слотов 5/6/8 на твёрдых мирах, уникальности зданий и лимита шахт; газовый гигант по GOFA-модели неколонизируем/незахватываем, без слотов и построек), `BusyQueueInterceptRules.kt` (предвалидация перехвата занятой очереди строительства с ценой `SpeedupRules`, лимитами/уникальностью и защитой `VC`), `fleet/FleetLoadout.kt` — экономика локальных складов планет (строго `MTL`, `GAS`, `CRY` и премиум-валюта `VC`; без `PWR` и без условий победы), детерминированные ежедневные контракты (`DailyContracts`), дистанции и стратегические тайминги полётов/миссий, эффекты построек и порогов сканера, профиль, пошаговый набор/нормализация состава и десанта (`FleetLoadout.normalize`, `FleetLoadout.planForMission`, `TransportRunTimings`), спавн и Keep-Out Rings санитизация событий (`AnomalyKeepOutRings`).
- `raid/ActiveRaid.kt`, `raid/RaidIntel.kt`, `raid/RaidResolver.kt`, `raid/RookieShield.kt`, `offline/OfflineProgress.kt` — детерминированные пиратские налёты, ступенчатая разведка (`RaidIntelTier`), щит новичка (`RookieShield`) и офлайн-прогресс по чанкам.

## core — пролог (tutorial)
- `com.voidalliances.core.tutorial.Prologue.kt` — необязательные подсказки-шаги (`PrologueStep`, `PrologueProgress`).
- `com.voidalliances.core.tutorial.PrologueTracker.kt` — детерминированный трекер 7 шагов с наградами (`PrologueTracker.status` / `stepDone`), правила в `balance/BalanceConfig.kt` (`PrologueRules`), забранные шаги в `PlayerProfile.claimedPrologueSteps`.

## core — OTA и тесты (ota, test)
- `OtaStartup.kt`, `OtaManifest.kt`, `OtaAssetCache.kt`, `Sha256.kt` — обновление, кэш и хеши.
- Тесты в `src/test/kotlin/com/voidalliances/core/`: `progression/CommanderProgressionTest.kt`, `progression/TacticalReconIntelTest.kt`, `progression/BidirectionalAutoRouteTest.kt`, `server/MechanicsTest.kt`, `server/StarlightMechanicsTest.kt`, `server/LocalAuthoritativeServerTest.kt`, `server/BuildingQueueGuardTest.kt`, `server/LocalGameServerTest.kt`, `fleet/FleetLoadoutTest.kt`, `server/ProfileSessionFixTest.kt`, `combat/CombatEngineTest.kt`, `combat/CombatOddsRulesTest.kt`, `server/GalaxyAndBattleTest.kt`, `balance/SpeedupRulesTest.kt`, `tech/TechTreeTest.kt`, `contracts/ContractsTest.kt`, `economy/DailyContractsTest.kt`, `economy/PlanetRatingRulesTest.kt`, `economy/PlanetBuildingRulesTest.kt`, `economy/FlightTimersTest.kt`, `economy/BusyQueueInterceptRulesTest.kt`, `economy/AnomalyKeepOutRingsTest.kt`, `economy/GasGiantGofaRulesTest.kt`, `server/Galaxy24GeneratorTest.kt`, `server/PulsarRaidZoneTest.kt`, `alliance/AiAlliancesAndPiratesTest.kt`, `alliance/AiWorldSimulationV69Test.kt`, `alliance/AiPlayerFairnessV69Test.kt`, `alliance/AiOfflineSettlementV69Test.kt`, `serialization/SaveSchemaResetTest.kt`, `raid/RaidIntelTest.kt`, `offline/OfflineProgressTest.kt` и др.

## androidApp — UI (ui)
- `VoidAlliancesApp.kt` — главный экран: навигация по системам и планетам, альянс/чат, журнал событий, окно косметики планет и звёзд (`CosmeticScreen`), HUD, `TopTelemetryBar`.
- `ActionDrawer.kt` — шторка/окно вылета и действий: контейнер панели `ActionDrawer`, демо-планета и `@Preview` ключевых состояний.
- `ActionDrawerBuildingSlots.kt` — слот базы: пустой слот, постройки, апгрейд, верфь, казарма, орбитальная оборона, ремонт и снос (`SlotActionContent`).
- `ActionDrawerPlanet.kt` — корень карточки планеты: `drawerCardRadius`, `PlanetActionContent` (шапка, алерт налёта, быстрые действия) и `BasePlanetTab` (`ПОСТРОЙКИ` / `ФЛОТ` / `ИНФО`).
- `PlanetActionDetails.kt` — секции своей колонии: склад/добыча, варп-маяк, целостность и массовый ремонт, орбитальный флот.
- `RemotePlanetActionContent.kt` — публичная `RemotePlanetActionContent`: производные флоты/флагманы, состояние черновика вылета (`selectedOriginId`, `selectedShips`, `selectedTroops`, `cargo*`, `tabIndex`, `bodyScroll`), порядок `remember`/`LaunchedEffect`, нормализация десанта/флагмана, `eta`/`spyEta`.
- `RemotePlanetTargetInfo.kt` — производные цели (`intelView`, `underProtectorate`, газовый гигант/пульсар) и шапка цели со стрелками `< / >`.
- `RemotePlanetFleetSections.kt` — секции флота: `RemoteDeadEndActions`, `RemoteOriginChips`, `RemoteFlagshipSection`, `RemoteTroopsSection`.
- `RemotePlanetCombatSections.kt` — боевые секции: `triggerQuickScout`, `RemoteTacticalIntelCard`, `RemoteStrikeSection`, `RemoteSpySection`, `remotePlanetBlockReason`.
- `RemotePlanetTransportFooter.kt` — транспорт/переброска (`RemoteTransportSection`, `RemoteDeploySection`) и закреплённый низ карточки с вердиктом боя (`RemoteFooterBar`).
- `PlanetBaseSplitPanel.kt` — оболочка Split-панели `БАЗА`: табы, ветки `FLEET`/`INFO`, скролл-затухание.
- `PlanetBaseHeaderAndSlotDetail.kt` — шапка `БАЗЫ`, карточка выбранного слота (`PlanetBaseSlotDetail`) и `SlotStickyUpgrade`.
- `BaseSlotRow.kt` — строка слота колонии (`BaseSlotRow`).
- `BaseSlotChrome.kt` — скошенные табы `BasePlanetChamferTabs` и `@Preview` Split-экрана БАЗЫ.
- `ActionDrawerFleet.kt` — орбитальный флот и вылет: `StationedFleetFocusContent`, `MissionFocusContent`, выбор кораблей (`FleetShipSelectorRow`, `shipStatReadouts`) и шаг груза (`CargoStepperRow`).
- `ActionDrawerObjects.kt` — объекты межзвёздья: аномалии (`AnomalyActionContent`) и пиратские цитадели (`CitadelActionContent`), а также `PlanetRatingBlock` (звёзды `MTL/GAS/CRY` + биомная эффективность) и `BusyQueueConfirmOverlay` (диалог перехвата занятой очереди стройки).
- `ActionDrawerComponents.kt` — общие мелкие части панели: `PlanetStock` и `shortName`.
- `FleetTroopScreen.kt` — корень экрана «Флот и десант» (публичная точка входа `FleetTroopScreen`, вкладки `FleetTab` и оркестрация); модули: `FleetTroopShared.kt` (общие data-классы, диалог переименования `FlagshipRenameDialog`, форматтеры, `shipRoleBadge` и превью), `FleetFlagshipsTab.kt` (сводка/стройка/полёт флагманов, роль и аура, блоки ремонта и апгрейда), `FleetFlagshipCard.kt` (карточка флагмана `FlagshipEntryCard`), `FleetTroopExchange.kt` (эскорт/ангар, обмен десантом, `FleetStepperRow`, гарнизон без флагмана), `FleetTransportTab.kt` (рабочая панель вкладки «Транспорт»), `FleetTransportSections.kt` (ползунок и строка груза, карточка рейса в пути, секции прямого/обратного груза и резерва, закреплённый футер), `FleetAutoRoutes.kt` (авто-маршруты `A → B` / `A ↔ B`, активные рейсы и строки груза).
- `TechScreen.kt` — панель «ТЕХНОЛОГИИ» (исследования из `com.voidalliances.core.tech.TechTree.kt`, требования, стоимость, прогресс).
- `ContractsScreen.kt` — панель «КОНТРАКТЫ» (NPC-контракты из `com.voidalliances.core.contracts`, принятие, прогресс, награды, адаптация под `sensorLandscape` при `1.3×`).
- `ActiveOperationsHud.kt` — список активных операций (`ACTIVE OPS` с `targetName`).
- `VisorStyle.kt` — дизайн-система Starlight HUD, разбитая на 8 модулей: корень (`VisorColors`, `VisorType`, палитры фракций, `UiThemeMode`, локали, `format*`, `rankFor`, `ruPlural`, `shortLabel`, `TacticalChamferShape`, `VisorCapsuleShape`, `VisorTrapezoidShape`), `VisorSurfacePrimitives.kt` (`VisorCapsule`, `NineSliceImage`, `VisorPanel`, `VisorModalSurface`, `VisorModalBackdrop`), `VisorHeaderAndText.kt` (`VisorModalHeader`, `VisorText`, `VisorButton`, `PlayerAvatar`, `VisorBadge`, `VisorStatReadout`, `VisorCoordsPill`), `VisorProfileDialog.kt`, `VisorCosmeticDialogs.kt`, `VisorPressAndButtons.kt` (`VisorPressSurface`, `VisorPressableBox`, кнопки), `VisorChipsAndWidgets.kt` (`VisorChip`, `VisorTab`, `VisorToast`, `VisorFleetWidget`), `VisorTabStripAndLocalization.kt` (`VisorTabStrip`, `localizeAllianceText`).
- `PrologueDialog.kt` — модальный трекер опционального 7-шагового пролога (`zIndex(40f)`, `Visor*`-примитивы, сбор наград).
- `StarSystem3DView.kt` (единая сцена `СИСТЕМА`/`БАЗА` с `basePlanetId`, `baseProjection` и frame pacing 60/30/15 FPS), `GalaxyMapAtmosphere.kt` (объёмный рукав туманности, звёздное поле, предвычисленные кисти `StarClass` и органические мембраны карты Галактики), `GalaxyZoomLod.kt` (3-уровневый Zoom-LOD `MACRO`/`SECTOR`/`TACTICAL`, `GalaxyLabelCollider` на `FloatArray`, спектральные профили `StarClass`, маркеры чокпоинтов `WARP_RELAY`/`PIRATE_CITADEL`, палитра 3 смешанных ИИ-альянсов и `resolveGalaxyCompassCenterSafePx`), `GalaxyAutoRouteOverlay.kt` (анимированный слой односторонних `A → B`, двусторонних `A ↔ B` и паузных автомаршрутов `CargoAutoRoute`), `GalaxySearchFilter.kt` (панель навигации и поиска по Галактике с фильтр-чипами `ВСЕ · МОИ · АЛЬЯНСЫ · ПИРАТЫ · УЗЛЫ · ГАЗ`), `MapLayers.kt` (корень: хелперы `GameState`, `GalaxyMapActions`, оркестрация `GalaxyMapLayer`, буферы кадра), `GalaxyMapShared.kt` (общие data-классы, константы, `drawSpectralStar`, `galaxyPanLimits`, `resolveGalaxyCompassCenterPx`, `StarfieldBackdrop`), `PlanetBaseScreen.kt` (`PlanetBaseScreen`), `SystemOverlays.kt` (`BaseSlotsRegistryDialog`, `SystemAnomalyLayer`), `SystemMapLayer.kt` / `SystemMapLabels.kt` (карта системы и её подписи), `GalaxyMapDerivedData.kt` (remember-производные, телеметрия, `aiSkirmishRoutes`), `GalaxyMapCamera.kt` (проекция, клампы, камера, маршруты/поиск/колонии), `GalaxyMapInputAndLabels.kt` (жесты pan/pinch/tap, `isScreenPointVisible`, `drawLabel`, `drawBackdropLabel`), `GalaxyMapCanvasBackdrop.kt` (Canvas-секции 0–6), `GalaxyMapCanvasEntities.kt` (Canvas-секции 7–12, включая `7a` стычек ИИ), `GalaxyMapOverlay.kt` (компас, панель навигации, демо-телеметрия FPS), `LeftOrbitalArc.kt`, `EmpireOverviewDialog.kt`, `AllianceChatModal.kt`, `BattleReplayHud.kt` (корень: вкладки `ReplayTab`, `BattleReplayHud` и `RecordTab`, `ReplayTransport`), `BattleReplayShared.kt` (общие константы/цвета голограммы, `ForceBalance`, `SectorCondition`, расширения `BattleReport`, форматирование и границы раундов), `BattleReplayHoloScene.kt` (`HoloUnit`/`HoloFormationGroup`/`HoloShipInstance`/`HoloVolley`, детерминированные `buildHoloFormation`/`buildHoloVolleys`/`buildHoloUnits`, `drawHoloShipGlyph`), `BattleReplayHoloCanvas.kt` (`HoloReplayCanvas`, `drawOrbitalHolo`, `drawDestroyFlare`), `BattleReplayReport.kt` (`ReportTab`, `EchelonWell`, `BuildingIntegrityRow`, `LossesWell`, `drawGroundHolo`), `BattleReplayOutcome.kt` (`BattleReplayScreen`, `BattleSummaryDialog`, превью), `DebugLogOverlay.kt`, `ThermalMonitorOverlay.kt` (переключаемый в `DEV MENU` «Термо / FPS монитор» с нулевым оверхедом в выключенном состоянии), `DevMenuDialog.kt` — слои карты, 3D-представления планет/систем/кораблей, сводка колоний «Империя», 2D/голографический реплей боя, отладка и OTA.

## androidApp — рендеринг, OTA и точка входа (render, ota, app)
- `StarSystemRenderer.kt` (обзор системы + режим камеры `PLANET_BASE` с `baseBlend`, `StarVisualProfile` и публикацией слотов), `PlanetLightSettings.kt`, `SceneLayout.kt`, `Shaders.kt`, `GlProgram.kt`, `MaterialProvider.kt`, `MeshProvider.kt`, `ObjMesh.kt`, `PlanetTextureCatalog.kt`, `TextureProvider.kt`, `AssetDataCache.kt` — рендеринг планет, звёздных систем, атмосфер/колец/корон и визуальных эффектов.
- `OtaAssets.kt`, `OtaDownloader.kt` — загрузка и кэширование OTA-ресурсов (быстрый hot-patch).
- `OtaUpdater.kt` — полное OTA приложения: `version.json` из rolling release, `versionCode`/`SHA-256`, прогресс APK и установка через `FileProvider`.
- `androidApp/src/main/res/xml/file_paths.xml` — виртуальный путь `ota_update/` для `FileProvider`.
- `MainActivity.kt`, `AndroidManifest.xml` — точка входа приложения.

## Инструменты ассетов и OTA (tools, ota-assets)
- `tools/bake_planets.py` — headless Blender (`bpy`) скрипт запекания 16 текстур планет в бесшовные `1024×512` PNG + генерация карт `*_specular.png` и ночных `*_emissive.png` (включая редкие бирюзово-изумрудные разломы/кратеры для `XYLAR`).
- `tools/generate_ota_manifest.py` — генератор `ota/ota-manifest.json` и SHA-256 по `ota-assets/`.
- `ota-assets/textures/planets/` — запечённые карты планет (`1024×512` PNG) для OTA-доставки без раздувания APK.

## Инструменты окружения и сборка
- Локальный тулчейн (в `.gitignore`, не хранится в репозитории): `local.properties`, `.tools/jdk-17.0.13+11`, `.tools/gradle-8.10.2`, `.tools/android-sdk`. При запуске проверок задавать `JAVA_HOME`, `ANDROID_HOME` и путь к Gradle.
- Локально запускаются **только** две обязательные оффлайн-проверки перед коммитом/пушем:
  - `gradle clean test --offline`
  - `gradle -p androidApp compileDebugKotlin --offline`
- Локальный запуск `assembleDebug` **строго запрещён** — сборка debug- и release-APK выполняется строго в GitHub Actions.

## Жёсткие инварианты
- **3D-модели:** сохраняются 3D-модели планет, звёзд и кораблей; **строго запрещены** 3D-рендер боя и кокпиты (бой только в тактическом 2D/голографическом формате).
- **Косметика:** применяется **только к планетам и звёздам** в отдельном окне (`CosmeticScreen`), без косметики кораблей.
- **Ресурсы и рамки:** в игре только `MTL`, `GAS`, `CRY` и премиум-валюта `VC` — без `PWR` и без условий победы / финала партии; хранение ресурсов на локальных складах конкретных планет.
- **Детерминизм и структура:** никаких `Math.random()` в симуляции (только детерминизм от `seed`); не дробить `.kt`-файлы на `.chunks`; не разрывать контракты `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` / `GameApiService`; все поля `@Serializable` моделей только с безопасными дефолтами.
- **Сборка:** локальный запуск `assembleDebug` **запрещён** (APK собираются строго в GitHub Actions).
- **Документация:** синхронизировать изменения с [`AGENTS.md`](AGENTS.md) и [`ForAgents.md`](ForAgents.md), обновлять `PROJECT_STATUS.md` после крупных изменений.