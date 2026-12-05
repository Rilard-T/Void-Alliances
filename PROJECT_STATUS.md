# PROJECT_STATUS.md — Void Alliances: Starlight

## Проход: связывание «Флот и десант» с отправкой миссий (текущий)

- main @ `<to-commit>` (только `core/src/main/kotlin/com/voidalliances/core/fleet/FleetLoadout.kt` и `androidApp/.../ui/ActionDrawer.kt`; экраны и кнопки тестового боя, боя 3 фракций и тестового штурма планеты не изменены — их удаляет параллельный агент; чат альянса, тайминги/орбиты полётов и верхний HUD/прозрачность шторок не трогались; счётчики `+`/`-` (`0..availableCount`) и переключение планеты-источника `selectedOrigin` сохранены).
- В `FleetLoadout` добавлено `resolveForLaunch(ships, garrison, wanted)` — детерминированная нормализация намерения игрока по актуальному составу планеты: убирает перебор по складу и вместимости, при потере кораблей/десанта или отправке миссии состав безопасно уменьшается до `0..availableCount` без рассинхрона с сервером.
- В `RemotePlanetActionContent` и `AnomalyActionContent` окно отправки миссии/рейда теперь предзаполняет состав флота и десанта через `FleetLoadout.resolveForLaunch(selectedOrigin.stationedFleet, selectedOrigin.garrison, wanted)`: при открытии с планеты-источника (или пустом намерении) подставляется актуальный план, инициализируется только при смене `selectedOrigin`; `selectedShips`/`selectedTroops` всё ещё корректируются вручную, `selectedOrigin = origin` всё ещё сбрасывает груз/транспорт, но теперь не ломает обновление десанта при выборе источника.
- Никаких новых экранов, ни `FleetLoadoutExplorer`, ни `ExploreFleetLoadoutScreen`, ни `fleetLoadoutExplorer` — в проекте нет таких файлов/интерфейсов, их создание не требовалось и не планировалось.
- Тесты: обновлён `src/test/kotlin/com/voidalliances/core/fleet/FleetLoadoutTest.kt` — добавлены/обновлены тесты на `resolveForLaunch` (предзаполнение, нормализация при изменении состава планеты, безопасное уменьшение, идемпотентность при передаче в композер миссии); `gradle clean test --offline` — BUILD SUCCESSFUL.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: UI-вёрстка HUD — перекрытия, плотные панели, аккуратные подписи (текущий)

- main @ `61d7592` (только Compose/UI-файлы `androidApp/.../ui`; серверная логика, тайминги, правила боя/миссий, счётчики `+`/`-` и чат альянса не менялись).
- `TopTelemetryBar`: `BoxWithConstraints` + один `Row` из трёх секций вместо трёх абсолютных выравниваний; на экранах < 640dp казна в одну строку `М…·Г…·К…·VC…`, кнопка `SET` (48dp), скрыты тег расы и бейдж PROTECTORATE — блоки больше не наезжают друг на друга.
- `ActiveOperationsHud`: ширина `fillMaxWidth(0.62f).widthIn(max = 248dp)` (не залезает под правый столбец кнопок), фон 0.82 → 0.95.
- Служебные кнопки (`АЛЬЯНС/ЖУРНАЛ/LOG/скорость/DEV`) опущены под верхнюю панель (`top 24 → 44`).
- Список колоний: `CenterStart` → `TopStart` + `top = 300dp` (ниже ACTIVE OPS HUD), фон 0.72 → 0.94.
- Нижний блок разведён: `VISOR`-переключатель (короткая подпись `▸/▾ VISOR`) и чипы `GALAXY/SYSTEM/BASE` (фон 0.92), тестовые кнопки боя/штурма подняты (`bottom 8/36 → 36/64`), баннер боя (`bottom 132`) и ERR-строка (`bottom 96`) — по центру выше навигации.
- `ИНФО` на виде планеты: `TopStart 66dp` (перекрывалась HUD) → `BottomStart 40dp`.
- Плотность выдвижных панелей: `ActionDrawer` 0.85 → 0.97.
- Модалки не шире экрана: `ProfileDialog`, `StartProfileDialog`, `SettingsDialog`, `BattleReplayHud`, `DevMenuDialog`, `DebugLogOverlay`, `OtaLoadingOverlay`, окна альянса и журнала империи — `fillMaxWidth(0.94f).widthIn(max = …)`.
- Без грубых обрезок подписей: добавлен `shortLabel()` (целое слово, затем резка по границе слова с `…`); применён к планетам-источникам миссий и списку колоний; теги орбитальных миссий — явные `ATT/TRAN/DEPL/COL/SPY` вместо `missionType.name.take(3)`.
- Проверки: `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL (в свежей VM не было JDK/Gradle/Android SDK — поставлены в `$HOME/tools` и `$HOME/android-sdk`).
- Визуальная проверка на устройстве не проводилась; открытый бэклог ниже (пп. 1–4) остаётся.

## Базовый коммит
- main @ `046f57f` (переработка динамики боя: широкие виражи, меньше слипания, более живое движение; увеличены разброс кораблей, частота и радиус маневрирования, скорость доворота носа).
- main @ `563e59b` (флагман противника в тылу по тем же правилам; спокойная орбитальная парковка без быстрого вращения; видимый обратный перелёт RETURNING; наземный штурм только после победы в космосе; синхронизация HOLO-TABLE с реальной симуляцией).
- main @ `fd9027e` (добавлены юнит-тесты: тыловая позиция флагмана защитника, спокойная орбита; исправлен флагман защитника в CombatEngine; тесты и сборка прошли).
- main @ `abeca38` (сквозное исправление: строгое разнесение флагманов по противоположным тылам, устранение дёрганий в BattleRenderer, тесты на флагманов и HOLO-TABLE).
- main @ `dc3a450` (подтверждение стабильности: флагманы строго в своих тылах ±60.0 по мировой оси, независимо от камеры; dt ограничен до 33 мс, шаг симуляции до 50 мс на 2x/4x; убрано экспоненциальное сглаживание renderPlaybackMs; статичная позиция после прибытия; юнит-тесты флагманов и HOLO-TABLE; gradle clean test + assembleDebug — BUILD SUCCESSFUL).

## Архитектура и модули
- Модули: `core` и `androidApp/`.
- Этапы 1–4 реализованы на локальном сервере: `PlayerCommand`, `ServerEvent`, `GameSnapshot`, `StateDelta`, `CommandResult`, `LocalGameServer` / `LocalAuthoritativeServer`, `BalanceConfig`, DEV-инструменты.
- Этап 5 (внешний сетевой сервер) отложен до стабилизации геймплея, баланса и рендера.

## Что уже реализовано
- Общая казна империи (`empireResources` / `EmpireTreasury`) для построек, апгрейдов, верфи, казарм и обороны; локальный склад планеты для погрузки груза. Отображение в `TopTelemetryBar`, слотах и окне планеты.
- Локальность бонусов зданий: бонусы лабораторий и других построек действуют строго на конкретной планете без глобального перебафа.
- 3D-бой и фракции: устранены дубли отрядов (`distinctBy { squadId }`), привязаны фракции и цвета, сглажена ориентация по курсу, отключено маневрирование носителей/турелей, штурм переведён на общую боевую логику.
- Флагман-авианосец: обязательное наличие флагмана для атаки, тыловая позиция в бою, сохранение при переходе между `BRIDGE COCKPIT` и `ORBIT VIEW`.
- Жизненный цикл миссий и старт: орбитальная фаза `ARRIVED` с таймером и анимацией вокруг планеты, автоматический возврат `RETURNING` по таймеру; стартовый диалог имени командира и выбора расы (`StartProfileDialog`) и переключение расы в `DEV`.
- UI и карты: шаги `±5` и `MAX` в окне высадки, тонкая линия орбиты ровно по центру планеты с расчётом на `Double`, пониженный `zIndex` фоновых кнопок `DEV`/скоростей/логотипа относительно модальных окон, двухколоночный `COMMANDER`, расширенный состав планет в системах (3–4 в родной, 4–5 в новых), подменю выбора события в `DEV`.
- Флагман GoF-style: расчёт ангара по тирам `MK1–MK3`, веса малых боевых кораблей, заглушки моделей `MK2`/`MK3` на базе `MK1`, погрузка/выгрузка, готовые флоты и отправка 1–2+ флотов, транспорт как отдельный юнит, вылет транспорта с пехотой только после победы в космическом бою.
- События и сканер: привязка спавна из `DEV` к текущей системе, разброс точек без наслоения, лимит 5 событий, пассивный спавн и активный поиск через `SCANNER`.
- OTA и баланс: быстрый загрузочный экран, проверка `ota-manifest.json` / `ota-pack.zip` по версии и `SHA-256`, сохранение валидного кэша, безопасная миграция `@Serializable`, вкладка тюнинга `BalanceConfig` в `DEV`.
- Надёжность сохранений: `@Serializable`-модели имеют безопасные дефолты для совместимости при обновлении APK.
- Безопасная отмена активных миссий и перебросок: `cancelMission`/`abortMission` возвращают флот, десант и груз на планету-источник и удаляют миссию без зависших состояний.
- Доводка 3D-боя: убраны синтетические заглушки орбитальной обороны и флагмана в `BattleRenderer` (только серверные манёвры по фракции/классу), флагман рендерится крупнее и держится в тылу строя, убрано повторное пересоздание GL-программ в `BattleRenderer`/`StarSystemRenderer`/`PlanetRenderer` при готовом контексте.
- Отдельное DEV-меню: по нажатию `DEV` открывается модальное окно с вкладками (ресурсы/время, раса, спавн событий с разбросом и лимитом 5, баланс, быстрые тесты), полностью помещается в экран без обрезки и не перекрывается служебными кнопками.
- Динамика боя в стиле GoF: истребители/перехватчики активно сближаются и заходят на виражи, ударные/средние держат дистанцию с плавной ориентацией носа; флагман увеличен и держится в тылу (1.6x rear multiplier, scale x2.4); снижены засветы от взрывов/вспышек/двигателей/лучей.
- Усиленная динамика боя: увеличены частота (2.2/1.4) и радиус (4.0/2.2) маневрирования, разброс кораблей по эшелонам (xDist +33%, zSpread +50%), скорость доворота носа (5→8), крен (2.5→3.5); корабли меньше слипаются и активнее маневрируют.
- Флагман противника держится в тылу по тем же правилам, что и флагман игрока (зеркальная якорная точка, rear multiplier).
- Спокойная орбитальная парковка без быстрого вращения (freq 0.3-0.6, orbitR 0.9-1.6).
- Видимый обратный перелёт RETURNING: маркер движется по маршруту от цели к базе.
- Наземный штурм только после победы в космосе; расчёт сил из реальных данных десанта/гарнизона/обороны.
- HOLO-TABLE синхронизирован с реальным ходом симуляции; засветы снижены.

## Требует проверки на устройстве
- Вёрстка «ИМП» в `TopTelemetryBar` и строк казны в панелях слотов/планеты.
- Плавность камер на `SYSTEM`/`BASE`, непрерывность орбит и тонкое кольцо.
- Работа степпера высадки (`±5`/`MAX`), двухколоночного профиля, стартового окна выбора расы и цикла миссии (`ARRIVED` -> автовозврат `RETURNING`).
- Заполнение состава флота/десанта из экрана «Флот и десант» при открытии окна отправки миссии/рейда и корректное поведение при смене планеты-источника.

## Подтверждено провереным состоянием (код + тесты + сборка)
- Флагманы обеих сторон строго в своих тылах: атакующий на `-60.0`, защитник на `+60.0` по мировой оси боя (FLAGSHIP_REAR_DISTANCE = 60.0f), независимо от камеры (`ORBIT VIEW` / `BRIDGE COCKPIT`).
- Флагманы на противоположных сторонах центра боя на большой дистанции (серверная траектория: ±420.0 для флагманов vs ±300.0 для обычных носителей; дистанция больше глубины фронтов в 2+ раза).
- Плавное движение без рывков: dt ограничен до 33 мс, шаг симуляции ограничен до 50 мс даже на 2x/4x; после прибытия корабли занимают статичную позицию (без синусоидального патрулирования); ориентация носа ограничена экспоненциальным доворотом с жёстким лимитом крена.
- Бой проходит через состояние HOLO-TABLE (GROUND_ASSAULT) до завершения миссии.
- HOLO-TABLE открывается при достижении PhaseTransition в реплее: панель GROUND ASSAULT // HOLO-TABLE появляется в течение наземного штурма, счётчики секторов/прогресса и сил сторон обновляются синхронно с воспроизведением (computeBattleProgressAt). Экран итогов (ПОБЕДА // ПЛАНЕТА ЗАХВАЧЕНА / ПОРАЖЕНИЕ // ОТСТУПЛЕНИЕ) открывается после завершения реплея, закрытие возвращает в BASE/SYSTEM без зависших оверлеев.

## Открытые задачи (бэклог)
1. UI-обратная связь: явные причины блокировок (нехватка казны, нет флагмана, лимит 5 событий, нехватка ангара/десанта/груза).
2. Дальнейшая полировка отмены миссий в UI (кнопки/статусы) и проверка на устройстве.
3. Визуальная проверка на устройстве: корабли и флагман в 3D-бою (маневрирование, отсутствие засветов), новое DEV-меню.
4. Полировка UI флагмана, OTA-экрана и DEV-вкладки баланса на устройстве.

## Проход 1 (core + тесты) — применён (commit this revision)

## Доработка BattleVisualEvent / BattleChoreography
- `BattleVisualEvent.kt`: KDoc поля `flagship` в `SquadManeuver` уточнён — флагман может быть у любой стороны (`ATTACKER` и `DEFENDER`).
- `BattleChoreography.kt`: добавлена чистая функция `flagshipSeparationOk(...)` (несколько перегрузок) для проверки разнесения флагманов и дистанции до ближайшего фронта; проверены согласованность `BattleScene`-констант с позициями флагманов; `positionAt` сохраняет отсутствие наземного сдвига при `groundStartMs == null` и плавный ramp по `smoothstep` при активном `groundStartMs`.
- `BattleChoreographyTest`: добавлены тесты непрерывности по `dt`, детерминированности/независимости от шага запроса, поведения `groundStartMs`, `flagshipSeparationOk`.
- Проверка: `gradle clean test --offline -x generateOtaManifest` — BUILD SUCCESSFUL.
- Заменён `BattleChoreography.kt` на каноническую реализацию (Vec3, BattleChoreography, positionAt/headingAt/smoothstep и др.); исправлены ошибки компиляции (`anchor.third`, `GROUND_ADVANCE_RAMP_MS`).
- `BattleVisualEvent.kt` синхронизирован с канонической версией (`GroundProgress`, `PhaseTransition.durationMs = 0L`).
- `CombatEngine.kt` / `CombatTypes.kt` / `BattleModels.kt` уже содержали изменения Прохода 1 (флагман, `GROUND_MIN_DURATION_MS`, наземная фаза с `GroundProgress`, `toReplay()` с `durationMs`).
- Проверка: `gradle clean test --offline -x generateOtaManifest` — BUILD SUCCESSFUL (все core-тесты зелёные).

## Правила ведения статуса
- После каждой крупной задачи / пакета правок перед финальным ответом обязательно обновлять этот файл: актуальный хэш коммита, перечень выполненных пунктов, что проверено тестами/сборкой, что требует визуальной проверки на устройстве и обновлённый список открытых задач.


## Проход: отказ от 3D-сцены боя → тактический экран (текущий)

- Удалены `androidApp/.../render/BattleRenderer.kt` и `androidApp/.../ui/Battle3DScene.kt` (OpenGL-рендер космических сражений, GLSurfaceView).
- `BattleReplayScreen`/`BattleReplayHud` переведены на чистый тактический Compose: фазы `ORBITAL ENGAGEMENT` → `GROUND ASSAULT`, шкала `ATTACKER/DEFENDER`, скорость `1x/2x/4x` + пауза + `SKIP`, `GroundAssaultPanel` (HOLO-TABLE). Воспроизведение таймера теперь управляется самим Compose (без GL-потока). Убраны `BridgeCockpitOverlay`, выбор камеры `BRIDGE COCKPIT/ORBIT VIEW`, debug-пикер мостика.
- `BattleSceneState` удалён (больше не нужен). `BattleCameraMode`/`BattleReplay.availableCameraModes` сохранены в контрактах.
- `core`: удалены `BattleChoreography.kt` и `BattleChoreographyTest.kt` (3D-хореография). Константы `BattleScene` (нужные `CombatEngine`) сохранены в `CombatTypes.kt`.
- Кнопки переименованы: `ТЕСТ 3D-БОЯ` → `ТЕСТ БОЯ` (включая `(3 ФРАКЦИИ)` варианты), `СМОТРЕТЬ 3D-РЕПЛЕЙ` → `СМОТРЕТЬ РЕПЛЕЙ`, `3D-РЕПЛЕЙ (SANDBOX)` → `РЕПЛЕЙ (SANDBOX)`.
- `StarSystemRenderer.kt`, `MapLayers.kt`, DEV MENU и межсистемное движение не изменены; логика `RETURNING` сохранена.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: тактический бой без визуализации + спокойная орбита/возврат + вращение планет (текущий)

- Удалены кокпит-оверлей `BridgeCockpitOverlay` и функции `draw*Aegis/Kryos/VesperaBridge`, debug-список `DEBUG_BRIDGE_FACTIONS`; кнопки «РЕПЛЕЙ» в баннере боя и «СМОТРЕТЬ РЕПЛЕЙ» в `BattleSummaryDialog` убраны — прямой просмотр итогов/сводки.
- `BattleReplayScreen` больше не анимирует таймер: показывает финальную тактическую сводку (`BattleReplayHud` с `playbackMs = durationMs`); `LAST BATTLE · REPLAY` → `LAST BATTLE · RESULT`.
- Орбитальный маркер миссии привязан к `orbitProgress` (smoothstep, 2 витка) вместо `simulationSeconds(now) × timeScale`; `RETURNING` использует корректные `departureTime/arrivalTime`.
- `OrbitalMotion.ANGULAR_SPEED` снижен в 2 раза (`1/12` рад/с).
- `PlanetRenderer`: добавлено плавное медленное вращение планеты вокруг оси в режиме `BASE`.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: корректная видимость миссий RETURNING (текущий)

- main @ `5b68873` (якорь старта возврата с аномалии к departureTime; без «мёртвых точек» на краю; бейдж времени обратного рейса).

- StarSystemRenderer.kt: стартовая точка возврата с аномалии привязана к `departureTime` (и для активной, и для закрытой аномалии) вместо `simulationSeconds(now)`; устранено «плывущее» начало.
- StarSystemRenderer.kt: в межсистемных перелётах маркер больше не «прилипает» к краю вне активного участка — рендер пропускается, если локальный прогресс вне [0,1].
- MapLayers.kt: в галактической карте время обратного рейса для бейджа ограничено снизу нулём (`arrivalTime - now`).
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: журнал событий империи и прозрачность аномалий (текущий)

- Добавлена модель `EmpireEvent`/`EmpireEventKind` и поле `empireEvents` в `GameState` (с дефолтом для совместимости сейвов).
- `LocalAuthoritativeServer.advance` и команды ускорения записывают события: завершение стройки/найма, разведка и рейды на аномалии, бои/захват планеты, разведка планет, транспорт, колонизация, возврат флота на базу.
- `AnomalyActionContent`: показывает тип объекта, риск засады/этапы, время исследования, награду и статус назначенной миссии (в пути/на орбите/возврат/не назначена).
- `VoidAlliancesApp`: компактный журнал событий империи с меткой непрочитанного и кнопкой открытия тактической сводки по `battleId`.
- Добавлен тест `anomaly exploration completes by timer and grants reward without desync` в `GalaxyAndBattleTest`.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась.

## Проход: надёжный цикл боя, HOLO-TABLE, итоги и возврат (текущий)

- CombatEngine: наземная фаза теперь собирает `GroundProgress` в отдельный список; при отсутствии гарнизона длительность `max(GROUND_MIN_DURATION_MS, 5 раундов)`, при наличии — по фактическим раундам; `PhaseTransition` и прогресс эмитятся в корректном порядке.
- BattleReplayHud: `GroundAssaultPanel` (HOLO-TABLE) показывается по фазе или fallback для старых реплеев (groundRounds/захват с десантом); не рисуется при отсутствии десанта у атакующего; панель потребляет последний `GroundProgress` (секторы/силы) с fallback к отчёту.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: мелочи BASE/системы/галактики (текущий)

- MapLayers.kt: убрано всегда-истинное условие `slot.type != null` внутри `isBuilt` (предупреждение компилятора).
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: регрессионная безопасность перед вечерней проверкой (текущий)

- Проверено отсутствие ссылок на удалённый 3D-рендер в коде (только комментарии/история).
- Юнит-тесты core зелёные; androidApp собирается.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: экономический цикл и тесты (текущий)

- Добавлен `src/test/kotlin/com/voidalliances/core/economy/EconomyResourcesTest.kt`: начисление ресурсов за прошедшее время, лимиты складов, рост вместимости от уровня склада/HQ, добыча на развитой планете, завершение апгрейда по таймеру.
- Публичные контракты сервера и рендер не менялись.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: ударные группы и сводка флотов (текущий)

- `FleetMission.hasGroundAssaultForce` — признак наличия десанта для фазы `GROUND ASSAULT`.
- `ActiveOperationsHud` помечает атакующие миссии без десанта как `(БЕЗ ДЕСАНТА)`.
- Добавлен `src/test/kotlin/com/voidalliances/core/model/FleetMissionTest.kt`.
- Публичные контракты сервера не менялись.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.

## Проход: тактические карточки юнитов (текущий)

- В `ActionDrawer.kt` добавлены роли/статы кораблей (перехват, удар, удар по крупным, носитель/флагман, транспорт) и десанта (штурмовой десант, тяжёлый штурм, осада) с ключевыми статами.
- Усилено предупреждение при атаке без десанта: орбита зачищается, но планета не захватывается.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.


## Проход: модуль альянсов и готовность серверного состояния к онлайн-синхронизации (текущий)

- Добавлена сериализуемая модель `Alliance` и связанные типы `AllianceRole`, `DiplomaticStatus`, `AllianceMember`, `AllianceMessage`.
- `GameState` расширен полем `alliances: List<Alliance>` и helper-методами `playerAlliance()` / `diplomaticStatus(...)`.
- В `GameProtocol` добавлены команды `CreateAllianceCommand`, `JoinAllianceCommand`, `LeaveAllianceCommand`, `SendAllianceMessageCommand`, `SetAllianceDiplomacyCommand`.
- `GameApiService`, `LocalAuthoritativeServer`, `LocalServerTransport` реализуют операции альянсов: создание/вступление/выход, общий чат, базовые дипломатические статусы (союзник/нейтрал/враг).
- Android UI получил экран-диалог альянса: участники и роли, чат, дипломатия, базовые действия; видимость союзных систем/планет через helper-методы состояния.
- Добавлен юнит-тест `SerializationRoundTripTest`: round-trip JSON для `GameState`, `GameSnapshot`, `ServerEvent`, `PlayerCommand`, `Alliance`, а также восстановление `LocalAuthoritativeServer` после перезапуска.
- Публичные сигнатуры `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` сохранены.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась.

## Проход fix-патча (повтор) — текущий коммит

- Убран кружной орбитальный маркер флота при статусе `ARRIVED` в `StarSystemRenderer` (флот паркуется на позиции цели).
- Проверено: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась.

## Проход fix-патча: старт профиля и сброс сессии (текущий)

- Исправлен `LocalServerTransport`: добавлены override `initializeProfile` и `resetSession` (раньше использовался no-op default из `GameApiService`, поэтому кнопка `НАЧАТЬ СЛУЖБУ` не создавала профиль).
- Добавлен `resetSession()` в `LocalAuthoritativeServer` (полный сброс состояния и сохранения к чистому seed без перезапуска приложения) и в интерфейс `GameApiService` (с алиасами `resetTestSession`/`clearSession`/`resetProfile`).
- Кнопка `СБРОСИТЬ ТЕСТОВУЮ СЕССИЮ` в настройках теперь вызывает `game.resetSession()` и обновляет статус.
- Добавлены юнит-тесты `ProfileSessionFixTest` (старт профиля и сброс сессии).
- Проверено: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась.
- Открытый бэклог: выбор источника миссии, расширение карты/гарнизоны/пираты, верстка HUD, обрезка текстов и таймстемпы, рандомизация боевых сводок (частично уже есть), стабилизация RETURNING/маркеров.

## Проход: fix-патч (старт/сброс, HUD, источники миссий, события, гарнизоны/пираты)

- Старт/сброс сессии: `LocalServerTransport.initializeProfile` теперь делегирует в сервер; `resetSession` сохраняет seed и возвращает чистый старт без перезапуска приложения. Тесты `ProfileSessionFixTest`.
- Выбор источника миссии: в `RemotePlanetActionContent` и `AnomalyActionContent` добавлен выбор планеты-источника среди owned-планет с кораблями; запуск использует выбранную планету.
- HUD и карточки: верхний правый HUD перестроен в `Column`/`Row` с `spacedBy`; `ActiveOperationsHud` показывает `mission.targetName` с fallback и допускает 2 строки заголовка.
- События: `
