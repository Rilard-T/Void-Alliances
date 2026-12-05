# PROJECT_STATUS.md — Void Alliances: Starlight
- cosmetic: заменена косметика кораблей на скины планет (атмосферы, ночные огни городов, орбитальные кольца/лифты) и звёзд (спектры/короны, двойные звёзды, свечение туманностей) для owned-планет/систем; расширены CosmeticCategory, CosmeticLoadout и CosmeticCatalog.
- androidApp: ACTIVE OPS HUD height capped for sensorLandscape (bottom safe margin 120dp, `contentMaxHeight` via `(maxHeight - 217.dp).coerceIn(48.dp, 195.dp)`); Empire Log modal resized to `fillMaxWidth(0.84f).widthIn(max = 560.dp)`, `fillMaxHeight(0.82f)` with opaque backdrop (0.97f) and click interception to prevent underlying button bleed-through.

## Проход: «Флот и десант» — шаг ±1, MAX и выбор флагмана (текущий)

- main @ `7c48e6b` (перед работой взят `git pull --rebase`; правки только в экране «Флот и десант», окне отправки/наборе состава и `core`; чат альянса, сводка боя, верфь, скорость, ACTIVE OPS, журнал, защита родной системы и скины не менялись).
- **Шаг ровно ±1:** `DropStepper.STEP = 1`, `increase`/`decrease` без блока по 5; в `ActionDrawer` подписи `-1`/`+1` и комментарий «шаг ровно ±1», в `FleetTroopScreen` — уже ±1. Тест `drop stepper changes count by one within limits` (`core`, `MechanicsTest`).
- **Кнопка `MAX` для каждого юнита:** в `FleetTroopScreen` у каждого типа десанта добавлена `MAX` рядом с `±` (ставит `FleetLoadout.maxTroops`: остаток казармы и свободная вместимость носителей); в `ActionDrawer` `MAX` уже был у каждого корабля и типа десанта и проверяется той же таблицей.
- **Выбор флагмана:** в `FleetLoadout` добавлены `flagshipCandidates` (только авианосцы, старшие тиры первыми, детерминированный порядок) и `resolveFlagship` (выбранный, пока он на орбите, иначе старший доступный; `null`, если авианосцев нет). Выбор хранится в общем состоянии приложения (`flagshipPlans`, id планеты → авианосец), показывается и в `FleetTroopScreen` (пометка «ФЛАГМАН» в списке флота + кнопки выбора), и в окне отправки (`ActionDrawer`: строка «ФЛАГМАН: … · ВХОДИТ В СОСТАВ», кнопки-кандидаты, метка `★ ФЛАГМАН` у корабля). Флагман входит в состав, а при потере/уходе с орбиты нормализуется на старший доступный; если авианосцев не осталось — показывается предупреждение, а атака остаётся выключенной. Тесты `flagship candidates are carriers from the highest tier`, `chosen flagship is normalized when the fleet changes` (`FleetLoadoutTest`).
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 145 тестов, 0 падений.
- Сборка: `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась: новые `MAX` и кнопки флагмана в обоих окнах стоит открыть глазами в landscape.

## Проход: колонизация возвращает флот, родная система неприкосновенна

- main @ `c9762ef` (перед работой взят `git pull --rebase`; правки в `core`, строке сводки боя и два compile-фикса чужого прохода ACTIVE OPS; после rebase проверки прогнаны повторно).
- **Колонизация:** на новой колонии остаются только высаженный десант и груз; **вся эскадра** (транспорты и боевой эскорт) уходит домой отдельной миссией `RETURNING` со своим таймером и возвращается на базу целиком (раньше корабли оседали на колонии). Если планету заняли, пока колонизатор летел, правило прежнее: всё возвращается домой.
- **Защита родной системы:** без нового сериализуемого состояния в профиле — родная система берётся из уже существующего признака столицы `Planet.capitalFaction` (`GameState.homeSystemIdOf`). Планеты родной системы владельца **не меняют владельца** даже после победы в обеих фазах: `ownerId`/`capitalFaction`/ресурсы остаются у защитника, трофеи не начисляются, выживший флот атакующего возвращается домой. В сводке боя — строка «ПЛАНЕТА НЕ ЗАХВАЧЕНА · РОДНАЯ СИСТЕМА ЗАЩИЩЕНА» (флаг `BattleReport.homeSystemProtected`, дефолт `false` для старых реплеев), в журнале — событие «РОДНАЯ СИСТЕМА ЗАЩИЩЕНА». Тест `home system planet is not captured even when the assault wins` построен на планете-столице соперника (`capitalFaction = Faction.AEGIS`) и проверяет, что признак столицы не стирается.
- **Ветка `scheduleReturn` без кораблей:** недостижима (без живых кораблей орбиту не удержать, десант не высаживается) — высадка десанта/груза на `ownedBerth` удалена, остался только безопасный выход.
- **MK3 и лаборатория:** UI и DEV-меню уже читают `ShipyardRules` (MK1/MK2/MK3 = 0/1/3); устаревших упоминаний лаборатории 2-го уровня для MK3 через `grep` не найдено, таблица закреплена тестом `core`.
- Тесты: `gradle clean test --offline` — BUILD SUCCESSFUL, 143 теста, 0 падений (новые: `colonization lands the troops and sends the whole fleet home`, `home system planet is not captured even when the assault wins`, `shipyard and lab requirements share a single table`; старый `colonization keeps the whole escort on the new colony` заменён).
- Сборка: `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL (попутно два compile-фикса прохода ACTIVE OPS: `reverseScrolling` вместо `reverseLayout` и импорт `fillMaxHeight`; раскладка и высота HUD не менялись).
- Визуальная проверка на устройстве не проводилась: строку «РОДНАЯ СИСТЕМА ЗАЩИЩЕНА» в сводке боя стоит открыть глазами.

## Проход: сводка боя, скорость, верфь и переброска флота

- main @ `4b5b275` (UI `androidApp/.../ui` + правила флота/миссий в `core`; чат альянса, раскладка ACTIVE OPS/HUD/журнала, косметика планет/звёзд и вращение маркеров на орбите не менялись).
- **Сводка боя:** `BattleSummaryDialog` (`BattleReplayHud.kt`) для незахваченной планеты пишет отдельной строкой «ПЛАНЕТА НЕ ЗАХВАЧЕНА · ДЕСАНТ НЕ ВЫСАЖЕН» (когда десанта в бою не было), «… · ОРБИТУ УДЕРЖАЛ ГАРНИЗОН» или «… · АТАКА ОТБИТА»; окно компактное под `sensorLandscape` (`fillMaxWidth(0.86f)`, `widthIn(max = 520.dp)`, `heightIn(max = 300.dp)`, прокрутка внутри рамки), а не растянуто на весь экран.
- **Скорость (`1x/5x/20x/60x`):** подпись кнопки выводится из реального `state.timeScale`, а не из локального `remember`-счётчика; индикатор больше не сбрасывается на `1x` при перестройке панели или переходе к фазе миссии. Следующая скорость считается от фактической.
- **Верфь и лаборатория:** требования тиров вынесены в `ShipyardRules` (`core/model/Ship.kt`) — верфь MK1/MK2/MK3 = 1/2/3, лаборатория MK1/MK2/MK3 = 0/1/3 (сервер и UI читают одну таблицу; MK3 требует лабораторию 3, у MK2 нет ложного завышенного порога). Панель верфи показывает `LAB L3`, подсказку «НУЖНА ЛАБОРАТОРИЯ L… (ЕСТЬ …)» и держит кнопку выключенной до выполнения обоих требований. Ошибка (`ERR // …`) сбрасывается при переключении вкладок MK1/MK2/MK3 и при нажатии «СТРОИТЬ» (`onClearError`).
- **Переброска/колонизация/возврат (`LocalAuthoritativeServer`):**
  - `ownedBerth(originPlanetId)` — детерминированная планета посадки: источник → своя планета в той же системе (по орбите) → любая своя (по id).
  - DEPLOY, если цель больше не своя: корабли, десант и груз не оседают у соперника, а идут обратным рейсом (`scheduleReturn`).
  - COLONIZE: на новой колонии остаётся **вся** эскадра (раньше оставались только транспорты, боевой эскорт исчезал); если планету заняли — флот, десант и груз возвращаются домой.
  - RETURNING при потерянной базе: флот не отдаётся врагу и не телепортируется — идёт на ближайшую свою планету своим ходом (пересчёт `arrivalTime`), событие «ФЛОТ ВЕРНУЛСЯ НА БАЗУ» пишет фактическую планету посадки.
  - `cancelMission` возвращает корабли/десант/груз на `ownedBerth`, а не на потерянную планету-источник.
  - `scheduleReturn` без кораблей не теряет десант и груз: высаживает их на ближайшую свою планету.
- Тесты (`core`, 141/141): новые — `deploy returns the fleet home when the target planet is lost`, `colonization keeps the whole escort on the new colony`, `colonization returns the fleet when the target is taken first`, `cancelled mission returns to another own planet when the origin is lost`, `mk3 needs a third level tech lab` (плюс шаговый хелпер `advanceTo`, не режущийся лимитом dt).
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL (141 тест, 0 падений); `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась: компактную сводку боя в landscape, подпись скорости и панель верфи с `LAB`-требованием стоит открыть глазами.

## Проход: план «Флот и десант» применяется при отправке миссии

- main @ `0433b1c` (UI + правила `core`; окно боя, счётчики `+`/`-` кораблей, чат альянса, тайминги/орбиты полётов и ландшафтный HUD не менялись).
- План загрузки десанта больше не живёт внутри `FleetTroopScreen`: он поднят в корневое состояние `VoidAlliancesApp` (`troopPlans`, id планеты → десант) и передаётся и в раздел, и в окно отправки миссии.
- Окно отправки (`RemotePlanetActionContent`, `ActionDrawer.kt`) при открытии/смене планеты-источника подставляет сохранённый план и выбирает корабли, стоящие на орбите (`stationedFleet`); правки `−`/`+`/`MAX` сразу пишутся обратно в общий план, а при потере кораблей или гарнизона выбранный десант подрезается по живому состоянию.
- `FleetLoadout.planForMission(ships, garrison, planned)` в `core`: единая точка применения плана — `normalize` по живому гарнизону и вместимости кораблей. Устаревший план (погиб авианосец, гарнизон истрачен) не даёт отправить больше, чем принял бы сервер; без кораблей/гарнизона десант не набирается.
- `FleetTroopScreen` принимает `plans`/`onPlansChange`, по-прежнему нормализует план для показа и обновляет его из `−`/`+`/`АВТО`/`СБРОС`; добавлена подсказка, что план подставится при отправке миссии с этой планеты.
- Тесты: в `FleetLoadoutTest` 5 новых тестов — применение плана в пределах живого гарнизона, обрезка после гибели авианосца, пустой план без кораблей/гарнизона, совпадение с `suggestedLoad` и идемпотентность (всего 19/19).
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL (19/19 в `FleetLoadoutTest`); `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL на базе `8dc7803` + эти изменения.
- Блокер сборки не в этом проходе: `main` @ `fc20653` («remove run{} wrapper in alliance chat») не собирается — `game.sendAllianceMessage()` (`suspend`) вызывается без локального хелпера `fun run(block: suspend () -> Unit)` в `VoidAlliancesApp.kt:928`. Зона чужого прохода (чат альянса), не правилась; владельцу прохода нужно сохранить текст в локальную переменную и вызвать `run { game.sendAllianceMessage(text) }`.
- Визуальная проверка на устройстве не проводилась (план в окне отправки стоит открыть глазами).

## Проход: исправлена отправка сообщений в чат альянса (UI-привязка)
- androidApp: убрана обёртка `run { }` из `onClick` кнопки «ОТПРАВИТЬ» в BasicTextField чата альянса — присваивание очистки поля не выполнялось, текст оставался в state и вызывал ложную ошибку «Сообщение не может быть пустым» на сервере.

## Проход: зафиксирована орбитальная парковка маркера флота при ARRIVED

- androidApp: StarSystemRenderer.kt — при статусе ARRIVED маркер интерсистемного флота больше не вращается по орбите аномалии, а фиксируется на точке прибытия.

## Проход: удалены заглушки тестового боя/штурма, стратегический темп полётов (текущий)

- main @ `13db17d` (UI + баланс/тайминги в core; обычные миссии, боевая логика, счётчики `+`/`-`, чат альянса и экран «Флот и десант» не менялись).
- Удалены заглушки тестового боя и штурма: `core/combat/BattleSandbox.kt` (`createThreeFactionReplay`, `createPlanetAssaultReplay`), кнопки `ТЕСТ БОЯ` / `ТЕСТ ШТУРМА ПЛАНЕТЫ` в HUD, `ТЕСТ БОЯ (3 ФРАКЦИИ)` в настройках и панели планеты, вкладка `ТЕСТЫ`/`РЕПЛЕЙ (SANDBOX)` в DEV-меню и параметры `onLaunchTestBattle` во всех панелях. Настоящие реплеи боёв (`report.toReplay()`, `BattleReplayScreen`) и боевые миссии остались.
- Полёты: `Economy.MIN_TRAVEL_SECONDS = 120` — даже прыжок внутри системы не короче 120 с; `anomalyTravelSeconds` (разведка и PvE) → 120–300 с (`MAX_ANOMALY_TRAVEL_SECONDS = 300`); `SPY_MAX_TRAVEL_MS` 15 с → 300 с. Перелёты на дистанциях Kepler→Vega занимают ~120–300 с.
- Процедуры на орбите (`BalanceConfig.MissionRulesConfig` и `MissionRules`): бой/транспорт/колонизация/аномалия — 300 с, разведка/переброска — 120 с (было 4–12 с).
- Тесты: `StarlightMechanicsTest` — новые дефолты (300 000) и новый тест `mission procedures keep strategic duration` (конфиг + статичные дефолты + аномалия); `GalaxyAndBattleTest` — проверка минимума 120 с и полёта на аномалию 120–300 с.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась (удалённые кнопки и обновлённый HUD стоит проверить глазами в landscape 360dp).

## Проход: PROTECTORATE в столбце кнопок и развязка низа для landscape

- main @ `8d8d56d` (только Compose/UI; серверная логика, тайминги, правила боя/миссий, счётчики `+`/`-` и чат альянса не менялись).
- Игра заперта в `sensorLandscape`, т.е. 360dp — это высота экрана: прошлые отступы под портрет давали пересечения HUD с нижними элементами.
- `ProtectorateBadge` больше не пропадает на телефонах: перенесён из верхней панели в правый столбец служебных кнопок (первым, над `АЛЬЯНС/ЖУРНАЛ`), показывается при `highestHq < 3`; параметр `highestHq` убран из `TopTelemetryBar`.
- Верхняя панель: порог компактного режима `640 → 560dp` (без бейджа полная шапка занимает ~505dp), так что на landscape-телефонах 640–780dp ресурсы остаются четырьмя блоками `MTL/GAS/CRY/VC`.
- Левая колонка `TopStart` (start 16, top 44): `ACTIVE OPS` + баннер боя + `ERR` стоят друг под другом — больше не наезжают друг на друга и на HUD; баннер получил `widthIn(max = 320dp)` и текст в `weight(1f)` с `maxLines = 2`.
- Высота контента ACTIVE OPS адаптивная: `contentMaxHeight = (maxHeight - 217dp).coerceIn(48, 195)`; колонка гарантированно заканчивается выше полосы колоний и навигации.
- Список колоний из вертикальной колонки `TopStart + 300dp` (в landscape уезжала за экран) переделан в горизонтальную прокручиваемую полосу `BottomStart` (`start 8, end 180, bottom 40`, фон 0.94, чипы 72–112dp).
- Нижний блок на 360dp по высоте сверен: навигация `GALAXY/SYSTEM/BASE` (чипы уже — padding 10, spacing 6) и `VISOR` стоят в полосе `bottom 8..32` с зазором ≥ 150dp по ширине; тестовые кнопки — `bottom 36..60` и `64..88` справа; полоса колоний — `bottom 40..68` (x до W−180), поэтому правая пара кнопок не пересекается; баннер и `ERR` вообще ушли с низа в левую колонку.
- Проверки: `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась (нужна глазами: шапка, левая колонка, низ на 360dp, правая колонка с бейджем).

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
- События: `FleetMission.targetName` добавлен и заполняется сервером для сохранения названия аномалии после удаления; журнал использует читаемое время (`только что`, `N мин назад`, `HH:mm:ss`).
- Гарнизоны и пираты: добавлен `EmpireEventKind.PIRATE_RAID`, базовый расчёт обороны колонии (гарнизон + флот на орбите) и периодические случайные налёты с записью в журнал; публичные методы `pirateRaid`/`triggerPirateRaid`/`defendColony`.
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась.

## Подпись APK: новый release-ключ (2026-12-05)

- Старый ключ был доступен только как write-only секреты GitHub Actions (`KEYSTORE_BASE64` и др.), прочитать его обратно невозможно, локальной копии не существовало. По решению владельца ключ перевыпущен.
- Новый ключ: PKCS12 `.signing/release.keystore`, alias `voidalliances`, RSA 4096, SHA256withRSA, срок до 2056-11-27, SHA-256 отпечаток `E8:5D:26:98:FF:FD:A0:DF:0C:25:3C:76:5E:42:51:70:0A:4C:8D:13:F3:28:68:9B:94:9E:55:29:C6:74:07:87`.
- Копия ключа лежит в облачной папке проекта: `.signing/` (`release.keystore`, `release.keystore.b64`, `keystore.properties`, `README.md`). Папка добавлена в `.gitignore` и в git не попадает.
- Секреты GitHub Actions `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` перезаписаны новым ключом (обновлены 2026-12-05 07:21 UTC).
- Проверено локально: `gradle -p androidApp assembleRelease --offline` (без `lintVital*`, которых нет в offline-кэше) — BUILD SUCCESSFUL; `apksigner verify --print-certs` у собранного APK показывает новый отпечаток, то есть APK подписан новым ключом, а не debug-фолбэком.
- CI с новым ключом не запускался (следующий push в `main` или ручной `workflow_dispatch` проверит декодирование `KEYSTORE_BASE64` в раннере).
- Важно: подпись сменилась, поэтому обновление «поверх» старых сборок невозможно — предыдущие установки придётся удалить и поставить APK заново.
- Визуальная проверка на устройстве не проводилась.

## Раздел «Флот и десант» (2026-12-05)

- Новый модуль `core/src/main/kotlin/com/voidalliances/core/fleet/FleetLoadout.kt`: чистые правила загрузки десанта без состояния — `FleetLoadout` (вместимость десанта/трюма по составу кораблей, вес единицы через `MissionRules.troopWeight`, `fits`, `maxTroops`, `suggestedLoad`, `normalize`, `problems`).
- Сводки по империи: `FleetTroopOverview.summarize/totals/summaryFor` и `FleetTroopSummary` / `FleetTroopTotals` — корабли на орбите, гарнизон планеты и уже отправленные в миссии силы по каждой колонии. Данные только читаются из `GameState`, собственных счётчиков нет.
- Новый экран `androidApp/.../ui/FleetTroopScreen.kt`: раздел «ФЛОТ И ДЕСАНТ» по планетам и системам — состав флота с тирами, вместимость десанта и трюма, гарнизон, силы в полёте, полоса загрузки, пошаговая настройка десанта (`−`/`+`, `АВТО`, `СБРОС`) и понятные причины, почему состав не уйдёт.
- План загрузки хранится только как намерение и каждый кадр нормализуется по живому `GameState`: при потере десанта или отправке миссии счётчики уменьшаются сами (без рассинхрона с сервером).
- Точка входа: кнопка `ФЛОТ И ДЕСАНТ` в правом верхнем блоке навигации `VoidAlliancesApp`.
- Контракты `ServerTransport`, `GameServer`, `LocalAuthoritativeServer` и модели `@Serializable` не менялись; окно отправки в бой, счётчики `+`/`-` атаки, чат альянса и тайминги миссий не затронуты.
- Тесты: новый `src/test/kotlin/com/voidalliances/core/fleet/FleetLoadoutTest.kt` — 14 тестов (вместимость, вес, автозагрузка, нормализация/идемпотентность, `maxTroops`, причины отказа, сводки по планетам и totals без чужих миссий).
- Проверки: `gradle clean test --offline` — BUILD SUCCESSFUL (14/14 в `FleetLoadoutTest`); `gradle -p androidApp clean assembleDebug --offline` — BUILD SUCCESSFUL.
- Визуальная проверка на устройстве не проводилась (экран не открывался в эмуляторе).
- Коммит: `1debadc` (поверх HUD-фикса `61d7592`/`eeedc12` после ребейза), запушен в `main`.
