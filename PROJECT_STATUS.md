# PROJECT_STATUS.md — Void Alliances: Starlight

История прежних проходов вынесена в [docs/HISTORY.md](docs/HISTORY.md). Здесь только актуальное состояние, один блок текущего прохода и открытый бэклог.

## Текущий проход: единый визуальный стандарт HUD и экранов (по 5 макетам Figma)

- main @ `c7dc512` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; все инварианты сохранены: 3D-модели планет/звёзд/кораблей на карте, косметика только планет и звёзд, статичные орбиты и сигналы, варп на границе системы с 3D-маяком, плавный скролл в шторках и модалках, `DEV`-меню с `БАЛАНС`, закрытие `ПРОЛОГ`, крупный зум планет слева в `SYSTEM`, ИИ-участники/заявки/дипломатия альянса, локальные склады `СКЛАД ПЛАНЕТЫ`, `RaidResolver` + `RookieShield`, точечный/массовый ремонт `repairBuilding` / `repairAllBuildings`, контракты `core` без изменений и без дробления `.kt` на `.chunks`; 3D-бой и кокпиты не добавлялись; локальная сборка APK не запускалась).
- **Сквозной каркас HUD и примитивы (`VisorIcons.kt`, `HudLayoutSpec.kt`, `VisorStyle.kt`, `TopTelemetryBar.kt`, `LeftOrbitalArc.kt`, `AdaptiveHudScaffold.kt`, `ActiveOperationsHud.kt`, `VoidAlliancesApp.kt`):**
  - В `VisorIcons` добавлены векторные иконки `Settings` и `WarpGate`; в `HudLayoutSpec` — `compactTopBar`, `ownPlanetDrawerFraction` и суженная правая колонка под перенесённые действия; в `VisorStyle` — скошенная плашка координат `VisorCoordsPill` и единая полоса вкладок `VisorTabStrip`.
  - `TopTelemetryBar` оформлен в скошенной рамке `TacticalChamferShape(6.dp)` с профилем/эмблемой фракции, сгруппированным локальным складом планеты (`MTL/GAS/CRY/VC`, `tnum`), действиями (`АЛЬЯНС` с `+N` заявок, `ЖУРНАЛ` со счётчиком/тревогой, `1X..60X`, `DEV`, настройки) и `safeDrawingPadding()` в `sensorLandscape`.
  - В `ActiveOperationsHud` кнопка `OPS · N` приведена к скошенному чипу с индикатором активности, а выпадающий список ограничен гибкой высотой через `weight(1f, fill = false)`. Строка `ПРОЛОГ` в `VoidAlliancesApp` оформлена в том же стиле с бейджем и крупной кнопкой закрытия `×` (`34.dp × 26.dp`).
  - В `LeftOrbitalArc` и `AdaptiveHudScaffold`: нижний переключатель `GALAXY | SYSTEM | BASE` переведён на `VisorTabStrip`, выпадающий список колоний `<ПЛАНЕТА> · HQ N ▾` доступен для любой колонии (с меткой `!` при повреждениях, density-offset и скроллом), добавлены `VisorCoordsPill` (`GX/GY` в `GALAXY`, `XY` в `SYSTEM`) и кнопки `ФЛОТ И ДЕСАНТ` / `LOG`.
- **Карта галактики, система и правая шторка (`MapLayers.kt`, `StarSystemRenderer.kt`, `StarSystem3DView.kt`, `ActionDrawer.kt`):**
  - В `GalaxyMapLayer`: динамическое нормирование области координат, тактическая координатная сетка, детерминированный граф гиперлиний (MST + ближайшие соседи) с градиентами фракций, цветовые узлы систем, плашки названий с пометкой `OWN`, передача живых координат `GX/GY` и плавный пан/зум по всему экрану.
  - В `StarSystemRenderer` / `StarSystem3DView` / `SystemMapLayer`: стартовая дистанция обзора `12.0f`, тонкий пунктирный периметр границы системы (`SYSTEM_EDGE_RADIUS`), постоянный 3D-маяк и интерактивный маркер `WARP EXIT` к ближайшей системе (`primaryWarpExitTarget`), цветовая дифференциация и ретикул планет, бейдж `! 50%` на повреждённых своих колониях.
  - В `ActionDrawer`: опциональная закреплённая шапка (`headerTitle`/`headerBadge`/`headerIcon`) для компактной шторки своей планеты справа в `SYSTEM` (`widthFraction = ownPlanetDrawerFraction`), структурированные карточки статуса повреждений + `РЕМОНТ ВСЕХ`, локального склада/добычи, флота и гарнизона.
- **Альянс, база и 2D-схема секторов боя (`AllianceChatModal.kt`, `MapLayers.kt`, `BattleReplayHud.kt`):**
  - В `AllianceCompactModal`: единый фракционный акцент панели, `VisorTabStrip` (`ЧАТ`/`СОСТАВ`/`ДИПЛОМАТИЯ`), бейдж `ИИ` в сообщениях, заголовок численности в `СОСТАВ` с заявками `ПРИНЯТЬ`/`ОТКЛОНИТЬ`, акцентные полосы статусов в `ДИПЛОМАТИЯ`, эмблемы альянсов при поиске и `.imePadding()`.
  - В `PlanetBaseScreen`: компактные тактические теги построек с иконками и `! 50%` при повреждении, выноска выбранного слота в `VisorPanel` с угловой линией.
  - В `BattleReplayHud` / `BattleSummaryDialog`: 2D-голограмма `HOLO-TABLE // 2D-СХЕМА СЕКТОРОВ` (`GroundSectorsDiagram`) + колонка тактической сводки потерь и бейдж `! 50%` повреждения при захвате (строго 2D Compose/Canvas, без 3D-боя и кокпитов).
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 217 тестов (26 наборов), 0 падений, 0 пропущено.
- UI-модуль: `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; визуальная проверка всех 5 экранов на реальном устройстве в `sensorLandscape` не проводилась.

## Проход: исправление жестов/скролла, DEV-меню, зума планет, пролога и дипломатии альянса (завершён)

- main @ `d240754` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; все инварианты сохранены: 3D-модели планет/звёзд/кораблей на карте, статичные орбиты и сигналы, варп на границе, переключение «ИСТОЧНИК ВЫЛЕТА», степперы `−`/`+`, компактная кнопка `OPS · N`, выпадающий список своих планет, локальные склады `payPlanetCost`, доставка груза и первый `HQ`, `RaidResolver` + `RookieShield` с тумблером в профиле, множители биомов, ремонт при захвате, 9-шаговый `Prologue`, компактный чат с `.safeDrawingPadding().imePadding()`; 3D-бой и кокпиты не добавлялись; локальная сборка APK не запускалась).
- **Прокрутка и клики в модалках + `DEV`-меню (`VisorStyle.kt`, `DebugLogOverlay.kt`, `TopTelemetryBar.kt`, `FleetTroopScreen.kt`, `BattleReplayHud.kt`, `OtaLoadingOverlay.kt`, `VoidAlliancesApp.kt`, `LeftOrbitalArc.kt`, `ActionDrawer.kt`, `DevMenuDialog.kt`, `LocalServerTransport.kt`):**
  - В `VisorPanel(consumeClicks = true)` убран вызов `change.consume()` на `PointerEventPass.Final` (он перехватывал события сверху вниз до `verticalScroll`, `LazyColumn` и `VisorButton`); добавлен общий `VisorModalBackdrop`, который выносит `detectTapGestures { onDismiss() }` на sibling-подложку позади `VisorPanel`, чтобы скролл и тапы внутри окон не закрывали модалку и не блокировались.
  - В `DebugLogOverlay` автоскролл вниз срабатывает при открытии и только когда список уже у нижней границы. В `LocalServerTransport` дописано явное делегирование методов `GameApiService` (`markPrologueStep`, `dismissPrologue`, `scanForEvent`, `applyBalance`, `resetBalance`, `exportBalance`, `loadFlagship`, `unloadFlagship`, `saveFleetPreset`, `deleteFleetPreset`, `launchFleets`), ранее уходивших в no-op дефолты интерфейса.
  - В `DevMenuDialog` переведены кнопки на реальные команды/статусы (фидбек `Accepted`/`Rejected` + запись в `DevLog`), исправлена вкладка `БАЛАНС` (переключатели множителя добычи `x1`/`x2`/`x5`, сброс и экспорт в лог) и закреплена шапка со статусом вне скролла.
- **Усиление зума планет в `SYSTEM` (`StarSystemRenderer.kt`):** `FOCUS_ZOOM_DISTANCE` уменьшена с `5.4f` до `1.45f` (`MIN_ZOOM_DISTANCE = 1.15f`), добавлено плавное боковое смещение камеры (`FOCUS_SCREEN_SHIFT_NDC = 0.40f` через `focusBlend`), чтобы выбранная планета читалась крупно в левой части экрана рядом с компактной шторкой управления.
- **Закрытие строки `ПРОЛОГ` (`VoidAlliancesApp.kt`, `LocalServerTransport.kt`):** устранена потеря вызова `dismissPrologue()` в `LocalServerTransport`, увеличен хитбокс кнопки `×` (`32.dp × 26.dp`), добавлен барьер кликов на самой плашке и локальное немедленное скрытие до прихода снимка.
- **Альянс, ИИ-союзники и вкладка `ДИПЛОМАТИЯ` (`AllianceAi.kt`, `GameStateSeed.kt`, `LocalAuthoritativeServer.kt`, `AllianceChatModal.kt`):**
  - При создании альянса игрока (и при загрузке старого дискового сейва с 1 участником) `AllianceAi.bootstrapPlayerAlliance` детерминированно по `worldSeed` добавляет 2 ИИ-союзников, 2 стартовые реплики в чат и 1 входящую заявку; в `GameStateSeed` добавлен 3-й ИИ-альянс (`[KRYO] Kryos Vanguard`).
  - Изменение дипломатии (`setAllianceDiplomacy`) добавляет в чат альянса детерминированный отклик ИИ-союзника (`AllianceAi.diplomacyAckMessage`).
  - Вкладка `ДИПЛОМАТИЯ` в `AllianceCompactModal` переработана: сводка статусов (`СОЮЗ`/`НЕЙТР`/`ВРАГ`), раздел `АЛЬЯНСЫ СЕКТОРА` и `КОМАНДИРЫ СЕКТОРА`, кнопки статуса для лидера/офицера и быстрые запросы в чат для рядовых участников; во вкладке `СОСТАВ` ИИ-союзники помечены как `· ИИ`.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 217 тестов (26 наборов), 0 падений, 0 пропущено (добавлены `PrologueTest.transportPropagatesMarkAndDismissPrologue` и `AllianceAiTest.createAllianceBootstrapsAiAlliesChatApplicationAndDiplomacyAck`).
- UI-модуль: `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; визуальная проверка на реальном устройстве в `sensorLandscape` (прокрутка всех окон, `DEV`-кнопки, зум планеты в `SYSTEM`, закрытие `ПРОЛОГ` и вкладка `ДИПЛОМАТИЯ`) не проводилась.

## Проход: входящие заявки в альянс игрока (завершён)

- main @ `e04cfff` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; инварианты сохранены: `AllianceAi` (генерация заявок, автопринятие ИИ-лидером, антиспам-чат, сведённая `supporting`), 9-шаговый `Prologue`, компактный чат с `.safeDrawingPadding().imePadding()`, статичные орбиты и сигналы, варп на границе, локальные склады, `RaidResolver` + `RookieShield`, ремонт при захвате, 3D-модели планет/звёзд/кораблей на карте; 3D-бой и кокпиты не добавлялись; локальная сборка APK не запускалась).
- **Решения лидера по заявкам (`core/alliance/AllianceApplications.kt`):** чистые функции `accept` / `reject` (+ `isExpired`, `remainingMs`, `canDecide`, `hasRoom`) возвращают `AllianceApplicationResult.Done(state)` или `Refused(AllianceApplicationRefusal)` с понятной причиной (`NO_ALLIANCE`, `NOT_LEADER`, `NOT_FOUND`, `EXPIRED`, `ALREADY_MEMBER`, `ALLIANCE_FULL`). Принятие добавляет кандидата в `members` (роль `MEMBER`, `ai`/фракция из заявки), удаляет заявку и пишет `EmpireEventKind.ALLIANCE_MEMBER_JOINED`; отклонение только удаляет заявку. Лимит — `BalanceConfig.allianceAi.maxMembers`, срок — та же граница `applicationExpireMs`, что и в `AllianceAi.tick`.
- **Контракты:** `GameApiService.acceptAllianceApplication` / `rejectAllianceApplication` (дефолт — `getPlayerState()`), команды протокола `AcceptAllianceApplicationCommand` / `RejectAllianceApplicationCommand`, диспетчер `LocalGameServer`, `LocalServerTransport`, `RemoteServerTransport`; в `LocalAuthoritativeServer` — два тонких метода через `mutate`.
- **UI (`AllianceChatModal.kt`, `VoidAlliancesApp.kt`):** во вкладке `СОСТАВ` — секция `ЗАЯВКИ НА ВСТУПЛЕНИЕ` (эмблема фракции `VisorIcons`, ник, фракция, остаток времени), бейдж `СОСТАВ +N` на вкладке; лидер видит `ПРИНЯТЬ` (блокируется с подсказкой при заполненном составе/истёкшей заявке) и `ОТКЛОНИТЬ`, рядовой участник — только список со статусом `ОЖИДАЕТ`. Вёрстка осталась в скролле компактного окна.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 215 тестов PASSED (0 FAILED); новый `AllianceApplicationsTest` (6: принятие лидером, отклонение, лимит `maxMembers`, несуществующая/просроченная заявка, не-лидер/посторонний, сквозной вызов через `LocalServerTransport` → `LocalGameServer` → `LocalAuthoritativeServer`).
- UI-модуль: `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; визуальная проверка на устройстве не проводилась (секцию заявок во вкладке `СОСТАВ` нужно открыть глазами).

## Проход: ИИ-участники альянсов и пролог-обучение (завершён)

- коммит прохода — `147b9f5`; main @ `64b9306` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; статичные орбиты и сигналы, локальные склады `payPlanetCost`, доставка груза и первый `HQ`, `RaidResolver` + `RookieShield` с тумблером в профиле, множители биомов и массовый ремонт, `ВЕРНУТЬ`, `±1`/`MAX`/флагман в `FleetTroopScreen`, 3D-модели планет/звёзд/кораблей сохранены; 3D-бой и кокпиты не добавлялись; локальная сборка APK не запускалась).
- **ИИ-участники альянсов (`core/alliance/AllianceAi.kt`, `model/Alliance.kt`, `balance/BalanceConfig.kt`, `server/GameStateSeed.kt`, `server/LocalAuthoritativeServer.kt`):**
  - Детерминированная симуляция по `worldSeed` и окнам `createdAt + k * intervalMs`: ИИ-кандидат подаёт заявку, ИИ-лидер принимает созревшую заявку (или она истекает), в общем чате появляются короткие реплики с антиспам-кулдауном и лимитами длины/хранения, а ИИ-союзники один раз за налёт усиливают гарнизон игрока: число поддержавших = `min(ИИ-участники, maxSupportPerRaid)`, и прибавка десанта (`supportTroops × поддержавшие`), и запись в `supportGiven`, и кулдаун считаются от этой одной величины. `Math.random()` нет: id заявок/сообщений включают окно, поэтому повторный тик и офлайн-догон не дают дублей; число окон догона ограничено `maxCatchUpWindows`.
  - Новые модели: `AllianceApplication`, `AllianceMember.ai`, `AllianceMessage.senderName`, `Alliance.pendingApplications`/`lastMessageAt`/`supportGiven`/`lastSupportAt`, `GameState.worldSeed` — всё `@Serializable` с безопасными дефолтами (старые сейвы читаются как есть). В `BalanceConfig` добавлена секция `allianceAi` с санитизацией; сид создаёт два ИИ-альянса (`VESP`, `AEGS`).
  - `EmpireEventKind`: `ALLIANCE_MEMBER_JOINED`, `ALLIANCE_SUPPORT`; компактный чат (`AllianceCompactModal`) берёт ник из состава, а для ИИ-сообщений бывшего участника — сохранённый `senderName`.
- **Пролог-обучение (`core/tutorial/Prologue.kt`, `GameState.prologue`, `GameApiService`, `LocalAuthoritativeServer`, `VoidAlliancesApp.kt`):**
  - 9 необязательных шагов (карта, склад, стройка, верфь, казарма, миссия, сигнал, оборона, альянс) в любом порядке: пролог ничего не блокирует, подсказки можно отключить (`dismissPrologue`). Шаги механик сервер отмечает по фактическим изменениям состояния (`Prologue.detect`), карту/склад отмечает UI (`markPrologueStep`). Прогресс пишется в `@Serializable PrologueProgress` и в журнал (`EmpireEventKind.PROLOGUE_STEP`).
  - В левой колонке HUD — одна компактная строка `ПРОЛОГ · <подсказка>` с кнопкой `×`; карта и управление не блокируются.
- Тесты: `gradle clean test --offline` — 209 тестов PASSED (0 FAILED); новые `AllianceAiTest` (8: детерминизм без дублей, лимит длины/хранения, кулдаун чата, принятие заявок, лимит участников, поддержка один раз, чужая планета, догон окон) и `PrologueTest` (7: порядок шагов, идемпотентность, отключение, завершение, стройка, орбитальная оборона, вступление в альянс).
- UI-модуль: `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; визуальная проверка на устройстве не проводилась (строку пролога и сообщения ИИ в чате нужно открыть глазами).

## Проход: визуальная доводка UI — `VisorIcons`, компактный чат (Вариант А), 2D-секторы боя и ремонт (завершён)

- main @ `a39cac4` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; все инварианты сохранены: 3D-модели планет/звёзд/кораблей на карте, статичные орбиты и сигналы, варп-маяк на границе системы, переключение «ИСТОЧНИК ВЫЛЕТА», степперы `-`/`+`, компактная кнопка `OPS · N`, dropdown колоний, компактная шторка своей планеты, цикл `1x/5x/20x/60x`, локальные склады, `RaidResolver` + `RookieShield`, множители биомов; 3D-бой и кокпиты не добавлялись; `core` и контракты не трогались; локальная сборка APK не запускалась).
- **Векторные иконки `VisorIcons` и элементы `VisorStyle` (`VisorIcons.kt`, `TopTelemetryBar.kt`, `ActiveOperationsHud.kt`, `FleetTroopScreen.kt`, `VisorStyle.kt`, `ActionDrawer.kt`):**
  - Создана библиотека чистых векторных `ImageVector`-иконок `VisorIcons` (24×24, без зависимости от Material и без 3D-вьюшек в списках): эмблемы фракций (`Aegis`, `Kryos`, `Vespera`, `Pirates`), силуэты 5 классов кораблей, 3 типа десанта, 11 построек и служебные иконки (`Wrench`, `AlertDamage`).
  - Иконки и элементы `VisorStyle` (`VisorBadge`, `VisorSegmentedBar`, `VisorPanel`, `tnum`) подключены в `TopTelemetryBar` (`FactionTag`), `ProfileDialog`, `ActiveOperationsHud` (`OperationRow`), `FleetTroopScreen`, `ActionDrawer` (верфь, казармы, слоты, карточка планеты, окно сигналов) и `BattleReplayHud`.
- **Компактный чат альянса (Вариант А) и вёрстка в `sensorLandscape` (`AllianceChatModal.kt`, `VoidAlliancesApp.kt`, `BattleReplayHud.kt`):**
  - Вынесен `AllianceCompactModal` в тактическом стиле: закреплённая шапка, вкладки `ЧАТ` / `СОСТАВ` / `ДИПЛОМАТИЯ` (чат по умолчанию занимает максимум высоты при открытой клавиатуре), компактные плашки сообщений с акцентной полосой, эмблемой фракции, именем участника и временем `HH:mm`.
  - Добавлены контроль длины сообщения (`MAX_MESSAGE_LENGTH = 160` со счётчиком), клиентский антиспам-кулдаун (`SEND_COOLDOWN_MS = 2000` с индикацией таймера), автоскролл и `.safeDrawingPadding().imePadding()`.
  - В `BattleSummaryDialog` выставлен `decorFitsSystemWindows = false`, закреплены шапка и нижние кнопки вне `verticalScroll`.
- **2D-схема секторов боя и индикация повреждений/ремонта (`BattleReplayHud.kt`, `ActionDrawer.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - В `GroundAssaultPanel` (переведён на `VisorPanel`) и `BattleSummaryDialog` добавлена лёгкая 2D-голограмма секторов планеты (`GroundSectorsDiagram` в `Canvas` с секторами `A / B / C...`, бейджами статуса и `VisorSegmentedBar`) без 3D-рендера боя.
  - На карте базы (`MapLayers.kt`) повреждённые слоты выделены красным маркером и меткой `!` / `ПОВРЕЖДЕНО (50%)`. В `SlotActionContent` добавлены бейдж повреждения, расчёт стоимости `CaptureDamage.repairCostOf`, кнопка `РЕМОНТ ПОСТРОЙКИ` (`game.repairBuilding`) и блокировка апгрейда до ремонта. В `PlanetActionContent` выведены список повреждённых построек с точечным `[РЕМ]` и кнопка массового ремонта `РЕМОНТ ВСЕХ` (`game.repairAllBuildings`, `CaptureDamage.repairAllCost`) со склада планеты.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 194 теста PASSED (0 FAILED). Локальная сборка APK не запускалась.


## Проход: компактный HUD, лимит флагманов, варп на границе и 2D-координаты (завершён)

- main @ `19cc320` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; все инварианты сохранены: 3D-модели карты, статичные орбиты и сигналы, локальные склады, `RaidResolver` + `RookieShield`, множители биомов, ремонт при захвате; 3D-бой и кокпиты не возвращались; локальная сборка APK не запускалась).
- **Компактная шторка своей планеты и жесты скролла (`VoidAlliancesApp.kt`, `ActionDrawer.kt`, `VisorStyle.kt`, `MapLayers.kt`):**
  - Карточка своей планеты в `SYSTEM` (`PlanetActionContent`) открывается компактно справа (`widthFraction = 0.44f`, `230..420dp`), оставляя планету видимой слева при плавном зуме.
  - В `VisorPanel` (`consumeClicks = true`) непроконсумированные события поглощаются на `PointerEventPass.Final`: скролл работает поверх любого элемента панели без утечки жестов в 3D-сцену. В `GalaxyMapLayer` добавлены панорамирование и зум (`detectTransformGestures`) по всей рабочей области экрана, включая область вне сферы графа.
- **Лимит флагманов (`BalanceConfig.FlagshipRules`, `FleetLoadout.kt`, `LocalAuthoritativeServer.kt`, `ActionDrawer.kt`, `FleetTroopScreen.kt`):**
  - В `FlagshipRules` добавлены `maxFlagshipsBase = 1`, `extraFlagshipsPerColony = 1`, `maxFlagshipsAbsolute = 12` с санитизацией. `LocalAuthoritativeServer.buildShips` проверяет лимит (`empireFlagshipCount` считает орбиты, очереди верфей и активные миссии); верфь и экран «Флот и десант» отображают `current / limit` и причину блокировки.
- **Логи (`DevLog`, `EmpireEvent.kt`, `LocalAuthoritativeServer.kt`, `VoidAlliancesApp.kt`):**
  - `DEBUG LOG` наполняется игровыми событиями (`EmpireEvent`), ошибками команд и GL-ошибками (`PlanetRenderer`, `StarSystemRenderer`). В `EmpireEventKind` добавлены `FLEET_LAUNCHED`, `MISSION_CANCELLED`, `DEPLOY_COMPLETED`, `ORBITAL_DEFENSE_BUILT` с лимитом `.takeLast(80)`.
- **Компактный `OPS · N` и выпадающий список колоний (`ActiveOperationsHud.kt`, `AdaptiveHudScaffold.kt`):**
  - `ACTIVE OPS` заменён на кнопку `OPS · N` с выпадающей карточкой операций; нижняя полоса колоний заменена на компактный dropdown-переключатель.
- **Границы `ProfileDialog` и `SettingsDialog`, отчёт боя и чат (`VisorStyle.kt`, `TopTelemetryBar.kt`, `VoidAlliancesApp.kt`):**
  - В диалогах профиля и настроек выставлен `decorFitsSystemWindows = false`, закреплены шапки и добавлен скролл в `safeDrawingPadding()`.
  - `BattleSummaryDialog` запоминает закрытые `battleId` в `rememberSaveable` (`dismissedReportIds`) и не всплывает повторно; в чате `АЛЬЯНС` добавлен `imePadding()`.
- **Варп на границе системы и расчёт таймингов по 2D-координатам (`OrbitalMotion.kt`, `Economy.kt`, `Fleet.kt`, `GameState.kt`, `StarSystemRenderer.kt`, `MapLayers.kt`):**
  - Введены детерминированные координаты (`planetLocalCoords`, `anomalyLocalCoords`, `systemBoundaryCoords` на `SYSTEM_EXIT_RADIUS_UNITS = 7.5`) и 3-сегментный расчёт межсистемных дистанций (`interSystemDistanceUnits`). В `FleetMission` добавлен `targetSystemId` с дефолтом `null`.
  - Убран пунктир маршрутов; на границе системы рисуется 3D-маяк варп-выхода (`drawWarpBeacon`), а флот в межсистемном варпе остаётся видимым с бейджем `WARP` на границе системы.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 194 теста PASSED (0 FAILED); добавлены `CoordinateDistanceTest` (3), тесты лимита флагманов в `FleetLoadoutTest` и `LocalAuthoritativeServerTest`, тест событий журнала.

## Проход: исправление 5 UI/UX-багов с реального устройства (`sensorLandscape`) (завершён)

- main @ `dddd7c7` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase origin main`; статичные орбиты планет, непрозрачные модалки с `zIndex`, локальные склады, логистика первого `HQ`, `RaidResolver` + `RookieShield` и тумблер в профиле, множители биомов и массовый ремонт колонии, `ВЕРНУТЬ`, `FleetTroopScreen`, 3D-модели карты и фильтр косметики сохранены; 3D-бой и кокпиты не возвращались; локальная сборка APK не запускалась).
- **Переключение «ИСТОЧНИК ВЫЛЕТА» и шапка окна сигналов (`ActionDrawer.kt`, `core/fleet/FleetLoadout.kt`, `VisorStyle.kt`):**
  - В `RemotePlanetActionContent` и `AnomalyActionContent` хранится `selectedOriginId` без списка `originOptions` в ключе `remember` (раньше 500мс-опрос состояния сбрасывал выбор второй планеты обратно на первую). Добавлены чистые функции `FleetLoadout.resolveOrigin`, `FleetLoadout.draftForOrigin` и `FleetLoadout.clampCargo`: при смене источника полностью обновляются доступный флот, гарнизон, локальный склад (`PlanetStock`), автовыбор `★ ФЛАГМАНА`, и сбрасываются хвосты прежней планеты.
  - В `AnomalyActionContent` убраны жёсткие ссылки на `originPlanet` (`scannerLevel`, `detectionRadius`, имя планеты), добавлены поддержка/автовыбор флагмана и `MAX`, заголовок сигнала и кнопка запуска закреплены вне `verticalScroll`, а `TacticalChamferShape` переведён на `Density` (`chamferSize.toPx()`), чтобы шапка окна сигнала не обрезалась и не наезжала на границу карточки.
- **Пошаговые кнопки `-` / `+` (`VisorStyle.kt`, `ActionDrawer.kt`):**
  - В `VisorButton` (а также `SettingsGlyph`, `ColonyRow` и тапах в `MapLayers`) добавлен `rememberUpdatedState(onClick)`: раньше `pointerInput(enabled)` навсегда захватывал первое замыкание `onClick`, из-за чего `-` и `+` на кораблях, десанте и грузе залипали после первого нажатия.
- **Плавный зум к своей планете и инфо-шторка (`VoidAlliancesApp.kt`, `StarSystemRenderer.kt`, `ActionDrawer.kt`):**
  - Тап по своей планете (`OWN`) в режиме `SYSTEM` больше не перескакивает сразу в полноэкранный `BASE`: камера плавно фокусируется и приближается (`FOCUS_ZOOM_DISTANCE = 5.4f` с плавным возвратом дистанции при снятии фокуса), а справа открывается обновлённая шторка `PlanetActionContent` со складом, производством, флотом/гарнизоном, кнопкой `УПРАВЛЯТЬ / БАЗА`, `ФЛОТ И ДЕСАНТ` и `ПЕРЕБРОСКА / ГРУЗ`.
- **Статичные сигналы/аномалии (`core/model/OrbitalMotion.kt`, `StarSystemRenderer.kt`, `StarSystem3DView.kt`):**
  - Удалено орбитальное вращение `anomalyAngle(index, now)`: 3D-маркер, траектории рейдов и 2D-проекция для хит-теста берут единую статичную позицию из `OrbitalMotion.staticAnomalyPosition` (и `staticClearedAnomalyPosition` для возврата). `StarSystem3DView` фильтрует активные аномалии по тому же игровому `now`, что и `SystemMapLayer`.
- **Скорость времени и раскладка `LOG` / `5X` в `GALAXY` (`core/balance/SimulationSpeed.kt`, `HudLayoutSpec.kt`, `AdaptiveHudScaffold.kt`, `VoidAlliancesApp.kt`, `MapLayers.kt`):**
  - Исправлено залипание на `5x` (причина — устаревшее замыкание `VisorButton` + вынесен чистый цикл `SimulationSpeed` `1x → 5x → 20x → 60x → 1x` от живого `game.state.value.timeScale`).
  - Правой колонке HUD выделена фиксированная ширина `spec.rightColumnWidth` (`180–196dp`), ряды кнопок (`АЛЬЯНС`/`ЖУРНАЛ`, `ФЛОТ И ДЕСАНТ`, `LOG`/`1x..60x`/`DEV`) растянуты по `fillMaxWidth()` с `weight(1f)` и зазором `6.dp`, `VisorButton` получил плотную подложку (`alpha = 0.82f`), а диапазон систем на карте галактики сдвинут (`0.16..0.78`), чтобы `Orion Spur` не заезжал под правый HUD.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 188 тестов PASSED (0 FAILED); добавлены тесты в `FleetLoadoutTest` (3), `OrbitalMotionTest` (3) и `SimulationSpeedTest` (2).
- Сборка APK: локально не запускалась по правилу прохода (сборка идёт в GitHub).

## Проход: множители типов планет и массовый ремонт колонии (завершён)

- main @ `b1bac7a`, коммит прохода — `7feac29` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase`; адаптивный каркас HUD `HudLayoutSpec` / `AdaptiveHudScaffold` / `VisorStyle`, статичные орбиты, локальные склады `payPlanetCost`, доставка груза и первый HQ, `ВЕРНУТЬ`, `±1`/`MAX`/флагман, чат и фильтр косметики не тронуты; 3D-модели планет, звёзд и кораблей сохранены, 3D-рендер боя и кокпитов не добавлялся).
- **Множители добычи по типу планеты (`core/model/Planet.kt` → `BiomeYield`, `core/balance/BalanceConfig.kt` → `BiomeModifiers`, `core/economy/Economy.biomeProductionMultiplier`):** профильный ресурс типа планеты получает `+10%` (`1.10`), остальные два — `-10%` (`0.90`). Множители живут в конфиге баланса (DEV-консоль меняет их на живом сервере), санитизация держит их в осторожном коридоре `0.5..2.0`; старые ключи `metal/gas/crystals` в JSON игнорируются как неизвестные. Типы: Терра/Газовый гигант/Ледяная → газ, Вулканическая/Безжизненная → металл, Пустынная/Токсичная/Кристаллическая → кристаллы.
- **Согласованность с `effectiveLevel` и офлайн-догоном:** повреждённые здания работают вполсилы и получают те же множители типа; `LocalAuthoritativeServer.advancePlanet` передаёт живой `balanceConfig` в `Economy.productionPerSecond`, поэтому офлайн-догон чанками считает ту же ставку, что и обычный тик (детерминизм по `seed` сохранён).
- **Массовый ремонт колонии (`core/economy/CaptureDamage.repairAllCost` / `repairedAll`, `GameApiService.repairAllBuildings`, `LocalServerTransport`, `LocalAuthoritativeServer.repairAllBuildings`):** все повреждённые захватом здания чинятся одним действием со склада этой же планеты; при нехватке ресурсов — `INSUFFICIENT_RESOURCES` с именем планеты и её остатком, если чинить нечего — `BUILDING_NOT_DAMAGED`; `hqLevel` и уровни построек сохраняются, в журнал пишется `КОЛОНИЯ ОТРЕМОНТИРОВАНА`. Точечный `repairBuilding` не менялся.
- **Захват:** отдельным серверным тестом подтверждено, что успешный захват чужой планеты сохраняет `hqLevel` и уровни построек, а не-штабные здания переходят повреждёнными (`damaged = true`) без сброса в ноль.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 180 тестов; новые `BiomeYieldTest` (профильный `+10%`/остальные `-10%`, кастомные множители, `effectiveLevel` вполсилы, офлайн-догон чанками и равенство крупных/мелких чанков), расширенный `CaptureDamageTest` (сумма массового ремонта и очистка), `LocalAuthoritativeServerTest` (массовый ремонт со склада планеты, отказ при нехватке, захват с сохранением HQ/зданий).
- Сборка APK локально не запускалась — сборка идёт на GitHub.
- Визуальная проверка на устройстве не требуется: UI не менялся.

## Проход: тумблер щита новичка в окне профиля (завершён)

- main @ `409aa08`, коммит прохода — `00825aa` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase`; адаптивный каркас HUD `HudLayoutSpec` / `AdaptiveHudScaffold` не тронут, статичные орбиты, склады, доставка груза и первый HQ, `ВЕРНУТЬ`, `±1`/`MAX`/флагман, чат и фильтр косметики не менялись).
- **Тумблер щита новичка (`core/raid/RookieShield.ToggleState` + `ProfileDialog` в `VisorStyle.kt`):** компактная строка «ЩИТ НОВИЧКА» с бейджем `АКТИВЕН`/`СНЯТ` и кнопкой `[ СНЯТЬ ]`/`[ ВКЛЮЧИТЬ ]` в существующем окне профиля (без новых экранов и без изменений каркаса HUD). Кнопка вызывает `GameApiService.setRookieShieldEnabled(enabled)` → `LocalAuthoritativeServer` пишет `PlayerProfile.rookieShieldDisabledManually`; повторное включение возвращает защиту, родная система по-прежнему неприкосновенна.
- **Когда тумблер виден:** `RookieShield.toggleState(...)` отличает «щит снят вручную, но его можно вернуть» от «щит больше не применяется»: строка показывается только при `hqLevel <= 3` **или** возрасте аккаунта `< 24 ч` (та же формула, что у `isActive`). Снятый щит не блокирует внешние колонии, но родная система защищена бессрочно.
- Тесты: `gradle test` — BUILD SUCCESSFUL, 171 тест; новый `RookieShieldTest` (5 тестов: доступность/активность, ручное снятие, молодой аккаунт, скрытие для старого HQ/сейва, согласие с `isActive`), серверный тест дополнен возвратом щита тем же тумблером (`ROOKIE_SHIELD_ACTIVE` снова).
- Сборка: `gradle -p androidApp assembleDebug` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась: строку тумблера в профиле нужно открыть глазами (плотность, `22dp`-кнопка, отсутствие перекрытий с бейджами и колонками косметики/колоний).

## Проход: финальные правила налётов, офлайн-чанки и захват с ремонтом (завершён)

- main @ `b18e92f` (перед работой: `git fetch origin`, `git checkout main`, `git pull --rebase`; адаптивный HUD `HudLayoutSpec` / `AdaptiveHudScaffold` / `VisorStyle`, статичные орбиты, склады `payPlanetCost`, доставка груза и первый HQ, `ВЕРНУТЬ`, `±1`/`MAX`/флагман, чат и фильтр косметики не тронуты).
- **Правила налётов (`core/raid/RaidResolver.kt` + `BalanceConfig.RaidRules`):** один раз в `12` часов офлайна, шанс `35%`, доля вывоза `15%` (оборона не прорвана) / `25%` (прорыв), несгораемый остаток `20%` текущего запаса каждого ресурса, скидка за уровень `ORBITAL_DEFENSE` с полом `minLootShare = 3%`; детерминизм по `seed`, внешние колонии не захватываются, гарнизон не сбрасывается.
- **Щит новичка «Б + В» (`core/raid/RookieShield.kt`):** активен при `hqLevel <= 3` **или** возрасте аккаунта `< 24 ч`, если не снят вручную (`PlayerProfile.rookieShieldDisabledManually`, `createdAt` с дефолтами); ручное снятие — `setRookieShieldEnabled`, родная система защищена бессрочно и при снятом щите.
- **Офлайн-догон чанками (`core/offline/OfflineProgress.kt` + `BalanceConfig.OfflineRules`):** потолок dt и размер чанка вынесены в конфиг (старая `MAX_REAL_DT_MS` удалена), 8 часов офлайна считаются последовательными чанками с лимитом `maxCatchUpMs`; структурированная сводка (`lastOfflineSummary`: добыча, стройки, корабли/десант, события, налёты и потери) выводится строкой `ОФЛАЙН-СВОДКА` в существующем журнале.
- **Видимые налёты v2 (`core/raid/ActiveRaid.kt`, `GameState.activeRaids`):** налёт создаётся за 30 минут до прибытия (`PIRATE_RAID_WARNING`: «ПЕРЕБРОСЬ ФЛОТ / ПОДКРЕПЛЕНИЕ / ОБОРОНА»), защита берётся по состоянию колонии в момент `arrivesAt`, сила и волны масштабируются развитием колонии (`RaidResolver.developmentPower`) и `seed` без `Math.random()`.
- **Захват чужой планеты (`core/economy/CaptureDamage.kt`):** в отличие от колонизации (пустой склад, без бесплатного HQ), захват сохраняет `hqLevel` и уровни построек, но не-штабные здания переходят повреждёнными (работают вполсилы), апгрейд блокируется до ремонта `repairBuilding` за половину стоимости уровня со склада планеты.
- Тесты: `gradle test` — BUILD SUCCESSFUL, 166 тестов; новые — `RaidResolverTest` (12 ч, 15/25%, 20% защиты, скидка турелей и пол, сила от развития, видимый налёт и окно реакции, щит новичка, детерминизм), `CaptureDamageTest`, `OfflineProgressTest` (8 ч чанками, сводка/строка журнала), серверный тест ремонта повреждённого здания.
- Сборка: `gradle -p androidApp assembleDebug` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась: строка офлайн-сводки и журнал налётов требуют взгляда вживую.

## Проход: статичные орбиты, непрозрачные модалки с z-порядком и адаптивный HUD (`VisorStyle` + `AdaptiveHudScaffold`) (завершён)

- main @ `be56dc7` (перед работой взят `git pull --rebase`: подтверждены коммиты `be56dc7`, `b09bff9`, `7dcaae5`, `1f27647`, `8c20448`, `7c48e6b`; правки только в `androidApp/`, `core` и контракты `ServerTransport`/`GameServer`/`LocalAuthoritativeServer`/`@Serializable` не менялись; 3D-рендер боя и кокпиты не добавлялись).
- **Статичные орбиты планет в системе (`StarSystemRenderer.kt`):** убраны мёртвые константы `ORBIT_ANGULAR_SPEED` / `ORBIT_PARKING_RADIUS` и дублирующийся расчёт позиции; позиция планеты вынесена в `planetWorldPos(planet, index)` поверх `OrbitalMotion.radius` + `OrbitalMotion.staticAngleRad(index, planet.id)` (без сдвига по времени). Камера, фокус, hit-testing (`ScreenProjection`), флоты, траектории и аномалии сохранены.
- **Непрозрачные модалки, журнал и чистый `zIndex`:** все in-tree модальные окна (`showEmpireLog`, `showAlliance`, `showFleetTroops`, `showDebugLog`, `showOfflineSummary`, `showOtaOverlay`) подняты на `zIndex(30f)` (раньше сидели на `zIndex(0f)` под HUD `10f`/`12f`) и включены в `overlayOpen`. Для всех модалок (`Empire Log`, `BattleSummaryDialog`, `ProfileDialog`, `SettingsDialog`, `DevMenuDialog`, `StartProfileDialog`, `FleetTroopScreen`, `DebugLogOverlay`, `OtaLoadingOverlay`, альянс) заданы плотные подложки (`alpha >= 0.96f`), `safeDrawingPadding()`, прокручиваемый список без обрезки и перехват кликов (`consumeClicks = true` в `VisorPanel`), исключающий прокликивание HUD и сцены.
- **Адаптивный HUD и дизайн-система `VisorStyle`:**
  - `MainActivity`: edge-to-edge (`WindowCompat.setDecorFitsSystemWindows(window, false)`); корень HUD использует `safeDrawingPadding()`.
  - `HudLayoutSpec.kt` + `AdaptiveHudScaffold.kt`: связный периметровый каркас `Column`/`Row` + `weight(1f)` с прозрачным центром для 3D-сцены; удалены жёсткие смещения `top = 44.dp`, `bottom = 40.dp`, `end = 180.dp`, `maxHeight - 217.dp` и плавающие `top = 48.dp` / `bottom = 40.dp` из `VoidAlliancesApp.kt` и `MapLayers.kt`. Кнопка `ИНФО` в режиме `BASE` перенесена в `AdaptiveBottomHudBar`.
  - `VisorStyle.kt`: добавлены палитры фракций (`Aegis Union`, `Kryos Dominion`, `Vespera Pact`, `PIRATE_RAID`), `fontFeatureSettings = "tnum"`, `TacticalChamferShape`, `VisorPanel`, `VisorBadge`, `VisorSegmentedBar`; `TopTelemetryBar` использует `heightIn(min = 36.dp)` и семантические цвета ресурсов.
  - `ActionDrawer.kt` и `FleetTroopScreen.kt`: адаптивная 2-колоночная раскладка при ширине `>= 600dp` и 1-колоночная при `< 600dp`, бейджи ролей кораблей, выделение `★ ФЛАГМАНА`, сегментированные шкалы десанта/груза и явные подсказки причин блокировки запуска.
  - В `AdaptiveHudScaffold.kt` добавлены 4 `@Preview` (`640x360`, `890x390`, `800x360` с `fontScale = 1.3f`, `1280x800`) и `ui-tooling-preview` / `ui-tooling` в `androidApp/build.gradle.kts`.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL (154 теста PASSED, 0 FAILED).
- Сборка: `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL (`androidApp/build/outputs/apk/debug/void-alliances-android-debug.apk`).
- Визуальная проверка на устройстве/эмуляторе не проводилась: стоит открыть глазами landscape `sensorLandscape` (вырезы слева/справа, `Empire Log`, `BattleSummaryDialog`, `ActionDrawer` в 2 колонки, `FleetTroopScreen`, `DEV`).

## База

- main @ `dddd7c7` + этот проход; до этого `7feac29` (множители биомов и массовый ремонт), `00825aa` (тумблер щита новичка в профиле), `409aa08` (налёты, офлайн-чанки, захват с ремонтом), `b18e92f` (адаптивный HUD, непрозрачные модалки), `be56dc7` (адаптивный HUD), `b09bff9` (доставка груза и `RaidResolver`), `7dcaae5` (roadmap), `1983061` (план UI), `1f27647` (локальная экономика и статичные орбиты).
- Модули: `core` (чистая логика) и `androidApp/` (Jetpack Compose + OpenGL-карта).

## Архитектура и модули

- Этапы 1–4 реализованы на локальном сервере: `PlayerCommand`, `ServerEvent`, `GameSnapshot`, `StateDelta`, `CommandResult`, `LocalGameServer` / `LocalAuthoritativeServer`, `BalanceConfig`, DEV-инструменты.
- Этап 5 (внешний сетевой сервер) отложен до стабилизации геймплея и баланса.
- Детерминизм по `seed`: симуляция и бой считаются без `Math.random()`, модели `@Serializable` с безопасными дефолтами.

## Что уже реализовано

- Локальная экономика планеты: постройки, апгрейды, верфь, казармы и оборона списываются со склада конкретной планеты (`payPlanetCost`); перевозка ресурсов между планетами — транспортной миссией с грузом и проверкой трюма. `empireResources()` — только сводка профиля.
- Сквозная логистика: колонизация с пустым складом оставляет колонию без HQ; груз доставляется транспортом/DEPLOY, ложится на локальный склад, и первый HQ строится уже из него.
- Боевая логика: детерминированный `CombatEngine` по `seed`, космическая фаза и наземный штурм по реальным силам десанта/гарнизона/обороны, реплей из отчёта, тактический Compose-HUD (`BattleReplayHud`, `BattleSummaryDialog`, `GroundAssaultPanel` / HOLO-TABLE).
- Миссии: `ARRIVED` на орбите с таймером, автовозврат `RETURNING`, видимый обратный маршрут, ручной отзыв флота (`ВЕРНУТЬ`), `cancelMission` возвращает корабли/десант/груз на ближайшую свою планету.
- PvE-налёты: `RaidResolver` (детерминизм по `seed`, только внешние колонии, склад вместо гарнизона, оборона из `stationedFleet`/турелей/союзного бонуса, лимит за офлайн-сессию); аномалии со сканером, наградой и таймером жизни.
- Карта: статичные планеты на орбитах в режиме системы, плавный зум камеры на выбранную планету, маркеры флотов и аномалий.
- UI: адаптивный каркас `AdaptiveHudScaffold` + `HudLayoutSpec` + `VisorStyle` (`VisorPanel`, `VisorBadge`, `VisorSegmentedBar`, фракционные акценты `Aegis Union`/`Kryos Dominion`/`Vespera Pact`/`PIRATE_RAID`, `tnum`), 2-колоночные `ActionDrawer`/`FleetTroopScreen` при ширине `>= 600dp`, `TopTelemetryBar` («ПЛ»), непрозрачные модальные окна (`alpha >= 0.96f`, `zIndex(30f)`) с перехватом кликов, подпись скорости из реального `state.timeScale`.
- Профиль: в косметике только скины планет, звёзд и туманностей (`CosmeticCatalog.profileItems`); чат альянса блокирует пустое сообщение (`trim()` + `runCatching`).
- OTA и сохранения: загрузочный экран, проверка `ota-manifest.json` / `ota-pack.zip` по версии и `SHA-256`, безопасная миграция `@Serializable`.

## Требует проверки на устройстве

- Поворот `sensorLandscape` (вырезы камеры слева/справа) с `safeDrawingPadding()`, `TopTelemetryBar` + `ACTIVE OPS` + правый столбец кнопок + `BottomScaleNavBar`/`VisorToggle` без перекрытий.
- `Empire Log`, `BattleSummaryDialog`, альянс, профиль и `DEV` на отсутствие просвечивания и прокликивания фона.
- Тумблер щита новичка в окне профиля: строка «ЩИТ НОВИЧКА» с бейджем и кнопкой `[ СНЯТЬ ]`/`[ ВКЛЮЧИТЬ ]`, её видимость при `HQ <= 3`/молодом аккаунте и эффект на налёты.
- `ActionDrawer` и `FleetTroopScreen` в 2-колоночном режиме (`>= 600dp`), переключение «ИСТОЧНИК ВЫЛЕТА» на вторую/следующие колонии (в планетах и сигналах), закреплённая шапка окна сигнала, `±1` / `MAX` / `★ ФЛАГМАН`, доставка груза на пустую колонию и постройка первого `HQ`.
- Статичные планеты и статичные сигналы/аномалии без вращения, плавный зум на свою планету (`OWN`) с открытием инфо-шторки (`УПРАВЛЯТЬ / БАЗА`), переключение скорости `1x → 5x → 20x → 60x → 1x`, отсутствие наезда `LOG` / `5X` / `DEV` в режиме `GALAXY`, кнопка `ВЕРНУТЬ` в ACTIVE OPS и журнал налётов (`PIRATE_RAID`).

## Подтверждено проверенным состоянием (код + тесты + сборка)

- Локальная экономика: пустая колония не оплачивается метрополией, ошибка `INSUFFICIENT_RESOURCES`; склад метрополии не тронут (`colony build is paid only from its own planet stock`).
- Сквозная доставка: колонизация без HQ и с пустым складом → DEPLOY с грузом → разгрузка на локальный склад → первый `HQ 1` (`cargo delivery builds the first HQ on a fresh colony end to end`, `transport colonizes neutral planet without a free HQ`).
- Налёты: родная система неприкосновенна, внешняя колония теряет часть склада, гарнизон/владелец не меняются, `stationedFleet` и турели усиливают оборону и снижают потери, одинаковый `seed` даёт одинаковый налёт, за офлайн-сессию не больше двух налётов, ручной и пассивный налёт используют один резолвер (`RaidResolverTest`).
- Ручной отзыв флота (`cancelMission`/`abortMission`) возвращает корабли, десант и груз без зависших миссий.
- Бой и реплей: `ARRIVED` → процедура на орбите → штурм (только после победы в космосе) → отчёт/реплей; несзахваченная планета описывается строками «ПЛАНЕТА НЕ ЗАХВАЧЕНА · …».

## Открытые задачи (бэклог)

1. Визуальный апгрейд карты и `ota-assets`: прицел с засечками вокруг выбранной планеты, градиентные шлейфы маршрутов миссий, слоевой формат скинов планет и векторные силуэты кораблей (`UI_ART_AND_ADAPTIVE_PLAN.md`, этап 3).
2. `Canvas`-голограмма секторов (`A/B/C`) в `GroundAssaultPanel` (`BattleReplayHud.kt`).
3. Полировка логистики: несколько рейсов с очередью груза и напоминание «перевези ресурсы» при пустом складе колонии.
4. Визуальная проверка на устройстве/эмуляторе по чек-листу `sensorLandscape`, модалок, `ActionDrawer` и налётов.
5. Полировка UI OTA-экрана и DEV-вкладки баланса.

## Правила ведения статуса

- После каждой крупной задачи / пакета правок перед финальным ответом обязательно обновлять этот файл: актуальный хэш коммита, перечень выполненных пунктов, что проверено тестами/сборкой, что требует визуальной проверки на устройстве и обновлённый список открытых задач.
- Старые проходы дописываются в `docs/HISTORY.md`, а не раздувают этот файл.
