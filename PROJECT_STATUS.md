# PROJECT_STATUS.md — Void Alliances: Starlight

## `[V63b]` — часть 2/3: контент модальных окон, карточки вылета, быстрые переходы из тупиков, фильтр журнала, `ruPlural` и сплэш

- **Коммит:** см. `git log` в `main`.
- **Проверка:** `verify.sh` (`JAVA_HOME=C:\jdk17\jdk-17.0.13+11`, Gradle 8.9 `--offline`): `scripts/check_locks.py` — `OK: regression locks passed`; `gradle test --offline` — `BUILD SUCCESSFUL` (`UP-TO-DATE`, `core/` не менялся); `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (без `assembleDebug`).
- **Первопричина пропавших элементов:** в V62c `VisorPressSurface` оборачивал `content()` в `Box(Modifier.matchParentSize())`, из-за чего все `VisorChip` и `VisorPressableBox` без явных размеров схлопывались в `0 dp`; дополнительно в V63b устранены наслоения и обрезки 9-slice рамок/чипов, низкий контраст мирного сигнала и обрезанные скроллом шапки.
- **Контракты и Технологии (`ContractsScreen.kt`, `TechScreen.kt`):**
  - В `КОНТРАКТАХ` чипы выбора колонии-склада вынесены на отдельную строку `СКЛАД:` с индикатором достаточности ресурсов, карточка `ContractCard` показывает русское имя связного (`Союз Эгиды` / `Пакт Весперы` / `Улей Ксилар`), прогресс, описание, награду без нулей и кнопки действий; активный/первый контракт раскрыт по умолчанию.
  - В `ТЕХНОЛОГИЯХ` восстановлена строка `СКЛАД:` с фиксированной подписью и прокручиваемыми чипами колоний, подзаголовок переименован в `МАКС. ЛАБ.: УР. N`, при нехватке уровня лаборатории показывается 1-тап кнопка `ПОСТРОИТЬ ЛАБ.` (при ур. 0) / `К БАЗЕ`, открывающая целевую колонию.
- **Флот (`FleetTroopScreen.kt`):**
  - Восстановлен контраст и видимость шапок карточек на обеих вкладках (`ФЛАГМАНЫ` и `ТРАНСПОРТ`), `CargoAutoRoutesBlock` переведён с двойного 9-slice на компактный аккордеон, увеличен нижний отступ `LazyColumn` (`24.dp`) против обрезки кнопок.
  - При нехватке ресурсов на апгрейд флагмана до `MK2/MK3` добавлена кнопка `ДОСТАВИТЬ С <колония>`, переключающая на `ТРАНСПОРТ` с раскрытой колонией-донором и предвыбранной целью.
- **Карточки целей и аномалий (`ActionDrawerObjects.kt`, `ActionDrawerPlanet.kt`):**
  - `АСТЕРОИДНЫЙ ТАЙНИК`: убран дубль заголовка, `PlanetStock` обёрнут в `VisorStatWell`, добавлен отступ сверху против наезда на рамку, поднят контраст мирного сигнала (`#B8D0E4`), возвращены `VisorChip` для `ИСТОЧНИК ВЫЛЕТА` и выбора перехватчиков.
  - Чужие и нейтральные планеты (`RemotePlanetActionContent`): убрана пустая полоса под заголовком, починены чипы `ИСТОЧНИК ВЫЛЕТА` и сброс/отступ скролла на вкладке `РАЗВЕДКА`, для пустых нейтральных планет (`ownerId == null`) первая вкладка называется `КОЛОНИЗАЦИЯ`, убрано противоречивое сообщение `НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА` при отсутствии флагмана; добавлены 1-тап кнопки выхода из тупиков `К ВЕРФИ` и `ФЛОТ`.
- **Профиль `ECHO`, `ЖУРНАЛ СОБЫТИЙ` и шторка `БАЗЫ` (`VisorStyle.kt`, `VoidAlliancesApp.kt`, `ActionDrawerPlanet.kt`):**
  - `ECHO`: исправлена 2-колоночная сетка `ИМПЕРСКИЕ БОНУСЫ` / `ПЛАНЕТЫ ИМПЕРИИ`, выведены склад и добыча/ч по колониям, убран лишний щиток рядом с `✕`, кнопке `СНЯТЬ` (`ЩИТ НОВИЧКА`) добавлен янтарный кант и компактное подтверждение на `hud_modal_frame_compact`.
  - `ЖУРНАЛ СОБЫТИЙ`: отфильтрованы нулевые отчёты `0 МИН` / нулевые счётчики `OFFLINE_SUMMARY` (в ленте, бейдже непрочитанных и `DevLog`), добавлены фильтры `ВСЕ` / `БОИ` / `СТРОЙКА` / `ФЛОТ`.
  - Шторка `БАЗЫ`: в списке `СЛОТЫ` добавлен мягкий нижний градиентный фейд, для `ШТАБ` добавлена кнопка `УЛУЧШИТЬ` (или статус `МАКС.` / `НЕХВАТКА` / `РЕМОНТ`), у `ОБОРОНА` сокращена подпись до `УР. N · ПВО: N бат.`, на вкладке `ИНФО` убран дубль подзаголовка и выровнен блок `ВАРП-МАЯК`.
- **Склонения `ruPlural` и сплэш (`VisorStyle.kt`, `VoidAlliancesApp.kt`, `EmpireOverviewDialog.kt`):**
  - Добавлен `ruPlural(count, one, few, many)` для счётчиков колоний (`ECHO`, `EmpireOverviewDialog`) и систем (`ГАЛАКТИКА · N СИСТЕМА/СИСТЕМЫ/СИСТЕМ`).
  - В `KeyArtSplashOverlay` полосы загрузки (`OtaIndeterminateLine` и `DOWNLOADING`) центрированы шириной `40%` (`2.5–3 dp`, скруглённые), ослаблена нижняя виньетка для читаемости логотипа `VOID ALLIANCES`.
- **Ограничения:** `core/`, заблокированные 3D-файлы (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`), `PlanetRenderer.kt`, `StarSystem3DView.kt`, `MapLayers.kt`, `HudChrome.kt` (`@LOCKED`), `HudTunerConfig.kt` (`DEFAULTS_VERSION = 11`) не тронуты; `assembleDebug` не запускался.

## `[V63a]` — часть 1/3: 9-slice рамы/карточки/кнопки из 7 PNG, фиксированный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`, `currentSystemId`, адаптивный верхний бар и механические замки

- **Коммит:** см. `git log` в `main`.
- **Проверка:** `verify.sh` (JDK 17 `C:\jdk17\jdk-17.0.13+11`, Gradle 8.9 `--offline`, `ANDROID_HOME`): `scripts/check_locks.py` — `OK: regression locks passed`; `gradle test --offline` — `BUILD SUCCESSFUL` (`413 PASSED, 0 FAILED` на `--rerun-tasks`); `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (без `assembleDebug`).
- **Сборка ресурсов (`NINE_SLICE_INSETS.txt`):** файл-справочник из коммита `c4de61d` перенесён из `androidApp/src/main/res/drawable-nodpi/NINE_SLICE_INSETS.txt` в `androidApp/NINE_SLICE_INSETS.txt`, так как `.txt` внутри `res/drawable-nodpi/` ломал `:mergeDebugResources`.
- **Механические замки регрессий:** добавлены `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `scripts/check_locks.py` (запрет правок locked-файлов без `UNLOCK=<file>`, возврата `VisorSideBrackets`, `ContentScale.FillBounds` на `hud_modal_*`/`hud_btn_action_*` и правок внутри `// @LOCKED(id=...)`..`// @END-LOCKED` без `UNLOCK=<id>`). Подключено в `.agents/skills/starlight-verify-and-push/scripts/verify.sh` и `.github/workflows/build-apk.yml` (`fetch-depth: 2` + шаг `Check regression locks`); принятые секции `bottom-dock-orb` и `top-right-buttons` в `HudChrome.kt` защищены `@LOCKED`.
- **7 PNG и окна (`VisorStyle.kt`, `TopTelemetryBar.kt`, `VoidAlliancesApp.kt`):**
  - В `nineSliceInsetsFor` подключены `hud_modal_frame_large` (217/165), `hud_modal_frame_compact` (182/154), `hud_modal_card_bg` (57/42), `hud_modal_btn_primary` (76/53), `hud_modal_btn_secondary` (69/46); в `VisorModalHeader` подключён `hud_modal_close_bg` (`30 dp` 1:1), убрана вертикальная полоса `|`, заголовок `13.5 sp SemiBold`, подзаголовок `10 sp`.
  - Полноэкранные меню (`0.95f` × `0.91f` с `safeDrawingPadding`) vs компактные диалоги (`0.60f` × `wrapContentHeight` до `0.72f`: `ВЫХОД`, `ПОКА ВАС НЕ БЫЛО`, подтверждения/переименование).
  - В `ExitConfirmDialog` иконка заменена на векторную дверь `ExitDoorIcon`, кнопка `ВЫЙТИ` переведена на `VisorSecondaryButton` без яркого циана; в `НАСТРОЙКАХ` (`TopTelemetryBar.kt`) добавлена кнопка `ВЫЙТИ ИЗ ПРИЛОЖЕНИЯ`.
- **Фиксированный док, `currentSystemId` и статусы (`HudChrome.kt`, `EmpireOverviewDialog.kt`, `ActionDrawerPlanet.kt`, `VoidAlliancesApp.kt`):**
  - В `DockHalfClipShape` вырезана центральная арка `hud_bottom_dock_bg`; `BottomDockOrb` переведён на `hud_dock_orb_ring.png` (`1:1`, `clip = false`, `+6 dp` базового подъёма).
  - Слоты дока зафиксированы: `ГАЛАКТИКА` | `СИСТЕМА` | `ИМПЕРИЯ` (`VisorIcons.HudEmpire` + счётчик колоний + красная/янтарная статус-точка).
  - Реализовано правило `currentSystemId` (`selectedSystemId`), сброс фокуса системы по повторному тапу на `СИСТЕМА`, удаление дублирующего `← СИСТЕМА` (`HudBackButton`), стрелки `<`/`>` для колоний на `БАЗЕ` и систем в `СИСТЕМЕ`, зазор `ActionDrawerPlanet` над крылом `ИМПЕРИЯ`.
  - `EmpireOverviewDialog`: группировка по системам с кликабельными заголовками (переход в 3D `СИСТЕМУ`), клик по планете открывает `БАЗУ`, 3 компактные иконки статуса (стройка, флагман, ремонт/склад >=95%).
- **Верхний бар и швы HUD (`HudChrome.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - Верхние правые кнопки (4 и 6) переведены на `hud_modal_close_bg` (`1:1`, зазор `4–5 dp`, бейджи внутри угла).
  - `SciFiTopBar` переведён на `SubcomposeLayout` — полоса ресурсов адаптируется без обрезки на `ГАЛАКТИКЕ` (6 кнопок); короткий тап открывает 3-секундную неблокирующую сводку добычи и склада; `Σ` скрыта на `БАЗЕ`; подпись профиля `9 sp` с правым отступом `16 dp`; на `ГАЛАКТИКЕ` `ДОМ` с одной иконкой `VisorIcons.Home`; `ФЛОТ` скрывается под открытой шторкой; `ВАРП-МАЯК · ШТАБ 4` при недоступности; попапы Поиск/Закладки на `hud_modal_frame_compact` + `VisorModalHeader`; легенда `АЛЬЯНСЫ` `10.5 sp`.
- **Ограничения:** `core/`, 3D-математика, шейдеры, `HudTunerConfig.kt` (`DEFAULTS_VERSION = 11`) и `VisorSideBrackets` не тронуты; `assembleDebug` не запускался.

## `[V62c]` — удалён старый синий слой по краям, фикс среза шара дока, оригинальная форма верхних кнопок, 9-slice PNG кнопок и окон

- **Коммит:** см. `git log` в `main`.
- **Проверка:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL` (`COMPILE_EXIT=0`, только старые предупреждения); `gradle test` — `BUILD SUCCESSFUL` (`TEST_EXIT=0`). Тулчейн развёрнут во временный `/tmp/tools` (JDK 17, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`, platform 35, build-tools 35.0.0), без `clean` и без `assembleDebug`.
- **Старый синий слой по краям:** удалён `VisorSideBrackets` (`VisorStyle.kt`, функция и `VisorBracketStatus`) и его вызов в `VoidAlliancesApp.kt` (`if (visorVisible) { VisorSideBrackets(...) }`, бывшие строки ~2741–2757, `zIndex(11f)`). Это был отдельный процедурный `Canvas` с вертикальными синими линиями и засечками на `2 dp` от левого/правого края; он не зависел от `visorFrame.alpha`. Теперь визор рисует только блок `visorFrame` в `HudChrome.kt` (`VisorEdges`): при `visorFrame.alpha = 0f` синих линий нет.
- **Срез шара дока на 12 часах (`HudChrome.kt`, `BottomDockOrb`):** причина — увеличенный `Canvas(requiredSize(outerSize))` оставался дочерним элементом контейнера `HudPressSurface` размером ровно `size × size` с `graphicsLayer`-слоем; кольцо радиуса `size / 2` упиралось в верхнюю границу этого бокса и обрезалось по 12 часам. Фикс: `BottomDockOrb` больше не оборачивает `Canvas` в `HudPressSurface`, корневой `Box` просто держит шар; `Canvas` на `size + 2 × max(0.55 × size, 40 dp)` центрирован поверх шара с явным `clip = false`; радиус кольца `size / 2 − strokeWidth`; у контейнера дока и `graphicsLayer` шара явно `clip = false`, высота дока получила дополнительный верхний запас `+40 dp`.
- **Верхние правые кнопки (`HudChrome.kt`):** убраны зум `1.17x`, `clip(SlantedIconButtonShape)` и `ContentScale.Crop`. PNG рисуются целиком по реальному непрозрачному bbox (`alpha > 8`): `hud_top_btn_normal/endcap.png` 129×101, bbox `4,4..126,98` (122×94, пропорция `1.298`); `hud_top_btn_active.png` 164×131, bbox `5,6..159,126` (154×120). Ширина/высота кнопок ряда считается по пропорции `122/94`, PNG вписывается в бокс через `srcOffset/srcSize` (новый `TopButtonPng`), `topRightButtons.iconOffsetX/Y/iconScale` и `alpha/bgScale` сохранены.
- **9-slice PNG (`VisorStyle.kt`):** добавлены `NineSliceInsets`, `nineSliceInsetsFor(resId)` и кэшируемый `NineSliceImage` (`BitmapFactory.decodeResource` + `remember`, 9 сегментов `drawImage`, углы 1-в-1, центральные тянутся, при нехватке места углы пропорционально сжимаются). Инсеты: `hud_btn_action_glow.png` (263×132, bbox 6..257 × 6..127) — `40/40/40/40`; `hud_btn_action_normal.png` (233×101, bbox 4..229 × 4..98) и `hud_btn_action_muted.png` (232×101) — `16/16/16/16`; вкладки — `14`/`12`. `VisorPressSurface` (кнопки `VisorPrimaryButton`, `VisorGlassButton`, `VisorSecondaryButton`, `VisorDangerButton`, `VisorButton`, `VisorTab`) переведён с `FillBounds` на `NineSliceImage`; `V41ActionButton` в `HudChrome.kt` тоже на 9-slice.
- **Окна (`VisorStyle.kt`):** из `VisorPanel` убран растянутый `hud_panel_frame_bg` с `FillBounds`; осталось чистое скошенное стекло `#07131E` alpha 0.94 и стальная кромка `#3D5B70` alpha 0.42. Добавлены опциональные параметры `frameRes` / `frameInsets` под будущий PNG-пак окон через `NineSliceImage`.
- **Ограничения:** изменены только `HudChrome.kt`, `VisorStyle.kt`, `VoidAlliancesApp.kt`, `PROJECT_STATUS.md`; `HudTunerConfig.kt` (`DEFAULTS_VERSION = 11`), инспектор, 3D-математика, `MapLayers.kt` и `core/` не тронуты.

## `[V62b]` — часть 2/2: все модальные окна на гибридный HUD, фикс `КОНТРАКТОВ`, `ECHO` и орбитальной метки под шторкой `БАЗЫ`

- **Проверка:** в облачной оболочке нет JDK/Gradle (`gradle: command not found`, `java: command not found`), поэтому `gradle -p androidApp compileDebugKotlin` и `gradle test` не запускались. Синтаксический баланс скобок проверен по всем изменённым `.kt`.
- **`VisorStyle.kt`:** единый стиль гибридного HUD. `VisorPanel` / `VisorModalSurface` — матовое стекло `#07131E`, PNG `hud_panel_frame_bg`, стальная кромка `#3D5B70` alpha 0.42 и мягкий белый блик; яркая сине-циановая обводка и неоновые уголки убраны. `VisorModalHeader` — единая шапка (белый заголовок 15.5 sp SemiBold, серо-циановый подзаголовок 10.5 sp, компактная стеклянная кнопка `✕`, разделитель `#3D5B70` alpha 0.28). `VisorTabStrip` / `VisorTab` — PNG `hud_tab_active` / `hud_tab_inactive`. `VisorPanelShell` — утопленная карточка `#0A1926` alpha 0.80, скругление 7 dp, стальная кромка 0.8 dp. `VisorStatWell` — тёмное стекло + стальная кромка. `VisorPrimaryButton` (`hud_btn_action_glow`), `VisorGlassButton` / `VisorSecondaryButton` / `VisorButton` (`hud_btn_action_normal`), `VisorDangerButton` (`hud_btn_action_muted`), цены в VC — янтарный текст `#F5C451` без сплошной заливки. `VisorChip` — тёмная карточка; `PlayerAvatar` — стальная кромка. `ProfileDialog` (`ECHO`) — колонки без верхнего/нижнего fade, нижний отступ и `Spacer(12.dp)`, уплотнённые отступы строк.
- **Модальные окна на общих примитивах:** `ФЛОТ` (`FleetTroopScreen`), `ECHO` (`ProfileDialog`), `КОСМЕТИКА`, `НОВЫЙ КОМАНДИР`, `КОНТРАКТЫ`, `ИМПЕРИЯ`, `ТЕХНОЛОГИИ`, `НАСТРОЙКИ`, `ЖУРНАЛ СОБЫТИЙ`, `ПРОЛОГ`, `ОПЕРАЦИИ`, `ПОКА ВАС НЕ БЫЛО`, `ВЫХОД`, подтверждение отказа в контрактах, `ПРОТЕКТОРАТ` / `ВАРП-МАЯК` / `ПОИСК` / `ЗАКЛАДКИ` (через `VisorPanel` / `VisorModalHeader` / `VisorModalBackdrop`).
- **`ContractsScreen.kt`:** причина схлопывания — `LazyColumn` с `weight(1f, fill = false)` внутри `Column` без собственного веса при адаптивной высоте панели. Фикс: панель получила `heightIn(min = 0.62f экрана, max = 0.82f экрана)`, внутренний `Column` — `weight(1f)`, `LazyColumn` — `weight(1f)`; сразу видны 2–3 карточки контрактов.
- **`ActionDrawerPlanet.kt` / `ActionDrawerObjects.kt` / `ActionDrawerFleet.kt` / `ActionDrawerBuildingSlots.kt`:** табы `БАЗЫ` `СЛОТЫ | ФЛОТ | ИНФО` переведены на `hud_tab_active/inactive`; кнопки `УСКОРИТЬ · N VC` / `УЛУЧШИТЬ` в строках слотов — на `hud_btn_action_glow/normal` с янтарным VC-текстом; цветные неоновые карточки (жёлтые/красные/оранжевые рамки) заменены на тёмную карточку `#0A1926` + стальную кромку `#3D5B70`; иконки VC в кнопках — янтарные. `БОЕВОЙ ВЫЛЕТ (PvE)`, `ПЕРЕБРОСИТЬ`, `АКТИВЕН`, `СНЯТЬ` идут через общие кнопки `VisorStyle.kt`.
- **`BasePlanetMedallionOverlay.kt`:** при открытой шторке `БАЗЫ` маркеры клампятся по `maxX` левее шторки; подпись правых слотов (2 часа и дальше) ставится слева от иконки и ограничена по ширине; символ `↻` таймера заменён на векторную мини-иконку часов без буквы `G`.
- **Ограничения:** изменены только `VisorStyle.kt`, `ContractsScreen.kt`, `ActionDrawerPlanet.kt`, `ActionDrawerObjects.kt`, `ActionDrawerFleet.kt`, `ActionDrawerBuildingSlots.kt`, `BasePlanetMedallionOverlay.kt`, `VoidAlliancesApp.kt` (убран тёмный `labelColor` у `VisorPrimaryButton` выхода), `PROJECT_STATUS.md`; `HudChrome.kt`, `HudTunerConfig.kt`, `HudTunerOverlay.kt`, `HudTunerPick.kt`, 3D-математика, `MapLayers.kt` и `core/` не тронуты.

## `[V62a]` — дефолты V11, PNG-визор без синих линий, фикс среза шара дока, `ВАРП-МАЯК` и 3 чипа в инспекторе, широкое окно `ОПЕРАЦИИ`

- **Проверка:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL`.
- **`HudTunerConfig.kt`:** `DEFAULTS_VERSION = 11`. Зашиты актуальные настройки пользователя в дефолты `resourcesBar`, `profileBlock`, `topRightButtons`, `dockOrb`, `dockWings`, `bottomLeftControls`, `fleetCard`, `visorFrame` (`borderAlpha = 0f`), `planetDrawer`, `planetMedallions`; `hudButtonBorderAlpha = 0f`. Добавлены 3 блока: `PROLOGUE_CHIP` (`Пролог`), `PROTECTORATE_CHIP` (`Протекторат`), `WARP_BEACON_CHIP` (`Варп-маяк`) с дефолтами `bgAlpha = 0.84f`, `borderAlpha = 0.42f`, `glowAlpha = 0f`; сохраняются в `SharedPreferences`, плоскую карту и JSON `📋 Копировать`.
- **`HudChrome.kt`:** при `visorFrame.useAsset = true` `VisorEdges` рисует ТОЛЬКО PNG-ассеты визора (`hud_visor_*`) — процедурный `Canvas`-контур и серые/синие полосы отключены жёстко; `Canvas` остаётся только при ручном `useAsset = false`. Шар дока `BottomDockOrb` рисуется в `Canvas` с безопасным внутренним запасом (`margin = 0.55 × size`) поверх подложки: свечение и оба кольца — полные окружности 360° без среза на 12 часах; контейнер дока получил верхний запас. Верхние кнопки: PNG-подложка `1.17x` внутри клипа — убрана микро-полоска на левом крае. Новый `HudCalmChip` (тёмное матовое стекло `#081624` alpha 0.84 + стальной кант `#3D5B70` alpha 0.42) и `HudBackButton` в том же спокойном стиле.
- **`VoidAlliancesApp.kt`:** `ВАРП-МАЯК` снова всегда на `СИСТЕМЕ` (`НЕ ПОСТРОЕН` / `АКТИВЕН` / `ПОВРЕЖДЁН N%`), клик открывает карточку своей колонии. `ПРОЛОГ`, `ПРОТЕКТОРАТ`, `ВАРП-МАЯК` привязаны к `prologueChip` / `protectorateChip` / `warpBeaconChip` и целям `PROLOGUE_CHIP`, `PROTECTORATE_CHIP`, `WARP_BEACON_CHIP`; старые `prologueOffsetX/Y` и `warpBeaconOffsetX/Y` в новом HUD не суммируются.
- **`HudTunerPick.kt` / `HudTunerOverlay.kt`:** 3 новых цели зарегистрированы для тапа `🎯` и перетаскивания `✋` 1-в-1; чипы `Пролог`, `Протекторат`, `Варп-маяк` добавлены в инспектор.
- **`ActiveOperationsHud.kt`:** окно `ОПЕРАЦИИ` для нового HUD — `~56%` ширины и до `65–72%` высоты экрана (`BoxWithConstraints`, `LazyColumn` без `.take(N)`), все активные операции с сразу видимыми 4–6 строками. Строка: бейдж типа (`СТРОЙКА`, `ФЛОТ`, `МИССИЯ`, `ИССЛЕД.`), название/маршрут `12.5 sp`, прогресс-бар `4 dp`, крупный таймер `15 sp`, кнопки `≥ 34 dp` (`УСКОРИТЬ · N VC`, `ОТМЕНА`). Оболочка — `#07131E` alpha 0.92, скошенные углы, стальной кант `#3D5B70` alpha 0.40.
- **Ограничения:** изменены только `HudTunerConfig.kt`, `HudTunerOverlay.kt`, `HudTunerPick.kt`, `HudChrome.kt`, `ActiveOperationsHud.kt`, `VoidAlliancesApp.kt`, `PROJECT_STATUS.md`; запрещённые файлы и `core/` не тронуты.

## `[V61]` — сетка `#`, перетаскивание `✋`, внутренности блоков, живые ползунки PNG, ровные верхние кнопки и док

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL` (`0 FAILED`, `core` не менялся).
- **`HudTunerConfig.kt`:** `DEFAULTS_VERSION = 10`. В `HudElementTune` аддитивно добавлены `contentOffsetX/Y` (`-80..80`), `iconOffsetX/Y` (`-60..60`), `textOffsetX/Y` (`-60..60`), `bgScaleX/Y` (`0.50..2.00`), `paddingH/V` (`-24..48`); дефолт `borderAlpha = 0f` (визор сохраняет `0.35f`). Все поля сериализуются в `SharedPreferences`, плоскую карту и JSON-экспорт `📋 Копировать`.
- **`HudChrome.kt`:** хелперы `tunerGlow`, `bgScaled`, `AssetBorder`; все новые поля подключены в профиле, трапеции ресурсов, верхних кнопках, шаре/крыльях дока, нижних кнопках, карточке `ФЛОТ` и визоре. `bgAlpha` передаётся в `Image(alpha = …)`, `glowAlpha` управляет свечением (при `0f` его нет), `borderAlpha > 0f` рисует тонкую рамку и на PNG. 4 верхние кнопки рисуются одной высотой, по `Alignment.Top`, обрезаются общим `SlantedIconButtonShape` (`ContentScale.Crop`, `1.12x`), иконки центрированы и привязаны к `topRightButtons.iconOffsetX/Y/iconScale`. Док: PNG `hud_bottom_dock_bg` в родных пропорциях `623×203`, верхняя арка срезана `DockWingsClipShape`, шар рисуется поверх стыка, иконки/подписи приподняты и привязаны к `iconOffsetY/textOffsetY`.
- **`ActionDrawerPlanet.kt` / `BasePlanetMedallionOverlay.kt`:** шторка и медальоны подключают все новые поля (`bgScale`, `iconOffset`, `textOffset`, `contentOffset`, `padding`), а также живые `glowAlpha`/`borderAlpha`/`bgAlpha` на PNG.
- **`HudTunerOverlay.kt` / `HudTunerPick.kt`:** в шапке `⇄ 🎯 ✋ # 👁 ✕`; полноэкранная симметричная сетка `#` (`20 dp` / `80 dp`, золотые оси с засечками, линейки сверху/слева) поверх HUD и под панелью без перехвата касаний; тумблер `Привязка` (шаг `4 dp`). Режим `✋` перехватывает касания и тащит любой из блоков 1-в-1 с учётом плотности HUD; бейдж `X: +… Y: …` у выбранного блока; панель плотная (`#06101B` alpha 0.95) с 4 секциями параметров.
- **Ограничения:** изменены только `HudTunerConfig.kt`, `HudTunerOverlay.kt`, `HudTunerPick.kt`, `HudChrome.kt`, `ActionDrawerPlanet.kt`, `BasePlanetMedallionOverlay.kt`, `PROJECT_STATUS.md`; 3D/камера, `MapLayers.kt`, `VisorStyle.kt`, `VoidAlliancesApp.kt` и `core/` не тронуты.

## `[V59b]` — часть 2/2: голографические медальоны `БАЗЫ`, фикс клиппинга шторки на `110%` и кадрирование 3D-планеты под HUD V59a

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (JDK `17.0.13+11`, `ANDROID_HOME`, без `clean`, без `--offline`, без `assembleDebug`) — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL` (`0 FAILED`, `core` не менялся).
- **Голографические медальоны на планете (`BasePlanetMedallionOverlay.kt`):**
  - Подтверждено, что слой рисуется в нативных `dp` экрана (вне `HudOverlay` / 640-скейла).
  - **Занятые и строящиеся слоты:** диаметр **`39 dp`**, полупрозрачная тёмно-сине-бирюзовая стеклянная подложка (`#13486B` → `#0A283D`, alpha `0.70–0.74`), двойная светящаяся циановая окантовка (мягкий внешний glow + чёткое кольцо `1.8 dp` `#4CEBFF` + тонкое внутреннее полупрозрачное кольцо `#A8F6FF`), яркая светло-циановая иконка `20 dp`, под кругом тёмная капсула `УР. X` (`#07131E` alpha `0.88`, кант `0.8 dp`, жирный шрифт `10 sp`); пульсация канта при стройке сохранена.
  - **Пустые слоты (`+`):** скруглённый пунктирный квадрат **`33 dp`**, полупрозрачное стекло `alpha = 0.36`, яркий светло-циановый пунктир (`1.5 dp`, `alpha = 0.88` + мягкий glow) и светлый `+` по центру; проекция и клики не изменены.
- **Правая шторка `БАЗЫ` и фикс клиппинга на `110%` (`ActionDrawerPlanet.kt`):**
  - Убран расчёт ширины от `LocalConfiguration.current.screenWidthDp` (не учитывавшего `HudScaleScope` `1.10x`), ширина (`~38–40%` экрана) и отступы жёстко привязаны к реальным `BoxWithConstraints.maxWidth` / `maxHeight` с безопасными зазорами (`>= 12 dp` справа, `>= 10 dp` от верхних кнопок и снизу) и клампом `planetDrawerOffsetX` — **0 px клиппинга** на `90%`, `100%` и `110%`.
  - Оболочка панели переведена на полупрозрачное стекло `#071422` (`alpha ~0.86`) со скошенным верхним левым углом (`chamfer 15 dp`), ярким циановым бликом по скосу и светящейся рамкой; добавлены скошенные табы `СЛОТЫ | ФЛОТ | ИНФО` (`BasePlanetChamferTabs` с циановым свечением снизу на активной вкладке) и два утопленных колодца `ДОБЫЧА` / `СКЛАД`.
  - В `BaseSlotRow`: 5–6 строк в видимой области, слева иконка `18 dp`, по центру название и длинная циановая шкала прогресса **`4.5 dp`** (`#3CE4FF` на треке `#13293D`) на всю ширину центральной колонки, справа добыча `+N/ч` либо скошенная кнопка `УЛУЧШИТЬ · ...` / `УСКОРИТЬ · ...` с адаптивным кеглем без обрезки на `90% / 100% / 110%`; для пустых слотов — чистая строка `[+] ПУСТОЙ СЛОТ`; футер `СЛОТЫ: N / M` + `ТАП — ДЕТАЛИ` без обрезки.
- **Кадрирование 3D-планеты (`StarSystemRenderer.kt`):**
  - Без изменения `M_planet`, `M_ring` и нулевого наклона камеры V57: дистанция `baseOrbitDistance()` увеличена на `+17%` (`BASE_HUD_DISTANCE_MULTIPLIER = 1.17f`, `BASE_ZOOM_MAX_DISTANCE = 5.0f * R`), а `baseShiftNdc()` получил лёгкий добор `BASE_HUD_SHIFT_BIAS_NDC = 0.06f` для центрирования сферы в левой свободной зоне между левым световым баром и правой шторкой `HELIOS PRIME`.
- **Ограничения:** изменены только `BasePlanetMedallionOverlay.kt`, `ActionDrawerPlanet.kt`, `StarSystemRenderer.kt` и `PROJECT_STATUS.md`; `HudChrome.kt`, `HudTunerConfig.kt`, `StarSystem3DView.kt`, `MapLayers.kt`, `VisorStyle.kt`, `ContractsScreen.kt`, `VoidAlliancesApp.kt` и `core` не тронуты; ресурсы строго `MTL / GAS / CRY / VC`.

## `[V59a]` — часть 1/2: возврат Visor HUD к реальным пропорциям концепта `Planet Base` в сетке `referenceHeight = 640f`

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean`, без `--offline`, без `assembleDebug`, JDK `17.0.13+11`, `ANDROID_HOME`) — `BUILD SUCCESSFUL`; `gradle test --offline` — прогон ядра (`core` не менялся).
- **Калибровка масштаба `HudOverlay` (`HudTunerConfig.kt`, `HudChrome.kt`):**
  - Подтверждена формула масштаба (`scale = constraints.maxHeight / 640f * userScale`, `LocalDensity = Density(scale, 1f)`), поэтому все дефолты на `100%` приведены к виртуальной высоте `640 dp`; `DEFAULTS_VERSION` поднят до **`8`**.
  - **Верхняя трапеция ресурсов (flush к `y = 0`):** ширина `~37%` экрана (`computeResTrapezoidWidthDp`, `resTrapezoidMinWidthDp = 420f`, без пустых боковых дыр), высота `64 dp` (`10%`), `resSigmaSizeDp = 34f`, `resIconSizeDp = 26f`, `resValueTextScale = 1.35f`, плотное тёмно-синее стекло `#071422` (`panelBgAlpha = 0.88f`), скошенные бока и выраженный циановый bloom (`trapezoidGlowAlpha = 0.58f`) вдоль нижней кромки.
  - **Верхний профиль `ECHO` и правые кнопки (4 шт.):** высота `66 dp` (`~10.3%`), `profileWidthDp = 264f`, `profileTextScale = 1.22f`, крупный `ECHO · Веспера` и чёткий светло-циановый подзаголовок `БАЗА · HELIOS PRIME`; скошенные стеклянные рамки с тонким циановым кантом и мягким верхним бликом; правые кнопки `66 dp` (`topButtonsSizeDp = 66f`, иконки `~30 dp`).
  - **Контур визора и скошенные боковые ниши (`VisorEdges`):** сверху — один чистый тонкий циановый рельс в скосы трапеции без двойных линий и ступенек; по центру левой и правой кромок (`~33%` высоты) — скошенные боковые ниши визора с ярким вертикальным светящимся циановым световым баром (сердцевина `4 dp` + средний ореол `8 dp` + мягкий вертикальный glow `15 dp`) без сплошной 1px-проволоки по всей высоте; снизу — тонкий светящийся рельс к внешним скосам крыльев дока с мягким затуханием без наезда на шторку `БАЗЫ` и кнопки.
  - **Нижний левый блок (`ОПЕРАЦИИ · N`, `🔧`, `◄ ДОМ`):** высота `64 dp` (`10%`), `ОПЕРАЦИИ` — `220 dp` (`opsChipWidthDp = 220f`), `◄ ДОМ` — `140 dp`, `🔧` — `64 dp`, скошенные углы, плотное тёмное стекло с циановым кантом и читаемым шрифтом.
  - **Центральный док (`ГАЛАКТИКА | БАЗА | СИСТЕМА`) и карточка `ФЛОТ`:** `dockOrbSizeDp = 116f` (`~18.1%`), `dockOrbLiftDp = 10f`, многослойное светящееся циановое кольцо с ореолом и крупной иконкой (`~56 dp`); крылья `dockWingWidthDp = 140f`, `dockWingHeightDp = 76f`, `dockWingIconSizeDp = 34f`, `hudLabelTextScale = 1.15f`; все 3 подписи строго выровнены по одной нижней линии (`Alignment.BottomCenter` + `DOCK_LABEL_BOTTOM_DP`); `fleetCardWidthDp = 192f`, `fleetCardHeightDp = 112f`.
- **Ограничения:** изменены только `HudTunerConfig.kt`, `HudChrome.kt` и `PROJECT_STATUS.md`; ресурсы строго `MTL / GAS / CRY / VC`, пресеты масштаба `90% / 100% / 110%` (дефолт `100%`) сохранены.

## `[V58]` — финальная визуальная полировка Visor HUD, шторки `БАЗЫ`, шапки `КОНТРАКТОВ` и перехода сплэша

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean`, без `--offline`, без `assembleDebug`, JDK `17.0.13+11`, `ANDROID_HOME`) — `BUILD SUCCESSFUL`; `gradle test --offline` — прогон ядра (`core` не менялся).
- **Эстетика визора (`HudChrome.kt`, `HudTunerConfig.kt`):**
  - В `VisorEdges` убраны сплошные вертикальные 1px-проволоки «рамки телевизора» по всей высоте левого и правого краёв.
  - Сверху — чистый скошенный контур из верхних углов (с мягким вертикальным затуханием боковых хвостов) прямо в борта трапеции ресурсов; в `SciFiTopBar` добавлено мягкое циановое свечение вдоль нижней кромки трапеции.
  - По центру левой и правой кромок — выразительные светящиеся циановые световые бары (`~28%` высоты экрана, яркая сердцевина `2.5 dp`, средний ореол `5 dp` и мягкое внешнее свечение `10 dp`).
  - Снизу — тонкая линия визора к внешним скосам крыльев дока с симметричным мягким градиентным затуханием к краям экрана (без резкого обрыва слева на `БАЗЕ`).
- **Золотая середина пропорций HUD и реально широкая трапеция (`HudChrome.kt`, `HudTunerConfig.kt`):**
  - Найдена причина узкой трапеции (~24–28% ширины экрана): внутри `HudOverlay` (`referenceHeight = 640f`) виртуальная ширина 20:9 смартфона составляет `~1422 dp`, а `SciFiTopBar` использовал `resTrapezoidMinWidthDp` (`340 dp`) как точную ширину. Введён общий расчёт `computeResTrapezoidWidthDp` (`~39%` ширины экрана при дефолте с пропорциональным масштабированием от тюнера и ограничением по свободному месту между профилем и правыми кнопками).
  - Поднят `DEFAULTS_VERSION` до `7`: `resTrapezoidMinWidthDp = 370f`, `resTrapezoidHeightDp = 46f`, `resIconSizeDp = 18f`, `resSigmaSizeDp = 24f`, `resValueTextScale = 1.08f`, `topBarHeightDp = 44f`, `profileWidthDp = 184f`, `topButtonsSizeDp = 50f` (реальная высота кнопок `44 dp`), `opsChipWidthDp = 162f`, `opsChipHeightDp = 44f`, `fleetCardWidthDp = 142f`, `fleetCardHeightDp = 82f`, `dockOrbSizeDp = 76f`, `dockOrbLiftDp = 7f`, `dockWingWidthDp = 102f`, `dockWingHeightDp = 52f`, `dockWingIconSizeDp = 23f`, `hudLabelTextScale = 0.92f`.
  - Усилена читаемость подзаголовка под `ECHO · Веспера`, плотная стеклянная заливка тактических кнопок `◄ ДОМ / ОПЕРАЦИИ / 🔧`, в карточке `ФЛОТ` силуэт корабля центрирован и целиком вмещён с ярким словом `ФЛОТ` в левом нижнем углу и чёткой чертёжной сеткой.
- **Шторка `БАЗЫ` и чужих планет (`ActionDrawerPlanet.kt`):**
  - Строка `ШТАБ`: убрана дублирующаяся обрезанная плашка справа — бонус `+10% ДОБЫЧА · +8% СТРОЙКА` выводится целиком в одном месте без многоточия.
  - Нижний футер: `ВЫБЕРИТЕ ПОСТРОЙКУ` заменено на компактную подсказку `ТАП — ДЕТАЛИ` с иконкой рядом со `СЛОТЫ: N / M`.
  - Шкалы построек: увеличены до `3 dp` высоты, яркий циан (`AccentHighlight`) на тёмной подложке (`BgDeep`).
  - Подзаголовок чужой планеты (`VESTA OUTPOST`): разнесён на две аккуратные однострочные строки (метаданные и `ВЛАДЕЛЕЦ: ...` с `maxLines = 1`).
- **Шапка `КОНТРАКТОВ` и чистый переход сплэша (`ContractsScreen.kt`, `VoidAlliancesApp.kt`):**
  - В `ContractsScreen` верхние служебные ряды (репутация/статус, вкладки фракций, выбор колонии, ресурсы и таймер/ускорение обновления) объединены в заголовок + 2 компактные строки, чтобы без скролла отображались 2–3 контракта.
  - В `KeyArtSplashOverlay` текст версии и нижний градиент гасятся (`showStatusText = false`) за `250 ms` до начала `fadeOut` сплэша, чтобы они не просвечивали поверх `БАЗЫ`.
- **Ограничения:** изменены только `HudChrome.kt`, `HudTunerConfig.kt`, `ActionDrawerPlanet.kt`, `ContractsScreen.kt`, `VoidAlliancesApp.kt` и `PROJECT_STATUS.md`; правки V57, `VisorStyle.kt`, `TechScreen.kt`, `TopTelemetryBar.kt`, `BattleReplayHud.kt` и `core` не тронуты; ресурсы строго `MTL / GAS / CRY / VC`, пресеты `90% / 100% / 110%` сохранены.

## `[V57]` — фикс 3 критических багов после V55: 3D-планета, pan/zoom `ГАЛАКТИКИ` и разведение планет `СИСТЕМЫ`

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean`, без `--offline`, без `assembleDebug`, JDK `17.0.13+11`, `ANDROID_HOME`) — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL` (`0 FAILED`, `core` не менялся).
- **3D-планета (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):**
  - **Орбитальные кольца (`baseOrbitRot`):** убрано умножение на `Ry(yaw)` слева — матрица плоскости статических колец строго `Rx(19°)` (`0°` бокового завала по Z при любом `basePlanetYawDeg` `0°..360°`). Угол `yaw` + орбитальное движение применяются только к координатам патрульных кораблей внутри плоскости (`Rx(19°) * Ry(shipAngle)`).
  - **Прыжок на первом касании:** в `StarSystemGlSurfaceView` добавлен трекинг `activePointerId`, корректная переякоровка на `ACTION_POINTER_UP` / выходе из pinch и безопасная инициализация якоря при `ACTION_MOVE` без предшествующего `ACTION_DOWN` (`delta = 0°` при касании без движения); `basePlanetYawDeg` сделан `@Volatile`.
  - **Вертикальная ось и камера:** в планетарном режиме (`baseBlend -> 1f`) камера плавно выравнивается в `yaw -> 0°`, `pitch -> 0°`, `roll = 0°`, `up = (0, 1, 0)` (единичный поворот матрицы вида); сфера планеты и 2D-пины используют строго `T(planetPos) * Ry(basePlanetYawDeg) * S(radius)` без наклона по X/Z.
  - **Вспышка светлых квадратов на 1 кадр при входе на `БАЗУ`:** добавлены синхронные флаги `planetaryRequested` / `baseSnapRequested` из `SideEffect` и общий гарда `hideSystemOverlays`, мгновенно скрывающий системные корабли, варп-билборды и аномалии в первый же кадр входа.
- **`ГАЛАКТИКА` (`MapLayers.kt`):**
  - **Разморозка pan/zoom:** устранён перехват `ACTION_DOWN` дочерним `Canvas.detectTapGestures` (который в V55 потреблял событие в проходе `Main` раньше родительского `BoxWithConstraints.awaitFirstDown(requireUnconsumed = true)`). Панорамирование, pinch-zoom (`0.65f..2.8f` вокруг центроида) и тап по системам/цитаделям объединены в один `awaitEachGesture` прямо на `Canvas`; `galaxyPanLimits` ослаблен, чтобы свободно двигать `SOL` внутри `galaxySafeRect` и не блокировать зум.
  - **Кадрирование на `zoom = 1f`:** введён внутренний отступ `GALAXY_CLUSTER_PAD = 0.20f` (`>= 18%`) внутри `galaxySafeRect` (едино для `projectPoint`, `centerOnSystem`, телеметрии и компаса).
  - **Звёзды и зоны влияния:** переведены размеры звёзд из сырых пикселей в `dp` (яркое белое ядро `4–5 dp`, многослойная золотистая/циановая корона `18–26 dp`, чёткие двойные эллиптические орбиты); зоны влияния переведены на мягкий радиальный градиент и тонкую кромку (`~0.28` на `КОСМОСЕ`, `~0.48` на `АЛЬЯНСАХ`) без наложенных «картофельных петель».
  - **Панель навигации `КОЛОНИИ | ПОИСК | ЗАКЛАДКИ`:** автозакрытие при открытии любой модалки (`LaunchedEffect(gesturesEnabled)`) и при переходе в систему; явная кнопка закрытия `×`.
- **3D `СИСТЕМА` (`StarSystemRenderer.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - **Разведение планет:** `ORBIT_INNER_RADIUS = 1.95f`, `ORBIT_OUTER_RADIUS = 3.65f`; `orbitAngle` детерминированно разводит планеты по разным квадрантам (биективная перестановка для 5+ планет, угловой разнос соседних орбит `>= 75–90°`).
  - **Бейдж гарнизона (`7`):** добавлена зона отчуждения вокруг центрального диска Солнца (`64 dp`), уводящая бейдж в сторону от звезды и подписи внутренней планеты.
  - **Шторка чужой планеты (`VESTA OUTPOST`):** добавлен мягкий fade-in `220 ms` (с задержкой `80 ms`), синхронизированный со стартом зума камеры.
- **Ограничения:** `HudChrome.kt`, `HudTunerConfig.kt`, `VisorStyle.kt`, `ActionDrawerPlanet.kt`, `BasePlanetMedallionOverlay.kt`, `TopTelemetryBar.kt`, диалоги и `core` не изменялись; ресурсы строго `MTL / GAS / CRY / VC`.

## `[V56]` — шаг 3/3: компактные медальоны `БАЗЫ`, шторка `38%` и плотные модальные окна под смартфон

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean`, без `--offline`, без `assembleDebug`, JDK `17.0.13+11`, `ANDROID_HOME`) — `BUILD SUCCESSFUL`; `gradle test --offline` — прогон ядра (`core` не менялся). Визуальная проверка на устройстве не выполнялась.
- **Медальоны 3D-планеты (`BasePlanetMedallionOverlay.kt`):**
  - Занятые слоты уменьшены с `44 dp` до `30 dp` (иконка `15 dp`, тонкая циановая окантовка `1.2 dp`, компактная плашка `УР. X` шрифтом `9 sp` с минимальными отступами).
  - Строящиеся слоты сохранили пульсирующий акцентный кант в том же размере `30 dp`.
  - Пустые слоты (`+`) переведены на деликатные полупрозрачные пунктирные скруглённые квадраты `25 dp` с тонкой рамкой `1 dp` и лёгким `+` по центру; проекция координат и клики сохранены.
- **Шторка `БАЗЫ` и чужой планеты (`ActionDrawerPlanet.kt`):**
  - Ширина `PlanetBaseSplitPanel` ограничена до `~38%` ширины экрана с чистыми зазорами от верхних кнопок, правого края и нижнего дока (`>= 12 dp`) и внутренними отступами `6–8 dp`.
  - Ужаты шапка, вкладки `СЛОТЫ / ФЛОТ / ИНФО` (`compact = true`) и колодцы `ДОБЫЧА` / `СКЛАД` (`10 sp`).
  - Строки `BaseSlotRow`: высота `36–38 dp`, зазор `4 dp`, иконка `16 dp`, компактная кнопка действия `26–28 dp` (`10 sp`, `horizontal = 6 dp`) — в списке помещается 5–6 построек; закреплённый футер с `heightIn(min = 20.dp)` и вертикальным отступом не режется по нижней кромке.
  - В `PlanetActionContent` и `RemotePlanetActionContent` ужаты вертикальные отступы и высота вкладок/кнопок при сохранении отсутствия дубля имени планеты под шапкой.
- **Модальные окна (`VisorStyle.kt` + диалоги):**
  - `visorModalWidthFraction()` ограничен до `0.76f`, внутренние паддинги `VisorPanel` (`10 dp`), `VisorPanelShell` (`8 dp`), `VisorStatWell` (`7×4 dp`), высота `VisorModalHeader` и базовые шрифты `VisorType` ужаты под альбомный смартфон (`~360–400 dp`); `HudModalScrim (0.88f)` и адаптивная высота `wrapContentHeight()` сохранены.
  - **`ТЕХНОЛОГИИ` (`TechScreen.kt`):** `LazyColumn` на `weight(1f, fill = false)`, компактные карточки (`padding 8×6 dp`, цена и кнопка `ИССЛЕДОВАТЬ` в одной строке, `heightIn(min = 26.dp)`) — помещается 3–4 технологии.
  - **`КОНТРАКТЫ` (`ContractsScreen.kt`):** компактная шапка (`VisorTabStrip 22 dp`) и карточки (`padding 8×5 dp`, `height = 3 dp` полосы прогресса) — помещается 2–3 контракта без скролла.
  - **`НАСТРОЙКИ` (`TopTelemetryBar.kt`):** строки `VisorTacticalToggle` высотой `32–34 dp`, компактные заголовки секций; `VisorTacticalToggle` и пресеты масштаба `90% / 100% / 110%` сохранены.
  - **`ECHO` (`VisorStyle.kt`):** добавлен правый отступ `end = 6.dp` в колонке `ПЛАНЕТЫ ИМПЕРИИ`, чтобы текст не прилипал к правой границе.
  - **`ИМПЕРИЯ` (`EmpireOverviewDialog.kt`), `ФЛОТ` (`FleetTroopScreen.kt`), `ШТУРМ КОЛОНИИ` (`BattleReplayHud.kt`):** приведены к общему компактному масштабу и отступам; `ЖУРНАЛ` наследует обновлённые `VisorStyle`-примитивы (`0.76f`, `VisorPanel`, `VisorModalHeader`, `VisorType`).
- **Ограничения:** `HudChrome.kt`, `HudTunerConfig.kt`, `HudTunerOverlay.kt`, `StarSystemRenderer.kt`, `StarSystem3DView.kt`, `Shaders.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt` и модуль `core` не изменялись; ресурсы строго `MTL / GAS / CRY / VC`.

## `[V55]` — шаг 2/3: строго вертикальная 3D-планета, глубокий космос и фикс камеры `ГАЛАКТИКИ`, 3 фикса `СИСТЕМЫ`

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean` и без `--offline`, JDK `17.0.13+11`, `ANDROID_HOME`) — `BUILD SUCCESSFUL`; `gradle test --offline` — прогон ядра (`core` не менялся). Визуальная проверка на устройстве не выполнялась.
- **3D-планета (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):**
  - В планетарном просмотре (своя `БАЗА` и чужие/нейтральные планеты) выставлены `BASE_AXIAL_TILT_DEG = 0f` и `roll = 0f`; удалён вертикальный наклон `basePlanetPitchDeg` (`±8°`), вертикальный свайп (`dy = 0f`) полностью игнорируется и в `StarSystemGlSurfaceView`, и в `applyDrag`.
  - Горизонтальный свайп (`dx`) крутит только непрерывный `basePlanetYawDeg` вокруг вертикальной оси `Y (0, 1, 0)`; камера на `baseBlend -> 1f` плавно выравнивается в экваториальную плоскость (`pitch -> 0°`, `up = (0, 1, 0)`), устраняя перспективный завал полюсов влево при боковом сдвиге под шторку. 2D-пины проецируются той же чистой вертикальной матрицей.
  - Орбитальные дуги `БАЗЫ`: ровно 2 тонкие сплошные светящиеся дуги (`1.46R`, `1.78R`) с матрицей `baseOrbitRot = Ry(yaw) * Rx(19°)` — наклон только по `X`, `0°` по `Z`; патрульные корабли идут строго по этим двум дугам.
- **`ГАЛАКТИКА` (`MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - Глубокий космос `#040811`: альфа `nebulaField` и диагональных рукавов снижена в 4–5× (суммарный пик `0.07–0.10`), сетка секторов приглушена до `alpha <= 0.032` (`<= 0.04`), текстовые метки `СЕКТОР A..L` скрыты.
  - Мембраны зон влияния переведены на гладкие замкнутые кубические Bezier-кривые (Catmull-Rom → `cubicTo`, заливка `0.068–0.085`, мягкое свечение + контур `1 dp`). Усилены звёздные узлы (многослойная тёпло-золотистая / голубая корона, двойные тонкие эллиптические кольца) и чёткие тонкие гиперлинии.
  - **Фикс срыва камеры:** исправлена формула `centerOnSystem` (убрано лишнее прибавление `cx/cy` к `panOffset`), переведён расчёт `galaxySafeRect` на реальный масштаб HUD (`h / 640 * hudScale`), убран сброс `zoom/pan` из `LaunchedEffect` на рекомпозициях тюнера/вкладок, убран `windowInsetsPadding(safeInsets)` с `GalaxyMapLayer`, добавлен `gesturesEnabled = !modalOpen` + `awaitFirstDown(requireUnconsumed = true)` и жёсткий покадровый кламп `clampGalaxyPan` в `galaxySafeRect`.
  - Убран 3-й ряд кнопок `КОЛОНИИ · N / ИМПЕРИЯ` из-под вкладок `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` (в V41 и legacy): под `ECHO` оставлен ровно один ряд вкладок.
- **`СИСТЕМА` (`StarSystemRenderer.kt`, `StarSystem3DView.kt`, `VoidAlliancesApp.kt`):**
  - Поднят центр проекции `SYSTEM_VIEW_LIFT_NDC` (`0.07f -> 0.20f`) и поджаты опорные радиусы орбит (`ORBIT_INNER_RADIUS = 1.55f`, `ORBIT_OUTER_RADIUS = 3.35f`), чтобы внешняя орбита и нижняя планета (`VESTA OUTPOST`) оставались выше дока.
  - Кнопка возврата на `СИСТЕМЕ` (`← СИСТЕМА` / `← ОБЗОР СИСТЕМЫ`) унифицирована через `HudBackButton` в левом верхнем углу строго под `ECHO` (единая позиция с `БАЗОЙ`, убран двойной `start`-отступ на `БАЗЕ`). В левом нижнем углу `СИСТЕМЫ` скрыта плашка `ВАРП-МАЯК · НЕ ПОСТРОЕН` над `ОПЕРАЦИИ · 0` (показывается только при реально построенном маяке).
  - Закрытие чужой планеты крестиком `X` (`closePlanetFocus`) запускает плавный отлёт в `Overview` немедленно в тот же кадр без паузы `REMOTE_DRAWER_EXIT_MS`, будит GL-цикл (`wakeRender`) и синхронизирует `PLANET_DEPARTURE_MS = 420L` с `BASE_EXIT_MS`.
- **Ограничения:** `HudChrome.kt`, `HudTunerConfig.kt`, `VisorStyle.kt`, `ActionDrawerPlanet.kt`, `BasePlanetMedallionOverlay.kt` и `core` не изменялись; палитра Весперы, вращение чужих планет без сброса шторки и ресурсы `MTL / GAS / CRY / VC` сохранены.

## `[V54]` — шаг 1/3: один тонкий контур визора, регулируемая трапеция ресурсов, смартфонные дефолты, плотный scrim модалок

- **Коммит:** см. `git log` (хэш в `main` указан в отчёте).
- **Проверка:** `gradle -p androidApp compileDebugKotlin` (без `clean`) — BUILD SUCCESSFUL (JDK 17, ANDROID_HOME через env). `gradle test` не запускался (`core` не менялся). На устройстве и сверку с концептом `Planet Base` визуально не выполнял.
- **Визор (`HudChrome.kt`):** удалены «козырёк» V49, ступенчатые рампы дока, рейлы и угловые клинья; `VisorEdges` рисует один цельный периметр `visorStrokeDp = 1.2` (альфа ~0.45, без bloom), нижняя линия обрывается у внешних скосов дока, при открытой шторке `БАЗЫ` правый нижний участок скрыт. Боковые циановые полосы — `2 dp`.
- **Трапеция:** `Box(TopCenter)` с шириной `resTrapezoidMinWidthDp.coerceAtMost(свободное место)` и высотой `resTrapezoidHeightDp`; контур, заливка и `resOffsetX/Y` относятся ко всей трапеции. `Σ, MTL, GAS, CRY, VC` равномерно на всех экранах (включая `БАЗУ`). Диапазон тюнера ширины `240..680`.
- **Дефолты (`DEFAULTS_VERSION = 6`):** трапеция `340×42`, `Σ 22`, иконки `16`, числа `0.96`; док `64/62/6`, крылья `84×46`, иконки `20`, зазор `5`, подписи `0.85`; `ОПЕРАЦИИ 142×36` (`◄ ДОМ` и `🔧` ту же высоту `36`), `ФЛОТ 128×68`; верхний бар `40`, кнопки `44`. Новый параметр `visorStrokeDp` (вкладка DECOR).
- **Модалки (`VisorStyle.kt`, `VoidAlliancesApp.kt`):** `VisorColors.HudModalScrim = 0xFF040A12 @ 0.88` рисуется первым слоем модального `Box` (`zIndex 40`) поверх всего `HudOverlay`.
- **Ограничения:** ресурсы только `MTL/GAS/CRY/VC`; пресеты `90/100/110%` не менялись. Высота дока считается из геометрии (шар + подпись), `dockHeightDp` по-прежнему справочный.
## `[V53]` — пакет Г: медальоны пинов `БАЗЫ`, чистая `ГАЛАКТИКА`, подписи шторки и единые диалоги

- **Коммит:** `2100e64`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK, поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, именованные параметры (`HudGlyph(imageVector = ...)`), метки циклов (`return@forEachIndexed`), баланс `{} () []` всех изменённых `.kt` и `git diff --check`. На устройстве и в Preview не смотрел.
- **Пины `БАЗЫ` (`BasePlanetMedallionOverlay.kt`, `VoidAlliancesApp.kt`):**
  - Новый composable `PlanetBaseMedallionOverlay` заменяет вызов `PlanetBaseScreen` в `VoidAlliancesApp`; `MapLayers.kt` не менялся. Проекция `StarSystemRenderer` и обработчик клика по слоту сохранены.
  - Занятые слоты — круглый медальон `44 dp`: плотная тёмно-синяя стеклянная подложка (`alpha ~0.86`), двойная светящаяся циановая окантовка (`1.8 dp` + внешнее свечение), яркая бело-циановая иконка `22 dp` и тёмная плашка `УР. X` с тонкой обводкой под кругом.
  - Строящиеся слоты получают пульсирующий янтарно-циановый кант вокруг медальона.
  - Пустые слоты — скруглённый `38 dp` пунктирный тактический квадрат со светлым `+` по центру.
- **`ГАЛАКТИКА` (`VoidAlliancesApp.kt`):**
  - `КОЛОНИИ · N` и `ИМПЕРИЯ` убраны из нижнего левого угла над `◄ ДОМ` / `ОПЕРАЦИИ`; внизу слева остался только `ДОМ` (и док).
  - Быстрый доступ к колониям и империи перенесён компактным рядом в верхний левый угол прямо под вкладки `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` (в обоих вариантах HUD). Легенда `АЛЬЯНСЫ` остаётся ниже и не пересекается с ним.
- **Шторка `БАЗЫ` (`ActionDrawerPlanet.kt`, `ActionDrawerBuildingSlots.kt`):**
  - Сокращения штаба заменены на `+X% ДОБЫЧА · +Y% СТРОЙКА` без обрезки слов; колодцы `ДОБЫЧА` / `СКЛАД`, шкалы, цены и футер V49 не тронуты.
  - Кнопки «ЗАНЯТЬ СЛОТ» в текущей шапке шторки нет; кричащая основная CTA пустого слота `ПОСТРОИТЬ` переведена на спокойный тёмно-стеклянный `VisorGlassButton` с циановой обводкой, чтобы не перетягивать внимание с заголовка.
- **Диалоги Visor HUD v2.2 (`TechScreen.kt`, `AllianceChatModal.kt`, `ContractsScreen.kt`, `FleetTroopScreen.kt`, `PrologueDialog.kt`):**
  - Оставшиеся ярко-залитые `VisorPrimaryButton` основных действий (`ИССЛЕДОВАТЬ`, `ПРИНЯТЬ`, `ОТПР.`, `СОЗДАТЬ`, `СДАТЬ`, `ЗАБРАТЬ`, `СОХРАНИТЬ`, `РЕМОНТИРОВАТЬ`, `ПЕРЕБРОСИТЬ НОСИТЕЛЬ`, `ОТПРАВИТЬ РЕЙС`) переведены на скошенный `VisorGlassButton`: глубокий сине-стальной фон и циановая обводка. Боевые и опасные действия остались на янтарном/аловом (`VisorDangerButton`).
  - Все чипы уже используют скошенный `VisorChip`; удалены неиспользуемые импорты `RoundedCornerShape` в `PrologueDialog.kt` и `FleetTroopScreen.kt`. `PWR` в коде отсутствует.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`. Запрещённые файлы (`HudChrome.kt`, `HudTunerConfig.kt`, `StarSystemRenderer.kt`, `Shaders.kt`, `MapLayers.kt`, `BattleReplayHud.kt`, `TopTelemetryBar.kt`) и модуль `core` не изменялись; палитра Весперы и пресеты масштаба `90% / 100% / 110%` сохранены.

## `[V52]` — отчёт и 2D-голографический реплей, компактные `НАСТРОЙКИ`, адаптивные модалки и сплэш

- **Коммит:** `c2a3f4e`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle`, `java`, `kotlinc` не найдены), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, баланс `{} () []` изменённых `.kt` и `git diff --check`. На устройстве и в Preview не смотрел.
- **Отчёт и реплей (`BattleReplayHud.kt`):**
  - Вкладки переведены на `ОТЧЁТ` и `ЗАПИСЬ`. Панель Play/Pause, скраббер и скорость `1× / 2× / 4×` показывается только на `ЗАПИСЬ`; на `ОТЧЁТ` — чистая сводка потерь, трофеев (`MTL / GAS / CRY / VC`), орбитальной и наземной фаз, секторов и состава сторон.
  - `ЗАПИСЬ` рисует строго 2D-голографический Canvas: тёмно-синий тактический фон, голографическая сетка, сканирующая линия, радиальное виньетирование, циановая атака против янтарно-алой обороны, силуэты классов (флагман позади строя, эскорт, орбитальная оборона), плавное движение отрядов по траекториям манёвров, лазерные/плазменные трассы, ракеты, вспышки щитов и гибели.
  - Добавлены обозначение перехода к наземному штурму (баннер и метка на скраббере) и 2D-скан секторов поверхности с маркерами десанта и полосой захвата.
- **`НАСТРОЙКИ` (`TopTelemetryBar.kt`):**
  - Переключатели звука, вибрации, маркеров и эффектов переведены на единый тактический тумблер `VisorTacticalToggle` вместо пары чипов; пресеты `МАСШТАБ HUD 90% / 100% / 110%` сохранены без изменений.
  - Главный блок `ИНТЕРФЕЙС И ЗВУК` поднят первым, отступы и высоты строк ужаты (`spacedBy(4.dp)`, компактные `VisorStatWell`), чтобы масштаб HUD, звук и вибрация помещались в видимую область без прокрутки.
- **Адаптивная высота модалок (`ContractsScreen.kt`, `FleetTroopScreen.kt`, `VoidAlliancesApp.kt`):**
  - У прокручиваемых `LazyColumn` в `КОНТРАКТЫ`, `ФЛОТ` (флагманы и транспорт) и `ЖУРНАЛ СОБЫТИЙ` вес изменён на `weight(1f, fill = false)`; корневые контейнеры уже были `fillMaxWidth()` без `fillMaxSize()/fillMaxHeight()`, `ИМПЕРИЯ` уже использовала `fill = false`.
- **Сплэш и ориентация (`MainActivity.kt`, `VoidAlliancesApp.kt`):**
  - `sensorLandscape` подтверждён в `AndroidManifest.xml`; в `MainActivity.onCreate` добавлен явный `requestedOrientation = SCREEN_ORIENTATION_SENSOR_LANDSCAPE` до первого кадра Compose.
  - Между строкой `ПРОВЕРКА ОБНОВЛЕНИЙ…` и полосой прогресса добавлен зазор `12 dp`.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; запрещённые файлы (`HudChrome.kt`, `HudTunerConfig.kt`, `StarSystemRenderer.kt`, `Shaders.kt`, `MapLayers.kt`, `ActionDrawer*.kt`) не изменялись, логика `core` не тронута.

## `[V51-fix]` — исправлены две ошибки компиляции release-Kotlin

- **Коммит:** `288bc0c`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle`, `java`, `kotlinc` не найдены), поэтому `:compileReleaseKotlin` не запускался. Проверены импорты, баланс `{} () []` обоих изменённых `.kt` и `git diff --check`. На устройстве и в Preview не смотрел.
- **`ActionDrawerPlanet.kt`:** `HudGlyph` в строке слота передаёт `ImageVector` через именованный аргумент `imageVector` (перегрузка для `VisorIcons`), а не `icon` (`@DrawableRes Int`).
- **`MapLayers.kt`:** `return@forEach` в цикле `nebulaField.forEachIndexed` заменён на `return@forEachIndexed`; визуальная логика слоя туманностей `ГАЛАКТИКИ` не менялась.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; другие файлы не изменялись.

## `[V51]` — камера и визуал `ГАЛАКТИКИ`, единые имена планет, чистка `ЖУРНАЛА` и адаптивные модалки

- **Коммит:** `e9e5e2e`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle`, `java`, `kotlinc` не найдены), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, баланс `{} () []` изменённых `.kt` и `git diff --check`. На устройстве и в Preview не смотрел.
- **Камера `ГАЛАКТИКИ` (`MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - `GalaxyMapLayer` получает `hudScale` из `VoidAlliancesApp` и считает безопасную область `galaxySafeRect` между верхним баром/вкладками и нижним доком с учётом масштаба HUD.
  - Проекция `projectPoint`, `centerOnSystem`, обратная проекция координат и компас переведены на эту безопасную область; `galaxyPanLimits` считает границы от её размера.
  - При смене размера вьюпорта, масштаба HUD или вкладок `LaunchedEffect` пересчитывает `zoom = 1f` и `pan = Offset.Zero`: `SOL` остаётся в центре безопасной зоны, внешние системы и гиперлинии не пропадают. Жесты перезапускаются при смене HUD-метрик.
  - Гиперлинии рисуются на всех уровнях LOD (на `FAR` чуть приглушённее), имена систем больше не отключаются на `FAR` для чужих систем, ключевые обходят бюджет подписей.
- **Визуал `ГАЛАКТИКИ` (`MapLayers.kt`):**
  - Сетка `СЕКТОР A..L` приглушена до `0.14 * galaxyBorderAlpha`, толщина `0.65 dp`.
  - Фон дополнен 9 крупными вуалями и многослойной отрисовкой туманностей (внешняя дымка, основной слой, смещённое тёплое/холодное ядро).
  - Звёздные узлы получили двухцветную тёплую/голубую корону; вокруг каждой системы рисуются два тонких чётких эллиптических кольца на всех LOD.
  - Добавлен слой мягких органических полупрозрачных мембран зон влияния фракций вокруг систем (с усилением на вкладке `АЛЬЯНСЫ`).
- **Имена планет и журнал (`core/server/GameStateSeed.kt`, `core/server/LocalAuthoritativeServer.kt`):**
  - `generateSystemPlanets` принимает `systemName` и строит имена от реальной системы: `Vega Drift` → `Vega 1..4`, `Orion Spur` → `Orion 1..5`; случайный чужой пул `Bellona` и смешение языков убраны.
  - Запись `ОФЛАЙН: ПРОПУЩЕНО N МИН` добавляется в журнал только при реальном офлайн-периоде (`>= 60 000 мс`); старые записи `ПРОПУЩЕНО 0 МИН` вычищаются при загрузке сейва.
- **Модалки и шторка чужой планеты (`VisorStyle.kt`, `ActionDrawerPlanet.kt`):**
  - `VisorModalBackdrop` использует адаптивный контейнер `wrapContentHeight` с потолком `0.86` высоты экрана и центрированием вместо жёсткого `fillMaxSize`.
  - В `RemotePlanetActionContent` убрана дублирующая строка с именем цели под шапкой шторки; колодцы `ДОБЫЧА`/`СКЛАД`, строки слотов и футер `БАЗЫ` не менялись.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; `HudChrome.kt`, `HudTunerConfig.kt`, `StarSystemRenderer.kt`, `Shaders.kt` не изменялись.

## `[V50]` — стабильный спин чужой планеты, единый `planetId` шторки, чистые переходы и композиция `СИСТЕМЫ`

- **Коммит:** `68cb5d3`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle`, `java`, `kotlinc` не найдены), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, баланс `{} () []` изменённых `.kt`, `git diff --check`. На устройстве и в Preview не смотрел.
- **Вращение чужой планеты (`VoidAlliancesApp.kt`, `StarSystem3DView.kt`, `StarSystemRenderer.kt`):**
  - Scrim шторки выключен в планетарном зуме (`focusedPlanetId != null`), поэтому свайп доходит до `GLSurfaceView` и `applyDrag` крутит `basePlanetYawDeg` вокруг фиксированной оси `14°`, как на `БАЗЕ`.
  - Одиночный тап по космосу и по уже открытой планете больше не закрывает шторку и не сбрасывает фокус: `suppressBackgroundTap` в `StarSystem3DView` и проверка `planet.id != focusedPlanetId` в `VoidAlliancesApp`.
  - Выход в `Overview (0, 0, 0)` — только `← СИСТЕМА`, системный `BackHandler` или нижний док (`closePlanetFocus`).
- **Рассинхрон `BELLONA 3 / ВЕГА 1` и шторка чужой планеты (`VoidAlliancesApp.kt`):**
  - Введён единый `selectedRemotePlanet`; заголовок шторки, тело `RemotePlanetActionContent` и `basePlanetId` рендерера читают один `planetId`. Устаревший id очищается при смене системы/списка планет.
  - Шторка чужой/нейтральной планеты вытянута по вертикали как у `БАЗЫ`: от `safeTopBelowBar` до нижнего края (`planetDrawerTopOffsetDp` / `planetDrawerBottomOffsetDp`, `safeRightDp`).
  - Дублирование имени планеты в `ActionDrawerPlanet.kt` не правилось: файл запрещён условиями задачи.
- **Профиль `ECHO`, `ВАРП-МАЯК` и переходы (`VoidAlliancesApp.kt`):**
  - На `БАЗЕ` плашка профиля `ECHO` снова в левом верхнем углу: в V41 — в верхнем баре, в legacy — `PlayerCard` в `topStart`; кнопка `← СИСТЕМА` стоит строго под ней в обоих режимах.
  - Плашка `ВАРП-МАЯК` в `СИСТЕМЕ` скрывается, когда нет активной варп-цели (нет маяка, своей колонии в системе и варп-флотов), а также во время планетарного зума/отлёта.
  - Ромбы аномалий гаснут сразу при старте входа на `БАЗУ` и на отлёте; шторка чужой планеты уезжает до старта камеры (`pendingRemoteExitId`), пины `БАЗЫ` гаснут в первом кадре (`baseLeaving`); `ПРОЛОГ`/`ВАРП-МАЯК` не возвращаются до конца отлёта (`planetDepartureActive`).
- **3D `БАЗА` и `СИСТЕМА` (`StarSystemRenderer.kt`, `Shaders.kt`):**
  - Пунктирные овалы патруля заменены тонкими сплошными аддитивными дугами (`RING_FRAG`: узкое ядро + ореол по `vUv.x`).
  - Патрульный корабль получил `uMatte`: блик срезан, контровой свет и выбеливание приглушены — белое пятно у левого края планеты убрано.
  - Центр проекции `СИСТЕМЫ` поднят на `0.07 NDC` (~3.5% высоты), на планетарном зуме сдвиг гаснет; добавлена вторая мягкая туманность в `SPACE_BG_FRAG`; fill/rim-light планет усилены только в обзоре системы (`sysFill`).
  - Двойные ромбы аномалий уменьшены на ~33%: 3D `ANOMALY_MARKER_*` и 2D-канвас `24 dp → 16 dp`.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; `HudChrome.kt`, `ActionDrawerPlanet.kt`, `HudTunerConfig.kt`, `MapLayers.kt` не изменялись.

## `[V49]` — честный масштаб HUD `100%`, широкий Visor HUD v2.2 и шторка `БАЗЫ` по концепту

- **Коммит:** `29443a1`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle: command not found`, `java` и `kotlinc` не найдены), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, баланс `{} () []` всех изменённых `.kt` и `git diff --check`. На устройстве и в Preview не смотрел.
- **Масштаб HUD (`HudScale.kt`, `TopTelemetryBar.kt`, `HudWidgets.kt`, `HudChrome.kt`):**
  - Пресеты заменены на `90% / 100% / 110%` (`0.90f / 1.00f / 1.10f`), дефолт строго `100%` (`HudScalePrefs.DEFAULT = 100`).
  - Добавлена однократная миграция в `SharedPreferences` (`hud_scale_defaults_version = 2`): сохранённые ранее `85 / 95 / 105` сбрасываются в `100%`. Подписи чипов в `НАСТРОЙКАХ` показывают новые проценты.
  - Пределы `userScale` в `HudOverlay`, `HudScaleScope` и `VisorEdges` подняты до `0.90f..1.10f`, чтобы `110%` реально применялись.
- **Верхняя консоль и визор (`HudChrome.kt`, `HudTunerConfig.kt`, `VoidAlliancesApp.kt`):**
  - Ширина трапеции ресурсов считается как доля экрана (~`48.5%` на `СИСТЕМЕ`/`БАЗЕ`, `45.5%` на `ГАЛАКТИКЕ` с 6 кнопками) и плавно сжимается по свободному месту между профилем и кнопками; ползунок `resTrapezoidMinWidthDp` масштабирует долю вокруг опорных `600 dp`.
  - `Σ` теперь передаётся в `SciFiTopBar` на всех экранах, включая `БАЗУ` (`V41HudTopBar` больше не скрывает значок).
  - Тонкие линии сверху заменены единым скошенным козырьком: тёмно-синяя стеклянная полоса с градиентом и циановым бликом `1.8 dp`, переходящая в борта и нижнюю кромку трапеции с мягким glow.
  - В `VisorEdges` добавлены светящиеся вертикальные циановые бары по центру левой и правой кромок (многослойное свечение + яркое ядро).
- **Угловые кнопки и док (`HudChrome.kt`, `HudTunerConfig.kt`):**
  - `ОПЕРАЦИИ` / `◄ ДОМ` / `🔧`: `opsChipWidthDp = 196f`, `opsChipHeightDp = 54f`, ширина больше не пересчитывается из высоты; крупный шрифт, плотная заливка и объёмная циановая рамка.
  - `ФЛОТ`: `fleetCardWidthDp = 186f`, `fleetCardHeightDp = 104f`, добавлена голографическая чертёжная сетка, силуэт корабля увеличен и осветлён без обрезки, `ФЛОТ` — крупно внизу слева.
  - Профиль и верхние правые кнопки получили плотную стеклянную заливку (`panelBgAlpha = 0.92f`), рамки `1.6 dp` и подсветку иконок.
  - Док: `dockOrbSizeDp = 96f`, `dockHeightDp = 94f`, `dockWingWidthDp = 124f`, `dockWingHeightDp = 74f`; `dockOrbLiftDp` теперь реально приподнимает шар, добавлен многослойный радиальный циановый bloom, дуги `arcTo` и линия подписей сохранены, внешние скосы крыльев состыкованы с нижней линией визора скошенными рампами.
- **Шторка `БАЗЫ` (`ActionDrawerPlanet.kt`, `HudTunerConfig.kt`):**
  - Верхние показатели оформлены двумя колодцами `ДОБЫЧА: +X/ч` и `СКЛАД: Y`.
  - Строка слота переведена на компактную тактическую вёрстку: под названием тонкая циановая шкала уровня/прогресса, на кнопке цена (`УЛУЧШИТЬ · 12K MTL` / `УСКОРИТЬ · 4 VC`), при отсутствии действия справа выработка (`+480/ч`).
  - Под списком слотов добавлен закреплённый тонкий футер `СЛОТЫ: N / M · ВЫБЕРИТЕ ПОСТРОЙКУ`.
  - `HudTunerPrefs.DEFAULTS_VERSION = 5`.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; `StarSystemRenderer.kt`, `Shaders.kt`, `MapLayers.kt` не тронуты.

## `[V48]` — единый планетарный 3D-зум, стабильный спин, чистые орбиты `БАЗЫ`, маркеры и подписи `СИСТЕМЫ`

- **Коммит:** `17b0a42`.
- **Проверка:** в рабочей машине нет JDK/Gradle/Android SDK (`gradle` и `java` не найдены), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` не запускались. Проверены импорты, баланс `{} () []` четырех изменённых `.kt` и чтение диффа. На устройстве и в Preview не смотрел.
- **Единый планетарный зум (`StarSystemRenderer.kt`, `StarSystem3DView.kt`, `VoidAlliancesApp.kt`):**
  - В `VoidAlliancesApp` введён `focusedPlanetId` для любой выбранной планеты: своя колония (БАЗА/подлёт) и чужая/нейтральная/вражеская в `СИСТЕМЕ` передаются в рендерер одним `basePlanetId`.
  - Камера для всех планет идёт через один `CameraGoal.BasePlanet`: одна дистанция `baseCameraDistanceR`, масштаб `basePlanetScale`, сдвиг `basePlanetOffsetX`/`baseScreenShiftNdc`, наклон `14°`, свободный свайп-спин `basePlanetYawDeg` и свет `heroLightDir`.
  - Для своей колонии справа открывается `БАЗА` (`СЛОТЫ / ФЛОТ / ИНФО`) с 2D/3D-пинами; для чужой — шторка `RemotePlanetActionContent` с реальным именем, пины скрыты флагом `basePinsVisible`.
  - Кнопка `← СИСТЕМА` доступна в верхнем левом углу в `СИСТЕМЕ` (обе ветки HUD) и на `БАЗЕ`; системный `BackHandler` использует те же выходы.
  - Выход с любой планеты — плавный отлёт в `CameraGoal.Overview` (цель `(0,0,0)`, дефолтный зум `СИСТЕМЫ`); жёсткий `resetSystemToken` для `БАЗА → СИСТЕМА` отключён, для `ГАЛАКТИКА → СИСТЕМА` сохранён.
- **Спин планеты (`StarSystemRenderer.kt`):** `spinOwnerPlanetId` хранит владельца непрерывного `basePlanetYawDeg`; угол сбрасывается только при смене планеты или новом входе из СИСТЕМЫ. Повторные вызовы `setBasePlanet` и `snapToBase` для той же открытой планеты (включая переключение вкладок `СЛОТЫ / ФЛОТ / ИНФО`) угол не откатывают.
- **Орбиты и маркеры `БАЗЫ` (`StarSystemRenderer.kt`, `Shaders.kt`):**
  - Убраны крупные светлые квады над тёмной сферой: `drawGlowBillboard` сам включает аддитивный блендинг и не пишет глубину, `GLOW_FRAG` получил жёсткий круглый `discard` и `edge`-затухание, а патруль БАЗЫ рисуется без текстурных карт и без квадов дюз (`enginesEnabled = false`) тёмным стальным корпусом.
  - Патрульные корабли и кольца привязаны к матрице `basePlanetRot` (микро-наклон + `14°` + спин) и лежат строго на внешних радиусах от `planetRenderRadius(base)` (учитывает `basePlanetScale`), не заходя на диск планеты; кольца стали пунктирными голографическими дугами.
  - Корабли и варп-эффекты `СИСТЕМЫ` не рисуются во время планетарного перехода; 2D/3D-пины построек мгновенно скрываются флагом `baseLeaving` и снятием `PlanetBaseScreen` при уходе в `СИСТЕМУ`.
- **Маркеры и подписи `СИСТЕМЫ` (`StarSystemRenderer.kt`, `Shaders.kt`, `VoidAlliancesApp.kt`):**
  - Жёлтые кубы аномалий заменены голографическим маркером `HOLO_FRAG` (ромб + прицел + ядро, круглый `discard`): циан для мирных сигналов, янтарный/алый для боевых.
  - `SystemAnomalyLayer` на карте заменён локальным `SystemAnomalyHoloLayer` с широкой пилюлей `220 dp` (без многоточия для «Брошенный крейсер» и «Астероидный тайник»).
  - Добавлен `labelProjection`: если прямоугольник подписи планеты пересекает экранный диск Солнца, якорь подписи минимально уводится в противоположную от звезды сторону (влево/вверх/вниз), не сдвигая 3D-сферу и боевые маркеры.
- **Ресурсы:** только `MTL`, `GAS`, `CRY`, `VC`; запрещённые файлы (`HudChrome.kt`, `MapLayers.kt`, `HudTunerConfig.kt`, `HudTunerOverlay.kt`) не изменялись.

## `[V47]` — свободная трапеция ресурсов, `UnifiedBottomDock`, чистка HUD и окна `ECHO` (ревизия кода `72e3c1e`)

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` **не запускались**: в рабочей машине нет JDK, Gradle и Android SDK (`gradle: command not found`, `java: command not found`). Проверены импорты, баланс `{} () []` всех изменённых файлов и чтение диффа. На устройстве и в Preview не смотрел.
- **Верхняя трапеция (`HudChrome.kt`, `HudTunerConfig.kt`):**
  - Убран жёсткий потолок `42%` кадра и `widthIn(max = …)`. Ширина считается только по свободному месту между правым краем профиля и левым краем блока правых кнопок (зазор `12 dp` с каждой стороны), поэтому на `СИСТЕМЕ`/`БАЗЕ` трапеция расширяется, а на `ГАЛАКТИКЕ` с 6 кнопками ужимается автоматически.
  - Дефолт `resTrapezoidMinWidthDp = 600f`, высота `resTrapezoidHeightDp = 66f`, диапазон ползунка `360f..780f`. `HudTunerPrefs.DEFAULTS_VERSION = 4`.
  - `Σ` перенесена внутрь левой части трапеции; `Σ`, `MTL`, `GAS`, `CRY`, `VC` распределены `SpaceEvenly` по всей внутренней ширине. Верхние крылья визора стартуют от внешних скосов новой ширины.
- **Нижний док (`HudChrome.kt`):**
  - Новый `UnifiedBottomDock` (обёртка `SciFiBottomDock` делегирует в него) — единый координатный блок, `Alignment.BottomCenter` с `bottom = 0.dp`. Все три подписи на одной базовой линии `8 dp`; центр шара поднят так, что внешнее свечение заканчивается на `5 dp` выше букв.
  - Крылья рисуются аналитическим `Path`: нижняя грань `y = bottom`, внешний диагональный скос, внутренняя дуга `arcTo` с центром `(cx, cy)` и радиусом `orbOuterRadius + dockWingGapDp`; `PathOperation.Difference` и старые `DockWingShape`/`DockWing` удалены.
  - Линия визора считает ширину дока той же функцией `unifiedDockHalfWidthDp` в масштабе `HudOverlay` и стыкуется с внешними нижними скосами крыльев. На `БАЗЕ` формула ширины шторки `HELIOS PRIME` обновлена под тот же зазор `>= 14 dp`.
  - Слева снизу `◄ ДОМ` слева и `ОПЕРАЦИИ` справа одного размера. Карточка `ФЛОТ`: чистое слово внизу слева, голограмма корабля по центру/справа, счётчик — маленький бейдж в правом верхнем углу.
- **HUD, `ГАЛАКТИКА`, `ECHO`, `БАЗА`:**
  - Кнопка аномалии `СБОР / ИССЛЕДОВАНИЕ` (`ActionDrawerObjects.kt`) переведена на `VisorGlassButton` — сине-стальной фон и циановая обводка.
  - `MapLayers.kt`: свечение и эллиптические кольца `VEGA DRIFT`, `ORION SPUR`, `KEPLER REACH` усилены; `VoidAlliancesApp.kt`: три слоя `ГАЛАКТИКИ` стали взаимоисключающими вкладками, легенда `МОЙ АЛЬЯНС / СОЮЗНИКИ / КОНФЛИКТ` показывается только на `АЛЬЯНСЫ` и перенесена под верхние вкладки.
  - Окно профиля `ECHO` (`VisorStyle.kt`): `ДОБЫЧА/С` заменена на `ДОБЫЧА/Ч` в формате `/ч` с десятичной долей, как в окне `ИМПЕРИЯ`.
  - `ActionDrawerPlanet.kt`: в строке строящегося/улучшающегося здания добавлена тонкая циановая полоса прогресса.
  - `StarSystemRenderer.kt`, `Shaders.kt`, `StarSystem3DView.kt` не тронуты; ресурсы только `MTL`, `GAS`, `CRY`, `VC`.

## `[A1-fix]` — ревизия `0c7d959`, контент вкладок `ГАЛАКТИКИ` и три мелких фикса HUD

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` **не запускались**: в рабочей машине нет JDK, Gradle и Android SDK (`java: command not found`). Проверены баланс `{} () []` всех пяти файлов, `git diff --check` и чтение сигнатур. На устройстве и в Preview не смотрел.
- **Ревизия `0c7d959` (`HudChrome.kt`, `VoidAlliancesApp.kt`):**
  - Найден двойной боковой отступ: правая панель `БАЗЫ` жила вне `HudOverlay`, но к её отступу складывались рамка `24 dp` и `safeRightDp = 24 dp` — `48 dp` на сторону. Теперь только `safeRightDp`, итог `~24 dp`, как у верхнего бара и дока.
  - Клиппинг трапеции и верхних крыльев **не подтверждён**: в `HudChrome.kt` нет `clipToBounds()`, `Box`/`Row`/`drawBehind` рисуют за границами layout-бокса, а `topCenter` в `HudOverlay` не обрезает контент. Трапеция по-прежнему сидит вплотную к `y = 0` компенсацией `topMarginDp`; менять её не стал.
  - Kotlin-код чистый: импорт `PathOperation` используется в `DockWingShape`, сигнатуры и скобки в порядке.
- **Вкладки `ГАЛАКТИКИ` (`MapLayers.kt`, `VoidAlliancesApp.kt`):**
  - Гиперлинии и имена систем больше не зависят от вкладок: блоки `6` и `11` не читают `showCosmos` / `showAlliances` / `showActivity`, линии остаются приглушёнными (`0.48 × galaxyLineAlpha`).
  - `АЛЬЯНСЫ`: заливка зон `0.15`, внутренний контур `0.65 × galaxyBorderAlpha` и `1.5 dp`, внешний `0.22` и `4.4 dp`. Легенда — компактная полупрозрачная панель внизу слева над `КОЛОНИИ` / `ИМПЕРИЯ` (`GalaxyMapLegend`).
  - `АКТИВНОСТЬ`: маршруты перелётов ярче (`0.85`), кольцо на системе-цели, кольца событий в системах, кольцо налёта `0.95` и `1.9 dp`. Сводка в той же легенде: `ПЕРЕЛЁТЫ · N`, `УГРОЗЫ · N`, при нуле — «Активных угроз и перелётов нет».
  - Сетка `СЕКТОР A..L`: альфа `0.42 × galaxyBorderAlpha` вместо `0.25`, линии `0.8 dp`. Подписи секторов: альфа `0.62 × galaxyBorderAlpha`, цвет `TextSecondary`, `Bold`.
  - Эллиптические кольца звёзд: `0.40` на дальнем зуме и `0.62` на среднем/ближнем вместо `0.26 / 0.42`, второе кольцо `0.36` вместо `0.24`, толщина до `1.8 dp`.
- **Мелкие фиксы HUD:**
  - `ПРОТЕКТОРАТ` в правом верхнем углу `СИСТЕМЫ`: тёмная подложка `#E6080D16` и внешняя обводка `1.4 dp` с альфой `0.92` (`SystemProtectorateBadge`).
  - `ОПЕРАЦИИ · 0` (`ActiveOperationsHud.kt`): раскрытие при нуле операций даёт компактную строку «Нет активных операций» вместо пустого тёмного блока.
  - Тюнер (`VoidAlliancesApp.kt`): `KeyArtSplashOverlay` сообщает видимость сплэша, и `HudTunerOverlay` не показывается, пока идёт сплэш или проверка обновлений.

## `[A1-visual]` — рамка Visor HUD, трапеция ресурсов и нижний док по эталону v2.2

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` **не запускались**: в рабочей машине нет JDK, Gradle и Android SDK. Код проверен чтением и балансом скобок. На устройстве и в Preview не смотрел.
- **Трапеция ресурсов (`HudChrome.kt`, `HudTunerConfig.kt`):**
  - Ширина `resTrapezoidMinWidthDp = 540f` с динамическим потолком `42%` кадра (`resWidth`), высота `66 dp`. Трапеция посажена вплотную к верхнему краю (`resOffsetY = 0` и компенсация `topMarginDp`).
  - Внутри: `Σ` — `32 dp`, иконки — `26 dp`, числа — `resValueTextScale = 1.32f`, четыре ресурса распределены через `SpaceEvenly`.
  - Верхние декоративные крылья рисуются в `drawBehind` строки: идут от внешних скосов трапеции почти по верхнему краю экрана и проходят над профилем и правыми кнопками.
- **Отступы от визора:** `safeLeftDp = 24f`, `safeRightDp = 24f`, `topMarginDp = 14f`, `bottomMarginDp = 12f`, `visorRailMarginDp = 2f`, толщина канта `3 dp`. Профиль, правые кнопки и нижние блоки больше не касаются скосов на `95%` и `105%`.
- **Нижний док (`HudChrome.kt`):**
  - Кант визора разрезан: нижний сегмент рисуется двумя линиями с зазором под док, ширина зазора считается в масштабе `HudOverlay`.
  - Корпус крыльев стоит вплотную к нижнему краю (компенсация `bottomMarginDp`).
  - Новый `DockWingShape` — скошенное крыло с вогнутой аркой на внутренней грани (`PathOperation.Difference`), арка огибает кольцо шара с зазором `dockWingGapDp`.
  - Подписи крыльев и шара выровнены по одной базовой линии `8 dp` от края; свечение шара поджато.
  - Дефолты: `dockHeightDp = 86f`, `dockOrbSizeDp = 86f`, `dockOrbLiftDp = 10f`, `dockWingWidthDp = 116f`, `dockWingHeightDp = 68f`, `dockWingIconSizeDp = 28f`, `dockWingGapDp = 6f`.
- **`БАЗА` и карточка `ФЛОТ`:** ширина шторки ограничена свободным местом справа от дока плюс `14 dp`. Сводка склада в шапке — одна строка (`maxLines = 1`). Подпись `ФЛОТ` перенесена в левый нижний угол, иконка убрана с голограммы.
- **Кэш дефолтов:** `HudTunerPrefs.DEFAULTS_VERSION = 3`. Новые 3D-дефолты прошлого коммита не тронуты.

## `[A1-3D]` — жёсткая ось планеты на `БАЗЕ`, стабильный фон, синхронные орбиты и сброс камеры `СИСТЕМЫ`

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` **не запускались**: в рабочей машине нет JDK, Gradle и Android SDK (`java: command not found`). Код проверен чтением и балансом скобок. На устройстве и в Preview не смотрел.
- **Ось планеты `БАЗЫ` (`StarSystemRenderer.kt`):**
  - Введён постоянный осевой наклон `BASE_AXIAL_TILT_DEG = 14f`, `roll = 0`. Спин идёт строго вокруг локальной оси `Y` (`rotateM(tilt, X) -> rotateM(yaw, Y)`).
  - `basePlanetYawDeg` больше не нормализуется: угол непрерывный (unwrapped), без перескока на `±180°`. Источник истины — поля рендерера, рекомпозиции Compose их не перетирают.
  - Вертикальный свайп ограничен микро-наклоном `±8°` (`BASE_PLANET_PITCH_LIMIT_DEG`), полюс в камеру больше не заваливается.
  - Угол спина сбрасывается только при реальном входе на `БАЗУ` (другая планета или выход из системы), а не на каждом повторном `setBasePlanet`.
- **Звёздный фон (`StarSystemRenderer.kt`):** на `БАЗЕ` параллакс отвязан от жеста: только медленный непрерывный дрейф `sin/cos` по времени. `uTime` считается без частой обрезки (сутки вместо 100 с), поэтому мерцание звёзд не прыгает.
- **Орбиты и корабли патруля (`StarSystemRenderer.kt`):**
  - Добавлена единая матрица `basePlanetRot` (наклон `14°` + спин). По ней считаются позиции и тангенсы патрульных кораблей и новые кольца `drawLocalOrbitRing` в экваториальной плоскости планеты.
  - Угол патруля берётся из непрерывного игрового времени: без wrap-скачка раз в ~16 минут.
  - Патруль БАЗЫ получил тёмно-стальной корпус `PATROL_HULL_COLOR`, свет `heroLightDir` и умеренное свечение (`uGlow 0.10`, `uEmissive 0.06`) вместо яркой заливки.
- **Камера `СИСТЕМЫ` (`StarSystemRenderer.kt`, `StarSystem3DView.kt`, `VoidAlliancesApp.kt`):**
  - Закрытие панели (`setCameraFocus(null)`) теперь ставит цель `CameraGoal.Overview`: точка взгляда строго `(0, 0, 0)`, зум — дефолт тюнера. Солнце больше не остаётся смещённым за доком.
  - Новый `resetSystemView()` и токен `systemResetToken`: камера жёстко сбрасывается при любом входе в `СИСТЕМУ` (из `БАЗЫ` или `ГАЛАКТИКИ`) и при закрытии панелей (`BackHandler`, `onClose` дровера).
  - Зум фокуса на объекте ограничен снизу `45%` обзорной дистанции (`FOCUS_ZOOM_FLOOR_FACTOR`): Солнце не срезается верхним баром.
- **Дефолты `СИСТЕМЫ` (`HudTunerConfig.kt`):** `systemCameraPitchDeg = 24f`, `systemOrbitScale = 1.48f`, `systemOrbitStepCompression = 0.78f`, `systemPlanetScale = 1.12f`, `systemStarScale = 0.58f`, `systemCameraDistance = 1.18f`. Добавлена версия дефолтов `HudTunerPrefs.DEFAULTS_VERSION = 2`: старый сохранённый конфиг один раз сбрасывается на новые дефолты.
- **Мелкие правки:** в `ActionDrawer` заголовок `ПАНЕЛЬ` заменён реальным именем выбранной планеты, аномалии, цитадели, миссии или планеты с флотом (`VoidAlliancesApp.kt`). В `EmpireOverviewDialog` добавлена строка добычи в час с десятичной долей (`+MTL/GAS/CRY …/ч`), а флот и транспорты разнесены на отдельные строки — обрезки справа на `105%` больше нет.

## `[V46e]` — процедурный тактический звук UI (`TacticalAudioEngine`), haptics и 100-цикловая стресс-симуляция `core`

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (413 PASSED, 0 FAILED, 0 SKIPPED); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Нетронутые файлы утренней проверки:** `HudChrome.kt`, `StarSystemRenderer.kt`, `Shaders.kt`, `GlProgram.kt`, `ActionDrawerPlanet.kt`, `MapLayers.kt`, `HudTunerConfig.kt` не изменялись.
- **Процедурный звук UI и Haptics (`TacticalAudioEngine.kt`, `MainActivity.kt`, `VisorStyle.kt`, `TopTelemetryBar.kt`, `VoidAlliancesApp.kt`):**
  - Добавлен движок `TacticalAudioEngine` (`AudioTrack.MODE_STATIC`, 22050 Гц, 16-bit mono PCM, кэш в памяти без внешних бинарных ассетов, косинусные `fade-in / fade-out` и нулевые крайние отсчёты без щелчков) с 6 событиями: `UI_TAP` (48 мс), `MODAL_OPEN` (120 мс), `MODAL_CLOSE` (110 мс), `BUILD_START` (165 мс), `WARP_ENGAGE` (180 мс), `ALERT_PING` (140 мс).
  - Звуки и `LocalHapticFeedback` подключены к нажатиям примитивов (`VisorPressSurface`, `VisorTabStrip`), открытию/закрытию модалок (`VisorModalBackdrop`), запуску строек/верфи/казармы/исследований/варп-маяка (`BUILD_START`), отправке флотов/рейдов/цитаделей/перебросок (`WARP_ENGAGE`), а также боевым отчётам, налётам и ошибкам (`ALERT_PING`).
  - В `НАСТРОЙКИ` (`TopTelemetryBar.kt`) уточнены переключатели «ТАКТИЧЕСКИЕ ЗВУКИ UI» и «ВИБРООТКЛИК» (сохраняются в `SharedPreferences` через `PlanetLightSettings`, включены по умолчанию); виброотклик в `VisorPressSurface`/`VisorTabStrip` теперь строго уважает `PlanetLightSettings.vibrationEnabled`.
  - В `MainActivity.kt` добавлена фоновая инициализация `TacticalAudioEngine.initialize()` при старте и безопасный `TacticalAudioEngine.release()` в `onDestroy()`.
- **Стабильность долгой сессии `core` (`RaidResolver.kt`, `PirateCitadels.kt`, `AllianceAi.kt`, `LocalAuthoritativeServer.kt`):**
  - `RaidResolver`: защита `lootOf`/`homeLootOf` от `IllegalArgumentException` при отрицательных/NaN ресурсах, `.nonNegative()` в `resolveArrival` и `.coerceAtLeast(0)` в расчёте обороны.
  - `PirateCitadels` и `LocalAuthoritativeServer`: история `clearedCitadelIds` ограничена последними 64 ID, просроченные `deepScanCooldowns` очищаются, `maybePirateRaid` не ставит два одновременных налёта на одну колонию, а `empireEvents` дедуплицируются по `id` в сервере и `AllianceAi`.
- **Стресс-симуляция 100 циклов (`src/test/kotlin/com/voidalliances/core/LongSessionStressSimulationTest.kt`):** детерминированный прогон 100 игровых циклов (~16.7 ч) по фракциям `Эгида`, `Пакт Весперы`, `Ксилар` с активными `Пиратами`, ИИ-альянсом, контрактами, очередями строек/исследований и варп-перелётами + проверки детерминизма и ограничений роста списков.

## `[V46d]` — ночной аудит модальных окон (Visor HUD v2.2), укрепление `core` и расширение тестов

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (411 PASSED, 0 FAILED, 0 SKIPPED); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Нетронутые файлы утренней проверки:** `HudChrome.kt`, `StarSystemRenderer.kt`, `Shaders.kt`, `GlProgram.kt`, `ActionDrawerPlanet.kt`, `MapLayers.kt`, `HudTunerConfig.kt` не изменялись.
- **Единый стиль Visor HUD v2.2 и тюнер во всех модалках (`VisorStyle.kt`, `VoidAlliancesApp.kt`, `TechScreen.kt`, `ContractsScreen.kt`, `FleetTroopScreen.kt`, `EmpireOverviewDialog.kt`, `PrologueDialog.kt`, `TopTelemetryBar.kt`, `AllianceChatModal.kt`, `ActiveOperationsHud.kt`, `BattleReplayHud.kt`, `DevMenuDialog.kt`, `DebugLogOverlay.kt`, `ActionDrawer.kt`, `ActionDrawerBuildingSlots.kt`, `ActionDrawerObjects.kt`):**
  - `VisorPanel`, `VisorPanelShell`, `VisorStatWell` и `VisorModalHeader` подключены к `HudTunerConfig.panelBgAlpha` и `panelBorderAlpha`; в `VisorModalHeader` добавлена скошенная тактическая шапка v2.2, масштабирование `fontSize`/`lineHeight` по `panelTitleTextScale`/`panelBodyTextScale`, перенос длинных заголовков до 2 строк и кнопка закрытия `✕` с тач-таргетом `>= 40 dp`.
  - В `VisorModalBackdrop` перенесены `modalOffsetX/Y`, `modalWidthScale/HeightScale` и `.tunerTarget(MODAL_WINDOW)` на контейнер окна (без сжатия полноэкранного scrim и без двойного сдвига во вложенных подтверждениях), а через `LocalVisorModalBodyScale` и `visorModalWidthFraction()` все модалки честно применяют `panelBodyTextScale` и `modalWidthFraction`.
  - Унифицированы шапки и корпуса окон `ОПЕРАЦИИ`, `ActionDrawer`, `ПРОЛОГ`, `ПОКА ВАС НЕ БЫЛО` (со скроллом и закреплённой кнопкой `OK`), `СЛОТЫ КОЛОНИИ`, `ВЫХОД ИЗ ПРИЛОЖЕНИЯ`, `ОТЧЁТ БОЯ`, `НОВЫЙ КОМАНДИР`.
  - Устранена обрезка текста и кнопок на мобильном ландшафте (`referenceHeight = 640f`): вынесены в отдельные строки требования технологий и кнопки активного исследования (`TechScreen`), расширен блок склада и наград без `124 dp` сжатия (`ContractsScreen`), разнесены кнопки дипломатии в 2-строчные карточки (`AllianceChatModal`), снята теснота шапки флагмана (`FleetTroopScreen`) и ускорения стройки (`ActionDrawerBuildingSlots`), добавлен нижний запас прокрутки и `.scrollEdgeFade()` во все длинные списки.
- **Аудит и багфиксы `core` (`Resources.kt`, `Economy.kt`, `PrologueTracker.kt`, `CombatEngine.kt`, `LocalAuthoritativeServer.kt`, `TechTree.kt`, `WarpBeacons.kt`):**
  - `Resources`: добавлен `nonNegative()`, защита `accrued` от отрицательного/NaN времени и отрицательных ставок без уничтожения уже имеющегося избытка склада; `covers` отклоняет нечисловые цены.
  - `Economy`: нулевые карты флота (`count <= 0`) дают `0L` в `travelSeconds`/`anomalyTravelSeconds`; защита от деления на ноль и отрицательных уровней/количеств в `upgradeCost`, `upgradeDurationSeconds`, `shipCost`, `orbitalDefenseCost`, `productionPerSecond`.
  - `PrologueTracker`: чужие и пиратские флоты в `state.fleets` больше не закрывают шаги `expedition_sent`, `first_ship` и `barracks_marines`; эскорт в ангаре флагмана (`flagshipLoads`) учитывается в `first_ship`.
  - `CombatEngine`, `LocalAuthoritativeServer`, `TechTree`, `WarpBeacons`: защита от отрицательных остатков на границе `EPSILON` и нулевого `hpPerUnit`; в `advancePlanet` истёкшие стройки завершаются даже при `planet.resources.serverTimestamp == now`; `completeProduction` игнорирует отрицательные заказы; `TechTree.normalize` самовосстанавливается от битых/нулевых таймеров исследований.
- **Новые детерминированные тесты (`src/test/kotlin/com/voidalliances/core/CorePreV44AuditTest.kt`):** 10 тестов на экономику/склады (`MTL`, `GAS`, `CRY`, `VC`), асимметричные бонусы фракций (`Эгида`, `Пакт Весперы`, `Ксилар`, `Пираты`), тактический бой и реплеи, варп-перелёты/маяки, пролог и очереди улучшений/исследований.

## `[V46c]` — сняты потолки ширины и высоты правой панели на экране `БАЗА`

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (0 FAILED); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Ширина по `planetDrawerWidthFraction` (`VoidAlliancesApp.kt`, `HudTunerConfig.kt`):**
  - У `PlanetBaseSplitPanel` убраны жёсткие `.fillMaxWidth(1f - BASE_SPLIT_3D_FRACTION)` и потолок `.widthIn(max = 320.dp)` (а у компактного системного `ActionDrawer` снят потолок `350.dp`).
  - Ширина панели на `БАЗЕ` задаётся строго через `.fillMaxWidth(hudTunerConfig.planetDrawerWidthFraction)`; в `HudTunerConfig.kt` диапазон параметра установлен `0.30f..0.56f`, дефолт — `0.45f`.
- **Высота до нижнего края экрана (`VoidAlliancesApp.kt`, `ActionDrawerPlanet.kt`):**
  - Верхняя граница контейнера: `(safeTopBelowBar + planetDrawerTopOffsetDp) * hudToScreen` (строго ниже правых кнопок верхнего бара); нижняя — `(bottomMarginDp + planetDrawerBottomOffsetDp) * hudToScreen` (без вычета `dockHeightDp`); правый отступ — `safeRightDp * hudToScreen`.
  - Подложка `PanelFrameBg` переведена на `ContentScale.FillBounds`, убрано дублирование `planetDrawerTopOffsetDp`/`planetDrawerBottomOffsetDp` во внутреннем `framePadding`, а `BaseSlotRow` привязан к `drawerRowHeightDp` (кнопка действия `rowHeightDp - 8.dp`).
- **Тюнер (`ActionDrawerPlanet.kt`):** `.offset(planetDrawerOffsetX, planetDrawerOffsetY)` и `.tunerTarget(TunerTarget.PLANET_DRAWER)` стоят до фона и клика, поэтому в `🎯 ВЫБОР` и `✋ ДВИГАТЬ` рамка и панель сдвигаются синхронно.

## `[V46b]` — визуал 3D-сцен (`БАЗА`, `СИСТЕМА`) и карты `ГАЛАКТИКИ` под Visor HUD v2.2

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (0 FAILED); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Космический фон 3D (`Shaders.kt`, `StarSystemRenderer.kt`, `GlProgram.kt`):** добавлен полноэкранный процедурный пасс `SPACE_BG_VERT`/`SPACE_BG_FRAG` до орбит и планет без записи в depth-buffer: глубокий градиент `#030812` → `#081628`, мягкая диагональная холодная туманность (`#102B48` / `#183D5E`) и 3 слоя детерминированных звёзд с параллаксом при вращении планеты на `БАЗЕ` и зуме в `СИСТЕМЕ`.
- **Динамический свет и атмосфера `БАЗЫ` (`StarSystemRenderer.kt`, `Shaders.kt`, `HudTunerConfig.kt`, `StarSystem3DView.kt`):**
  - Исправлен знак продольной оси в `heroLightDir` (`- basisForward * forward`, т. к. `forward = look - eye` смотрит от камеры вглубь), убран принудительный переворот `L = -L` и «лобовая» засветка `+0.16 * NdotV` в `PLANET_FRAG`, блики `uSpecularMap` привязаны к общему `L`, а `applyTuner` сразу запрашивает кадр.
  - Дефолт света `БАЗЫ` в `HudTunerConfig`: `azimuth = 38°`, `elevation = 28°`, `ambient = 0.11` (глубокий мягкий терминатор слева снизу и контрастные ночные огни).
  - Френелевский ореол в `PLANET_FRAG` и `ATMOSPHERE_FRAG` модулируется освещённостью (`smoothstep(-0.2, 0.7, rawNdl)`): светится со стороны солнца и почти растворяется на теневой стороне.
  - Вращение планеты на `БАЗЕ` (`pitch ∈ [-22°, +22°]`, `roll = 0`) и центр звезды `(0, 0, 0)` в `СИСТЕМЕ` не изменены.
- **Чистые подписи планет в `СИСТЕМЕ` (`MapLayers.kt`):** убраны серые прямоугольные коробки под названиями планет; чистый белый/светло-голубой текст с мягкой тёмной тенью, цветной точкой принадлежности и тегом `ШN` смещён вправо от края сферы на `radius + 8 dp` (у правого края экрана — влево).
- **Карта `ГАЛАКТИКИ` (`MapLayers.kt`):** добавлена диагональная сине-бирюзовая туманность и оттеночные фоновые звёзды; сетка секторов смягчена до `0.25 * galaxyBorderAlpha`; звёзды систем рисуются с радиальным ореолом, ярким ядром, лучами и 1–2 тонкими эллиптическими орбитальными колечками (`galaxyNodeScale`); зоны влияния переведены на органические замкнутые контуры (`fill 0.08`, граница `0.45 * galaxyBorderAlpha`); гиперлинии стали тонкими с затуханием к концам (`galaxyLineAlpha`), названия систем — без рамок, с мягкой тенью.

## `[V46]` — исправление 5 структурных багов вёрстки Visor HUD

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (0 FAILED); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Нет наложений под верхним баром (`VoidAlliancesApp.kt`, `MapLayers.kt`, `HudChrome.kt`):**
  - Введён единый отступ `safeTopBelowBar = (topMarginDp + maxOf(topBarHeightDp, resTrapezoidHeightDp, topButtonsSizeDp) + 8f).dp` (с учётом `24 dp` рамки `HudOverlay`) для `ПРОЛОГ · 0/7`, вкладок `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ`, плашки `ПРОТЕКТОРАТ` (выровнена по правому краю ниже правых кнопок) и безопасной зоны подписей `MapLayers.kt`.
  - Подключены реальные `.offset(...)`, `.graphicsLayer(scale)` и `.tunerTarget(...)` для `PROLOGUE_BADGE` и `WARP_BEACON_BADGE`; `galaxyTabsTopOffsetDp`, `galaxyTabsOffsetX/Y` и `TunerTarget.GALAXY_TABS` привязаны к ряду вкладок `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ`, а правые кнопки всегда используют `TOP_BUTTONS`.
- **Пропорции правых кнопок верхнего бара (`HudChrome.kt`):** зафиксировано соотношение сторон `1.06 : 0.88` (`width = topButtonsSizeDp * 1.06f`, `height = topButtonsSizeDp * 0.88f`), на `ГАЛАКТИКЕ` (6 кнопок) пропорционально масштабируются через `galaxyTabsScale` и ужимаются без вертикального вытягивания.
- **Нижний док Visor HUD v2.2 (`HudChrome.kt`, `VoidAlliancesApp.kt`):**
  - Боковые крылья (`DockWing`) сохраняют скошенный корпус, полупрозрачную заливку и голубую обводку независимо от `hudButtonBorderAlpha` (параметр гасит только внутренние линии).
  - Центральный шар: иконка увеличена до `46%` от диаметра, подпись активного экрана выровнена по одной линии с подписями крыльев, добавлен нижний запас высоты, чтобы нижнее светящееся кольцо не обрезалось краем экрана.
  - Блок `ОПЕРАЦИИ · N` (на всех трёх экранах) и карточка `ФЛОТ` (в `СИСТЕМЕ` и `ГАЛАКТИКЕ`) выровнены по единой нижней линии; `ВАРП-МАЯК` и `КОЛОНИИ / ИМПЕРИЯ` размещены строго над `ОПЕРАЦИИ` (`safeBottomAboveOps`).
- **Шторка `БАЗЫ` (`ActionDrawerPlanet.kt`, `HudWidgets.kt`, `HudChrome.kt`):** компактный формат выработки в карточках построек (`2640 MTL/ч`, `990 GAS/ч`, `495 CRY/ч`, `+50% доб. · +30% стр.`), уменьшенные отступы внутри `HudProgressRow` и `V41ActionButton` без обрезки `...`.

## `[V44i]` — Live-тюнер: сетка, сброс блока, чистый экран, импорт JSON

- **Проверка:** `gradle test` — BUILD SUCCESSFUL; `gradle -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Сетка (`HudTunerOverlay.kt`):** локальный переключатель `# СЕТКА` в шапке и на чипе; Canvas без перехвата кликов: центральные оси `alpha=0.45`, сетка `32 dp` `alpha=0.14`, пунктирная рамка безопасной зоны с учётом `safeLeftDp`/`safeRightDp` и скруглённых углов.
- **Сброс блока:** кнопка `↺ СБРОСИТЬ БЛОК` в карточке выбранной цели сбрасывает только её параметры к `HudTunerConfig()`.
- **Чистый экран:** кнопка `👁` скрывает панель, чип, сетку и подсветки; остаётся полупрозрачная кнопка-глаз `alpha=0.35` для возврата.
- **Импорт JSON:** кнопка `ВСТАВИТЬ JSON` читает буфер через `LocalClipboardManager`, парсит частичный JSON через `HudTunerConfig.fromJson`, игнорируя неизвестные ключи и не падая на битой строке; статус `JSON применён` / `Ошибка JSON`.

## `[V44h]` — расширение тюнера: ПРОЛОГ, ВАРП-МАЯК, модальные окна, рамки кнопок HUD

- **Проверка:** `gradle test` — BUILD SUCCESSFUL; `gradle -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Конфиг (`HudTunerConfig.kt`):** добавлены `prologueOffsetX/Y`, `prologueScale`, `warpBeaconOffsetX/Y`, `warpBeaconScale`, `modalOffsetX/Y`, `modalWidthScale`, `modalHeightScale`, `hudButtonBorderAlpha`. Все в каталоге с русскими подписями и диапазонами.
- **Цели (`HudTunerPick.kt`):** добавлены `DOCK_ORB`, `DOCK_LEFT_WING`, `DOCK_RIGHT_WING`, `PROLOGUE_BADGE`, `WARP_BEACON_BADGE`, `MODAL_WINDOW`; для них реализовано `applyDragDelta`.
- **Док (`HudChrome.kt`):** шар и крылья получили `.tunerTarget(...)`; обводка/фон крыльев и Σ умножаются на `hudButtonBorderAlpha`.
- **Модалки (`VoidAlliancesApp.kt`):** общий контейнер `zIndex(40f)` получил `.offset(modalOffsetX, modalOffsetY)`, `.graphicsLayer(modalWidth/HeightScale)` и `.tunerTarget(MODAL_WINDOW)`.
- **Слой тюнера:** остаётся `zIndex(100f)` поверх модалок.

Актуальный срез состояния проекта. Полная история изменений: см. [CHANGELOG.md](CHANGELOG.md) (и более ранние записи в [docs/HISTORY.md](docs/HISTORY.md)).

## `[V44f]` — верхний бар и док растут под крупные элементы тюнера

- **Проверка:** `gradle test --offline` — `BUILD SUCCESSFUL` (`TEST_EXIT=0`); `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`COMPILE_EXIT=0`). Без `clean`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Причина обрезки:** у строки верхнего бара и строки дока стоял жёсткий `.height(...)`, поэтому ползунки «Высота верхнего бара», «Высота дока», «Размер иконок ресурсов», «Размер кнопок бара», «Размер шара дока» упирались в потолок контейнера и содержимое сжималось.
- **Правка (`ui/hud/HudChrome.kt`):** жёсткая высота заменена на минимальную (`heightIn(min = ...)`) у строки верхнего бара, плашки профиля, трапеции ресурсов, кнопок бара, строки дока и трапеции дока. Теперь контейнер растёт вместе с содержимым, а прежние значения остаются нижней границей.

## `[V44e]` — режим `🎯 ВЫБОР`, понятные подписи, широкие диапазоны и вращение планеты `БАЗЫ`

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` — см. итог задачи; без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Подписи (`ui/hud/HudTunerConfig.kt`):** у каждого параметра есть поле `label` с русским названием (`Отступ слева`, `Высота дока`, `Масштаб орбит`, `Азимут света` и т. д.). Панель выводит только `label`, сырые имена полей остались лишь в ключах JSON.
- **Диапазоны (там же):** отступы `0..120`, высоты баров и дока `28..140`, ширины `60..520`, иконки, кнопки и шар `12..120`, масштабы `0.4..2.5`, дистанция камеры `БАЗЫ` `1.4..6.0`, `basePlanetOffsetX` `-1.5..1.5`, углы света `-180..180` / `-85..85`, орбиты и камеры `СИСТЕМЫ` — с широким запасом в обе стороны. Жёсткие `coerceIn` в `StarSystemRenderer.kt` и `HudChrome.kt` расширены под новые пределы, поэтому ползунок больше не упирается в старый потолок.
- **Ползунки не «залипают» (`ui/hud/HudTunerOverlay.kt`):** список параметров заменён на `LazyColumn` с `items(params, key = { it.key })`; `-`/`+` и бар считают значение от самого свежего конфига через `rememberUpdatedState` (раньше `pointerInput(Unit)` держал первый снимок `config`). При смене вкладки прокрутка сбрасывается на первый параметр.
- **Режим `🎯 ВЫБОР` (`ui/hud/HudTunerPick.kt`, `HudTunerOverlay.kt`):** кнопка есть и в шапке панели, и рядом с чипом `TUNER`. `Modifier.tunerTarget(TunerTarget)` навешен на `PROFILE`, `RESOURCES`, `TOP_BUTTONS`/`GALAXY_TABS`, `DOCK`, `OPS_CHIP`, `FLEET_CARD`, `PLANET_DRAWER`, `VISOR_DECOR`; в режиме выбора каждый блок получает рамку `1.5 dp`. Тап ловит полноэкранный слой тюнера и выбирает самый маленький блок под точкой, иначе — сцену текущего экрана (`3D БАЗА`, `3D СИСТЕМА`, `ГАЛАКТИКА`). Игра тап не получает. Панель показывает название цели и кнопку `ВСЕ ВКЛАДКИ`.
- **Вращение планеты `БАЗЫ` (`render/StarSystemRenderer.kt`):** знак `basePlanetYawDeg` исправлен на `+`, поэтому свайп вправо ведёт лицевую сторону вправо. Знак `basePlanetPitchDeg` оставлён `+`: проверка матрицами `rotateM(pitch, X) → rotateM(yaw, Y)` при камере `yaw 20° / pitch 22°` даёт для `pitch +10°` смещение лицевой точки на `−0.164` по экранной вертикали, то есть вниз, как и требует жест. Коридор `pitch` — `±22°`, `roll = 0`.
- **Сдвиг подписи камеры (`core/render/SystemCameraController.kt`):** `shiftNdc` допускает `-0.5..0.5`, чтобы `basePlanetOffsetX` двигал планету в обе стороны. `startBaseAnim` берёт `abs(shift)`, поэтому вход на `БАЗУ` по-прежнему ставит планету слева от панели.

## `[V44c]` — последние ползунки тюнера подключены к интерфейсу

- **Проверка:** `gradle test` и `gradle -p androidApp compileDebugKotlin` — см. итог задачи; без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **`galaxyTabsScale` (`HudChrome.kt`):** масштаб ряда из шести скошенных кнопок верхнего бара на экране `ГАЛАКТИКА`. Ряд `СИСТЕМЫ`/`БАЗЫ` (четыре кнопки) масштаб не берёт и остаётся прежним.
- **`drawerCardRadiusDp` (`ActionDrawerPlanet.kt`):** скругление карточек шторки `БАЗЫ` — блок ремонта построек, карточки повреждённых слотов, блок `ФЛОТ НА ОРБИТЕ` и блок носителя/флагмана. Помощник `drawerCardRadius()` читает `LocalHudTuner`, поэтому ползунок срабатывает мгновенно.
- **`panelTitleTextScale` / `panelBodyTextScale` (`VisorStyle.kt`):** подключены вне панели `БАЗЫ` — в общем заголовке модалок `VisorModalHeader` (заголовок и подпись). Через него идут `ТЕХНОЛОГИИ`, `КОНТРАКТЫ`, `ФЛОТ И ДЕСАНТ`, `ИМПЕРИЯ`, `ЖУРНАЛ`, `ЧАТ АЛЬЯНСА`, `ОТЧЁТ БОЯ` и остальные модалки.

## `[V44b]` — тюнер `HUD & 3D TUNER` реально включается и сразу применяется

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (exit 0); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL` (exit 0). Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Где был обрыв:** `HudTunerOverlay` стоял внутри `if (modalOpen)` в модальном слое. Пока `DEV MENU` открыт, панель рисовалась под его фоном, а после закрытия меню `modalOpen` становился `false` — и чип `TUNER` вместе с панелью исчезал. Переключатель при этом честно менял состояние, но на экране не оставалось ничего.
- **Корневой слой (`VoidAlliancesApp.kt`):** `hudTunerEnabled` и `hudTunerConfig` живут в `remember` в корне и сохраняются в `SharedPreferences` (`HudTunerPrefs`). `HudTunerOverlay` перенесён из модального слоя в корневой `Box` с `zIndex(100f)`, поэтому чип и панель видны на `СИСТЕМЕ`, `БАЗЕ`, `ГАЛАКТИКЕ` и поверх `HudOverlay` и шторок.
- **`DEV MENU` (`DevMenuDialog.kt` → `VoidAlliancesApp.kt`):** `onToggleHudTuner` при включении закрывает `DEV MENU` (`showAdminPanel = false`) и поднимает `expandSignal`, поэтому панель тюнера разворачивается сама.
- **`HudTunerOverlay.kt`:** новый параметр `expandSignal` (`LaunchedEffect` разворачивает панель), чип `TUNER` стоит в правом нижнем углу (при переносе `◄/►` — в левом), выше дока.
- **Применение конфига:** весь контент уже обёрнут в `CompositionLocalProvider(LocalHudTuner provides hudTunerConfig)`, HUD-модули читают `LocalHudTuner`. Для 3D добавлен `LaunchedEffect(tuner, glView)` → `StarSystemGlSurfaceView.applyTuner(config)`: `queueEvent { renderer.tuner = config }` и запуск цикла отрисовки. Раньше 3D-ползунки меняли поле, но кадр не запрашивался и сцена обновлялась только на следующем жесте или переходе камеры.

## `[V44]` — структурные багфиксы Visor HUD и 3D, геометрия `СИСТЕМЫ` по GoF:A и Live-тюнер

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. Среда собрана вручную: Temurin JDK 17, Gradle 8.10.2, Android SDK 35. На устройстве и в Preview не смотрел.
- **Верхний бар (`ui/hud/HudChrome.kt`):** правый ряд кнопок получил `Arrangement.End` в слоте `weight(1f)`, поэтому кнопки прижаты строго к правому краю и пустой дыры справа больше нет. Левый слот (профиль) стоит `CenterStart` с регулируемым `safeLeftDp`, центр — трапеция ресурсов ровно по центру.
- **Нижний док (`HudChrome.kt`):** крылья-трапеции рисуют крупную иконку режима сверху и подпись снизу; шар режима получил отдельный `dockOrbLabelGapDp` под двойным кольцом. Карточка `ФЛОТ` показывается на `СИСТЕМЕ` и `ГАЛАКТИКЕ` всегда (раньше исчезала, если обработчик не передан).
- **Ось планеты `БАЗЫ` (`render/StarSystemRenderer.kt`):** свайп ведёт только `basePlanetYawDeg` (свободно) и `basePlanetPitchDeg` (`coerceIn(-22°, 22°)`), порядок `rotateM(pitch, X)` → `rotateM(yaw, Y)`, `roll = 0`. Путей, где жест меняет `cameraPitch/cameraYaw`, в коде нет: `onPan/onPlanetRotate/dragYaw/dragPitch` рендерер не вызывает.
- **Свет `БАЗЫ` (`Shaders.kt`, `StarSystemRenderer.kt`):** `L_hero` собирается из азимута и высоты тюнера в базисе камеры (дефолт `-40°/25°`: спереди-сверху-слева). В шейдере добавлен разворот света к камере, если `dot(L, viewDir) < 0`, и мягкая подсветка лицевой стороны: 65–70% диска любой планеты (включая `UMBRA REACH`) освещены. Ambient приходит из тюнера (`0.14`).
- **Переход `БАЗА ↔ СИСТЕМА`:** радиус планеты на `БАЗЕ` интерполируется по `baseBlend`, поэтому огромная планета не вспыхивает одним кадром; маркеры аномалий рисуются только при `systemDetail > 0.98` и `overviewReveal > 0.99`, поэтому жёлтые ромбы не мелькают.
- **Геометрия `СИСТЕМЫ` (`StarSystemRenderer.kt`):** нелинейный сжатый шаг орбит (`ORBIT_INNER_RADIUS 1.95`, `ORBIT_OUTER_RADIUS 4.4`, степень `systemOrbitStepCompression`), крупные планеты (`systemPlanetScale`, дефолт `2.3`), камера обзора дальше (`systemCameraDistance`, дефолт `1.5`). Планеты движутся по орбитам детерминированно: период `900 + 150 · (orbit − 1)` секунд (15–29 минут), фаза от `id`, пауза при `systemOrbitSpeedMultiplier = 0`. Core, тайминги флотов и сейвы не менялись.
- **Live-тюнер (`ui/hud/HudTunerConfig.kt`, `ui/hud/HudTunerOverlay.kt`):** `HudTunerConfig` — единый `@Immutable` data class, `HudTunerSpec.catalog` описывает 8 вкладок и все поля (диапазон, шаг, get/set). Конфиг хранится в `SharedPreferences` (`hud_tuner_config`), раздаётся через `LocalHudTuner`, экспортируется в JSON кнопкой `КОПИРОВАТЬ JSON`. Панель `312 dp`, `alpha = 0.84f`, кнопки `◄/►`, `СБРОС`, `✕`, у каждого параметра слайдер и `-`/`+`. Включается переключателем `HUD & 3D TUNER` в `DEV MENU`, свёрнутая — чип `TUNER`.
- **Где применяется:** `HudChrome.kt` (верх, док, декор, визор, тексты HUD), `SystemCameraController.kt` (`baseDistanceFactor`, `overviewPitchDeg`, `overviewDistanceOverride`, пределы зума, `applyOverviewPitch`), `StarSystemRenderer.kt` (камера, орбиты, планеты, звезда, свет, пины), `StarSystem3DView.kt`, `MapLayers.kt` (узлы, подписи, линии и верхняя граница Галактики), `ActionDrawerPlanet.kt` (отступы, заголовки, высота кнопок), `DevMenuDialog.kt` (ширина модалки). `HudWidgets.kt` (LEGACY) не тронут.
- **Инварианты:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed`, `@Serializable`-модели и `GameApiService` не менялись.

## `[V43-fit]` — верхний бар и док без перекрытий, рейлы визора без растяжения

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL` (exit 0); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL` (exit 0). Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Верхний бар (`androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudChrome.kt`, `SciFiTopBar`):** три наложенных слоя `Box` заменены одним `Row` из трёх слотов. Профиль — `widthIn(160..220 dp)` в слоте с весом `1f`; трапеция ресурсов — по содержимому (`min 330 dp`); кнопки — слот с весом `1f`, каждая кнопка `weight(1f, fill = false).widthIn(max = 46/50 dp)`. При нехватке ширины ряд кнопок сжимается, а не наезжает на трапецию.
- **Нижний док (`HudChrome.kt`, `SciFiBottomDock`):** тоже один `Row` (`BoxWithConstraints`): левая группа с весом `1f` (`ОПЕРАЦИИ` сжимается по слоту), трапеция дока `min 272–300 dp`, карточка `ФЛОТ` `88–96 dp` в правом слоте. Компактный порог — `900 dp` HUD-ширины.
- **Рейлы визора (`HudChrome.kt`, `VisorEdges`):** `ContentScale.FillBounds` заменён на `ContentScale.Crop`, поэтому `hud_visor_rail_left/right` (`108 x 711`) больше не растянуты по высоте, а обрезаны по пропорции. Полоса остаётся `8 dp`.
- **Масштаб:** `HudOverlay` ставит `Density(scale, 1f)`, то есть системный `fontScale 1.3` внутрь активного Visor HUD не попадает. При `800 x 360` и HUD `105%` `scale = 0.5906`, ширина HUD-слоя — около `1354 dp`, перекрытий нет с большим запасом.

## `[V43-final]` — заморозка камеры `СИСТЕМЫ`, свет БАЗЫ и активный Visor HUD

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`, 0 `FAILED`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве визуально не проверялось.
- **Камера `СИСТЕМЫ` (`src/main/kotlin/com/voidalliances/core/render/SystemCameraController.kt`, `.../app/render/StarSystemRenderer.kt`):** свайп не двигает камеру; центр жёстко на звезде `(0,0,0)`, `yaw = 20°`, `pitch = 43°` заморожены, остаётся только `pinch-to-zoom`. Цель `Overview` всегда строится с этими константами.
- **Чистый выход `БАЗА → СИСТЕМА` (`StarSystemRenderer.kt`):** звезда и остальные планеты проявляются только когда камера отлетела на `72–100%` обзорной дистанции (`overviewReveal`), поэтому огромная звезда/планета не мелькает одним кадром.
- **Ось и свет планеты на `БАЗЕ` (`StarSystemRenderer.kt`, `.../app/render/Shaders.kt`):** свайп вращает только сферу (`pitch(X)` затем `yaw(Y)`, `pitch` в `±22°`, `roll = 0`). Свет `L = normalize(mix(L_star, L_hero, smoothstep(baseBlend)))`, где `L_hero = normalize(-0.60 right + 0.45 up + 0.65 forward)` в базисе камеры. Терминатор мягкий `smoothstep(-0.12, 0.85, dot(N,L))`, холодный ambient `0.12–0.13`, Fresnel-контур, огни колонии только на теневой стороне. Постройки освещены тем же смешанным светом.
- **Активный Visor HUD (`androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudChrome.kt`):** `SciFiTopBar` вырос до `52 dp`, трапеция ресурсов `min 330 dp`, иконки `18 dp`, `Σ` в светящемся кружке `24 dp`. `SciFiBottomDock` — `64 dp`, орб `58 dp` с двойным кольцом, подпись через `4 dp`; крылья — трапеции `46 dp` с иконкой `22 dp` сверху и подписью внутри. `VisorEdges` получил боковые рейлы `hud_visor_rail_*` и периметр-кант с `safeDrawing`. `HudWidgets.kt` (LEGACY) не тронут.
- **Рамка панели `БАЗЫ` (`androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt`):** внутренние отступы `14/14/20/10 dp` — `HELIOS PRIME` и `ИНФРА 100%` внутри рамки, без наезда на скос.

## `[V43-hard-fix]` — возврат всех пяти пунктов камеры, кораблей, дока и панели БАЗЫ в `main`

- **База:** `main` (`d4419ca`), поверх него без отката Visor HUD v2.2 и `SystemCameraController`. При сведении конфликтов ранее были взяты стороны `main`, поэтому правки ветки `work/v43-hard-fix` в 6 файлах потерялись. Все пять пунктов перенесены заново.
- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`, 401 тест `PASSED`, 0 `FAILED`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. Среда: Temurin JDK 17, Gradle 8.9, Android SDK 35. На устройстве визуально не проверялось.
- **Камера `СИСТЕМЫ` (`StarSystemRenderer.kt`):** `yaw` и `pitch` заморожены (`43°` в контроллере), свайп всегда панорамирует цель в плоскости `Y = 0` даже при выбранном флоте; `focusAlignUntilMs`/`approachYaw` (автодоворот) удалены; pinch-зум без изменений.
- **Ось планеты на `БАЗЕ`:** жест вращает саму сферу (`rotateM(pitch, X)` затем `rotateM(yaw, Y)`), `pitch` зажат `[-22°, +22°]`, `roll = 0f`, без наклона, прецессии и авто-спина. Фокус на колонии снимается только после отлёта камеры на 60% обзора — огромная планета не вспыхивает на выходе.
- **Корабли (`StarSystemRenderer.kt`):** в `СИСТЕМЕ` остаются все флоты в полёте и флагманы/носители на орбитах; гарнизонные патрули без флагмана скрыты и появляются только на `БАЗЕ` при `baseBlend > 0.35f` в масштабе `0.20–0.24×` на трёх наклонных орбитах.
- **Док и `Σ` (`HudWidgets.kt`, `VoidAlliancesApp.kt`):** центральный Orb `58 dp` с двойным кольцом и подписью через `4 dp`; боковые кнопки — скошенные трапеции с иконкой сверху и подписью внутри; нижний отступ `6 dp`. `Σ` в светящемся кружке возвращён слева от `MTL` в трапеции ресурсов на `СИСТЕМЕ` и `ГАЛАКТИКЕ`.
- **Панель `БАЗЫ` и Журнал:** в `ActionDrawerPlanet.kt` вернулась закреплённая кнопка `УЛУЧШИТЬ` (`SlotStickyUpgrade`, параметр `onStartUpgrade`), цифры `ДОБЫЧА / СКЛАД` идут одной строкой реальными значениями, `УР. N` перенесён в подпись под названием слота. Третья кнопка верхнего бара (`TopLog`) снова открывает игровой `ЖУРНАЛ СОБЫТИЙ`, чип `Лог` из нижнего бара убран, а `DEBUG LOG` доступен только внутри `DEV MENU`.
- **Чип `← ОБЗОР СИСТЕМЫ`:** показывается только при закрытой шторке, поэтому не мелькает при входе на БАЗУ.

## `[V43]` — UI-ремонт Visor HUD v2.2 и единый `SystemCameraController` (`work/v43-ui-and-camera-fix`)

- **База:** ветка `work/v43-ui-and-camera-fix` от `main` (`484ce49`). Два логических коммита, проверка после каждого.
- **Проверка:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL`, 401 тест, 0 падений. `clean`, `--offline` и `assembleDebug` не запускались. Локальная среда: Temurin JDK 17, Gradle 8.9, Android SDK 35. На устройстве визуально не проверялось.

### Коммит 1 — `fix(hud): Visor HUD v2.2 layout per concepts and DEV access back`
- **Верхний бар (`HudChrome.kt`, `VoidAlliancesApp.kt`):** на `СИСТЕМЕ` и `БАЗЕ` строго 4 скошенные кнопки (`Контракты → Технологии → Журнал событий → Настройки`), на `ГАЛАКТИКЕ` — 6 (плюс `Поиск` и `Закладки`). Порядок задают сами вызовы `HudChromeAction`, `V41HudTopBar` режет список до `4`/`6`. Кнопка скорости `1x` из бара убрана; `TopLog` теперь открывает `ЖУРНАЛ СОБЫТИЙ` (`showDebugLog`).
- **Геометрия кнопок:** плотный ряд параллелограммов (`46 dp`, последняя `50 dp`), зазор `3 dp`, `ContentScale.FillBounds`, прижат к правому краю внутри Safe Area.
- **`НАСТРОЙКИ` (`TopTelemetryBar.kt`):** новый верхний блок `СЛУЖЕБНОЕ` — переключатель скорости времени (`speedLabel` + `onCycleSpeed`) и кнопка `DEV MENU` (`onOpenDevMenu`, только при `ENABLE_DEV_MENU`), поэтому тумблер `HUD: V41 / LEGACY` и Демо 300 систем всегда доступны.
- **Нижний док:** `BottomDockOrb` поднят на `11 dp` над крыльями, подпись режима — ниже кольца с зазором `5 dp` на тёмной круглой подложке, крылья `40 dp` со скосом `14 dp`, `ОПЕРАЦИИ · N` и ключ слотов — `38 dp`.
- **Трапеция ресурсов:** `Σ` (суммарный склад империи) слева от `MTL` на `СИСТЕМЕ` и `ГАЛАКТИКЕ`; тап ведёт в `ИМПЕРИЮ`. На `БАЗЕ` значка нет — там склад планеты. Плоская кнопка `ИМПЕРИЯ · N` из-под профиля убрана, подзаголовок профиля получил вертикальный зазор.
- **Панель `БАЗА` (`ActionDrawerPlanet.kt`, `VoidAlliancesApp.kt`):** внутренний `paddingTop = 14 dp` внутри `hud_panel_frame_bg`, вкладки только `hud_tab_active/inactive`, строка `ДОБЫЧА / СКЛАД` возвращена и на 800×360, `УЛУЧШИТЬ/УСКОРИТЬ` — на `hud_btn_action_*`, выезд панели без обрезки правого края (`translationX` по полной ширине, `clip = false`).
- **Модалки:** новый `VisorGlassButton` (тёмное стекло, циановая рамка, светлый текст) для `ПРИНЯТЬ` в `КОНТРАКТАХ` и `СХЕМА БОЯ` в отчёте боя.

### Коммит 2 — `fix(camera): single-source camera controller`
- **`SystemCameraController` — единственный источник правды.** Сам хранит `yawDeg`, `pitchDeg`, `distanceNow/distanceTarget`, точку взгляда, `baseBlend`, сдвиг под панель и цель слежения. Новые входы: `onPan`, `onZoom`, `onPlanetRotate`, `setFollowTarget`, `snapTarget`, `setShiftTarget`, `approachYaw`, `saveZoom/restoreSavedZoom/forgetSavedZoom`, `prepareBasePitch`, `resetOverview`, `isSettling`.
- **`StarSystemRenderer` больше не хранит полей камеры.** Удалены `yaw/pitch/distance/desiredDistance/camTarget*/yawVel/pitchVel/focusBlend/currentShiftNdc/baseBlend` и `adoptControllerPose()`; матрица `setLookAtM` строится строго из `cameraController.pose`. Рендерер передаёт только сырые дельты жестов и мировые координаты планет/флотов.
- **Угол обзора `СИСТЕМЫ`:** фиксированный тактический наклон `43°` (коридор `40°–46°`), `roll = 0f`, без завала. Свайп панорамирует `targetX/targetZ` строго в плоскости орбит (`Y = 0`) с ограничением радиуса `6`; без цели слежения точка взгляда больше не откатывается к звезде.
- **Переходы `СИСТЕМА <-> БАЗА`:** только `setGoal` от фактической `fromPose`; на `БАЗЕ` жёсткий `pitch` в `[-22°, +22°]`, `roll = 0f`, `autoRotate = false`. Кадр окончания выхода снимает режим и применяет отложенный тап в том же кадре.
- **Тесты:** добавлены `overviewPanIsSmoothAndMonotonic` (40 кадров по 16 мс: `pitch` неизменен, цель монотонна, нет отката) и `transitionsHaveNoEdgeFrameJump` (`Overview <-> BasePlanet`, `FocusFleet -> BasePlanet`, `BaseA -> BaseB`: нет скачка в первом и последнем кадре, после завершения поза стоит).

## `[V42-camera-pose]` — реальная поза камеры и рамки событий при движении камеры

- **`SystemCameraController`:** добавлены `follow(...)` и `setAspect(...)`. Контроллер сам строит и хранит позу кадра (`orbitPose`): точка взгляда с боковым сдвигом под панель, позиция глаза, дистанция, `yaw`/`pitch`, `baseBlend`. Пока идёт переход, команды рендерера игнорируются — поза принадлежит переходу.
- **`StarSystemRenderer.kt`:** `CameraScene` больше не заглушка: центр планеты берётся из мировых позиций кадра, радиус — `PLANET_RENDER_RADIUS`, позиция флота — из поз миссий и патрулей. Матрица вида строится из `cameraController.pose`; старые поля (`yaw`, `pitch`, `distance`, `camTarget*`) остались только командами ввода. В кадре окончания перехода `adoptControllerPose()` переносит позу контроллера в поля рендерера, поэтому нет скачка. `resetToOverview` сбрасывает цель контроллера в `Overview`. Дистанция `БАЗЫ` выровнена: `3.3 × R` в контроллере и рендерере.
- **`V41-04` (случай движения камеры):** рамки событий вынесены в отдельный слой `SystemAnomalyLayer` (`MapLayers.kt`). Слой не гаснет вместе с подписями планет при `systemCameraFocus`, выбранном слоте и открытой карточке события: голого 3D-ромба без рамки и подписи больше нет. Индексы проекции те же: аномалии идут сразу после планет.
- **Тесты:** `SystemCameraControllerTest` — 11 тестов, новые: поза из команд рендерера, боковой сдвиг точки взгляда, команды не прерывают переход, цель `БАЗЫ` стоит на реальном центре планеты.
- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`, 399 тестов, 0 падений; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Визуально на устройстве не проверялось.

## `[V42]` + `[V41-polish2]` — ночной проход: HUD v2.2, камера и баги трекера (`work/v42-overnight-hud-camera`)

- **База:** ветка `work/v42-overnight-hud-camera` создана от `main` (`0dce490`/`2bbb61f`, куда уже влита `work/v41-visor-hud-assets` с 43 PNG-ассетами). В `main` напрямую ничего не пушилось.
- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`, 395+ тестов `PASSED` (включая новый `SystemCameraControllerTest`); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. `assembleDebug` / `clean` / `--offline` не запускались. Локальная среда: Temurin JDK 17, Gradle 8.10.2, Android SDK 35.

### Коммит 1 — `d2a7eb8` — `fix(v41): finish Visor HUD v2.2 polish pass`
- **Пины планеты (`MapLayers.kt`):** в занятом пине внутри круга — иконка здания (краснеет при повреждении), в нижней тёмной плашке — только `УР. N`. Старые бейджи `[иконка] N` и `[+]` для V41 больше не рисуются (`!v41 &&`), пустой слот — только ассет `hud_orbital_pin_empty`.
- **Подпись режима (`HudChrome.kt`):** шар дока `52 dp`, подпись `СИСТЕМА / ГАЛАКТИКА / БАЗА` — ровно под ним, внутри рамки дока, без обрезки нижним краем и Safe Area.
- **Трапеция ресурсов:** текстовые `MTL/GAS/CRY/VC` убраны, остаётся `[иконка] формат` (`formatAmount`), ряд центрирован по вертикали трапеции, отступы `14 / 10 / 4 dp`.
- **Верхний бар:** поиск и закладки скрываются вне `ГАЛАКТИКИ` (`V41HudTopBar` фильтрует `TopSearch`/`TopBookmark`); текст `1x` получил собственный отступ; красные точки `BadgeAlert` — отдельная точка без `!`, счётчики остались плашкой. `КОСМЕТИКА` и `АЛЬЯНС` добавлены в `НАСТРОЙКИ` (`onOpenCosmetics`, `onOpenAlliance`).
- **Визорные клинья:** высота `24 dp`, ширина `196 dp`, `alpha 0.65f`; нижний правый скрывается при открытой панели `БАЗЫ` или шторке (`hideBottomRight`).

### Коммит 2 — `d993036` — `feat(v42): one camera controller, locked base axis and light patrols`
- **`core/render/SystemCameraController.kt`:** чистая математика без Android/GL. Один вход `CameraGoal` (`Overview`, `FocusFleet`, `BasePlanet(planetId, panelFraction)`); при смене цели текущая поза замораживается в `fromPose`, переход идёт по `t = 0..1` (ease-in-out, пиковая скорость `1.5`).
- **`StarSystemRenderer.kt`:** переход `СИСТЕМА <-> БАЗА` ведёт контроллер (`syncBaseBlend` + `setGoal`); конфликтующие `snapToBase`/`clearFocus`/`panelShift` больше не пишут `baseBlend` напрямую. На `БАЗЕ` автоповорот выключен (`baseBlend < 0.5f`), `pitch` зажат `±22°`, `roll = 0f`.
- **Тактический вид `СИСТЕМЫ`:** свайп в `Overview` без фокуса панорамирует по плоскости орбит (радиус до `MAX_PAN_RADIUS = 6`), 3D-вращения нет; pinch-зум без изменений.
- **Патрули:** мелкие гарнизонные корабли убраны с карты `СИСТЕМЫ` (остаются флагманы/носители и миссии). На `БАЗЕ` 3 лёгких патруля: орбиты `1.28..1.52 × R`, разные скорости/направления/наклон, масштаб `0.20–0.24×`, проявление по `baseBlend`.
- **Тесты:** `SystemCameraControllerTest` — переходы `Overview -> BasePlanet`, `BasePlanet -> Overview`, `FocusFleet -> BasePlanet`, `Home -> BasePlanet`, `BaseA -> BaseB`, возврат на середине выхода; шаг `16 мс`, ни один кадр не несёт больше 12% хода; экстремальные вертикальные свайпы держат `pitch` в `[-22, +22]`, `roll == 0`.

### Коммит 3 — `fix(v41-bugs): anomaly frames, fleet badge, splash and modal headers`
- **`V41-04`:** при открытом окне аномалии 2D-рамки событий остаются на карте (`showLabels` не гаснет при `selectedAnomalyId`).
- **`V27-05`:** плашка флота `A` сдвинута на `+18 dp` вправо и `-40 dp` вверх, `freeMarkerTop` дополнительно разводит её с названием планеты.
- **`V27-06`:** пустые `ОФЛАЙН`-записи уже отфильтрованы в `LocalAuthoritativeServer` (`hasSummaryCounters`); подтверждено, правок не потребовалось.
- **`V27-02`:** тяжёлой виньетки по периметру нет, остался мягкий нижний градиент под строкой статуса.
- **`V27-07`:** все модалки (`ИМПЕРИЯ`, `ФЛОТ`, `ТЕХНОЛОГИИ`, `КОНТРАКТЫ`, `ЖУРНАЛ`, `КОСМЕТИКА`) используют общий `VisorModalHeader`; в шапку добавлена циановая полоса Visor HUD v2.2 и активный контур.

## `[V41]` — Visor HUD v2.2 на готовых PNG-ассетах (`work/v41-visor-hud-assets`)

- **База:** ветка `work/v41-visor-hud-assets` создана от `8619c9b` (`main` + коммит `ui 2.2`, где лежат PNG-ассеты в `androidApp/src/main/res/drawable-nodpi/`). В `main` ветка не пушилась. Цель — PR в `main` для прогона CI `Build & Sign APK` (`gradle test`, `assembleRelease`).
- **Статус проверки:** локально развёрнуты Temurin JDK 17, Gradle 8.9 и Android SDK (`platforms;android-35`, `build-tools;35.0.0`). `gradle test` — `BUILD SUCCESSFUL in 1m 39s` (все тесты ядра `PASSED`). `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 2m 9s`; одно предупреждение `Condition is always 'true'` в `VoidAlliancesApp.kt:2436` (строка с `drawerOpen && ownPlanet != null`, к V41 не относится). `assembleDebug` / `assembleRelease` локально не запускались — APK собирает CI.
- **Изоляция и откат:** примитивы V41 живут в `HudTokens.kt`, `HudShapes.kt`, `HudChrome.kt`; `HudWidgets.kt` не переписан. Флаг `HudChromePrefs` (`use_hud_chrome_v41`, дефолт `true`) в `SharedPreferences`; переключатель `HUD: V41 / LEGACY` в `DEV MENU` работает без перезапуска. Точки рендера ветвятся `if (hudChromeV41) { V41 } else { LEGACY }`, а панель `БАЗА` и пины планеты читают режим через `LocalHudChromeV41`.
- **Ассеты (`HudChrome.kt`):** `HudAssets` — единый список `R.drawable.*` всех PNG из `drawable-nodpi`; `HudAssetIcon` рисует цветную иконку без подкраски, `HudAssetBg` растягивает подложку по контейнеру (`ContentScale.FillBounds`).
- **`SciFiTopBar`:** высота `46 dp`, `safeDrawing` + отступ `14 x 8 dp`. Слева профиль на `hud_top_profile_bg` с контекстной подписью, в центре плашка на `hud_top_resources_bg` (`ic_res_mtl/gas/cry/vc` + `MTL/GAS/CRY/VC` + `formatAmount`), справа скошенные кнопки на `hud_top_btn_normal/active/endcap` с `ic_top_*` и `BadgeAlert`. Вызов — общий хелпер `V41HudTopBar`.
- **`SciFiBottomDock`:** высота `60 dp`, тот же safe area. `ОПЕРАЦИИ` на `hud_ops_btn_bg` с янтарным индикатором, `ДОМ` на `hud_home_btn_bg`, утилита на `hud_util_square_bg`, центр на `hud_bottom_dock_bg` с Orb `58 dp` (двойное кольцо, `ic_mode_*`, выступ вверх и подпись режима), крылья режимов `46 dp`, карточка `ФЛОТ` `96 x 56 dp` на `hud_fleet_card_bg` с живым счётчиком `state.fleets`.
- **Визорные вставки:** `VisorEdges` выводит четыре угловых ассета `hud_visor_edge_*` с `alpha = 0.75f` на `zIndex(3f)` — поверх 3D-сцены и под кнопками HUD.
- **Панель `БАЗА` (`ActionDrawerPlanet.kt`):** задник на `hud_panel_frame_bg`, вкладки `СЛОТЫ/ФЛОТ/ИНФО` на `V41HudTabs` (`hud_tab_active/inactive`), кнопки на `V41ActionButton` (`hud_btn_action_glow/normal`). В LEGACY остаются `hudPanel`, `HudTabs` и `VisorSecondaryButton`.
- **Орбитальные пины (`MapLayers.kt`, `PlanetBaseScreen`):** занятый слот — `hud_orbital_pin_occupied` с двойным циановым кольцом и тёмным бейджем `УР. X`, пустой — `hud_orbital_pin_empty` с `(+)`. `StarSystemRenderer.kt` не менялся: фиксы V40/V41a на месте (`BASE_PITCH_LIMIT = 0.3839724f` ≈ `±22°`, `autoRotate = scale != MapScale.BASE`, мгновенная остановка вращения).
- **Правка вёрстки (`[V41-fix]`):** `HudAssetBg` рисует PNG через `ContentScale.Fit` вместо `FillBounds`, поэтому ассеты больше не сплющиваются. Визорные вставки держат своё соотношение `464 x 46` (`height = 34.dp` + `aspectRatio`), фон дока — `623 x 203`, кнопки верхнего бара — `129 x 101` (≈`52 x 46 dp`). Плашка ресурсов идёт на всю высоту бара, числа компактные (`HudType.ResourceValueCompact`, 13 sp). Верхний бар теперь ровно на шесть кнопок (`actions.take(6)`): альянс, контракты, технологии, скорость, DEV, настройки; кнопка косметики убрана из бара, чтобы уложиться в шесть. Кнопки `DEV` и `ЛОГ` и дальше доступны в LEGACY-каркасе.
- **Инварианты:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed`, `@Serializable`-модели не менялись, `assembleDebug` локально не запускался.
- **Изменённые файлы:** `ui/hud/HudChrome.kt`, `ui/hud/HudTokens.kt`, `ui/VoidAlliancesApp.kt`, `ui/ActionDrawerPlanet.kt`, `ui/MapLayers.kt`, `PROJECT_STATUS.md`.
- **Повторная проверка после правки:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 42s` (то же единственное старое предупреждение).

## `[V41a-polish]` — safe area, крупные хитбоксы HUD, ось планеты на БАЗЕ и мелкие фиксы

- **База:** ветка `work/v41a-hud-chrome` заново создана от `main` (`8808873`, PR #4 уже смёржен), затем в неё влит актуальный `main` (`c616897`) и ветка влита в `main` merge-коммитом `99b1315` (PR не открывался: `gh` и токена в окружении нет, слияние сделано локально и запушено в `main`).
- **Статус проверки:** Gradle-среды в этой сессии нет (нет JDK, `gradle` и Android SDK), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` локально не запускались. Локально — только статическая проверка диффа. Реальный прогон — в CI `Build & Sign APK` на push в `main`.
- **[V41a] Safe Area (`HudChrome.kt`).** `SciFiTopBar` и `SciFiBottomDock` получили `windowInsetsPadding(WindowInsets.safeDrawing)` плюс внешний отступ `padding(horizontal = 12.dp, vertical = 8.dp)`: угловые кнопки не упираются в скругления и вырез экрана. Внутренняя высота бара сохранена и живёт во вложенном `Box`.
- **[V41a] Размеры и хитбоксы (`HudChrome.kt`).** Бар: высота `46 dp` (было `38`), профиль `38 dp`, правые скошенные кнопки `40 x 40 dp` с иконками `21 dp` (кнопка со значением скорости — `52 x 40 dp`), выше и читаемее трапеция ресурсов. Док: `ОПЕРАЦИИ` и `ДОМ` — `44 dp`, действие БАЗЫ — `44 x 44 dp`, крылья режимов — `46 dp`, `BottomDockOrb` — `60 dp` с подписью активного режима и выступом над линией дока, карточка `ФЛОТ` — `96 x 56 dp`, высота дока `64 dp`.
- **[V41a] Один верхний бар (`VoidAlliancesApp.kt`).** Дублирующийся вызов `SciFiTopBar` из трёх V41-веток заменён общим composable-хелпером `V41HudTopBar`; ветки передают только контекст, ресурсы и действия.
- **[V41a] Ось планеты на БАЗЕ (`StarSystemRenderer.kt`, `VoidAlliancesApp.kt`).** Наклон камеры на БАЗЕ ограничен жёстко `±BASE_PITCH_LIMIT` (22°) и в вертикальном свайпе (`applyDrag`), и в кадре (`onDrawFrame`), без плавной примеси: сфера не заваливается к полюсу с первого кадра. Вход на БАЗУ (`setBasePlanet`, `snapToBase`) сразу ставит наклон в этот коридор. Авто-вращение планет выключается на всём экране `БАЗА` (`autoRotate = scale != MapScale.BASE`), а не только после выбора слота, поэтому пины построек не уходят за горизонт.
- **[V41a] Мелкие фиксы.** `ContractsScreen.kt` печатает ресурсы компактно (`133.9K MTL`) через `formatAmount` вместо `toInt()`. `PlanetBaseSplitPanel` (`ActionDrawerPlanet.kt`) вынес подзаголовок `ТЕРРА · ОРБИТА 2 · ШТАБ УР. N` отдельной строкой на всю ширину панели: бейдж `ИНФРА 100%` больше не сжимает его.
- **Инварианты:** тумблер `HUD: V41 / LEGACY` в `DEV MENU` не тронут, ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed`, `@Serializable`-модели не менялись, `gradle clean` / `--offline` / `assembleDebug` не запускались.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudChrome.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/StarSystem3DView.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/render/StarSystemRenderer.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ContractsScreen.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt`, `PROJECT_STATUS.md`.

## Пайплайн текстур планет в Blender и интеграция в рендер (`feat/planet-textures-pipeline`)

- **Статус:** выполнен на ветке `feat/planet-textures-pipeline` (ребейз на `origin/main` `8808873`, влит fast-forward в `main`).
- **Скрипт запекания (`tools/bake_planets.py`):** воспроизводимый headless-пайплайн для **Blender 5.3.1** (`blender -b --python tools/bake_planets.py -- ...`).
  - Режим по умолчанию `--mode equirect-seamless`: незеркальная сшивка нулевого меридиана `0°/360°`, сферическое сглаживание полюсов, запекание `CYCLES EMIT` (`Standard` Color Management) на полную UV-сферу `128×64` без вырожденных треугольников на полюсах в `1024×512` PNG (`seam_L1 = 0.00` по всем 16 картам); также сохранён режим `--mode triplanar` (`--box-blend 0.30`).
  - **Пилот на `planet_home_vespera.jpg`:** отрендерены 3 превью-сферы (экватор на шве, северный полюс, ночная сторона) в `C:\Temp\planet_test\`, визуально подтверждены отсутствие шва `0°/360°`, гладкая полярная шапка без звёздочки-стяжки, блики океана и огни строго на суше вне полюсов и морей.
  - **Вспомогательные карты:** маски воды/льда (`*_specular.png`), городские огни для `AEGIS`/`VESPERA`, **редкие бирюзово-изумрудные биолюминесцентные узлы вдоль разломов и кратеров** для `XYLAR` (`planet_xylar_emissive.png`), лавовые трещины для `volcanic_01..03`, кристаллические разломы для `ice_crystal_01..02` и аванпосты для колонизированных нейтральных миров (`*_colonized_emissive.png`).
- **Ассеты и OTA (`ota-assets/textures/planets/` + `ota/ota-manifest.json`):**
  - 43 файла PNG (`1024×512`), суммарный вес **15.14 МБ** (`15 880 004` байт) вместо прежних ~88.5 МБ (`92.8 МБ` архив при `2048×1024`). Устаревшие неиспользуемые карты удалены; `planet_gas_giant.png` и `planet_toxic.png` сжаты до `1024×512`, а `planet_toxic_colonized_emissive.png` (`100.9 КБ`) перегенерирована напрямую из `planet_toxic.png` (свечение кислотных бассейнов + аванпосты на сухой коре).
  - Манифест `ota/ota-manifest.json` обновлён (`version = 2`, `revision = 2026-12-13`, 43 записи с точными `size`/`sha256`); `ota-pack.zip` в репозиторий не добавлялся.
- **Интеграция в `androidApp/`:**
  - `Shaders.kt` (`PLANET_FRAG`): добавлены опциональные `uHasSpecular` и `uSpecularMap` (при `0` работает прежняя ветка `specular *= 0.35`, старые карты не ломаются); освещение `uLightDir` от звезды сохранено.
  - `PlanetTextureCatalog.kt`: добавлен `specularMap: String? = null` в `PlanetTextures`, привязка домашних карт `AEGIS`, `VESPERA`, `XYLAR` и детерминированный выбор вариантов `01/02/03` от `planet.id` через FNV-1a (без `Math.random()`).
  - `StarSystemRenderer.kt`, `PlanetRenderer.kt`, `Planet3DView.kt`, `AssetDataCache.kt`: загрузка, предзагрузка и биндинг `uSpecularMap` на texture unit 2, проброс `planetId`.
- **Проверки:**
  - Python-аудит `ota/ota-manifest.json` и `PlanetTextureCatalog.kt`: `43/43` файлов присутствуют, размеры и `SHA-256` совпадают 1-в-1, неиспользуемых/пропущенных путей нет.
  - `git diff` чист от `Math.random()`, `git diff --check` без ошибок, `assembleDebug` не запускался.
  - `gradle test --offline` и `gradle -p androidApp compileDebugKotlin --offline` (Gradle 8.7) на локальной Windows-машине не прошли из-за отсутствия JDK 17 (установлен только JDK 19) и офлайн-кэша AGP 8.7.3 в кэше Gradle 8.7 (сборка и тесты проверяются в CI).

## `[V41a]` — каркас дизайн-системы HUD V41: верхний бар и нижний док под тумблером

- **База:** ветка `work/v41a-hud-chrome` от `main` (`600abc9`, merge PR #3 / V40). Точка отката — тег `stable-pre-v41` на том же коммите. PR #4 (`work/v41a-hud-chrome`) влит в `main` merge-коммитом `7072022`.
- **Статус проверки:** Gradle-среды в сессии нет (нет JDK и `gradle`), поэтому `gradle test` и `gradle -p androidApp compileDebugKotlin` локально не запускались (как и в V38). Локально — статическая проверка: импорты, сигнатуры, баланс скобок (`{ }` и `( )` = 0), `git diff --check`. CI `Build & Sign APK` #295 на `9830aca` — `completed successfully`, то есть `gradle test` и компиляция Android-модуля прошли.
- **Новые файлы (только примитивы, старый HUD не тронут):**
  - `ui/hud/HudTokens.kt` — палитра и типографика V41: `PanelBgTop 0xDF0E2133`, `PanelBgBottom 0xEB07111C`, `SlotBg 0xB80A1927`, `ActiveTabBgTop/Bottom`, `BorderDefault 0x882E5F7E`, `BorderActive 0xFF5CE1FF`, `TopEdgeHighlight 0x558AE8FF`, `CyanGlow 0x4438BDF8`, `TextPrimary/Secondary/Muted`, `BadgeAmber`, `BadgeAlert`. `HudType`: `tnum` для чисел, `letterSpacing 0.8–1.2 sp` для заголовков и вкладок.
  - `ui/hud/HudShapes.kt` — скосы 45° вместо радиусов: `TopResourceTrapezoidShape(cut = 16.dp)`, `ChamferedPanelShape(topLeft, topRight, bottomRight, bottomLeft)`, `SlantedIconButtonShape(slant = 8.dp)`, `HudV41TabShape`. Реализованы через `Shape.createOutline` в координатах `dp`.
  - `ui/hud/HudChrome.kt` — `SciFiPanel`, `SciFiTopBar` (высота `38 dp`, профиль + контекст `СИСТЕМА/БАЗА/ГАЛАКТИКА · ...`, трапеция ресурсов `MTL/GAS/CRY/VC` со свечением по нижней грани, ряд скошенных кнопок с `BadgeAlert`), `SciFiBottomDock` (высота `52 dp`: `ОПЕРАЦИИ · N` + `ДОМ` + действие БАЗЫ, `BottomDockOrb 52 dp` с двойным кольцом и `CyanGlow`, трапециевидные крылья, карточка `ФЛОТ`), `BottomDockOrb`.
- **Тумблер и откат:** `HudChromePrefs` (`hud/HudScale.kt`) хранит `use_hud_chrome_v41` в `SharedPreferences` (по умолчанию `true`), `@Serializable`-сейвы не меняются. В `DEV MENU` (`DevMenuDialog.kt`) добавлен переключатель `HUD: V41 / LEGACY` — `V41` / `LEGACY` применяются сразу, без перезапуска. `VoidAlliancesApp.kt` держит `hudChromeV41` и чисто ветвится в точках рендера: `if (!visorVisible) … else if (hudChromeV41) { V41 } else { HudOverlay legacy }`. Ветка LEGACY оставлена байт-в-байт, старые виджеты `HudWidgets.kt` не переписаны.
- **Подключение:** `SciFiTopBar` и `SciFiBottomDock` работают на всех трёх экранах (`СИСТЕМА`, `БАЗА`, `ГАЛАКТИКА`). Правая панель `БАЗЫ` и модалки остались прежними (их черёд — `V41b`). Всё живёт внутри `HudOverlay`/`HudScaleScope`, поэтому масштаб HUD и `fontScale` сохраняются, 3D-сцена не масштабируется.
- **Минимальная правка вне новых файлов:** `ActiveOperationsHud` получил `expandedOverride` / `onExpandedChange` / `showChip` / `onOperationCountChange` (все с дефолтами) — кнопка `ОПЕРАЦИИ · N` переехала в док, панель осталась прежней, а счётчик дока берётся из того же списка операций.
- **Инварианты:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed` не тронут, `Math.random()` не добавлен, команды `gradle clean`, `--offline`, `assembleDebug` не запускались.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudTokens.kt`, `HudShapes.kt`, `HudChrome.kt`, `HudScale.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/DevMenuDialog.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActiveOperationsHud.kt`, `PROJECT_STATUS.md`.

## `[V40-01]`…`[V40-04]` — ось планеты и пауза вращения, метки событий 1-в-1, эскорт флагмана и мелкие UI-фиксы

- **База:** ветка `work/v40-fixes-4d40db6` от `main` (`4d40db6`). Изменения подготовлены, PR в `main` для прогона `Build & Sign APK`.
- **[V40-01] Ось планеты и пауза вращения (`StarSystemRenderer.kt`, `StarSystem3DView.kt`, `VoidAlliancesApp.kt`).**
  - Наклон камеры на `БАЗЕ` ограничен `±22°` (`BASE_PITCH_LIMIT = 0.3839724f` вместо 25°): сфера вращается пальцем строго по `yaw` вокруг вертикальной оси, полюса не заваливаются. Осевой наклон планеты (`tiltDeg`) не меняется.
  - Новый флаг `renderer.autoRotate` (из UI при выбранном слоте, открытой панели или модалке слотов) и `renderer.setTouchActive()` (касание сферы) останавливают авто-вращение планет. Фаза вращения замораживается, после возобновления продолжается без рывка.
  - Выход с `БАЗЫ` гасит `focusBlend` и возвращает `currentShiftNdc = FOCUS_SCREEN_SHIFT_NDC` в том же кадре, где `baseBlend` дошёл до 0, — остаточный скачок масштаба/позиции `СИСТЕМА <-> БАЗА` убран.
  - Камера в фокусе на флоте держит безопасную дистанцию до центра звезды (`STAR_SAFE_CAMERA_RADIUS = STAR_RENDER_RADIUS * 2.6`): сквозь солнце и корону не пролетает. Плавное слежение за кораблём сохранено.
- **[V40-02] Метки событий.** `anomalyWorldPos()` возвращает точку с `Y = 0`; 2D-рамка аномалии (`MapLayers.kt`) центрирована ровно на этой проекции, подпись смещена вниз отдельно. Значок, рамка и хит-тест тапа совпадают 1-в-1 в едином финальном проходе `drawAnomalyMarkers()` с `glDisable(GL_DEPTH_TEST)`.
- **[V40-03] Эскорт флагмана.** `ActionDrawerPlanet.kt` и `ActionDrawerObjects.kt`: загруженный ангар (`flagshipLoads.escorts`) добавляется в счётчики доступных кораблей и автоматически подставляется при выборе флагмана; `−`, `+`, `ВСЕ` работают как ручная правка. `VoidAlliancesApp.kt` перед `launchFleet`/`raidAnomaly` выгружает ангар на планету, иначе сервер не находит эскорт в `stationedFleet`.
- **[V40-04] Мелкие UI-фиксы.** `PlanetBaseSplitPanel` не даёт правому краю (`ИНФРА`, `ЛИМИТ`) уйти за экран (обрезка текста в колонке, `end = 12.dp`); кнопка вылета — `ОТПРАВИТЬ ФЛОТ • АТАКА`; чипы `ИСТОЧНИК ВЫЛЕТА` показывают полные имена в горизонтальном скролле; `formatSpeedupLabel`/`formatMissionCompleteLabel` при `0 VC` пишут просто `ЗАВЕРШИТЬ`; чат альянса держит шапку `[TAG] ...` над списком сообщений с `weight(1f)`.
- **Инварианты:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed`, `@Serializable`-модели не менялись (новых полей нет), HUD v2.1 (`800x360`, `fontScale 1.0/1.3`), команды `gradle clean`/`--offline`/`assembleDebug` не запускались.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/render/StarSystemRenderer.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/StarSystem3DView.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/MapLayers.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerObjects.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/AllianceChatModal.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VisorStyle.kt`, `PROJECT_STATUS.md`.

## `[V39-01]`…`[V39-04]` — телепорт флота, иконки событий поверх карты, дубль `ФЛОТ` и дёргание камеры

- **Коммит в `main`:** `453777f` — `V39: возврат флота без телепорта, иконки событий поверх карты, дубль ФЛОТ и камера (#2)` (merge PR #2, база `19036a1`, код `d2d70e4`).
- **Статус:** выполнен в ветке `work/v39-fixes-19036a1` от `19036a1`, PR #2 смёржен в `main`. `gradle test` в CI (`Build & Sign APK`, шаг `Core unit tests`) — успешно. Первый прогон `gradle assembleRelease` упал на компиляции: `StarSystem3DView.kt` брал `StarSystemRenderer.BASE_SCREEN_SHIFT_NDC` из приватного companion. Параметр стал `baseScreenShiftNdc: Float? = null` (значение рендерера по умолчанию), после правки `gradle -p androidApp compileDebugKotlin` походит локально.
- **[V39-05] Компиляция Android-модуля.** `StarSystem3DView.kt`: `baseScreenShiftNdc` теперь nullable, рендереру значение присваивается только когда оно задано; `VoidAlliancesApp.kt` передаёт своё, `null` — `BASE_SCREEN_SHIFT_NDC` рендерера.
- **[V39-01] Телепорт флота при `ORBITING -> RETURNING`.** `StarSystemRenderer.kt` держит `lastPoseByMission` (позиция каждого флота в прошлом кадре) и `returnStartByMission` (мировая точка старта возврата). `captureReturnStarts()` вызывается ДО расчёта поз, поэтому в кадре смены фазы старт берётся из фактической позиции флота на орбите. `computeMissionPose()` для `RETURNING` строит маршрут от этой замороженной точки к живой позиции планеты текущего кадра и не применяет орбитальный отступ (`SAFE_ORBIT_RADIUS`) к старту. Прежний код стартовал от центра целевой планеты, поэтому корабль перескакивал.
  - Если кадр возврата не был отрисован (вход в систему в середине рейса), замороженной точки нет и работает прежний расчёт — без регрессии.
  - Пары `missionId -> точка` живут, пока живёт миссия; за кадр нет новых `FloatArray`.
- **[V39-01] Варп только для межсистемных прыжков.** `updateWarpEffects()` пропускает миссии без участка `scene.crossSystemLegs`: внутрисистемный перелёт идёт субсветом (обычный факел и шлейф `drawEngines`), без варп-разрыва и вспышек входа/выхода. Межсистемные прыжки не изменились.
- **[V39-02] Иконки событий поверх орбит и планет.** Маркеры аномалий вынесены из прохода после орбит в отдельный `drawAnomalyMarkers()` — финальный проход `onDrawFrame` после звёзд, орбит, планет, кораблей и варп-вспышек, с `glDisable(GL_DEPTH_TEST)` и обратным `glEnable` на выходе. Проваливание под эклиптику и перекрытие линиями орбит/дисками планет прекращается.
  - Тап не менялся: `projectPoint()` публикует те же `anomalyWorldPos()` и `vpMatrix`, поэтому экранная позиция иконки и хит-тест совпадают 1-в-1.
- **[V39-03] Один вход в `ФЛОТ`.** В верхнем баре `СИСТЕМЫ` убран чип `Флот` (`VoidAlliancesApp.kt`); остались `АЛЬЯНС`, `КОСМЕТИКА`, скорость и `DEV`, зазоры не менялись. Нижняя правая карточка на `СИСТЕМЕ` и `ГАЛАКТИКЕ` называется строго `ФЛОТ`: у `HudFleetCard` (`hud/HudWidgets.kt`) вторая строка стала необязательной (`subtitle: String? = null`), без неё подпись рисуется крупным стилем `HudText.Title`. Счётчика в этой карточке в коде нет — терять было нечего: вторая строка всегда была литералом `Носитель` (проверено по истории файла), число `0/107` рисует не она.
- **[V39-04] Дёргание планет и камеры.** Позиции планет, позы флотов и `cameraTarget`/`viewMatrix` по-прежнему считаются в одном тике `onDrawFrame` (позиции — первыми), устаревшая позиция не читается.
  - Фокус на планете (`PlanetFocus`, не на `БАЗЕ`) теперь жёстко ставит `camTarget` в позицию этого кадра без экспоненциального догоняния: отставания на кадр и дрожания нет.
  - Сдвиг центра проекции под Split-панель стал параметром рендерера (`baseScreenShiftNdc`): `VoidAlliancesApp.kt` считает его из `BASE_SPLIT_3D_FRACTION` (`0.36 * (1 - 0.66) / 0.40 ≈ 0.306` вместо прежнего `0.36` под `0.60`), `StarSystem3DView` передаёт его в рендерер, а `currentShiftNdc` ведёт значение плавно, поэтому смена ширины панели не даёт скачка. Переключение вкладок панели `snapToBase` не вызывает — камера не пересоздаётся.
- **Проверено без правок:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed` (`Math.random()` не добавлен), `@Serializable`-модели и серверные контракты не тронуты (новых полей нет), HUD v2.1 и `sensorLandscape` сохранены, `gradle clean`/`--offline`/`assembleDebug` не запускались.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/render/StarSystemRenderer.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/StarSystem3DView.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt`, `PROJECT_STATUS.md`.

## `[V38-01]`…`[V38-03]` — единый масштаб HUD для окон, компактная панель построек и дёргание планет

- **Статус:** выполнен. Gradle-среды в сессии нет: проверка только статическая — импорты, сигнатуры, баланс скобок, `git diff --check`.
- **Коммит в `main`:** `360bb18` — `ui(hud): scale every window with the HUD preset and tighten the base panel`.
- **[V38-01] Масштаб HUD теперь действует на все окна и кнопки.** Пресет `МАСШТАБ HUD` (`85 / 95 / 105%`) применялся только внутри `HudOverlay`, поэтому модалки (`НАСТРОЙКИ`, `ФЛОТ`, `КОНТРАКТЫ`, `ИМПЕРИЯ`, `СЛОТЫ КОЛОНИИ`) и правая панель `БАЗЫ` оставались в жёстких размерах: при `85%` они выглядели крупнее HUD, при `105%` — мельче.
  - Новый `hud/HudWidgets.kt` → `HudScaleScope(userScale)`: `@Composable`-обёртка, которая умножает `LocalDensity.density` на пресет (`0.85…1.05`) и сохраняет системный `fontScale`. Все `dp`, `sp`, отступы и `heightIn` внутри окон масштабируются одним множителем с HUD, жёстких размеров не остаётся.
  - `VoidAlliancesApp.kt`: `HudScaleScope(HudScalePrefs.factor(hudScalePercent))` оборачивает единый модальный слой (`zIndex(40f)`) и блок правой панели колонии на `БАЗЕ` (`zIndex(14f)`). Вёрстка внутри не изменилась: `BoxScope`/`BoxWithConstraintsScope` (`Modifier.align`, `maxHeight`) по-прежнему видны из вложенного контента.
  - Карта и 3D-сцена не масштабируются: они лежат вне обёртки.
- **[V38-02] Панель построек `БАЗЫ` компактнее.** `BASE_SPLIT_3D_FRACTION` `0.60 → 0.66`: панель занимает 34% ширины (`~272 dp` на 800×360) вместо 40%, `widthIn(max = 360.dp) → 320.dp`. Отступы `top 44/64 → 42/60`, `bottom 0.21H (58…76) → 0.18H (52…66)`, `104 → 96 dp`: 3D-планете остаётся больше кадра.
  - `ActionDrawerPlanet.kt` (`PlanetBaseSplitPanel`): внутренние отступы `8 → 6 dp`, межстрочный зазор `4 → 3 dp`, зазор списка `3 → 2 dp`. Строка слота (`BaseSlotRow`) получает `compact`: `HudProgressRow(dense = true)` даёт иконку `22 dp`, отступы `8/4 dp`, название `12 sp`; кнопка `УСКОРИТЬ/УЛУЧШИТЬ` — `22 dp` высотой вместо `26 dp`. В кадр влезает больше слотов без прокрутки.
  - `hud/HudWidgets.kt`: у `HudProgressRow` новый параметр `dense` (по умолчанию `false`), остальные вызовы не меняются.
  - Модалка `СЛОТЫ КОЛОНИИ`: список `252 → 216 dp`, строка `36 → 32 dp`, отступы `7/4 → 6/3 dp`, зазор `3 → 2 dp`.
- **[V38-03] Дёргание планет при тапе, переходах и панелях.**
  - `VoidAlliancesApp.kt` (`openBaseFor`): повторный вход на уже открытую `БАЗУ` (тап по сфере своей колонии, список, империя) теперь выходит до любых изменений состояния — камера и маркеры слотов не переставляются. Раньше повторный вызов включал `baseEntrySnap`, `snapToBase` ставил дистанцию и `baseBlend` прыжком в одном кадре — был видимый скачок.
  - Смена колонии на уже открытой `БАЗЕ` идёт без мгновенной посадки: `baseEntrySnap = false` + `baseApproachToken++`, тот же плавный подход рендерера.
  - `StarSystem3DView.kt`: `LaunchedEffect(basePlanetId, baseApproachToken, baseSnap)` объявлен до `LaunchedEffect(cameraFocus)`. Снимок кадра включает режим колонии раньше, чем снятие фокуса возвращает обзорную дистанцию, поэтому подлёт больше не даёт «ближе-дальше-ближе».
  - `StarSystem3DView.kt`: убран `renderer.applyZoom(MAP_OVERVIEW_ZOOM_BOOST)` при старте. Приближение `× 1.28` уже внутри `OVERVIEW_DISTANCE` (`12.0f / 1.28f`), двойное применение давало другой масштаб системы после выхода с `БАЗЫ`. Константа `MAP_OVERVIEW_ZOOM_BOOST` удалена.
  - `StarSystemRenderer.kt`: `snapToBase()` снимает прежние цели камеры (`cameraFocus`, `focusPlanetId`, `preFocusDistance`, `pullBackPlanetId`, окно доворота) — второй источник движения на первом кадре `БАЗЫ` убран. `setCameraFocus()` не возвращает обзорную дистанцию, пока запрошена мгновенная посадка (`pendingBaseSnap`).
- **Проверено без правок:** ресурсы только `MTL/GAS/CRY/VC`, детерминизм по `seed`, `@Serializable`-модели и серверные контракты не тронуты; `snapToBase`/`beginPullBack`/`resetToOverview` сохранили прежние тайминги (`BASE_APPROACH_MS` 500, `BASE_EXIT_MS`); карта, 3D-модели планет и орбит не менялись; `HUD_DESIGN_GUIDE` и документы на Google Диске не редактировались.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/StarSystem3DView.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/render/StarSystemRenderer.kt`, `PROJECT_STATUS.md`.

## `[V37-01]` — сборка `Build & Sign APK` снова зелёная: `consume()` у `PressGestureScope`

- **Статус:** исправлено. Прогон CI `#283` (run `48983404381`) на `bad6564` зелёный: `Core unit tests`, `Build release APK`, `Verify build metadata`, `Publish APK to rolling release` и `publish-ota` — `success`.
- **Коммит в `main`:** `bad6564` — `fix(build): drop the nonexistent consume() from the splash tap blocker`.
- **Корневая причина падений `#275…#282`:** шаг `Build release APK` (`gradle assembleRelease`) падал на компиляции Kotlin, шаг `Core unit tests` был зелёным. В `KeyArtSplashOverlay` (`VoidAlliancesApp.kt`) перехватчик касаний сплэша вызывал `detectTapGestures(onPress = { consume() }, onTap = {})`. У `androidx.compose.foundation.gestures.PressGestureScope` есть только `awaitRelease()` и `tryAwaitRelease()`; `consume()` в нём нет (это метод `PointerInputChange` / `PointerInputScope`, а не `PressGestureScope`). Вызов появился в `d9a6d94` (`onPress = { it.consume() }`, где `it` — `Offset`) и не был исправлен в `98e63ee` (сменилось только `it.consume()` на `consume()`), поэтому все прогоны после зелёного `fe8833c` упали.
- **Фикс:** перехват остался прежним по смыслу — `detectTapGestures(onTap = {})`. `detectTapGestures` сам гасит первый `down` и финальный `up`, поэтому карта под сплэшем нажатие не получает; `press`-фаза с ручным `consume()` больше не нужна. Гейт обновления (`quiet`, `updateConfirmed`, `ПОВТОРИТЬ`) и остальная логика `d9a6d94`/`98e63ee` не тронуты.
- **Проверено без правок по диффу `fe8833c..HEAD`:** новые вызовы в `OtaUpdater` (`manifest`, `retry`, `cleanupStaleApks`, `DevLog.warn`, `TAG`), `AllianceChatModal` (`delay`, `inFlightIds`), `VisorStyle` (`drawWithContent`, `Size`, `dismissArmed`), `MapLayers` (`GalaxyNavTab.COLONIES`, `centerOnSystem`, `openColoniesAction`), `HudIcons.NavBase` / `VisorIcons.NavBase`, `localizedCommanderName`, `scrollEdgeFade` — всё объявлено и доступно в тех же пакетах. Workflow `.github/workflows/build-apk.yml` менять не нужно: шаги `setup-android`, `setup-gradle`, `Core unit tests` проходили.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`.

## `[V36-02]` — плавный вход на планету на экране `СИСТЕМА`

- **Статус:** выполнен. Gradle-среды в сессии нет: проверка только статическая — импорты, сигнатуры, баланс скобок, `git diff --check`.
- **Коммит в `main`:** `139275b` — `ui(system): fade the planet labels and stop the double card motion`.
- **[V36-02] Лишнее движение камеры при открытии карточки колонии.** В `systemCameraFocus` (`VoidAlliancesApp.kt`) ветка `planetPanelOpen && ownPlanet != null -> PlanetFocus(ownPlanet.id)` убрана. Карточка своей колонии на `СИСТЕМЕ` открывается чипом `ВАРП-МАЯК` / баннером налёта / карточкой гарнизона, а не тапом по сфере. Зум до `FOCUS_ZOOM_DISTANCE` (`6 × R`) и сдвиг `0.34 NDC` стартовали в одном кадре с выездом правого дровера — получалось два движения сразу. Плюс в том же кадре вырастал столбец `topStart` на чип `← ОБЗОР СИСТЕМЫ`, то есть ещё и сдвиг вёрстки HUD. Теперь при открытии карточки двигается только дровер.
  - Фокус на объект сохранён: тап по чужой планете (`selectedRemotePlanetId`), по миссии и по гарнизону по-прежнему ведёт камеру и сдвигает цель из-под карточки — там планета стоит ровно под пальцем.
  - Логика отложенного фокуса после отлёта из `БАЗА` (`393d7a2`, `StarSystemRenderer`) не тронута.
- **[V36-02] Плавное скрытие подписей планет.** В `VoidAlliancesApp.kt` условие `showLabels` вынесено в `showMapLabels`, а сам слой `SystemMapLayer` гаснет и проявляется через `animateFloatAsState` + `graphicsLayer { alpha }`: 180 мс на скрытие, 140 мс на показ. Раньше `if (showLabels)` убирал весь слой подписей (планеты, аномалии, флоты, гарнизоны) одним кадром, и он так же резко возвращался.
  - Слой снимается из композиции только когда альфа дошла до `0.01`, поэтому невидимых зон тапа не остаётся.
  - Альфа рисуется на готовом слое: `offset`, `width`, `heightIn` и `maxW/maxH` подписей не пересчитываются, верстка при `800x360` и `fontScale = 1.0f / 1.3f` не сдвигается.
  - Тайминги совпадают с дровером (`slideOut 180` / `slideIn 220`): на открытии подписи гаснут вместе с выездом панели, на закрытии проявляются вместе с её уходом.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`.

## `[V36-01]` — дёргание при входе на планету и при выходе с неё

- **Статус:** выполнен. Gradle-среды в сессии нет: проверка только статическая — импорты, сигнатуры, баланс скобок, `git diff --check`.
- **Коммит в `main`:** `393d7a2` — `fix(camera): keep the planet exit one motion and hold the focus`.
- **[V36-01] Выход с планеты больше не открывает дровер.** На `БАЗЕ` карточка планеты (`planetPanelOpen`) и выбранный слот (`selectedSlotId`) дровер не открывают: правую панель там рисует `PlanetBaseSplitPanel`. Но флаги переживали выход. Кнопка «Назад» (`BackHandler`, `MapScale.BASE -> leaveBaseForSystem()`) выбор не снимала, поэтому на кадре `БАЗА -> СИСТЕМА` одновременно стартовали отлёт камеры, `systemCameraFocus` снова тянул зум на планету и выезжал правый `ActionDrawer` с той же карточкой — три движения в одном кадре.
- **[V36-01] Сброс выбора в кадре смены режима.** `leaveBaseForSystem()` теперь вызывает `clearSelection()` внутри корутины выхода, в одном снимке состояния со `scale = MapScale.SYSTEM` и `systemPullBackToken++`. Промежуточного кадра с открытой панелью нет, а содержимое `PlanetBaseSplitPanel` (`selectedSlotId`) не перерисовывается за 240 мс до выезда.
- **[V36-01] Защёлка мгновенной посадки.** `baseEntrySnap` (`snapToBase`) снимается на выходе: повторный сброс камеры больше не может поставить кадр прыжком.
- **[V36-01] Фокус, потерянный во время отлёта.** `StarSystemRenderer.setCameraFocus()` выходит по guard-у `baseBlend > 0.001f || basePlanetId != null`. Тап по планете в эти 420 мс терялся полностью, а следующий пересчёт зума давал рывок. Теперь такой фокус применяется один раз в кадре, где отлёт закончился (дистанция берётся из нового общего хелпера `focusZoomDistance()`).
- **Проверено без правок:** `TapThrottle` (280 мс на ключ) не участвует в пути планеты; `animateContentSize` в проекте нет; ширина дровера (`HudLayoutSpec.ownPlanetDrawerFraction` `0.48 / 0.38 / 0.35`) и отступы `top 66 / bottom 42 / end 6 dp` от инсетов не зависят, поэтому при `800x360` и `fontScale 1.0f / 1.3f` открытие и закрытие не меняют размер панели; мгновенное скрытие подписей планет при выборе оставлено намеренно (карточка закрывает ту же область).
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/render/StarSystemRenderer.kt`.

## `[V35-01]`…`[V35-05]` — 5 фиксов ревью `9e7d8d5..b7f8ae0`: тест лимита флагманов, поиск на карте, кромки прокрутки, OTA-гейт, слотов флагманов

- **Статус:** выполнен. Gradle-среды в сессии нет: проверка только статическая — импорты, сигнатуры, баланс скобок, `git diff --check`.
- **Коммит в `main`:** `ab831d1` — `fix(review): unblock galaxy search, edge fade, flagship slots and the OTA gate`.
- **[V35-01] Компиляция `FlagshipLimitTest`:** объект шаблонов давно называется `FlagshipTemplateOps`; тест импортировал и вызывал несуществующий `FlagshipTemplates`. Импорт и оба вызова `apply(state, templateId, planetId, flagship, now)` переведены на `FlagshipTemplateOps`.
- **[V35-02] Поиск на карте галактики:** `MapLayers.kt` — список результатов рисовался только при `navTab == BOOKMARKS`, поэтому вкладка `ПОИСК` оставалась пустой. Теперь один список рендерится при `navTab != COLONIES` (ветки `SEARCH` и `BOOKMARKS`), пустое состояние различает «введите запрос», «ничего не найдено» и «закладок нет». Строка поиска сбрасывается при переключении на `ПОИСК` / `ЗАКЛАДКИ` и в `openSearchAction` — старые координаты не прячут результаты.
- **[V35-03] Порядок кромок прокрутки:** в `ActionDrawer.kt` и `FlagshipRenameDialog` (`FleetTroopScreen.kt`) `.scrollEdgeFade()` перенесён до `.verticalScroll(...)`: градиент рисуется на уровне вьюпорта и больше не прокручивается вместе с контентом.
- **[V35-04] OTA-гейт при ошибке проверки:** `OtaUpdater.check()` сбрасывал `updateConfirmed` в `ERROR`, если повторная проверка `version.json` / sha256 падала уже после подтверждения. Теперь флаг и версия переносятся из предыдущего состояния (`previous.updateConfirmed || manifest != null`), вход остаётся закрытым.
- **[V35-05] Свободные слоты флагманов:** `FleetTroopScreen.kt` (`FlagshipSummaryWell`) — подпись считает `(flagshipLimit - flagshipCount).coerceAtLeast(0)`, отрицательное число слотов не показывается.
- **Изменённые файлы:** `src/test/kotlin/com/voidalliances/core/server/FlagshipLimitTest.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/MapLayers.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawer.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/FleetTroopScreen.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ota/OtaUpdater.kt`.

## `[V34-01]`…`[V34-04]` — 4 фикса статического ревью: haptic, tap-through, заявки альянса, локализация

- **Статус:** выполнен. Gradle-среды в сессии нет: проверка только статическая — импорты, сигнатуры, баланс скобок, `git diff --check`.
- **Коммит в `main`:** `6e570b1` — `fix(hud): arm dismiss after open, move haptic to click and localize leftovers`.
- **[V34-01] Haptic при скролле:** `hud/HudWidgets.kt` (`HudPressSurface`) — `performHapticFeedback` убран из `LaunchedEffect(pressed)` и перенесён в подтверждённый `onClick`: прокрутка списков поверх чипов и карточек больше не даёт ложную вибрацию.
- **[V34-02] Защита от tap-through:** `VisorStyle.kt` (`VisorModalBackdrop`) и scrim правого `ActionDrawer` в `VoidAlliancesApp.kt` активируют закрытие через `~280 мс` после появления композиции, поэтому второй тап быстрого дабл-тапа по кнопке открытия не закрывает модалку/дровер мгновенно.
- **[V34-03] Заявки в `АЛЬЯНС`:** `AllianceChatModal.kt` (`PendingApplicationsSection`) — `LaunchedEffect(application.id, pendingDecision)` снимает `id` из `inFlightIds` через `8 с`, если сервер молча отказал и заявка осталась в списке; кнопки `ПРИНЯТЬ` / `ОТКЛОНИТЬ` больше не залипают.
- **[V34-04] Локализация:** `ActionDrawerPlanet.kt` — `owner?.nickname` идёт через `localizedCommanderName`; `core/tech/TechTree.kt` — `Фракционная пассивка Aegis Union.` заменена на `Фракционная пассивка Союза Эгиды.` в одном стиле с `Пакта Весперы` / `Улья Ксилар`.
- **Изменённые файлы:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VisorStyle.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/AllianceChatModal.kt`, `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt`, `src/main/kotlin/com/voidalliances/core/tech/TechTree.kt`.

## `[V27-04]`…`[V27-09]` — Большой проход фиксов и полировки HUD (6 атомарных коммитов)

- **Статус:** выполнен. Gradle в облачной среде нет: проверка только статическая — импорты, сигнатуры (именованные аргументы composable из `HudWidgets.kt` / `VisorStyle.kt`), дубли объявлений, баланс скобок, `git diff --check`.
- **Коммиты в `main`:**
  1. `6ecb065` — `fix(fleet): delegate escort transfer through the transport and harden galaxy init`
  2. `62957df` — `feat(hud): add HUD scale presets and compact the oversized panels`
  3. `8f12bfe` — `feat(hud): move ОПЕРАЦИИ to the top bar and enrich the panel`
  4. `404337b` — `fix(hud): cyan visor brackets, full-size galaxy icon and richer base slots`
  5. `5c704df` — `fix(3d): lock planet spin to its axis, sync repair marker and soften splash`
  6. коммит документации этого прохода (эта запись + `docs/HUD_DESIGN_GUIDE.md`).

### Коммит 1 — критичные баги
- **`transferFlagshipEscort` (причина бага):** `LocalServerTransport` реализует `GameApiService` и переопределял `loadFlagship` / `unloadFlagship`, но **не** переопределял `transferFlagshipEscort`. Вызов из `ФЛОТ → ЭСКОРТ` / вкладки слотов уходил в безопасный дефолт интерфейса — `GameApiService.transferFlagshipEscort(...) = getPlayerState()`, то есть просто снимок состояния. Сервер не вызывался, `НА БОРТУ` и `СЛОТЫ: 0 / 18` не менялись, ошибки тоже не было. Теперь транспорт делегирует вызов в `LocalAuthoritativeServer.transferFlagshipEscort`, а UI обновляется из `game.state` после каждого нажатия (`− / + / МАКС / ПОГРУЗИТЬ АВТО / ВЫГРУЗИТЬ ВСЁ`).
- Из шапки `ProfileDialog` убрана лишняя валюта (`STL` / `ЗВЁЗДЫ`); grep по `androidApp/` подтверждает, что `STL` в UI больше нет.
- `MapLayers.kt`: рамка карты строится только по системам с конечными координатами, а зум и панорама нормализуются один раз при известном размере вьюпорта — пустой первый кадр `ГАЛАКТИКИ` (без систем) больше не воспроизводится из-за `NaN`/нулевого вьюпорта.
- Новый тест `src/test/kotlin/com/voidalliances/core/server/FlagshipEscortTransportTest.kt`: погрузка `+`, `МАКС`, выгрузка `−`, отказ для `CARGO`, переполнение ангара — всё через `LocalServerTransport`.

### Коммит 2 — масштаб HUD и пропорции
- `hud/HudScale.kt` (`HudScalePrefs`): пресеты `85 / 95 / 105%` (по умолчанию `95%`), `SharedPreferences`; `HudOverlay(userScale = …)` умножает базовый масштаб, порог `0.85…1.05` держит шрифт ≥ 10–11 sp и кнопки ≥ 44 dp.
- `TopTelemetryBar.kt`: в `ИНТЕРФЕЙС И ЗВУК` добавлен блок `МАСШТАБ HUD` из трёх `VisorChip`.
- Пропорции: `HudLayoutSpec` (`drawerMaxWidthFraction` `0.40`, `ownPlanetDrawerFraction` `0.38`), `BASE_SPLIT_3D_FRACTION` `0.60` (панель 40% ≈ 320 dp), `HudIconButton` 60×44, `HudFleetCard` 50 dp, компактные `HudChip`/`HudProgressRow`, `СЛОТЫ КОЛОНИИ` до 560 dp с плотной шапкой.

### Коммит 3 — `ОПЕРАЦИИ` сверху
- `ActiveOperationsHud.kt`: раскрытая панель `440–500 dp` × до `250 dp` со скроллом; в строке — тип с иконкой и цветом, маршрут, состав (`КОРАБЛИ / ДЕСАНТ / ГРУЗ`) или оценка угрозы рейда, прогресс-бар, крупный `tnum`-таймер и кнопки `38 dp`; пустое состояние `АКТИВНЫХ ОПЕРАЦИЙ НЕТ`.
- Чип `ОПЕРАЦИИ · N` перенесён в `topStart` под карточку игрока на `СИСТЕМА`, `БАЗА`, `ГАЛАКТИКА`; левый низ освобождён под `ВАРП-МАЯК` и кнопку реестра слотов.

### Коммит 4 — аудит HUD (A1–A3, A5–A6)
- `VisorSideBrackets` рисует голубой `HudColors.Accent` (alpha `0.60…0.80`) вместо красного и остаётся чистым `Canvas` без перехвата касаний (A1).
- Фильтры `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` на `ГАЛАКТИКЕ` передают `active = …` (A2); `ic_nav_galaxy` перерисован в полную спираль по viewport 24×24 (A3).
- `ДОБЫЧА` и `СКЛАД` в шапке `БАЗЫ` — `singleLine = true` (A5); строки `СЛОТЫ` плотнее (5–6 сразу) и показывают таймер, текущий эффект и компактную кнопку `УЛУЧШИТЬ` / `УСКОРИТЬ` на существующих обработчиках (A6).

### Коммит 5 — 3D-планета (`[V27-02]`)
- `PlanetRenderer.applyDrag`: горизонтальный свайп меняет только `yaw`; `dy` игнорируется, `pitch` жёстко `0.35` рад и переустанавливается каждый кадр, поэтому планету нельзя перевернуть или закрутить вертикалью. Автоматическое медленное вращение по оси (`+0.0008f` за кадр) сохранено; `yaw`/`pitch` защищены от `NaN`.
- Маркер ремонта: `CaptureDamage.planetNeedsRepair` — единый признак для 3D-маркеров слотов, выносок, бейджа планеты и цветов слотов; после ремонта до `ИНФРА: 100%` красный маркер исчезает.
- Сплэш: тяжёлая виньетка по периметру убрана, остался мягкий градиент только внизу под строкой статуса и версии.

### Коммит 6 — бой `ОРБИТА` и документация
- `BattleReplayHud.kt`: окно трассеров и попаданий привязано к последнему событию боя (`trailAnchorMs`), поэтому на кадре `0:06 / 0:06` финальный обмен остаётся видимым; добавлена базовая ось противостояния между эшелонами, чтобы поле не выглядело пустым.
- `docs/HUD_DESIGN_GUIDE.md` синхронизирован с `HUD_DESIGN_GUIDE v2.1.md`: верхнее положение `ОПЕРАЦИИ`, панель `БАЗЫ` 38–40%, плотные строки слотов, масштаб HUD `85/95/105%`.

## `[V27-07]` + `[V27-06]` + `[V27-08]` — Модальные окна в стиле HUD v2.1, фильтр пустых офлайн-записей и синхронизация гайда

- **Статус:** выполнен перевод оставшихся модальных окон и диалогов на тёмный скошенный стиль HUD v2.1 (`#0B1422` / `#060B14`, контурные иконки `24×24` `HudIcons` / `HudGlyph`, `BasicText` через `VisorText`, единые тактильные кнопки/чипы без голых `.clickable`).
- **Изменённые файлы:**
  - `docs/HUD_DESIGN_GUIDE.md` — синхронизирован с `HUD_DESIGN_GUIDE v2.1.md` (`[V27-08]`).
  - `src/main/kotlin/com/voidalliances/core/server/LocalAuthoritativeServer.kt` — отфильтрованы пустые нулевые записи `EmpireEventKind.OFFLINE_SUMMARY` при нулевых счётчиках построек, кораблей, десанта, миссий и налётов (`[V27-06]`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudTheme.kt`, `HudPanel.kt`, `HudWidgets.kt` — палитра `#0B1422` / `#060B14` (`Border #1C324A`), единый тактильный отклик `hudClickable` (`scale 0.96f` + haptic), компонент `HudStatTag` и кликабельный `HudStatusStrip`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VisorStyle.kt` — скошенный `VisorPanel` (`CutCornerShape(10.dp)`), `VisorModalHeader` с `hudIcon: Int?` (`HudGlyph`), скошенные `VisorPanelShell` / `VisorStatWell` / `VisorTabStrip` / кнопки и чипы; обновлены `ProfileDialog` и `CosmeticsDialog`; добавлены `localizedCommanderName` и `localizeAllianceText`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/FleetTroopScreen.kt` — `ФЛОТ` (шапка `HudIcons.Fleet`, тактильные заголовки аккордеона `VisorPressableBox`, `HudStatTag` для эскорта/десанта/груза/цен ремонта и апгрейда).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/TechScreen.kt` — `ТЕХНОЛОГИИ` (шапка `HudIcons.Science`, `VisorStatWell` склада и цен, `VisorPanelShell` карточек, русские названия фракций через `displayNameRu`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/ContractsScreen.kt` — `КОНТРАКТЫ` (шапка `HudIcons.Tasks`, тактильные карточки `VisorPressableBox`, `HudStatTag` наград, диалог отказа `VisorModalBackdrop` + `VisorPanel`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/EmpireOverviewDialog.kt` — `ИМПЕРИЯ` (шапка `HudIcons.Emblem`, сводная казна `VisorStatWell`, строки колоний на `HudIcons.NavBase` / `HudStatTag` / `HudIcons.Fleet` / `HudIcons.Box`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/TopTelemetryBar.kt` — `НАСТРОЙКИ` разделены на пользовательские секции (`ИНТЕРФЕЙС И ЗВУК`, `ГРАФИКА И ОСВЕЩЕНИЕ`) и скрытый по умолчанию аккордеон `ДИАГНОСТИКА И ОБНОВЛЕНИЯ (OTA)`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` — выделен `EmpireLogDialog` (`ЖУРНАЛ СОБЫТИЙ`) с иконками `HudIcons` по типу события и фильтром пустых офлайн-записей; в `SYSTEM` `HudOverlay` скрывает `topEnd`/`bottomStart`/`bottomEnd` при `overlayOpen`, а `HudStatusStrip` варп-маяка открывает колонию системы.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/AllianceChatModal.kt` — `АЛЬЯНС` переведён на `VisorStatWell` / `VisorPanelShell` / `HudIcons.Emblem`, убраны остаточные английские имена ИИ-командиров и фракций (`localizedCommanderName`, `localizeAllianceText`, `displayNameRu`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/MapLayers.kt` — удалён дублирующий чип `ВАРП-МАЯК` на карте системы (оставлена единая полоса `HudStatusStrip` в `HudOverlay.bottomStart`).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActiveOperationsHud.kt` — панель операций и строки переведены на `VisorPanel` / `VisorPanelShell` / `HudIcons`, ограничение высоты `320.dp` для `sensorLandscape` `800×360`.
- **Проверки:** `git diff` чист от `Math.random()`. Запуск `gradle test` и `gradle -p androidApp compileDebugKotlin` в текущем окружении завершился ошибкой Gradle toolchain: на машине установлен только JDK 19, а проект требует Java 17 без настроенных toolchain download repositories.

## Текущий этап и состояние

- **Этап:** Проход 2 по видео-тесту (`140457.mp4`, S23): компактный визорный HUD по концептам, мультитач и LOD карты Галактики, сетка `ПУСТОГО СЛОТА` и локализация NPC-альянсов. Предыдущий — проход 1 того же теста (вход на `БАЗУ`, скрытие звезды, коридор `pitch`, фокус на флоте, декоративные корабли, центр 2D-иконки).
- **Принят в работу:** [`docs/HUD_DESIGN_GUIDE.md`](docs/HUD_DESIGN_GUIDE.md) — руководящий документ по визуальному оформлению органов управления (HUD) в `androidApp`. Работа пойдёт строго по промптам раздела 5 — по одному шагу за раз, начиная с **Промпта 1**.

## Единый отклик нажатия в HUD ([V32-01])

- **Статус:** выполнен. Gradle-проверки в этой сессии не запускались (нет окружения сборки); проверка — только чтение диффа и поиск `.clickable`.
- `hud/HudWidgets.kt` — добавлен `HudPressSurface`: сжатие `0.97f`, вспышка фона, `ripple` по контуру и haptic; без `onClick` — простой контейнер.
- На него переведены `HudIconButton`, `HudRoundButton`, `HudChip`, `PlayerCard`, `HudStatusStrip`, `HudFleetCard`, `HudProgressRow`, неактивные вкладки `NavDock` и элементы `HudTabs`. Внутренние отступы перенесены внутрь содержимого, чтобы область тапа покрывала всю плашку.
- `VoidAlliancesApp.kt` — баннер налёта на экране `СИСТЕМА` тоже переведён на `HudPressSurface`.
- Голых `.clickable` в `ui/hud` больше нет. Кнопки `VisorStyle` уже имели отклик. Пустой `clickable` в `ActionDrawerPlanet` намеренно оставлен: он только гасит тапы по карте.

## Кликабельный статус маяка в HUD ([V31-01])

- **Статус:** выполнен. Gradle-проверки в этой сессии не запускались (нет окружения сборки); проверка — только чтение диффа.
- `hud/HudWidgets.kt` — `HudStatusStrip` получил параметр `onClick: (() -> Unit)? = null`. При ненулевом колбэке полоса становится кнопкой: сжатие `0.97f`, вспышка фона цветом статуса, `ripple` по контуру плашки и лёгкий haptic.
- `VoidAlliancesApp.kt` — тап по статусу маяка на экране `СИСТЕМА` открывает карточку колонии: `clearSelection()`, `selectedPlanetId`/`selectedSystemId` якорной колонии, `planetPanelOpen = true`. Якорь — своя колония активной системы, иначе домашняя планета; маяка нет — тапа нет.
- **Дубль статуса:** чип `ВАРП-МАЯК` остался только в HUD; на карте `СИСТЕМА` второго маркера нет. Прежнее действие (открыть колонию) сохранено.
- `[V31-02]` — тап ограничен: карточка открывается только при своей колонии в активной системе. Запасного варианта с домашней планетой нет, `onClick = null` — статус остаётся некликабельным индикатором.
- **Не проверено:** устройство/эмулятор — отклик на нажатие и открытие карточки нужно смотреть вручную.

## Проход по окнам `АЛЬЯНС`, `НАСТРОЙКИ` и дедупликации операций ([V30-01]–[V30-03])

- **Статус:** выполнен. Gradle-проверки в этой сессии не запускались (нет окружения сборки); проверка — только чтение диффа.
- **[V30-01] Локализация окна `АЛЬЯНС`:**
  - `AllianceChatModal.kt` — новый `localizedCommanderName`: имена ИИ-командиров и NPC (`Iris Vale`, `Galen Rook`, `Krios Dain`, `Mimir Ash`, `Erebus Thorn`, `Warden Kael`) показываются по-русски. Маппинг применён в списке участников, заявках, плашках чата и строках дипломатии (включая текст запросов).
  - Проверено: вкладки `ЧАТ / СОСТАВ / ДИПЛОМАТИЯ`, роли (`Лидер/Офицер/Участник`), статусы (`Союзник/Нейтрал/Враг`), кнопки и пустые состояния уже русские; названия альянсов идут через `localizedAllianceName`.
- **[V30-02] Структура `НАСТРОЙКИ`:**
  - `TopTelemetryBar.kt` — пользовательские настройки идут первыми (`ВИЗОР`, `ОСВЕЩЕНИЕ ПЛАНЕТЫ`, `ГРАФИКА / ИНТЕРФЕЙС`, `3D-РЕНДЕР`, `ЭФФЕКТЫ И ЗВУК` — новая подпись у переключателей).
  - Ниже — разделитель и секция `СЛУЖЕБНОЕ` с одной кнопкой `ДИАГНОСТИКА И ОБНОВЛЕНИЯ`. Длинные строки ОТА, лог, сейв, сессия и номер сборки по умолчанию скрыты (`showDiagnostics = false`).
- **[V30-03] Дедупликация `ActiveOperationsHud` и `ВАРП-МАЯК`:**
  - В `VoidAlliancesApp.kt` ровно один `ActiveOperationsHud` в каждой ветке `СИСТЕМА`/`БАЗА`/`ГАЛАКТИКА`; запасной слой без планеты его не рисует. `AdaptiveHudScaffold` вызывается только в своём превью.
  - Найден дубль статуса маяка на `СИСТЕМЕ`: чип `ВАРП-МАЯК` в `SystemMapLayer` и `HudStatusStrip` в HUD. Чип с карты удалён (`MapLayers.kt`), остался один индикатор в HUD.
- **Не проверено:** устройство/эмулятор. Внешний вид окон и отсутствие наездов нужно смотреть вручную.

## Проход по вкладкам, карте Галактики и меткам системы ([V29-01]–[V29-05])

- **Статус:** выполнен. Gradle-проверки в этой сессии не запускались (нет окружения сборки); проверка — только чтение диффа.
- **[V29-01] Защита от двойного нажатия по каждой вкладке отдельно:**
  - `hud/HudWidgets.kt` — `TapThrottle` стал по-ключевым: `accept(key)` хранит время последнего тапа отдельно для каждого ключа (`HashMap`), протухшие ключи вычищаются. Без ключа работает как раньше (одно окно на компонент).
  - `NavDock` передаёт `tab.name`, `HudTabs` — `tab<индекс>`, `VisorTabStrip` — `seg<индекс>`. Быстрое переключение `ГАЛАКТИКА → СИСТЕМА → БАЗА` или соседних вкладок модалки больше не блокируется общим окном 280 мс.
  - Повторный тап по уже активной вкладке по-прежнему игнорируется (`i != selected`), `VisorModalBackdrop` сохраняет защиту от двойного закрытия.
- **[V29-02] Карта `ГАЛАКТИКА`:**
  - `MapLayers.kt` — `StarfieldBackdrop` теперь сначала рисует непрозрачный градиент `#0A1728 → BgDeep` (тот же, что у карты), поэтому при переходе `СИСТЕМА → ГАЛАКТИКА` нет кадра чистого чёрного, пока карта готовит первый кадр и раскладку подписей.
  - Сетка секторов и гиперлинии получили тёмную подложку (`BgDeep` 55–62%) и поднятый контраст (сетка `0.12 → 0.30`, линии `0.30 → 0.62`, толщина `1.1 → 1.2 dp`): при сдвиге и зуме они не выцветают на туманностях и звёздной пыли.
- **[V29-03] Метки `СИСТЕМА` и база:**
  - `MapLayers.kt` — подписи планет резервируют прямоугольник 100×28 dp; плашка миссии флота (88×18 dp) и метка гарнизона (64×36 dp) ищут свободное место функцией `freeMarkerTop` — исходная точка, затем над подписью, затем под ней. Значок флота больше не накрывает текст `ИМЯ Ш4` по центру.
  - Маркеры слотов на 3D-планете (`PlanetBaseScreen`) получили тёмный ореол под иконкой: значок читается на терминаторе и на ярком лимбе при вращении сферы.
- **Не проверено:** устройство/эмулятор и реальные переходы не запускал. Внешний вид, читаемость при `1.3×` и отсутствие двойных тапов на устройстве нужно проверить вручную.

## Проход 800×360 — компактная панель базы и защита от двойных тапов ([V28-01]–[V28-02])

- **Статус:** выполнен. Gradle-проверки в этой сессии не запускались (нет окружения сборки); проверка — только чтение диффа.
- **[V28-01] Двойные тапы:**
  - `hud/HudWidgets.kt` — новый `TapThrottle`: один тап за 280 мс. `NavDock` и `HudTabs` игнорируют повторное нажатие; `HudTabs` не переключает уже выбранную вкладку. Добавлен параметр `compact` (меньше вертикальный отступ).
  - `VisorStyle.kt` — `VisorTabStrip` (вкладки модалок) и `VisorModalBackdrop` (закрытие тапом мимо панели) используют тот же ограничитель; выбранная вкладка повторно не срабатывает.
- **[V28-02] Панель базы на 800×360:**
  - `VoidAlliancesApp.kt` — при `maxHeight < 420 dp` отступы панели считаются от высоты экрана: `top 44 dp`, `bottom ≈ 21%` (58–76 dp) вместо `64/104 dp`, поэтому нижний `NavDock` не перекрывается.
  - `ActionDrawerPlanet.kt` — `PlanetBaseSplitPanel` меряет свою высоту: при `< 330 dp` уменьшены внутренние отступы и зазор, компактные вкладки, иконка 13 dp; строка `ДОБЫЧА / СКЛАД` скрыта (те же цифры есть на вкладке `ИНФО`), список слотов и действий получает больше места и прокручивается. Обновлены оба превью `800×360` (`fontScale 1.0` и `1.3`).

## Проход по видео `140532.mp4` — переходы, док, скобки и локализация модалок ([V27-01]–[V27-04])

- **Статус:** выполнен. Проверки: `gradle test` — успешно, `gradle -p androidApp compileDebugKotlin` — успешно.
- **[V27-01] Переходы `СИСТЕМА ↔ БАЗА ↔ ГАЛАКТИКА`:**
  - `StarSystemRenderer.kt` — новый `snapToBase(planetId)`: камера ставится в целевой кадр базы (дистанция `BASE_ORBIT_DISTANCE`, сдвиг `BASE_SCREEN_SHIFT_NDC`, `baseBlend = 1`, центр на планете) до расчёта матриц первого кадра. Вход из `ГАЛАКТИКИ`/`ИМПЕРИИ`/боя больше не показывает мелкую планету, ползущую в кадр.
  - `beginPullBack()` на базе теперь сам запускает плавное гашение `baseBlend` (`BASE_EXIT_MS` поднят до `420 мс`) и не ставит дистанцию скачком. Выход `БАЗА → СИСТЕМА` идёт одним непрерывным кадром: звезда проявляется, сфера уходит в обзор.
  - `VoidAlliancesApp.kt` — новое состояние `baseEntrySnap`: `openBaseFor()` из `СИСТЕМЫ` выключает его (летит подлёт), из `ГАЛАКТИКИ`/`ИМПЕРИИ` включает; панель базы при мгновенном входе выезжает через 60 мс, а не 300 мс (планета и панель приходят вместе).
  - `StarSystem3DView.kt` — параметр `baseSnap`; при входе из другого режима вызывается `renderer.snapToBase(...)` вместо анимации `setBasePlanet(...)`.
  - Ветка `ГАЛАКТИКИ` получила звёздное поле `StarfieldBackdrop` (zIndex 1.6) поверх непрозрачной подложки: нет кадра пустого цвета, пока карта готовит первый кадр.
- **[V27-02] Док и скобки:**
  - `hud/HudWidgets.kt` — `HudOverlay` больше не сжимает всё содержимое вырезом камеры: `windowInsetsPadding(displayCutout)` применяется только к краевым элементам (`24 dp`), а `bottomCenter`/`topCenter` считаются от полного экрана. `NavDock` стоит на одной горизонтальной оси во всех режимах.
  - `VoidAlliancesApp.kt` — низ правой панели базы поднят с `68 dp` до `104 dp`: центральный `NavDock` не уходит под `PlanetBaseSplitPanel`, ширина левого блока `ОПЕРАЦИИ` ограничена `236 dp` на `БАЗЕ` и `СИСТЕМЕ` (нет наезда на центр дока).
  - `VisorStyle.kt` — `VisorSideBrackets` остаются тонкой линией без перехвата касаний, но спокойное свечение снижено (`0.30 → 0.22`, ореол `0.18 → 0.10`); ярче — только при `ALERT`/`DANGER`.
- **[V27-03] Локализация и настройки:**
  - `TopTelemetryBar.kt` — в `НАСТРОЙКАХ` появился заголовок `НАСТРОЙКИ ИГРЫ`, разделитель и одна кнопка `ДИАГНОСТИКА И ОБНОВЛЕНИЯ`: отладка планет, OTA, обновление игры, отчёты и сброс сессии скрыты по умолчанию, длинные строки больше не создают шум при прокрутке.
  - `AllianceChatModal.kt`, `core/economy/CommanderProfile.kt`, `core/alliance/AllianceAi.kt`, `core/alliance/AllianceApplications.kt`, `core/tech/TechTree.kt` — сырые `Faction.displayName` (`Aegis Union` и т. п.) заменены на `displayNameRu` в заявках альянса, сводке `ECHO` и сообщении о фракционной технологии.
- **Не проверено:** внешний вид на устройстве и в эмуляторе не смотрел. Двойное срабатывание тапов по модалкам/вкладкам не воспроизводил: в `VisorTabStrip`/`VisorChip` вложенных `clickable` нет.

## HUD-гайд v2.1, Промпт E — HUD экрана «Галактика» (финал перевода 2D-HUD)

- **Статус:** выполнен Промпт E. Все три экрана (`ГАЛАКТИКА`, `СИСТЕМА`, `БАЗА`) используют единый `HudOverlay` и примитивы v2.1. Старый `AdaptiveHudScaffold` больше не вызывается из `VoidAlliancesApp`.
- **Изменённые файлы:**
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` — новая ветка `else if (scale == MapScale.GALAXY)` с одним `HudOverlay` поверх карты:
    `topStart` — `PlayerCard` (`HudIcons.MenuGrid` слева, `HudIcons.Emblem` справа, `subtitle = scaleHeaderLabel`, то есть `ГАЛАКТИКА · N СИСТЕМ`, в демо-режиме `ГАЛАКТИКА · 300 СИСТЕМ`), под ним три компактных `HudChip` (`КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` с прежним состоянием фильтра), затем чип налёта, пролога и баннер боя в стиле `HudChip`;
    `topCenter` — трапециевидный `ResourceBar` с суммарными ресурсами империи (`state.empireResources()`) на `HudIcons.Metal/Fuel/Crystal/Core`;
    `topEnd` — один ряд из шести `HudIconButton` 64×46: задачи, наука, журнал (прежние бейджи), поиск (`HudIcons.Search`), закладки (`HudIcons.Bookmark`), настройки с красной точкой `Alert`; под ними `ProtectorateBadge`; ряд скрыт при `overlayOpen`;
    `bottomStart` — `HudChip("Дом")` с `HudIcons.HomeArrow` (тот же перебор домашней системы и колоний), чип `ИМПЕРИЯ · N` и единственный `ActiveOperationsHud(hudStyle = true, contentMaxHeight = 400 dp)`;
    `bottomCenter` — `NavDock(selected = GALAXY)` на `HudIcons.Nav*`;
    `bottomEnd` — `HudFleetCard("Флот", "Носитель")` с `HudIcons.Fleet`, скрыт при `overlayOpen`.
    Фильтры слоёв и мостик к жестам карты объявлены выше `when (scale)`: `galaxyMapActions`, `galaxyShowCosmos/Alliances/Activity`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/MapLayers.kt` — `GalaxyMapLayer` больше не рисует собственные кнопки HUD:
    фильтры `showCosmos/showAlliances/showActivity` стали параметрами (состояние живёт в HUD, по умолчанию `true`);
    удалены ряд чипов слоёв и ряд `ДОМ / поиск / закладки`, их действия передаются через `GalaxyMapActions` (`cycleHome`, `openSearch`, `openBookmarks`, привязка в `SideEffect`);
    панель поиска/закладок опущена с `76 dp` до `128 dp`, чтобы не наезжать на чипы слоёв;
    строка телеметрии демо-режима (`ДЕМО 300 · FPS N · ВИДНО K/300`) перенесена из `BottomEnd` в `TopEnd` под кнопки HUD и сохранена полностью;
    удалена неиспользуемая константа `GALAXY_CHIPS_TOP_DP`.
  - `PROJECT_STATUS.md` — этот раздел.
- **Старый нижний слой удалён:** блок `if (scale == MapScale.GALAXY) { Box { ActiveOperationsHud(...) } }` (zIndex 12f) удалён из `VoidAlliancesApp`. Ветка `AdaptiveHudScaffold` заменена на `HudOverlay`, поэтому `AdaptiveHudScaffold` в приложении больше не вызывается. В итоге на всех трёх экранах ровно один экземпляр `ActiveOperationsHud` — внутри `HudOverlay.bottomStart`.
- **Сохранено:** все `onClick`-обработчики (профиль, задачи, наука, журнал, поиск, закладки, настройки, операции, ускорения, сбор миссий, флот, дом, империя), бейджи контрактов/теха/событий/налёта, `ProtectorateBadge`, скрытие при `overlayOpen`, свёрнутый визор (`VisorToggle` + `NavDock`), `displayCutout` из `HudOverlay`, строка телеметрии демо-режима и вход в систему из демо заблокирован прежним тостом. Карта (сетка 20×15, звёзды, туманности, LOD, жесты, pinch-to-zoom), 3D-рендер, `core`, модели и навигация не тронуты; новых зависимостей нет.
- **Запасной слой:** если `scale == BASE` и `ownPlanet == null`, ветка `else` рисует минимальный `HudOverlay`: `PlayerCard`, чип `СКРЫТЬ ВИЗОР` и `NavDock(selected = BASE)`. Переход на `БАЗУ` без планеты ничего не меняет, экран не остаётся без органов управления.
- **Что проверить на устройстве:** `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` не наезжают на карточку игрока и на карту, панель поиска не перекрывает чипы, телеметрия демо-режима читается под правыми кнопками, «ДОМ» и поиск/закладки открывают прежние панели. Внешний вид не смотрел.

## HUD-гайд v2.1, Промпт D — HUD экрана «База»

- **Статус:** выполнен только Промпт D. «Система» не менялась, «Галактика» осталась на прежнем визорном HUD.
- **Изменённые файлы:**
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` — новая ветка `scale == MapScale.BASE && ownPlanet != null` с одним `HudOverlay` поверх 3D-сферы.
    `PlayerCard` (меню слева, эмблема справа), `ResourceBar` с локальным складом выбранной планеты (`ownPlanet.resources`) и иконками `HudIcons.Metal/Fuel/Crystal/Core`.
    `topEnd` — один ряд из 4 `HudIconButton` (задачи, наука, журнал, настройки) с прежними бейджами, скрыт при `overlayOpen`.
    `bottomStart` — `ActiveOperationsHud(hudStyle = true, contentMaxHeight = 400 dp)` плюс квадратная `HudIconButton` 46 dp с `HudIcons.Wrench` для реестра слотов (`showBaseSlots`), скрыто при `overlayOpen`.
    `bottomCenter` — `NavDock(selected = BASE)` с прежними переходами. `bottomEnd` пуст — `HudFleetCard` на «Базе» нет.
    Старый нижний слой с `ActiveOperationsHud` теперь рендерится только на «Галактике» (`if (scale == MapScale.GALAXY)`).
    Модификатор правой панели: `widthIn(max = 360 dp)`, отступы `top = 64 / bottom = 68 / end = 8 dp` — между `ResourceBar` и `NavDock` с учётом `displayCutout`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActionDrawerPlanet.kt` — `PlanetBaseSplitPanel` переведён на v2.1: внешний `VisorPanel` заменён на `Box` с `Modifier.hudPanel(cut = 12 dp)`, пустой `clickable` сохраняет прежнее поглощение кликов; вкладки — `HudTabs` (`СЛОТЫ / ФЛОТ / ИНФО` с прежним `baseTab`); строка экономики — два компактных `HudChip` («Добыча: +N/ч» с `HudIcons.Pickaxe` и «Склад: MTL / GAS / CRY» с `HudIcons.Box`). Содержимое вкладок, прогресс, `onClick` и данные не менялись.
- **Дубли и наложения:** на «Базе» остался один экземпляр `ActiveOperationsHud` — внутри `HudOverlay.bottomStart`; старый нижний слой исключён. Правая панель ограничена `360 dp` и отступами, поэтому не наезжает на `ResourceBar` и `NavDock`. `HudFleetCard` на «Базе» не рисуется.
- **Сохранено:** все `onClick`-обработчики, вкладки, бейджи, `ProtectorateBadge`, скрытие при `overlayOpen`, свёрнутый визор, `displayCutout` / `safeDrawingPadding`, 3D-сфера и маркеры слотов. Карта, рендер, `core/`, модели и навигация не тронуты; новых зависимостей нет.
- **Отступление:** строки построек остались прежними (`BaseSlotRow`), потому что `HudProgressRow` принимает только `DrawableRes`-иконку, а постройки используют `ImageVector` из `VisorIcons`.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, `TEST_EXIT=0` (`UP-TO-DATE`: тесты ядра не менялись); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 16s`, `COMPILE_EXIT=0`. Без `clean`, без `--offline`, без `assembleDebug`.
- **Что проверить на устройстве:** читаемость панели при `1.3×`, переключение вкладок и кнопки, отсутствие наложения правой панели на ресурсы и док. Внешний вид не смотрел.

## HUD-гайд v2.1, Промпт C — HUD экрана «Система»

- **Статус:** выполнен только Промпт C. Экраны «База» и «Галактика» остались на прежнем визорном HUD.
- **Изменённые файлы:**
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` — только ветка `scale == MapScale.SYSTEM`.
    `PlayerCard` получил `leading = HudIcons.MenuGrid 20 dp` и `trailing = HudIcons.Emblem 26 dp`.
    `ResourceBar` — трапеция с суммарными ресурсами империи (`state.empireResources()`), иконки `HudIcons.Metal/Fuel/Crystal/Core`.
    `topEnd` разделён на два ряда: основные кнопки `HudIconButton` 64×46 (задачи, наука, журнал, настройки, с прежними бейджами и `Alert` при налёте) и второй ряд компактных `HudChip` для прежних кнопок — альянс (число заявок в оранжевом акценте), флот, косметика, скорость, DEV.
    Левый низ: единственный `ActiveOperationsHud` внутри `HudOverlay.bottomStart` с `hudStyle = true`, `contentMaxHeight = 400 dp`, `anchorBottom`, плюс `HudStatusStrip` с реальным состоянием варп-маяка активной системы.
    Внизу по центру — `NavDock` на `HudIcons.Nav*`; справа внизу — `HudFleetCard` с `HudIcons.Fleet`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/ActiveOperationsHud.kt` — новый параметр `hudStyle: Boolean = false`. Только при `true` чип «ОПЕРАЦИИ» рисуется компонентом `HudChip` (цифра оранжевая, точка `Warning`, `Alert` при налёте), а панель ограничена `heightIn(max = 470.dp)` и шириной `300 dp`. Для «Базы» и «Галактики` поведение по умолчанию не менялось.
- **Дубли убраны:** на «Системе» старый нижний слой с `ActiveOperationsHud` не рендерится (`if (scale != MapScale.SYSTEM)`), поэтому чип «ОПЕРАЦИИ» и «ВАРП-МАЯК» есть только в новом слое `HudOverlay`. Раскрытая панель растёт вверх, ограничена `470 dp` и не доходит до `NavDock` (ширина ≤300 dp слева).
- **Сохранено:** все `onClick`-обработчики, бейджи (контракты, тех, заявки альянса, нечитанные события, `!` при налёте), `ProtectorateBadge`, чипы империи/обзора/налёта/пролога/боя, скрытие кнопок при `overlayOpen`, свёрнутый визор, `displayCutout` / `safeDrawingPadding` из `HudOverlay`. Карта, фон, 3D-рендер, `core/`, модели и навигация не тронуты; новых зависимостей нет.
- **Осознанное отступление:** `Σ` в `ResourceBar` не показан, потому что на «Системе» значения уже суммарные по империи; отдельного переключателя в данных нет, а пустая кнопка была бы фиктивной.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL in 13s`, `TEST_EXIT=0`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 1m 4s`, `COMPILE_EXIT=0`. Без `clean`, без `--offline`, без `assembleDebug` (JDK 17 `/tmp/tools/jdk-17.0.21.1+2`, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`).
- **Что проверить на устройстве:** читаемость двух рядов правого блока, отсутствие наложения «ОПЕРАЦИИ»/«ВАРП-МАЯК» на `NavDock` при раскрытой панели, клики по всем чипам. Внешний вид не смотрел.

## HUD-гайд v2.1, Промпт B — 22 контурные иконки 24×24

- **Статус:** выполнен только Промпт B. Промпты C–E (экраны) не запускались.
- **Стиль всех иконок:** `viewport 24×24`, `24dp`, только контур (`fillColor #00000000`), `strokeColor #FFFFFF`, `strokeWidth 1.8`, `strokeLineCap/Join = round`, линейная геометрия без мелких деталей; цвет задаётся кодом через `tint`.
- **22 иконки (файлы в `androidApp/src/main/res/drawable/`):**
  `ic_menu_grid` (сетка 3×3), `ic_emblem` (щит с крылами), `ic_tasks` (планшет с галочками), `ic_science` (атом), `ic_codex` (раскрытая книга), `ic_settings` (шестерёнка), `ic_search` (лупа), `ic_bookmark` (закладка), `ic_home_arrow` (стрелка навигации), `ic_wrench` (гаечный ключ), `ic_nav_galaxy` (спираль), `ic_nav_system` (орбиты вокруг точки), `ic_nav_base` (ракета), `ic_metal` (слиток), `ic_fuel` (канистра), `ic_crystal` (кристалл), `ic_core` (кольцо с точкой), `ic_fleet` (корабль), `ic_pickaxe` (кирка), `ic_box` (ящик), `ic_bolt` (молния), `ic_target` (прицел).
- **Совместимость:** `ic_gas` оставлен под прежним именем (его используют экраны) и нарисован тем же контуром канистры, что и `ic_fuel`. Так вызовы в `VoidAlliancesApp.kt` не менялись.
- **Изменённые файлы:**
  - 13 новых drawable: `ic_menu_grid`, `ic_emblem`, `ic_codex`, `ic_search`, `ic_bookmark`, `ic_home_arrow`, `ic_wrench`, `ic_fuel`, `ic_fleet`, `ic_pickaxe`, `ic_box`, `ic_bolt`, `ic_target`.
  - 10 перерисованных drawable: `ic_tasks`, `ic_science`, `ic_settings`, `ic_nav_galaxy`, `ic_nav_system`, `ic_nav_base`, `ic_metal`, `ic_crystal`, `ic_core`, `ic_gas` (прежние заливки заменены контуром 1.8).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt` — добавлен `object HudIcons` с `DrawableRes`-константами всех 22 иконок и списком `HudIcons.all` для превью. Сами виджеты не менялись.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudPreview.kt` — превью пересобрано на `HudIcons`: `PlayerCard(leading = ic_menu_grid, trailing = ic_emblem)`, `ResourceBar(ic_metal/ic_fuel/ic_crystal/ic_core)`, кнопки `ic_tasks/ic_science/ic_settings`, `HudFleetCard(ic_fleet)`, `NavDock` на трёх `ic_nav_*`, плюс галерея всех 22 иконок. Три `@Preview` на `800×360`: `fontScale 1.0`, `fontScale 1.3` и крупный план иконок `24 dp`.
- **Не менялось:** карта, фон, планеты, события, корабли, 3D-рендер, `core/`, модели, навигация, вызовы в `VoidAlliancesApp.kt`. Новых зависимостей нет.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, `TEST_EXIT=0` (задачи `UP-TO-DATE`: менялись только ресурсы `androidApp` и превью); `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 12s`, `COMPILE_EXIT=0`, единственное предупреждение — старое `Condition is always 'true'` в `VoidAlliancesApp.kt:1472`. Без `clean`, без `--offline`, без `assembleDebug` (JDK 17 `/tmp/tools/jdk-17.0.21.1+2`, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`).
- **Что проверить:** три превью в Android Studio (`HUD 800x360 · fontScale 1.0`, `1.3` и `HUD иконки 22 · 24dp`) — единый штрих 1.8, читаемость контуров на тёмном фоне. Внешний вид иконок я не смотрел.

## HUD-гайд v2.1, Промпт A — обновление компонентов `ui/hud`

- **Статус:** выполнен только Промпт A. Промпт B (иконки) и Промпты C–E (экраны) не запускались.
- **Источник кода:** `HUD_DESIGN_GUIDE v2.1.md` в корне репозитория (разделы 4.1–4.3). В `docs/HUD_DESIGN_GUIDE.md` пока лежит прежняя версия гайда (1.0); файл в `docs` не заменялся, чтобы не выходить за рамки Промпта A.
- **Изменённые файлы:**
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudTheme.kt` — полностью заменён на код 4.1: `HudColors` (`PanelTop` `#CC0C1D31`, `PanelBottom` `#CC060F1B`, `Accent`, `AccentDim`, `TextPrimary`, `TextSecondary`, `Warning`, `Alert`), `HudFont`, `HudText` (`Title` 20 sp, `Value` 20 sp, `Label` 15 sp / 1.2 sp, `Caption` 12 sp / 1.2 sp, `Tiny` 10 sp / 1 sp).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudPanel.kt` — полностью заменён на код 4.2: `HudTabShape` (трапеция книзу), `hudTopCutShape(cut)`, `Modifier.hudPanel(cut, glow, active, shape)`; свечение рисуется через `shape.createOutline(...)` до `clip`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt` — полностью заменён на код 4.3: `HudOverlay` (масштаб `1 dp = 1 px` концепта по `referenceHeight = 640f` и подмена `LocalDensity(scale, 1f)`; `WindowInsets.displayCutout` снимается до подмены), `HudGlyph`, `HudIconButton` (64×46), `HudRoundButton`, `HudChip(text, accent, badge, active, compact, leading, onClick)`, `PlayerCard(title, subtitle, leading, trailing, onClick)`, `HudStatusStrip`, `HudFleetCard`, `ResourceUi` + `ResourceBar(items, onSigmaClick)` с трапецией и светящейся линией, `HudTab` + `NavDock` (`HudTab.entries`, активная вкладка в центре кругом 96 dp), `HudSidePanel(title, titleAccent, footer, content)`, `HudTabs`, `HudProgressRow(title, icon, caption, progress, trailing)`.
  - Удалены из `HudWidgets.kt`: `SpaceBackground`, `PlanetSphere`, `SystemOrbitView`, `OrbitBody`. Обёрток `HudScaled(...)` в проекте не было — удалять нечего.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudPreview.kt` — убран `SpaceBackground` (тёмный фон задаёт `backgroundColor` превью); `PlayerCard` вызывается без `initial`; `ResourceBar` получил `onSigmaClick = {}`; иконки кнопок через `HudGlyph` 24 dp; чип операций — `HudChip("Операции ·", accent = "0", badge = Warning)`.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` (только экран `СИСТЕМА`): у `PlayerCard` убран параметр `initial`; тинт VC `HudColors.Sun` заменён на `HudColors.Warning` (цвета `Sun` в v2.1 нет). Все данные, бейджи и `onClick`-обработчики сохранены.
- **Осознанное отступление:** `androidx.compose.material3` в проекте нет, поэтому вместо `Text` используется приватный `HudLabel` на `androidx.compose.foundation.text.BasicText` (перегрузки для `String` и `AnnotatedString`, чтобы сохранить оранжевую цифру в `HudChip` и голубой акцент в `HudSidePanel`). Новых зависимостей нет.
- **Не менялось:** карта, фон, планеты, события, корабли, 3D-рендер, `core/`, модели, навигация, остальные экраны.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL in 2m 57s`, проваленных тестов нет; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 1m 50s`, единственное предупреждение — старое `Condition is always 'true'` в `VoidAlliancesApp.kt:1472`. Команды выполнены без `clean`, без `--offline` и без `assembleDebug` (JDK 17 `/tmp/tools/jdk-17.0.21.1+2`, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`).
- **Что проверить:** превью `HUD компоненты 915x412` и экран `СИСТЕМА` на устройстве — панели со скошенными углами, активная вкладка в центре, края HUD не под вырезом камеры. Внешний вид не смотрел.

## Промпт 3 — HUD экрана «Система» на компонентах `ui/hud`

- **Статус:** выполнен только Промпт 3. Переделан только экран `СИСТЕМА`; `ГАЛАКТИКА` и `БАЗА` остаются на прежнем визорном HUD до Промптов 4–5.
- **Изменённый файл:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt`.
  Для `scale == MapScale.SYSTEM` вместо `AdaptiveHudScaffold` рисуется один `HudOverlay` поверх карты; для остальных экранов ветка `AdaptiveHudScaffold` сохранена без изменений.
  Слоты: `topStart` — `PlayerCard` (ник · фракция, подзаголовок `СИСТЕМА · <имя>`), `HudChip("Империя · N")`, чип `← ОБЗОР СИСТЕМЫ` при фокусе; чип налёта, чип пролога и плашка боя сохранены на своих местах.
  `topCenter` — `ResourceBar` из 4 ресурсов (`ic_metal` / `ic_gas` / `ic_crystal` / `ic_core`), значения через `formatAmount`, VC через `HudColors.Sun`.
  `topEnd` — два ряда `HudIconButton`: настройки, альянс, флот, контракты, технологии; косметика, журнал, скорость (`1X` текстом внутри), DEV-кнопка только в DEV-сборке. Бейджи: `pendingAllianceApps`, `availableContracts`, `availableTech`, нечитанные события; `!` красным при налёте.
  `bottomCenter` — `NavDock` с выбранной вкладкой `SYSTEM`; переходы повторяют прежний `onSelectScale` (`openBaseFor` / `leaveBaseForSystem` / смена `scale`).
  `bottomEnd` — `HudFleetCard("Флот", "Носитель")` с тем же переходом в `Флот`, чип `Лог` только в DEV-сборке.
  Свёрнутый визор (`visorVisible = false`) сохранён: `VisorToggle` слева и `NavDock` по центру.
- **Сохранено без изменений:** все `onClick`-обработчики, переходы, бейджи, DEV-логика, боковые скобки, `ActiveOperationsHud`, тосты, `ActionDrawer`, `ProtectorateBadge`, `WindowInsets.displayCutout` / `safeDrawingPadding`. Карта, 3D-рендер, `core/`, модели и навигация не тронуты; новых зависимостей нет.
- **Осознанные отступления от текста промпта (чтобы не дублировать функции):**
  - чип `ОПЕРАЦИИ · N` не добавлен повторно — его уже рисует `ActiveOperationsHud` в отдельном нижнем слое;
  - `HudStatusStrip("Варп-маяк · Активен")` не добавлял: в данных игры нет такого статуса, это была бы фиктивная функция;
  - иконки взяты из заглушек Промпта 2 (альянс — `ic_core`, косметика — `ic_crystal`, журнал — `ic_nav_galaxy`, скорость — текст, DEV — `ic_nav_base`).
- **Проверки:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 9s`; `gradle test` — `BUILD SUCCESSFUL`.
- **Что проверить на устройстве:** на `СИСТЕМЕ` — читаемость 4 ресурсов по центру и двух рядов кнопок справа при `fontScale 1.3f`; клики по всем иконкам и по `NavDock`; отсутствие наложений с чипом `ОПЕРАЦИИ` и карточкой `ФЛОТ`; свёрнутый визор. Внешний вид не смотрел — эмулятора и устройства нет.

## Промпт 2 — превью компонентов `ui/hud`

- **Статус:** выполнен только Промпт 2. `HudPreview.kt` — только для Android Studio; игровой код его не вызывает, к экранам ничего не подключено.
- **Новый файл:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudPreview.kt` — один `@Preview` `device = "spec:width=915dp,height=412dp"` (ландшафт, фон `#040913`). Внутри `SpaceBackground` + `HudOverlay`:
  - `topStart`: `PlayerCard("E", "ECHO · Эгида", "Система · SOL")` и `HudChip("Империя · 4")` в `Column`;
  - `topCenter`: `ResourceBar` из 4 ресурсов (151K / 62K / 34K / 352);
  - `topEnd`: три `HudIconButton` — `badgeText "3"` с `Warning`, `badgeText "!"` с `Alert`, без badge;
  - `bottomStart`: `HudChip("Операции · 0")` и `HudStatusStrip("Варп-маяк · Активен")` одна под другой;
  - `bottomCenter`: `NavDock` с выбранной вкладкой `SYSTEM`;
  - `bottomEnd`: `HudFleetCard("Флот", "Носитель")` и `HudChip("Лог")`.
- **Новые векторные drawable (10, заглушки, `24 dp`, белая заливка, тонируются в коде):** `ic_metal`, `ic_gas`, `ic_crystal`, `ic_core`, `ic_nav_galaxy`, `ic_nav_system`, `ic_nav_base`, `ic_settings`, `ic_tasks`, `ic_science` в `androidApp/src/main/res/drawable/`.
- **Что НЕ менялось:** игровой код, `core/`, навигация, карта, рендер, существующие экраны и уже принятые файлы `HudTheme.kt` / `HudPanel.kt` / `HudWidgets.kt` не тронуты. Новых зависимостей нет.
- **Проверки:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 10s`; единственное предупреждение — старое `Condition is always 'true'` в `VoidAlliancesApp.kt:1158`.
- **Что проверить в Android Studio:** превью `HUD компоненты 915x412` — скошенные панели с голубой рамкой и свечением, активная круглая вкладка `СИСТЕМА` крупнее боковых, чипы в углах не перекрываются. На устройстве не смотрел.

## Промпт 1 — базовый слой `ui/hud` по `docs/HUD_DESIGN_GUIDE.md`

- **Статус:** выполнен только Промпт 1. Дальше промпты 2–5 не запускались.
- **Созданные файлы (только три, рядом с существующими экранами `com.voidalliances.app.ui`):**
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudTheme.kt` — пакет `com.voidalliances.app.ui.hud`; `HudColors` (фон `#040913`, панель `#0E2238`/`#07121F` при 85%, акцент `#5BD1FF`, рамки `#2B6F94`, текст `#E6F4FF`/`#8FB3C9`, предупреждение `#FFA726`, тревога `#FF4D4D`, солнце `#FFC46B`), `HudFont` (`FontFamily.SansSerif`), `HudText` (`Value` 16 sp, `Title` 18 sp, `Label` 12 sp / 1.2 sp, `Caption` 10 sp / 1 sp).
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudPanel.kt` — `Modifier.hudPanel(cut, glow, active)` из раздела 4.2: путь со скошенными углами в `drawBehind` (до `clip`), мягкое свечение в 4 прохода, `CutCornerShape`, вертикальный градиент панели и 1 dp градиентная рамка; `active = true` даёт яркий акцентный край.
  - `androidApp/src/main/kotlin/com/voidalliances/app/ui/hud/HudWidgets.kt` — `SpaceBackground`, `PlanetSphere`, `HudIconButton`, `HudChip`, `PlayerCard`, `HudStatusStrip`, `HudFleetCard`, `HudSidePanel`, `HudTabs`, `HudProgressRow`, `HudOverlay` (шесть слотов поверх карты с `safeDrawingPadding`), `ResourceUi` + `ResourceBar`, `HudTab` + `NavDock`, `OrbitBody` + `SystemOrbitView`.
- **Одно осознанное отличие от текста гайда:** в проекте нет зависимости `androidx.compose.material3`, поэтому `Text` из `material3` не использован. Все подписи идут через приватный `HudLabel` на `androidx.compose.foundation.text.BasicText` (тот же подход уже применён в `VisorText`). Новых зависимостей нет.
- **Что НЕ менялось:** игровой код, `core/`, навигация, карта и 3D-рендер, существующие экраны (`VisorStyle.kt` и другие) не тронуты; компоненты `ui/hud` пока ни к чему не подключены; новых обработчиков и функций нет. Имена новых типов с существующими не конфликтуют (пакет `ui.hud` отдельный).
- **Проверки (JDK 17 `1.17.0.21.1+2`, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`):**
  `gradle test` — `BUILD SUCCESSFUL`, проваленных тестов нет; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL in 43s`; единственное предупреждение — старое `Condition is always 'true'` в `VoidAlliancesApp.kt:1158`, к новым файлам не относится.
  Сборки выполнены без `clean` и без `--offline`: в этой среде нет кэша зависимостей, а `clean` с нуля не укладывается в 5-минутный лимит команды. `assembleDebug` не запускался (запрещён `AGENTS.md`).
- **Что проверить на устройстве:** после следующих промптов — скошенные углы, голубая рамка и свечение панелей, читаемость при `fontScale 1.3f`, отсутствие наложений чипов в углах.

## Приёмка `docs/HUD_DESIGN_GUIDE.md` в работу (шаг приёмки, без изменений кода)

- **Статус:** гайд принят как обязательный документ для слоя HUD. Файл перенесён из корня (`HUD_DESIGN_GUIDE (Updated).md`) в `docs/HUD_DESIGN_GUIDE.md`, потому что на этот путь ссылаются промпты раздела 5 и сам гайд в преамбуле. Правка чисто документальная: код, ресурсы, `core/`, навигация и логика не менялись, локальная сборка не запускалась.
- **Изучено полностью:** разделы 1 «Что такое стиль концепта», 2 «Жёсткие правила для агента», 3 «Токены дизайна», 4 «Готовый код» (4.1 `HudTheme.kt`, 4.2 `HudPanel.kt`, 4.3 `HudWidgets.kt`), 5 «Промпты для агента», 6 «Проверка результата», 7 «Отдельные задачи вне гайда», 8 «Что улучшить позже».
- **Зафиксированные ограничения гайда:**
  - только Jetpack Compose (2D) для HUD поверх текущей карты; без 3D, OpenGL, `SurfaceView`, новых библиотек и зависимостей;
  - не менять игровую логику, `core`, модели данных, навигацию, карту, события и корабли; обработчики нажатий, данные и переходы сохраняются как есть;
  - панели, кнопки и чипы — только через `Modifier.hudPanel(...)` и компоненты из `HudWidgets.kt`; «голые» `Box` с чёрным фоном запрещены;
  - иконки — векторные drawable из `res/drawable`, без эмодзи и текстовых символов (исключение — явные текстовые режимы `1x` / `ОТЛ` внутри `content`);
  - новые функции не добавлять, существующие не удалять; один промпт = одна задача;
  - учитывать `safeDrawingPadding` / `displayCutout` в `sensorLandscape`;
  - если нет ресурса — ставить заглушку и писать об этом в отчёте.
- **Токены дизайна (раздел 3):** фон космоса `#040913`; панель `#0E2238` → `#07121F` при 85% прозрачности; акцент `#5BD1FF`; приглушённый акцент `#2B6F94`; текст `#E6F4FF` / `#8FB3C9`; уведомления `#FFA726` / `#FF4D4D`; солнце `#FFC46B`. Срез углов 8–14 dp, кнопка-иконка 40–44 dp, рамка 1 dp, отступы 16×8 dp, активная вкладка нижней навигации 64 dp против 46 dp у остальных. Шрифт — заглавные, `letterSpacing` 1–1.2 sp; пока нет `res/font`, остаётся `FontFamily.SansSerif`.
- **Проверка репозитория перед Промптом 1:**
  - `git status` чистый, ветка `freebuff/64c3ef8b1d67b26d695d96c1` от `main` (`ca3d058`);
  - пакет `androidApp` — `com.voidalliances.app`, существующие UI-экраны лежат в `com.voidalliances.app.ui`; папки `ui/hud` и файлов `HudTheme.kt`, `HudPanel.kt`, `HudWidgets.kt` нет, `Modifier.hudPanel(...)` в проекте отсутствует — конфликтов пакетов и импортов при создании не будет;
  - имён `HudColors`, `HudText`, `HudFont`, `HudOverlay`, `NavDock`, `HudTab`, `ResourceUi`, `OrbitBody`, `HudChip`, `HudTabs` и других типов гайда в коде нет (единственное совпадение — приватная функция превью `PreviewHudTablet1280x800` в `AdaptiveHudScaffold.kt`, не конфликтует);
  - уже есть собственный визорный слой `ui/VisorStyle.kt` (`VisorColors`, `VisorType`, `VisorPanel`, `VisorText` на `BasicText`, `VisorCapsule`, `VisorIcons`); гайд его не отменяет — на Промптах 1–2 новый слой `ui/hud` создаётся рядом и не затрагивает существующие экраны;
  - **важно для Промпта 1:** в `androidApp/build.gradle.kts` нет зависимости `androidx.compose.material3` (есть только `ui`, `foundation`, `animation`, `runtime`). Импорт `androidx.compose.material3.Text` из гайда без новой зависимости не скомпилируется, поэтому `Text` будет взят из `androidx.compose.foundation.text.BasicText` (как уже сделано в `VisorText`). Новых зависимостей не добавляем;
  - **важно для Промпта 2:** в `res/drawable` нет ни одного файла (есть только `drawable-nodpi` с PNG/WEBP), поэтому иконки-заглушки будут созданы как новые векторные drawable;
  - **важно для проверок:** `AGENTS.md` запрещает локальный `assembleDebug` (APK собираются в GitHub Actions), а раздел 2 гайда его требует. Приоритет у `AGENTS.md`: проверки остаются `gradle test` и `gradle -p androidApp compileDebugKotlin`; `--offline` в этой облачной среде недоступен (нет кэша зависимостей), поэтому команды идут с сетью.
- **Готовность:** документ зафиксирован в работе. Следующий шаг — **Промпт 1** (создать `ui/hud/HudTheme.kt`, `HudPanel.kt`, `HudWidgets.kt`), затем остановка и отчёт; следующие промпты — только после отдельного подтверждения.

## Тактические 2D-реплеи боя `[V20-10]` и три хвоста после `4b7e6d1` / `be4cfe6`

- **База:** ветка `feat/tactical-2d-battle-replays` от `origin/main` (`be4cfe6`).
  Менялись только файлы `androidApp/` (`ui/BattleReplayHud.kt`, `ui/VisorStyle.kt`, `ui/VoidAlliancesApp.kt`, `render/StarSystemRenderer.kt`) и этот журнал.
  `core/` не тронут, локальный `assembleDebug` не запускался, `Math.random()` не добавлялся, 3D-боя и кокпитов нет.
- **[V20-10] Вкладка `ОРБИТА` — тактический 2D-радар:** вместо почти пустого поля `HoloTable` рисует `Canvas`-радар в стиле `StarlightVisorPalette` (`#080D16` / `#0B1422`): три концентрических тактических кольца (внешнее — акцент, среднее — пунктир), секторная сетка из 12 спиц по 30°, линия противостояния и центральный маркер.
  Эшелон атакующего стоит слева, эшелон защитника — справа; каждая строка класса получает векторный силуэт: `Носитель` (ромб с палубой и ангарными линиями), `Истребитель` (дельта), `Перехватчик` (узкий дротик с осевой), `Бомбардировщик` (блок с двумя двигателями), `ПВО ОРБИТЫ` (турель с двумя стволами и дугой захвата).
- **[V20-10] Живые полоски сторон:** над радаром четыре реальные шкалы — `ЩИТ` и `КОРПУС` атакующего и защитника. Щит берётся из последнего `ShieldImpact` до текущего `playbackMs` (`remainingShieldRatio`), корпус — из живых единиц `forceBalanceAt`. Значения и подписи чисто русские, без сырых ID.
- **[V20-10] Синхронизация с таймлайном:** трассеры и ракеты строятся по `WeaponFire` в окне 2.2 с (`MISSILE` — пунктир с летящей точкой, остальные — свечение + яркая линия); попадания `ShieldImpact` дают расширяющееся кольцо и гексагон по `hitIntensity`; уничтоженные единицы гаснут по отметкам `UnitDestroyed` (альфа `0.26..1.0` от доли живых) с коралловой вспышкой затухания 700 мс.
  Позиции отрядов детерминированы: полосы берутся из отсортированного списка `squadId` маневров, без случайности.
- **[V20-10] Вкладка `ШТУРМ ПОВЕРХНОСТИ` — скан сектора:** заглушка заменена на 2D-карту поверхности (`Canvas`): сетка 2×2 по реальным `GroundSectorId` из `GroundSectorReport`, зоны высадки слева (пунктирный коридор и три метки), маркеры отрядов `Пехота` / `Мех` / `Осадный танк`, которые идут от высадки к своим секторам по прогрессу реплея, штриховка и пульс штурма в повреждённых секторах.
  Статус сектора: `УЦЕЛЕЛ` — спокойный зелёный `Gas`, `ПОВРЕЖДЁН` — янтарь `Warning`, `РАЗРУШЕН` — коралл `Danger`; статус считается из `GroundSectorStatus` и `damagePercent`. Под картой — легенда из четырёх чипов с реальными постройками и уроном, ниже сохранены карточки секторов и состояние построек.
- **[V20-10] Управление воспроизведением:** добавлена кликабельная шкала фаз с засечками и головкой, часы `м:сс` и счётчик раундов `КОСМ. / НАЗЕМ.`; тап по шкале переводит реплей в точку таймлайна (`onSeek`). Кнопки `▶` / `⏸`, `1×` / `2×` и `К ОТЧЁТУ` сохранены.
- **Инварианты реплея:** вкладка `СВОДКА` по умолчанию открыта при входе в отчёт; у боёв у аномалий вкладка `ШТУРМ ПОВЕРХНОСТИ` по-прежнему скрыта; `WindowInsets.displayCutout`, `dismissTopLayer()` («Назад») и `@Preview` `800x360` при `1.0f` и `1.3f` не менялись.
- **[V20-10] Отмена автодоворота камеры (`StarSystemRenderer.kt`):** `applyDrag` и `applyZoom` сразу сбрасывают `focusAlignUntilMs = 0L`, поэтому 900-мс окно доворота на выбранный флот не спорит с пальцем при перетаскивании и pinch.
- **[V20-10] Опечатка альянса (`VisorStyle.kt`):** в `localizedAllianceName()` `Xylar Vanguard` теперь `Авангард Ксилара` — единообразно с «Улей Ксилар».
- **[V20-10] Чип `ИМПЕРИЯ · N` (`VoidAlliancesApp.kt`):** условие показа в левой колонке изменено с `!overlayOpen` на `!modalOpen`: правая шторка действий больше не прячет чип, он стабильно открывает `EmpireOverviewDialog` и не перекрывается панелью справа.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, `0 FAILED`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL` (JDK 17 `/tmp/tools/jdk-17.0.21.1+2`, Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`).
  `--offline` в этой облачной среде недоступен: локального кеша зависимостей нет, плагин `com.android.application:8.7.3` не разрешается без сети — обе команды выполнены с сетью. `assembleDebug` не запускался.
- **Что проверить на устройстве:** радар `ОРБИТА` на реальном отчёте (силуэты классов, трассеры, затухание), скан `ШТУРМ ПОВЕРХНОСТИ` на захвате колонии, скрытие наземной вкладки у аномалии, тап по шкале фаз, чип `ИМПЕРИЯ · N` при открытой шторке, отсутствие спора камеры с пальцем после выбора флота.

## Проход 2 по видео-тесту `140457.mp4` (S23) — `V26-01`, `V26-02`, `V26-05`, `V26-07`, `V26-08`

- **База:** ветка `fix/pass26-hud-3d-galaxy-polish` от `origin/main` (`4b7e6d1`).
  Менялись только файлы `androidApp/` (`ui/LeftOrbitalArc.kt`, `ui/AdaptiveHudScaffold.kt`, `ui/TopTelemetryBar.kt`, `ui/ActiveOperationsHud.kt`, `ui/MapLayers.kt`, `ui/ActionDrawerPlanet.kt`, `ui/ActionDrawerBuildingSlots.kt`, `ui/AllianceChatModal.kt`, `ui/VisorStyle.kt`, `ui/VoidAlliancesApp.kt`) и этот журнал.
  `core/` не тронут, локальный `assembleDebug` не запускался.
- **[V26-05] Нижний док:** `BottomScaleNavBar` остаётся строго из трёх режимов. Активный режим — крупный выступающий светящийся круг (`32–36 dp`), два других — компактная иконка `16–18 dp` с подписью. Ширина дока `214..302 dp`, поэтому он не растягивается на пол-экрана.
- **[V26-05] Левый низ:** из нижнего ряда `AdaptiveBottomHudBar` убраны чип `ВИЗОР`, чип колонии `ИМЯ · ШТАБ N` и текстовый `ИНФО`. На `ГАЛАКТИКЕ` остаётся только `ДОМ` со стрелкой, на `БАЗЕ` — ключ реестра слотов. Вход в «Империю» переехал в компактный чип `ИМПЕРИЯ · N` в левой колонке HUD. Капсула `ОПЕРАЦИИ · N` получила оранжевую точку (красная — только при налёте) и раскрывается вверх без перекрытия рядом.
- **[V26-05] Правый низ:** скошенная карточка `ФЛОТ` с силуэтом носителя видна на `СИСТЕМЕ` и `ГАЛАКТИКЕ` и скрыта на `БАЗЕ` и при открытой шторке. Дубль иконки флота из верхнего бара удалён.
- **[V26-05] Боковые скобки:** `VisorSideBrackets` рисует только тонкую вертикальную линию (`0.9 dp` + мягкое свечение) с короткими засечками по концам. Жирные `[` `]`, ромб и постоянное свечение убраны; красный/янтарный цвет — только при реальном налёте или важном событии.
- **[V26-05] Верхний бар:** три плавающие капсулы (`#0B1422`, тонкая циановая рамка) сохранены: профиль с подзаголовком экрана, центральная капсула ресурсов с `Σ` вне `БАЗЫ` и `tnum`-значениями, правый ряд скошенных иконок с бейджами. Технический `ЛОГ` в нижнем баре и `ОТЛ` в верхнем показываются только в DEV-сборке (`BuildConfig.ENABLE_DEV_MENU`), диагностика и демо на 300 систем работают как раньше.
- **[V26-05] Панель `БАЗА`:** вкладки переименованы в `СЛОТЫ / ФЛОТ / ИНФО`, под вкладками добавлена компактная строка `ДОБЫЧА +N/ч / СКЛАД MTL GAS CRY`. Строки построек сохраняют прогресс и кнопки `УСКОРИТЬ` / `УЛУЧШИТЬ`.
- **[V26-01] Мультитач Галактики:** `detectTransformGestures` заменён на собственный цикл `awaitEachGesture` + `awaitPointerEventScope`. Зум считается по расстоянию между пальцами и применяется вокруг центроида (`pan' = anchor − (anchor − pan) · k`), шаг масштаба ограничен `0.82..1.22` за событие. При смене числа пальцев (`2 → 1` и `1 → 2`) камера переякоряется без рывка: в этом кадре движение не применяется. Панорамирование осталось в прежних границах `±0.45 W / ±0.30 H`.
- **[V26-02] LOD и подписи:** на дальнем зуме бюджет 18 подписей, на среднем — 38; после бюджета второстепенные имена скрываются, свои/домашние/закладки/выбранные остаются. Коллизия прямоугольников подписей и `clipRect` по безопасному вьюпорту (вне чипов `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` и нижней навигации) работают как раньше.
- **[V26-07] `ПУСТОЙ СЛОТ`:** сетка построек стала `4` в ряд по `24 dp` вместо `3 × 26 dp` — 11 типов дают 3 строки, предпросмотр и кнопка `ПОСТРОИТЬ` видны без лишней прокрутки; отступы предпросмотра уплотнены до `5 dp`.
- **[V26-08] Локализация NPC-альянсов:** добавлен `localizedAllianceName()` в `VisorStyle.kt`: `Vespera Compact → Весперский Пакт`, `Aegis Accord → Согласие Эгиды`, `Xylar Vanguard → Авангард Зилара`, `Varden Veil → Покров Вардена`. Применяется в заголовке чата, списке альянсов для вступления и в дипломатии (`AllianceChatModal.kt`); имена в сиде `core/` не менялись.
- **Блок Б (проход 1) сохранён без регрессий:** вход на `БАЗУ` с гарантированным зумом, скрытие звезды при `baseBlend ≥ 0.85`, коридор `pitch ±25°`, дистанция `3.3 × R`, фокус на флоте, 3 декоративных корабля и центрирование 2D-иконки не переписывались.
- **Проверки:** `gradle -p androidApp compileDebugKotlin` (JDK 17 + Gradle 8.10.2, `ANDROID_HOME=/tmp/sdk`). `--offline` в этой среде недоступен: локального кеша зависимостей нет, плагин `com.android.application:8.7.3` не разрешается без сети — сборка выполнена с сетью. `assembleDebug` не запускался, `Math.random()` не добавлялся.
- **Что проверить на устройстве:** pinch двумя пальцами и отпускание одного пальца на Галактике; чистота подписей в `ДЕМО 300` на дальнем и среднем зуме; нижний ряд без `ВИЗОР` и чипа колонии; активный круг дока; карточка `ФЛОТ` скрыта на `БАЗЕ`; строка `ДОБЫЧА / СКЛАД` и сетка построек `ПУСТОГО СЛОТА` при `1.3×`; русские имена альянсов в чате и дипломатии.

## Проход 1 по видео-тесту `140457.mp4` (S23) — `V26-03`, `V26-04`, `V26-06`, `V26-09`, `V26-10`

- **База:** ветка `fix/planet-base-and-fleet-3d` от `origin/main` (`b3f14ff`).
  Менялись только файлы `androidApp/` (`render/StarSystemRenderer.kt`, `render/Shaders.kt`, `ui/StarSystem3DView.kt`, `ui/MapLayers.kt`, `ui/VoidAlliancesApp.kt`) и этот журнал.
  `core/` не тронут, локальный `assembleDebug` не запускался.
- **[V26-03] Вход на `БАЗУ` из `ИМПЕРИИ` / `ГАЛАКТИКИ`:** `openBaseFor` фиксирует `selectedPlanetId` и `selectedSystemId` цели до смены режима, поэтому система колонии всегда активна.
  `resetToOverview(pendingBasePlanetId)` в `StarSystemRenderer` теперь восстанавливает запрошенный зум: сброс обзора при смене системы больше не «съедает» вход на `БАЗУ` в том же кадре.
  `StarSystem3DView`: эффект базы идёт по `LaunchedEffect(basePlanetId, baseApproachToken)`, новый токен подлёта повторяет запрос даже для той же колонии.
  В `onDrawFrame` добавлена страховка: если `basePlanetId != null`, анимация не идёт и `baseBlend < 0.999`, зум `baseBlend: 0f -> 1f` взводится заново (500 мс, `cubicOut`). Зависание на далёком обзорном кадре исключено.
- **[V26-04] Скрытие звезды на `БАЗЕ`:** `Shaders.STAR_FRAG` получил `uniform float uAlpha`; сфера звезды и аддитивная корона гаснут по `starVisibility = clamp((0.85 - baseBlend) / 0.85)` и при `baseBlend >= 0.85` полностью пропускаются в отрисовке (`alpha = 0f`).
  Терминатор день/ночь планеты остаётся живым: он считается от `uLightDir = normalize(starPos - planetPos)`, а не от модели звезды; пресеты освещения `PlanetLightSettings.emissive` не менялись.
- **[V26-04] Коридор `pitch` на `БАЗЕ`:** границы наклона интерполируются по `baseBlend` от обзорных `[0.15, 1.2]` рад к узкому коридору `[-25°, +25°]` (`BASE_PITCH_LIMIT = 0.4363323f`) в `applyDrag` и в кадровом зажиме.
  Сфера не переворачивается через полюса и не даёт полярных растяжений; вне `PLANET_BASE` обзорный диапазон остался прежним.
- **[V26-04] Масштаб и центрирование на `БАЗЕ`:** `BASE_ORBIT_DISTANCE = 3.3 × PLANET_RENDER_RADIUS`, пределы ручного зума `3.0..4.4 × R`.
  Сфера занимает ~0.72 высоты кадра и стоит в левой области между верхним и нижним HUD; левый, верхний и нижний края не обрезаются.
- **[V26-06] Фокус на флоте в `СИСТЕМЕ`:** `SHIP_FOCUS_ZOOM_DISTANCE` поднят до `6.5 × R` — корабль читается на безопасной дистанции.
  Добавлено окно `FOCUS_ALIGN_MS = 900`: при выборе миссии или гарнизона камера коротко доворачивается по `yaw = atan2(shipX, shipZ)` так, чтобы звезда оказалась за спиной, а не гигантским диском сбоку кадра.
  Наведение идёт на актуальные координаты `pose.pos` корабля/флота (`MissionFocus` / `StationedFleetFocus`), а не на центр звезды.
- **[V26-09] Декоративные корабли гарнизона:** если у планеты нет флагмана `CARRIER`, но в гарнизоне есть корабли, рисуются 3 уменьшенных корабля (`0.48 ×` масштаба носителя) на орбите `1.12 × STATIONED_PATROL_RADIUS`.
  Орбита выше `SAFE_ORBIT_RADIUS`, поэтому сферу планеты они не пересекают. Поза и id кэшируются (`escortPoses`, `escortIdsByPlanet`): новых аллокаций матриц/буферов в `onDrawFrame` нет.
  В 2D-слой эти корабли не публикуются: метка гарнизона остаётся одна, на основном корабле.
- **[V26-10] Центрирование 2D-иконки:** в `MapLayers.kt` иконка флота центрируется на проекции 3D-модели: бокс иконки `24×24 dp` в точке `(x − 12, y − 12)`, гарнизон — фиксированный бокс `64×36 dp` с `Alignment.Center` на `(x − 32, y − 18)`.
  Прежние вертикальные смещения (`posY − 18`, `posY − 14`) убраны; бейдж статуса миссии вынесен в отдельную плашку над иконкой (`y − 34 dp`) и больше не сдвигает саму метку.
- **Проверки:** `gradle test --offline` и `gradle -p androidApp compileDebugKotlin --offline` (JDK 17 + Gradle 8.10.2, `ANDROID_HOME` с `platforms;android-35`).
- **Что проверить на устройстве:** из `ГАЛАКТИКИ` открыть `ИМПЕРИЮ` и выбрать колонию — камера гарантированно летит в её систему и плавно входит на `БАЗУ`; на `БАЗЕ` звезды и короны нет, терминатор дня/ночи виден; вращение не уводит сферу за полюс; края сферы не режутся HUD; фокус на летящем/орбитальном флоте показывает сам корабль, а звезда не закрывает кадр; у планеты без флагмана видны 3 малых корабля охраны; 2D-метка стоит ровно на 3D-корабле.

## Проход 31 — фракционные 3D-эффекты варп-прыжка (`V26-01`)

- **База:** проход 31 — ветка `feat/faction-warp-effects` от `origin/main` (`13661cc`).
  Менялись только файлы `androidApp/` (`render/Shaders.kt`, `render/StarSystemRenderer.kt`) и этот журнал.
  `core/` не тронут, `assembleDebug` локально не запускался.
- **Новый шейдер (`Shaders.kt`):** `WARP_VERT` + `WARP_FRAG`. Вершина берёт `aPos.xy ∈ [-1, 1]` квада и строит смещение по базису `uAxisX / uAxisY` и размерам `uSizeX / uSizeY` — поэтому один и тот же квад служит билбордом камеры, плоскостью колец вокруг оси прыжка и продольным растяжением по курсу.
  Фрагмент выбирает вид по `uKind` (0 `AEGIS`, 1 `VESPERA`, 2 `XYLAR`) и проход по `uMode` (0 карточка колец/разлома, 1 продольный импульс).
- **`AEGIS`:** холодный цианово-белый импульс — яркое продольное ядро и мягкий ореол вдоль вектора полёта, короткий хвост за кормой и тонкое радиальное ударное кольцо с расходящимся радиусом `mix(0.10, 0.82, phase)`.
- **`VESPERA`:** золотисто-янтарные 2–3 концентрических кольца (цикл на постоянном числе шагов в шейдере) в плоскости, перпендикулярной оси прыжка: `rr = mix(0.16, 0.86, fract(phase*0.9 + i/3))`; кольца плавно раскрываются и схлопываются, в центре — мягкое золотое свечение.
- **`XYLAR`:** изумрудно-бирюзовый био-разлом: неровный край `wob = 0.60 + 0.12·sin(5θ+2.2t) + 0.07·sin(9θ−1.7t) + 0.05·sin(17θ+3.7+0.9t)`, пульсирующее ядро, яркая рваная кромка и тонкие биожилы.
- **Чистота краёв:** во всех ветках альфа гасится `smoothstep` по `max(|x|,|y|)` до нуля строго до границы квада (`edge = 1 − smoothstep(0.80, 0.98, box)`), плюс радиальное затухание — квадратных артефактов нет.
  Смешивание аддитивное (`glBlendFunc(SRC_ALPHA, ONE)`), `glDepthMask(false)` при включённом `glDepthTest`, после пула состояние восстанавливается.
- **Триггеры (`StarSystemRenderer.kt`, `updateWarpEffects`):** в реальных 3D-позициях и по курсу `pose.fwd` из `computeMissionPose`.
  Вход в варп — окно `0..700 мс` от `mission.departureTime` (`WARP_ENTER_MS = 700`), эффект уходит в импульс вместе с разгоном корабля.
  Выход — окно `0..690 мс` после `mission.arrivalTime` (`WARP_EXIT_MS = 690`), затухающая вспышка в точке прибытия/возврата домой.
  Палитра — фракция игрока (`AEGIS`/`VESPERA`/`XYLAR`), враждебные и пиратские миссии всегда `XYLAR` (`WARP_KIND_*`).
- **Связь с `baseBlend`:** общий конверт `uAlpha` умножается на `1 − baseBlend`, поэтому на экране `БАЗА` варп-вспышки гаснут вместе с остальными объектами системы.
  Тайминг не зависит от кадров: `phase = (now − startMs) / (endMs − startMs)`, конверт `smoothstep`-подобный (подъём 20% жизни, затем плавный спад).
- **Производительность:** фиксированный пул `Array(WARP_MAX_EFFECTS = 16) { WarpSlot() }` — объекты и `FloatArray` создаются один раз при создании рендерера, в `onDrawFrame` аллокаций матриц/буферов нет.
  Один слот — не более двух вызовов `QUAD` (второй только у `AEGIS`), завершённый эффект сразу освобождает слот и не тратит GPU; взвод эффекта продлевает окно активной отрисовки (`markActive`) на время полёта.
- **Детерминизм:** без `Math.random()` — только игровое время `now`, фаза события и константы шейдера.
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`0 FAILED`).
- **Что проверить на устройстве:** отправка флота/разведки/переброски — на старте видна вспышка у планеты и уход корабля в импульс; прибытие — затухающая вспышка в точке выхода; вид эффекта совпадает с фракцией игрока (`AEGIS` — циановый импульс с кольцом, `VESPERA` — золотые кольца по оси, `XYLAR` — изумрудный разлом); на экране `БАЗА` вспышек системы нет; нет квадратных рамок у краёв эффекта; FPS в обзоре системы не падает.

## Проход 30 (`V25-02..V25-05` из полевого видео-теста `0.1.246-169a210`: равномерная тактическая сетка Галактики с глубоким зумом, безопасный вьюпорт подписей и чипов, счётчик демо на 300 систем, стандарт `MTL / GAS / CRY` и `ШТАБ` в `DEV MENU`). Предыдущий — проход 29 (единый 3D-зум камеры к своей колонии).

## Проход 30 — тактическая сетка Галактики, безопасный вьюпорт подписей и демо-счётчик (`V25-02..V25-05`)

- **База:** проход 30 — ветка `fix/galaxy-grid-zoom-and-hud-clip` от `origin/main` (`123ae44`).
  Менялись только файлы `androidApp/` (`GalaxyMapDemo.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt`, `DevMenuDialog.kt`) и этот журнал; `core/` и сейвы не тронуты.
  Локальный `assembleDebug` не запускался: APK собираются в GitHub Actions.
- **[V25-02] Раскладка Галактики (`GalaxyMapDemo.kt`):** спиральные рукава с перегруженным центром убраны.
  Вместо них — равномерная тактическая сетка `20 × 15` ячеек на 300 систем в духе GoF:A.
  Шаг сетки: `GALAXY_GRID_STEP_X = 4.0`, `GALAXY_GRID_STEP_Y = 3.4`; индекс системы даёт `col = index % 20`, `row = index / 20`.
  Каждая звезда смещается внутри своей ячейки детерминированным джиттером `±27%` шага (`GALAXY_GRID_JITTER_FRACTION`).
  Поэтому соседи по горизонтали и вертикали не могут сблизиться ближе `0.46` шага (≈1.6 усл. ед.), диагональные — ближе ≈2.4 усл. ед.
  Гарантия зазора математическая, без дополнительного прохода релаксации и без `Math.random()`: раскладка повторяется от `seed` при каждом запуске.
  Имена, планеты, альянсы, варп-маяки и пиратские цитадели строятся по той же сетке.
- **[V25-02] Глубокий зум (`MapLayers.kt`):** предел `maxScale` поднят с `2.5` до `9.0` (`GALAXY_MAX_SCALE`, ×3.6).
  Минимум `0.65` вынесен в `GALAXY_MIN_SCALE`; пинч-жест использует обе константы.
  Ограничитель панорамы (`0.45 × ширины` и `0.30 × высоты` на каждый шаг зума) при ×9 даёт доступ ко всем краям карты без пустых полей.
  На ближнем зуме в кадре остаётся ~6–12 систем: две-три колонки и три-четыре ряда сетки с крупным «воздухом» вокруг каждой звезды.
  Тап-радиусы `15 / 22 / 30 dp` и пороги LOD (`0.95` и `1.6`) сохранены, поэтому промахов пальцем на глубоком зуме нет.
- **[V25-03] Чипы слоёв (`MapLayers.kt`):** ряд `[КОСМОС] [АЛЬЯНСЫ] [АКТИВНОСТЬ]` стоит на `GALAXY_CHIPS_TOP_DP = 52dp`.
  Это строго под левой капсулой профиля (`ГАЛАКТИКА · N СИСТЕМ`) с отступом ~11dp даже при `fontScale 1.3f`.
  Чипы не перекрывают профиль, кнопку `ОПЕРАЦИИ · N` в нижнем левом углу и боковые скобки визора в центре краёв.
  Панель поиска/закладок осталась под чипами и больше не накрывает их при открытии.
- **[V25-03] Безопасный вьюпорт (`MapLayers.kt`):** введены `GALAXY_SAFE_TOP_DP = 84`, `GALAXY_SAFE_BOTTOM_DP = 56`, `GALAXY_SAFE_SIDE_DP = 20`.
  Верхняя граница ниже ряда чипов и правых кнопок `ДОМ / поиск / закладки`; нижняя — выше трапеции навигации; боковые — уже скобок визора.
  Подписи систем, теги `@TAG`, подписи `n пл · m анм`, подписи секторов и зон альянсов и подпись `ЦИТ` рисуются только внутри этого прямоугольника.
  Дополнительно они режутся `clipRect`, поэтому плашка и текст не выползают за HUD даже у края экрана.
  Подпись, которая не помещается в вьюпорт или пересекает уже занятую, пропускается; сдвиг вниз ограничен нижней границей.
- **[V25-04] Счётчик демо (`VoidAlliancesApp.kt`, `GalaxyMapDemo.kt`):** добавлен единый `GALAXY_DEMO_SYSTEM_COUNT = 300`.
  При включённом тумблере `ДЕМО 300` капсула профиля показывает `ГАЛАКТИКА · 300 СИСТЕМ`, а не число систем сейва (`· 4 СИСТЕМ`).
  Та же константа используется для сборки демо-состояния и для параметра `demoTotal` строки телеметрии `ДЕМО 300 · FPS · ВИДНО`.
- **[V25-04] Нейминг демо (`GalaxyMapDemo.kt`):** префикс `Криос` заменён на `Ксилар`.
  Устаревших названий вроде `КРИОС РЕЗЕРВ`, `КРИОС ВРАТА` и `КРИОС ПРАЙМ` в демо-галактике больше нет.
- **[V25-05] `DEV MENU` (`DevMenuDialog.kt`):** склад планеты показывает `MTL / GAS / CRY` вместо старых `M / G / C`.
  Строка `ДОБЫЧА` и экспорт баланса в `DEBUG LOG` тоже используют `MTL / GAS / CRY`.
  Все потолки уровней переведены на `ШТАБ`: `ШТАБ 0` в селекторе колонии для налёта, `ШТАБ 10/15/20`, кнопки `ШТАБ ±1`, сообщения статуса.
  Английских `HQ` в окне больше нет; в коде остаются только имена enum `BuildingType.HQ`.
- **Совместимость:** все прежние тапы (системы, цитадели, `ДОМ`, поиск, закладки, чипы слоёв) работают как раньше.
  Визорный HUD (`1e1c169`), единый 3D-зум (`123ae44`), `dismissTopLayer()` и `WindowInsets.displayCutout` через `safeDrawingPadding` сохранены.
  Навигация `ГАЛАКТИКА / СИСТЕМА / БАЗА`, `ОПЕРАЦИИ · N`, правые кнопки и `ФЛОТ` не меняли позиций.
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`0 FAILED`).
  Локальный `assembleDebug` не запускался.
- **Что проверить на устройстве:** равномерность сетки и зазоры между соседними звёздами на дальнем зуме, глубину зума до ×9 и попадание пальцем, положение чипов под капсулой профиля при `1.3×`, отсутствие подписей и `@TAG` под верхним HUD и над нижней навигацией, число `300 СИСТЕМ` в демо-режиме и новые подписи `MTL / GAS / CRY`, `ШТАБ` в `DEV MENU`.

## Проход 29 — единая 3D-сфера колонии и режим камеры `PLANET_BASE` (`V25-01`)

- **База:** проход 29 — ветка `feat/unified-planet-base-zoom` от `origin/main` (`1e1c169`), код в `main` — `df90c6e`; менялись только `androidApp/` и этот журнал, `core/` не тронут.
- **[V25-01] Один `GLSurfaceView` (`VoidAlliancesApp.kt`):** наложение `Planet3DView` поверх `StarSystem3DView` на экране `БАЗА` убрано. Одна персистентная сцена системы работает в обоих режимах (`СИСТЕМА` и `БАЗА`) и получает `basePlanetId`, `basePlanetOverride` и общий буфер проекций слотов `baseProjection`. Переход на `ГАЛАКТИКУ` и обратно GL-контекст не пересоздаёт (ветка `when (scale)` осталась одна).
- **[V25-01] Режим камеры `PLANET_BASE` (`StarSystemRenderer.kt`):** новый метод `setBasePlanet(id)` ведёт `baseBlend: 0f -> 1f` за 500 мс по `cubicOut` и обратно за 320 мс. Камера летит к той же самой 3D-сфере в её мировых координатах `planetPos` на дистанцию `2.6 × PLANET_RENDER_RADIUS` (0.884): `zNear` 0.30 сферу не срезает. Позиции планет в системе статичны, поэтому сфера не уплывает из-под пальца; фокус дополнительно удерживается с частотой слежения 16.
- **[V25-01] Свет звезды:** модель планеты и вектор `normalize(starPos - planetPos)` не подменяются — колония освещена со стороны звезды так же, как в обзоре системы. Ручные пресеты (`PlanetLightSettings`) совместимы: `emissive` применяется к своей планете на `БАЗЕ`.
- **[V25-01] Сдвиг под Split-панель:** центр проекции планеты сдвигается влево (`BASE_SCREEN_SHIFT_NDC = 0.36f`) пропорционально `baseBlend`, поэтому сфера стоит в левой половине и не залезает под правую панель колонии.
- **[V25-01] Жесты на `БАЗЕ`:** `drag` вращает камеру (`yaw`/`pitch`) вокруг `planetPos`, pinch работает в безопасных пределах `0.78..1.60` дистанции (`BASE_ZOOM_MIN/MAX_DISTANCE`). Выход `БАЗА -> СИСТЕМА` по «Назад» или нижней навигации плавно возвращает `baseBlend: 1f -> 0f` и восстанавливает прежнюю обзорную дистанцию без рывка; `beginPullBack` в этом режиме больше не прыгает к планете второй раз.
- **[V25-01] 3D-постройки (`drawFocusedPlanetSurface`):** отрисовка поверхностных площадок, зданий и слота ПВО на якоре `GEOMETRIC_LOCAL_DIR` перенесена из `PlanetRenderer.kt` в `StarSystemRenderer.kt`. Вызывается строго для выбранной планеты при `baseBlend > 0.1f` и использует матрицу той же сферы; свет — реальное направление на звезду. Буферы `surfaceModel`/`surfaceMvp` переиспользуются, аллокаций в кадре не добавлено.
- **[V25-01] 2D-выноски (`publishFocusedPlanetSlots`, `ScreenProjection.kt`, `MapLayers.kt`):** экранные позиции слотов публикуются в `baseProjection` в том же кадре и теми же матрицами, что сфера; маркеры `PlanetBaseScreen` по-прежнему сидят на субпиксельных `graphicsLayer { translationX/Y }`, плавно проявляются (`baseBlend > 0.35f` + `fadeIn`) и открывают `ActionDrawer` по тапу. Скрытая сторона сферы отсекается по нормали (`normalDotView > 0.28`).
- **[V25-01] Затухание «шума» системы:** линии орбит, ось вращения, маркеры аномалий, флоты, варп-индикация и ореол звезды гаснут пропорционально `baseBlend` (`systemDetail`); планеты, кроме выбранной, не рисуются при `baseBlend > 0.7f`. Остаются чистая сфера, звёздный фон и мягкий свет системы.
- **Совместимость:** `dismissTopLayer()` («Назад»), все существующие тапы, вырез фронтальной камеры (`safeDrawingPadding`) и адаптивный FPS (60 на переходе, 30 в покое через `AdaptiveRenderLoop`) сохранены. `Planet3DView.kt` и `PlanetRenderer.kt` больше не вызываются из приложения — вызовов-конфликтов нет; файлы оставлены как справка по прежней сцене базы.
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`0 FAILED`). Локальный `assembleDebug` не запускался.
- **Что проверить на устройстве:** отсутствие двойной планеты на `БАЗЕ`, гладкость подлёта/отлёта, положение сферы под панелью, точность выносок слотов при вращении и `pinch`.

## Проход 28 — визорный HUD: плавающие капсулы, док и боковые скобки (`V25`)

- **База:** проход 28 — ветка `feat/visor-hud-redesign` от `origin/main` (`0b9de56`); менялись только файлы `androidApp/`, `core/` не тронут.
- **[V25-01] Единая геометрия (`VisorStyle.kt`):** добавлены `VisorCapsuleShape` (скосы 45° со всех четырёх углов) и `VisorTrapezoidShape` (верхние скосы глубже нижних). Все капсулы рисуются одной подложкой `#0B1422` при ~85% альфы (`VISOR_CAPSULE_ALPHA`) с тонкой циановой обводкой и мягким верхним/угловым акцентом.
- **[V25-02] Примитивы (`VisorStyle.kt`):** новые `VisorCapsule` и `VisorCapsuleBox` — кликабельная капсула поверх `VisorPressSurface` (сжатие `0.96f`, light haptic, контрастный `Disabled`). `VisorPressableBox`, `VisorChip` и `VisorBadgeIconButton` получили параметр контура (`shape`), поэтому визорная геометрия доступна без копирования кода.
- **[V25-03] Верхний HUD (`TopTelemetryBar.kt`):** сплошная полоса заменена тремя независимыми плавающими капсулами. Слева — капсула профиля (`ИМЯ · Фракция`, эмблема фракции и мелкий подзаголовок экрана); по центру — жёстко центрированная трапециевидная капсула склада (`Σ` вне `БАЗЫ`, `MTL / GAS / CRY / VC` с `tnum`); справа — ряд скошенных иконок-кнопок с прежними бейджами (контракты, технологии, журнал, альянс, скорость, косметика, настройки, DEV).
- **[V25-04] Прозрачный центр (`TopTelemetryBar.kt`):** у контейнера больше нет фона, обводки и `clip`, поэтому промежутки между капсулами пустые и не перехватывают жесты камеры. Выбор тира (`LONG/SHORT/DENSE`) остался измеряемым через `SubcomposeLayout`.
- **[V25-05] Подзаголовок экрана (`VoidAlliancesApp.kt`):** строка `ГАЛАКТИКА · N СИСТЕМ` / `СИСТЕМА · <имя>` / `БАЗА · <колония>` больше не висит отдельным чипом в левой колонке — она передаётся в капсулу профиля (`screenLabel`).
- **[V25-06] Док навигации (`LeftOrbitalArc.kt`):** `BottomScaleNavBar` — плавающая трапециевидная док-панель. Три равных слота с фиксированными позициями и подписями; активный режим выделен крупным светящимся кругом за иконкой и нижней засечкой. Кнопки не сдвигаются и не обрезаются при `fontScale = 1.3f`.
- **[V25-07] Нижний HUD (`AdaptiveHudScaffold.kt`):** слева снизу — компактные капсульные чипы (`ВИЗОР`, колония, `ДОМ` только на Галактике, `ИНФО`, иконка 2D-реестра слотов на БАЗЕ); справа снизу — угловой виджет `ФЛОТ` с силуэтом носителя (`VisorFleetWidget`), скрытый на `БАЗЕ`, при открытом `ActionDrawer` и на Split-экране колонии; кнопка `ЛОГ` переведена на капсулу.
- **[V25-08] ОПЕРАЦИИ (`ActiveOperationsHud.kt`, `VoidAlliancesApp.kt`):** чип `ОПЕРАЦИИ · N` переехал в нижний левый угол (новый параметр `anchorBottom`), раскрытый список рендерится ВЫШЕ чипа и не уходит за край экрана. Кнопки ускорения и отзыва флота работают как раньше.
- **[V25-09] Боковые скобки (`VisorStyle.kt`):** `VisorSideBrackets` — тонкие вертикальные светящиеся скобки по центру левого и правого краёв. Рисунок полностью на `Canvas`, без `clickable` и `pointerInput`, поэтому мёртвых зон нет и системный «Назад» не конфликтует. Состояние: циан в норме, янтарная подсветка левой скобки при входящем налёте, красная — при непрочитанном налёте.
- **[V25-10] Безопасные отступы:** HUD по-прежнему живёт внутри `safeDrawingPadding()` (`AdaptiveHudScaffold`), поэтому капсулы не залезают под фронтальную камеру с учётом `WindowInsets.displayCutout`; 3D-космос и карта Галактики остаются во весь экран.
- **[V25-11] Превью:** добавлены/обновлены `@Preview` для `800×360` при `fontScale = 1.0f` и `1.3f`: `Visor HUD 800x360 (1.0x/1.3x)` в `AdaptiveHudScaffold.kt` и `Visor Top HUD 800x360 (1.0x/1.3x)` в `TopTelemetryBar.kt`.
- **Проверки:** `gradle test --offline` — 381 тест, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`0 FAILED`). Локальный `assembleDebug` не запускался.
- **Что проверить на устройстве:** отсутствие мёртвых зон по краям экрана, попадание капсул в вырез камеры, читаемость дока при `1.3×` и скрытие виджета `ФЛОТ` при открытой шторке.

## Проход 27 — карта, DEV-демо и хвосты полевого теста (`V24`)

- **База:** проход 27 — `169a210` в `main` (ветка `fix/pass2-galaxy-demo-and-ui`).

- **[V24-09] Туманности карты (`MapLayers.kt`):** градиент пятна получил явные `colorStops` — `0.0f` 16 % альфы, `0.30f` 5 %, `0.72f` и `1.0f` прозрачно, — а окружность рисуется на 25 % шире градиента. Альфа уходит в `0f` строго до границы рисования, поэтому прямоугольных и квадратных кромок у туманностей больше нет.
- **[V24-03] Чипы слоёв (`MapLayers.kt`):** ряд `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ` опущен с `44 dp` до `78 dp` и стоит строго ниже шапки `ГАЛАКТИКА`, без наезда на заголовок.
- **[V24-20] DEV-демо на 300 систем (`DevMenuDialog.kt`, `MapLayers.kt`, `VoidAlliancesApp.kt`):** в DEV-меню появился тумблер `Демо Галактики · 300 систем`. Он подставляет `demoGalaxyGameState(300)` только на экране `ГАЛАКТИКА` и только в памяти: сейв игрока не читается на запись и не меняется, выключение сразу возвращает обычную галактику. В углу карты идёт строка `ДЕМО 300 · FPS N · ВИДНО K/300` (FPS считается по `withFrameNanos`, видимые системы — по текущей камере). Вход внутрь демо-системы заблокирован коротким тостом «Демо-режим: вход в систему отключён».
- **[V24-04] Кнопки базы (`VoidAlliancesApp.kt`, `FleetTroopScreen.kt`):** `ПЕРЕБРОСКА ФЛОТА` и `ТРАНСПОРТ` во вкладке `ФЛОТ` больше не открывают карточку с целью, равной самой базе (из-за этого отправка блокировалась и тап ни к чему не вёл). Теперь они открывают окно `ФЛОТ` на нужной вкладке (`ПЕРЕМЕСТИТЬ` / `ТРАНСПОРТ`) через новый параметр `initialFleetTab`. Без флагмана на орбите или без свободного транспорта кнопка стоит в явном `disabled`-состоянии и под ней написан причина.
- **[V24-05] Шаг 6 пролога (`core`, `Pass27MissionFlowTest`):** `launchFleetLocked` поднимает `hasDispatchedFleet` для `DEPLOY` так же, как для остальных типов; новый тест проверяет флаг и закрытие шага `expedition_sent` после `DEPLOY` на свою колонию.
- **[V24-19] ФОРСАЖ по фазам миссии (`LocalAuthoritativeServer.kt`, тест в `core`):** `collectMission` теперь работает по текущей фазе: `IN_TRANSIT` — прилёт и орбитальная процедура, `ARRIVED` — только орбитальная фаза с расчётом результата и трофеев, `RETURNING` — завершение обратного рейса. Возврат всегда планируется минимум на 1 с вперёд (`scheduleReturn`), поэтому телепорта флота домой нет. Тест `boost on mission orbit finishes procedure and returns fleet home by timer` проверяет `RETURNING` и что домашняя планета не получила корабли сразу.
- **[V24-17] Сплэш (`VoidAlliancesApp.kt`):** к боковой виньетке добавлена радиальная, поэтому поля и углы `splash_key_art` на `20:9` растворяются в `#080D16` без обрезанных краёв.
- **[V24-10] ОПЕРАЦИИ (`ActiveOperationsHud.kt`):** строка таймера получила `weight(1f)`, `maxLines = 1` и `TextOverflow.Ellipsis`, кнопки справа в неужимаемой ширине — время больше не вылетает за карточку на длинных маршрутах.
- **[V24-12] КОНТРАКТЫ (`ContractsScreen.kt`, `core/contracts`):** полоса чипов колоний-складов клипуется и прокручивается отдельно, остатки склада ограничены `150 dp` и одной строкой с `…`. Название связного в журнале событий переведено: `Связной · Пакт Весперы` (`NpcBroker.displayNameRu`).
- **[V24-14] Бейдж миссии (`MapLayers.kt`):** плашка `ПЕРЕБ · 00:28` сдвинута по верхней дуге вправо (`markerX + 10 dp`, `markerY − 30 dp`) и больше не накрывает подпись планеты и маркер флота.
- **[V24-06] Фракции (`Faction.displayNameRu`, `CommanderProfile.kt`, `ActionDrawerObjects.kt`):** `Faction` получил русский `displayNameRu`; карточка аномалии пишет `ОХРАНА (Улей Ксилар)`, профиль — `Союз Эгиды` / `Пакт Весперы` / `Улей Ксилар` вместо английских форм.
- **[V24-13] Журнал налётов (`LocalAuthoritativeServer.kt`):** запись о налёте использует `MTL / GAS / CRY` вместо `M / G / C`.
- **Проверки:** `gradle test` — 381 тест, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Локальный `assembleDebug` не запускался.
- **Границы:** менялись `androidApp/`, точные фиксы в `core/` (`LocalAuthoritativeServer.kt`, `Faction.kt`, `CommanderProfile.kt`, `Contracts.kt`), новый тест `Pass27MissionFlowTest.kt` и этот журнал; `Math.random()` не добавлялся, `.chunks` не создавались, публичные контракты сервера не менялись, новые поля `@Serializable` не появились.
- **Не проверено:** вид карты, сплэша, бейджа миссии и кнопок базы на S23 — устройства и эмулятора в VM нет. Туманности, телеметрия демо, раскладка `ОПЕРАЦИЙ` и шапки `КОНТРАКТОВ` требуют взгляда на живом экране.
- **База:** проход 26 — `00716a9` в `main`; предыдущий — `eeab195`; CI — GitHub Actions `Build & Sign APK`.
- **Замечание окружения:** в этой VM не было JDK/Gradle/Android SDK, поэтому тулчейн поставлен во временный `/tmp/tools` (JDK 17, Gradle 8.9, platform 35, build-tools 35). В репозиторий он не попал. Проверки пройдены именно этими версиями.
- **Проверки:** JDK 17, Gradle 8.9 и Android SDK 35 в VM; `gradle test --offline` и `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0.
- **Границы:** менялись только `androidApp/` и этот журнал; `core/` не тронут; `Math.random()` не добавлялся; `.chunks` не создавались; `assembleDebug` локально не запускался.

## Проход 26 — стабильность 3D-сцены, FPS и ввод (`V24`)

- **[V24-01] Бесшовный переход `СИСТЕМА <-> БАЗА` (`VoidAlliancesApp.kt`, `StarSystem3DView.kt`):** экраны `SYSTEM` и `BASE` собраны в одну ветку `when (scale)`. Живой `StarSystem3DView` больше не уничтожается: на `БАЗЕ` он остаётся под сферой планеты, пока `PlanetRenderer` не отрисует первый реальный кадр (`onFirstFrameRendered` → `onFirstFrame` → `base3dReady`). До этого момента кадр системы виден под сферой, после — сцена замирает. Пустого кадра и скачка фона на стыке экранов больше нет.
- **[V24-01] Постоянная GL-сцена (`StarSystem3DView.kt`, `StarSystemRenderer.kt`):** `scene`, `renderer` и его текстуры создаются один раз на экран. Смена системы больше не пересоздаёт GL-контекст и кэш текстур: `renderer.projection` и `renderer.playerFaction` обновляются в `SideEffect`, камера сбрасывается через `resetToOverview()`. Раньше смена системы/возврат с модалки могла оставить сцену без отрисованных программ.
- **[V24-01] Корректный `release()` (`StarSystem3DView.kt`, `Planet3DView.kt`):** эффект жизненного цикла ключуется по `glView`, а рендерер освобождается через `view.rendererRef`. Раньше `DisposableEffect(renderer, glView)` при смене view мог освободить **новый** рендерер через старый view — GL-программы удалялись, и сцена пропадала.
- **[V24-11] Возврат отрисовки после модалки:** снятие `renderPaused` помечает камеру активной (`markActive()`) и сразу запускает цикл; `ON_RESUME` перерисовывает сохранённый буфер. «Назад» внутри модалок больше не уводит приложение в фон.
- **[V24-02] FPS карты системы (`StarSystemRenderer.kt`):** горячий путь `onDrawFrame` больше не создаёт `FloatArray`/`IntArray` на кадр — матрицы, буферы вьюпорта, позиции планет и позы флотов переиспользуются. Убраны повторные `filter` аномалий (они же сдвигали индексы проекции), каталог текстур планеты кэшируется по `id` и подписи биома/владельца.
- **[V24-02] Шлейфы двигателей (`drawEngines`):** позиции сопел считаются один раз в общий буфер, сначала рисуются все билборды дюз одним проходом `GLOW`, затем шлейфы `BEAM`. Раньше на каждое сопло приходилось три переключения программы и свежие массивы.
- **[V24-02] Рекомпозиция HUD (`ScreenProjection.kt`):** у проекции появился счётчик `revision`; `rememberProjectionFrame` публикует новый массив только после нового кадра GL, а не на каждый display-frame. HUD карты системы перерисовывается на 30 кадрах/с в спокойном режиме вместо 60.
- **[V24-07] Мёртвые зоны касания (`StarSystem3DView.kt`, `MapLayers.kt`):** контейнер подписи планеты (160 dp) больше не перехватывает жесты — тап ловит только сама плашка. Добавлен хит-тест диска планеты: тап по сфере с комфортным запасом `14 dp` вокруг экранного радиуса выбирает планету, остальное — фон или перетаскивание камеры.
- **[V24-08] Системная кнопка «Назад» (`VoidAlliancesApp.kt`):** вместо трёх конкурирующих `BackHandler` — одна лестница `dismissTopLayer()`: выход из подтверждения → верхняя модалка (реплей, отчёт, профиль, настройки, косметика, альянс, контракты, технологии, флот, лог, журнал, офлайн-сводка, пролог, слоты, империя, переименование, dev-меню) → шторка/фокус → `БАЗА` → `СИСТЕМА` → подтверждение выхода на корне `ГАЛАКТИКА`. Приложение завершает только кнопка `ВЫЙТИ`.
- **[V24-18] Вырез фронтальной камеры (`values-v28/themes.xml`, `MainActivity.kt`):** тема API 28+ ставит `windowLayoutInDisplayCutoutMode = shortEdges`, активность уже включает edge-to-edge и `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`. HUD отступает от выреза через `safeDrawingPadding()` и `WindowInsets.displayCutout`, а 3D-космос и фон карты тянутся от края до края.
- **[V24-15] Синхронизация 2D-метки флота (`MapLayers.kt`):** метка миссии ставится строго по проекции 3D-корабля из текущего кадра. Прежняя перестановка на отдельную «орбитальную дугу» вокруг планеты давала рассинхрон угла и радиуса с моделью.
- **[V24-16] Носитель в гарнизоне (`StarSystemRenderer.kt`, `MapLayers.kt`, `StarSystem3DView.kt`):** флагман живёт в `flagshipLoads`, а не в `stationedFleet`. Планеты с флагманом-носителем теперь входят в список патрульных, `stationedCombatantFor` приоритетно выбирает `CombatantType.CARRIER`, а иконка флота на карте показывает носитель.
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`COMPILE_EXIT=0`).
- **Границы:** менялись только `androidApp/` и этот журнал; `core/` не тронут, `Math.random()` не добавлялся, `.chunks` не создавались, `assembleDebug` локально не запускался.
- **Не проверено:** вид, плавность и поведение на S23 — эмулятора и устройства в VM нет. Переход `СИСТЕМА ↔ БАЗА` с двумя живыми `GLSurfaceView`, хит-тест планет и вырез камеры нужно подтвердить на устройстве.

## Проход 25 — демо-галактика на 300 систем и плотность подписей (`GALAXY-DEMO`)

- **[GALAXY-DEMO] Демо-состояние 300 систем (`GalaxyMapDemo.kt`):** `demoGalaxyGameState(systemCount = 300, seed, nowMs)` строит три спиральных рукава с детерминированным разбросом (`Random(seed)`, без `Math.random()`), 13 своих колоний с `HQ`, две фракции соперников, два альянса (`AGIS`, `XYLR`), варп-маяки и две раскрытые пиратские цитадели. Имена и координаты не меняются между запусками, поэтому кадр карты повторяем.
- **[GALAXY-DEMO] Превью на большой галактике (`GalaxyMapDemo.kt`):** два `@Preview` `800x360` — `fontScale 1.0` и `1.3` — открывают `GalaxyMapLayer` на этом состоянии, так что плотность подписей, отсечение и LOD видно без ручной сборки мира.
- **[GALAXY-DEMO] Порядок подписей (`MapLayers.kt`):** системы сортируются один раз в `labelOrder` (выбранная → дом → свои → закладки → остальные), поэтому в плотном кластере свои имена ставятся первыми, а не теряются из-за случайного соседа.
- **[GALAXY-DEMO] Пересечения и края экрана (`drawLabel`):** каждая подпись (включая вторую строку `@TAG` и `N пл`) попадает в общий список `placedLabels`; свои и домовые подписи при занятом месте сдвигаются вниз до 4 попыток, остальные пропускаются. Прямоугольник держится в границах `4 dp` по бокам и между `52 dp` сверху и `44 dp` снизу от HUD, поэтому текст не обрезается и не уезжает под чипы.
- **[GALAXY-DEMO] Секторы и зоны альянсов (`GalaxyBackdropLabel`):** подписи фона больше не рисуются поверх имён — они ставятся последними и только на свободное место. Отступ второй строки считается от измеренной высоты имени, поэтому при `fontScale 1.3` строки не слипаются.
- **[GALAXY-DEMO] Бюджет дальнего зума (`MapLayers.kt`):** на `FAR` остаются только свои, дом, выбранная и закладные системы, не больше 18 подписей, — экран на 300 системах остаётся спокойным.
- **Проверка плотности:** геометрическая симуляция раскладки на 300 системах, `800x360`: `FAR` — 14 подписей при `1.0` и 13 при `1.3`, `MID` — 67 и 52; пересечений `0`, выходов за экран `0` (ширины текста оценочные, реальные метрики в превью не измерялись).
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL`.
- **Границы:** менялись только `androidApp/src/main/kotlin/com/voidalliances/app/ui/{MapLayers.kt, GalaxyMapDemo.kt}` и этот журнал; `core/` не тронут, `assembleDebug` локально не запускался. Вид карты на устройстве не проверен: эмулятора в VM нет.

## Проход 24 — карта большой галактики: LOD, навигация и слои (`GALAXY-LOD`)

- **[GALAXY-LOD] Многослойный параллакс-фон (`MapLayers.kt`):** глубокий градиент `BgDeep`, 12 туманностей по секторам (по одной на клетку сетки `4×3`) и 7 свободных пятен, плюс 300 звёзд пыли в трёх слоях глубины. Каждый слой сдвигается от `panOffset` со своим коэффициентом параллакса и слегка масштабируется с зумом, поэтому карта «дышит» при перетаскивании. Туманности — дешёвые радиальные градиенты, у каждой проверка `isOnScreen` до рисования; в `remember(bounds)` лежит только геометрия, на кадр не создаётся ни одного объекта.
- **[GALAXY-LOD] Спектральные звёзды (`drawSpectralStar`):** класс `O/B/A/F/G/K/M` плюс особые `ПУЛЬСАР`, `ДВОЙНАЯ`, `ЧЁРНАЯ ДЫРА` выбирается детерминированно от `worldSeed` и `system.id` (без `Math.random()`). Цвет ядра и ореола, размер, корона, лучи пульсара, второе ядро двойной и аккреционное кольцо чёрной дыры различают типы систем с первого взгляда. Ореол — два полупрозрачных круга, а не градиент на каждую звезду.
- **[GALAXY-LOD] Умный LOD:** `FAR` (`zoom < 0.95`) — компактные цветные точки, без сетки, гиперлиний и маяков; подписи только у своих колоний, дома, выбранной и закладных систем, плюс названия секторов, зоны влияния альянсов и цитадели. `MID` (`0.95..1.6`) — короны, все читаемые подписи и теги альянсов (`@TAG`), маркеры варп-маяков, гиперлинии и варп-коридоры. `NEAR` (`> 1.6`) — крупные звёзды, подписи `11 sp` и строка `N пл · M анм`; радиус тапа растёт `15 → 22 → 30 dp` для комфортного тапа на телефоне.
- **[GALAXY-LOD] Отсечение и замена оверлеев (`MapLayers.kt`):** все звёзды, линии, маркеры и подписи проходят проверку `Offset.isOnScreen` (viewport culling) до отрисовки. Подписи систем больше не 300 отдельных `Box`-композаблов: текст рисуется в единственном `Canvas` через `rememberTextMeasurer(cacheSize = 1200)` и `drawText`; измеряются только видимые системы, а пересекающиеся плашки отбрасываются (`placedLabels`), чтобы на 100–300+ системах не было каши и лишних рекомпозиций. Тап по всей карте обрабатывается одним `pointerInput` (система или цитадель по ближайшей точке).
- **[GALAXY-LOD] Навигация:** кнопка `ДОМ` центрирует камеру на домашней системе и повторными нажатиями перебирает свои колонии (`homeSystemIdOf` + колонии игрока). Если дом ушёл за экран, у края появляется компактный компас-стрелка с дистанцией до дома в `св.г`; тап возвращает камеру к дому. Панель навигации даёт поиск по имени системы и по координатам (`12.4, -8.1` → ближайшие системы), закладки (звёздочка в строке результата, маркер-ромб на карте, вкладка `ЗАКЛАДКИ`) и центрирование на выбранной системе.
- **[GALAXY-LOD] Слои карты:** компактные `VisorChip` `КОСМОС` (туманности, пыль, сектора), `АЛЬЯНСЫ` (зоны влияния и теги) и `АКТИВНОСТЬ` (цитадели, варп-маяки, варп-коридоры флотов). Панель, кнопки и компас собраны только из примитивов `VisorStyle.kt` в палитре `StarlightVisorPalette`; без разноцветных самодельных кнопок.
- **[GALAXY-LOD] Иконки и превью (`VisorIcons.kt`, `MapLayers.kt`):** добавлены `Home`, `Search`, `Star`; для `GalaxyMapLayer` добавлены `@Preview` `800x360` и `800x360 (1.3×)` на демо-состоянии (10 систем, столица, колония, соперник).
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`COMPILE_EXIT=0`).
- **Границы:** менялись только `androidApp/src/main/kotlin/com/voidalliances/app/ui/{MapLayers.kt, VisorIcons.kt}` и этот журнал; `core/` не тронут, `assembleDebug` локально не запускался. Вид и плавность на устройстве (S23) не проверены.

## Проход 23 — переход в управление планетой и дочистка OTA (`V23`)

- **[V23-01] Тап по своей колонии больше не застревает в инспекторе (`VoidAlliancesApp.kt`):** в режиме СИСТЕМА тап по своей планете сразу вызывает `openBaseFor()` — камера `620 мс` летит к планете (`PlanetFocus`, `cubicOut`/экспоненциальное сглаживание), затем открывается Split-экран БАЗЫ со слотами построек и панелью колонии. Боковая инфо-карточка (шторка `PlanetActionContent`) для своей планеты из системы больше не открывается.
- **[V23-01] Двухступенчатый подлёт без «второго зума» (`PlanetRenderer.kt`, `Planet3DView.kt`):** на БАЗЕ сфера продолжает подлёт от дистанции `6.8` (такой же видимый размер, как у планеты в фокусе системы) к `4.2`, но короче — `BASE_APPROACH_MS = 420 мс`; панель выезжает через `300 мс`. Итог — непрерывное приближение без остановки на стыке экранов.
- **[V23-01] Выход обратно в систему (`StarSystemRenderer.kt`, `StarSystem3DView.kt`):** `beginPullBack(planetId)` снимает фокус, ставит камеру у планеты (первый кадр наводится на неё, а не на звезду) и уводит её к `OVERVIEW_DISTANCE`; панель уезжает за `240 мс`.
- **[V23-01] Отмена и повторный вход:** тап по космосу и уход с экрана сбрасывают `approachPlanetId`, поэтому незавершённый подлёт не оставляет камеру навсегда в фокусе; защита после `delay` не даёт панели выехать при уже начавшемся отлёте; системная кнопка «Назад» на БАЗЕ возвращает в систему плавным отлётом, а не спрашивает выход; жесты и ручной зум по-прежнему прерывают анимацию.
- **[V23-03] Старт подлёта на первом кадре (`PlanetRenderer.kt`, `Planet3DView.kt`):** раньше рендерер создавался с дистанцией `4.2`, а подлёт включался только из `LaunchedEffect` — первый кадр мог показать сферу уже на конечной дистанции и дать рывок. Теперь длительность приходит в конструктор параметром `approachDurationMs`, и `init` сразу вызывает `beginApproach()`, поэтому первый же кадр рисуется с `6.8`. Повторный тап по-прежнему перезапускает подлёт через `approachToken`.
- **[V23-02] Проверка обновлений (`OtaUpdater.kt`):** бюджет `9 с`, connect/read `6 с`, две попытки с паузой `900 мс` (повтор только на сети/DNS/таймауте — холодный старт S23 больше не даёт глухую ошибку связи); проверка идёт по двум адресам (`releases/download/latest/...` и `releases/latest/download/...`), кэш отключён; `HTTP 404` сообщается как «файла нет в релизе latest»; при любой ошибке в статус пишется причина и точный URL (`<причина> · <url>`); `CancellationException` пробрасывается, состояние не зависает в `ПРОВЕРКА`.
- **[V23-02] Сплэш (`VoidAlliancesApp.kt`):** через `2.6 с` тап по фону открывает игру даже во время долгой проверки — она продолжается в фоне.
- **[V23-02] Метаданные сборки (`build-apk.yml`):** новый шаг `Verify build metadata` падает, если в APK не `versionCode = run_number` и не `versionName = 0.1.<run>-<sha7>`; fallback `0.1.0-local`/`local` больше не может уехать в релиз незамеченным.
- **Проверки:** `gradle test --offline --rerun-tasks` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL` (`COMPILE_EXIT=0`).
- **Границы:** менялись только `androidApp/`, `.github/workflows/build-apk.yml` и этот журнал; `core/` не тронут; `assembleDebug` локально не запускался. Вид на устройстве (S23) не проверен.

## Проход 22 — 3D-зум и точечная полировка по итогам S23 (`V20`)

- **[V20-07] Плавный подлёт камеры (`VoidAlliancesApp.kt`, `PlanetRenderer.kt`, `StarSystem3DView.kt`):** переход СИСТЕМА → БАЗА больше не прыжок экрана. Из системы камера 620 мс летит к выбранной планете (`approachPlanetId` → `PlanetFocus`), затем на хвосте подлёта открывается Split-экран, где сфера продолжает приближение от дистанции `6.8` к `4.2` по `cubicOut` (`PlanetRenderer.beginApproach`). Правая панель выезжает через `300 мс` (`graphicsLayer.translationX`), маркеры слотов проявляются `fadeIn` в том же окне.
- **[V20-07] Обратный отлёт и терморежим:** `returnToSystem`/навигация «СИСТЕМА» гасят маркеры, уводят панель вправо за `240 мс` и только потом меняют режим, а `StarSystemRenderer.beginPullBack()` плавно поднимает камеру от планеты к обзору звезды (`OVERVIEW_DISTANCE`). На время перехода цикл отрисовки держит 60 FPS (`PlanetRenderer.isAnimating()` + `settling` в `StarSystemRenderer`), после — спокойные 30 FPS. Переход прерываем: ручной зум и нажатие «Назад» работают сразу.
- **[V20-08] Субпиксельные маркеры слотов (`MapLayers.kt`):** `Modifier.offset { IntOffset(roundToInt()) }` заменён на `Modifier.graphicsLayer { translationX/translationY }` с `Float`-координатами проекции. Округление до целых пикселей на каждом кадре убрано — маркеры сидят на сфере без микрорывка. Проекция слотов по-прежнему считается в одном кадре с матрицей вращения (`PlanetRenderer`, `modelMatrix` → `projection.publish` → `commit`).
- **[V20-09] Свечение двигателей (`StarSystemRenderer.kt`, `Shaders.kt`):** `uEmissiveBoost` 1.15 → 1.65, тление дюз в полёте ярче (0.95 → 1.25, размер 1.2 → 1.45), корпус получил надбавку `uGlow`/`uEmissive`. Шлейф двухслойный: плотное ядро (2.1 корпуса) и широкий ионный хвост (3.2) в цвете плазмы фракции. В `BEAM_FRAG` усилено радиальное затухание (`edge`/`core`/`halo`) и продольное `along` (`smoothstep`) — квадратные артефакты у кормы не возвращаются; в `SHIP_FRAG` к карте emissive добавлен мягкий ореол.
- **[V20-10] Реплей (`BattleReplayHud.kt`):** вкладка `СВОДКА` открывается по умолчанию вместо почти пустого чёрного поля `ОРБИТА`; fallback смены вкладки тоже ведёт в `СВОДКА`.
- **[V20-11] Карта системы и смена панели (`VoidAlliancesApp.kt`, `StarSystemRenderer.kt`):** сдвиг камеры при фокусе уменьшен (`FOCUS_SCREEN_SHIFT_NDC` 0.40 → 0.34, корабль 0.36 → 0.32), заголовок левого чипа ограничен одной строкой и `150 dp` — звезда при открытой карточке чужой планеты больше не уходит под чипы `ОБЗОР СИСТЕМЫ / ПРОЛОГ`. Под GL-поверхностью базы и системы добавлена звёздная подложка `StarfieldBackdrop`, поэтому смена панели не даёт кадра пустого чёрного фона.
- **Проверки:** `gradle test --offline` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin --offline` — `BUILD SUCCESSFUL`.

## Проход 21 — сквозной аудит APK-OTA (`V21`)

- **Симптом:** после выхода новой сборки игра подтягивала только ассеты (`ota-pack.zip`), APK не обновлялся, качать приходилось вручную.
- **[21-1] Сеть в главном потоке (`OtaUpdater.kt`, корневая причина):** `check()` запускался из `rememberCoroutineScope()` на `Dispatchers.Main`, а `fetchManifest()` читал сокет в том же потоке. Android бросал `NetworkOnMainThreadException`, `runCatching` превращал его в `null` → показывалось «Нет сети», и полный APK-апдейт не предлагался никогда. Теперь и проверка, и загрузка идут через `withContext(Dispatchers.IO)`; `CancellationException` пробрасывается, реальная причина сохраняется в `detail`.
- **[21-2] `versionCode`/`versionName` (`androidApp/build.gradle.kts`, `build-apk.yml`):** `versionCode = GITHUB_RUN_NUMBER` (fallback `VERSION_CODE`, затем `1` для локальной сборки) — только растёт. `versionName = 0.1.<run>-<sha7>` в CI и `0.1.0-local` локально, поэтому смена версии видна на сплэше и в Настройках. Шаг `Build release APK` теперь получает `GIT_SHA` — раньше `BuildConfig.GIT_SHA` в CI всегда был `local`, и сравнение по коммиту было невозможно.
- **[21-3] Единый URL (`build.gradle.kts`, `OtaUpdater.kt`, `build-apk.yml`):** все OTA-ссылки привязаны к тегу rolling release: `https://github.com/Rilard-T/Void-Alliances/releases/download/latest/{version.json,ota-manifest.json,void-alliances-starlight.apk}`. Раньше клиент читал `releases/latest/download/version.json`, а `apkUrl` в `version.json` вёл на `releases/download/latest/...` — расхождение убрано.
- **[21-4] `publish-ota` берёт APK текущей джобы (`build-apk.yml`):** подписанный APK и вывод `aapt2 dump badging` загружаются артефактами (`void-alliances-starlight`, `apk-version-info`) и скачиваются в `publish-ota`. `versionCode`/`versionName` в `version.json` читаются из самого APK, `versionCode` сверяется с `github.run_number`, а `sha256`/`size` считаются по этому же файлу — старый APK из release в метаданные попасть больше не может. Джоба запускается только при `needs.build.outputs.signed == 'true'`, поэтому debug-подписанный fallback не публикует `version.json`.
- **[21-5] Рекурсивные редиректы и таймауты (`OtaUpdater.kt`):** `openFollowingRedirects` вручную проходит до 5 хопов (GitHub отдаёт 302 на `objects.githubusercontent.com`) и сообщает `HTTP <код>` или «HTTP <код> без Location». Бюджет проверки — 5 с, connect/read — 4 с (было 2.8/2.5/2.5). Ошибки размечены: таймаут, DNS, `version.json не разобран`, пустой `apkUrl`, нет `sha256`, несовпадение размера и `SHA-256` (с первыми 12 символами обоих хэшей).
- **[21-6] Сравнение версий (`OtaUpdater.kt`):** обновление предлагается при `remote.versionCode > BuildConfig.VERSION_CODE` **или** при равном `versionCode` и другом `commit` (перезапуск CI сохраняет `run_number`, но меняет SHA). При равенстве обеих величин в `detail` пишется точная причина: `Совпадение версии: versionCode N = N · commit abc1234 = abc1234`.
- **[21-7] Настройки и сплэш (`TopTelemetryBar.kt`, `VoidAlliancesApp.kt`):** блок `ОБНОВЛЕНИЕ ИГРЫ` показывает строку `УСТАНОВЛЕНО: <versionName> (<versionCode>) · <sha7>` и статус с причиной (3 строки). На сплэше вместо «НЕТ СЕТИ» — `ОБНОВЛЕНИЕ НЕ ПРОВЕРЕНО` плюс причина, при `NONE` — `ВЕРСИЯ АКТУАЛЬНА · <versionName>`.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, `FAILED` — 0; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`.
- **Границы:** только `androidApp/`, `.github/workflows/` и этот журнал; `core/`, 3D-рендер и `.agents/skills/` не менялись, локальный `assembleDebug` не запускался.

## Проход 20 — фиксы полевого теста S23 (`V20`)

- **[20-1] Сплэш и OTA-строка (`VoidAlliancesApp.kt`):** `splash_key_art` теперь на `ContentScale.Fit` (лого `VOID ALLIANCES · STARLIGHT` виден целиком на 20:9) на фоне `#080D16` с мягкой горизонтальной виньеткой по бокам. Нижняя строка `OtaSplashStatusBar` видна с первого кадра: `IDLE` показывается как `ПРОВЕРКА ОБНОВЛЕНИЙ…`, затем `ВЕРСИЯ АКТУАЛЬНА` / `ДОСТУПНА ВЕРСИЯ X.Y` / прогресс / `ОБНОВЛЕНИЕ ЗАГРУЖЕНО` / `НЕТ СЕТИ · ВЕРСИЯ АКТУАЛЬНА`; строка стоит над `navigationBars`.
- **[20-2] Ручная проверка OTA (`TopTelemetryBar.kt`):** в `SettingsDialog` добавлен блок `ОБНОВЛЕНИЕ ИГРЫ` — кнопка `ПРОВЕРИТЬ ОБНОВЛЕНИЕ ИГРЫ` (перезапуск `OtaUpdater.checkForUpdates`), строка статуса и кнопки `ОБНОВИТЬ` / `УСТАНОВИТЬ` для фаз `AVAILABLE` / `DOWNLOADED`.
- **[20-3] Шаг 6 пролога (`PrologueTracker.kt`, `PlayerProfile.kt`, `LocalAuthoritativeServer.kt`):** в `PlayerProfile` добавлен `hasDispatchedFleet: Boolean = false` (безопасный `@Serializable`-дефолт). Сервер ставит флаг при отправке флота (миссия и штурм цитадели). Условие шага: флот в полёте **ИЛИ** флаг прошлого вылета, поэтому шаг не откатывается после возврата на базу. `PrologueTrackerTest.expeditionStepStaysDoneAfterFleetReturns` проверяет это.
- **[20-4] Один вход в сводку «Империя» (`TopTelemetryBar.kt`, `VoidAlliancesApp.kt`):** второй вход убран правильно — капсула склада в верхнем баре больше не кликабельна (убран `onResourcesClick`, капсула снова пассивный индикатор `MTL`/`GAS`/`CRY`/`VC` с рамкой `Hairline`). Единственный вход в `EmpireOverviewDialog` — чип колонии с иконкой `HudEmpire` в нижнем HUD. `FactionTag` (значок фракции) возвращён в плашку профиля: это не отдельный вход, он внутри той же зоны тапа «аватар + ник», что и переход в профиль.
- **[20-5] Кнопка `ВЫЙТИ` (`VisorStyle.kt`, `VoidAlliancesApp.kt`):** у `VisorPrimaryButton` появился параметр `labelColor`; в диалоге выхода задан контрастный тёмный текст `#080D16` на циановой заливке.
- **[20-6] Подписи планет на карте системы (`MapLayers.kt`):** контейнер подписи расширен с `108.dp` до `160.dp` (смещение `posX - 80.dp`), имя `shortLabel(..., 18)` без прежнего сжатия; шаг проверки пересечения подписей — `158.dp`.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, 0 `FAILED`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`.

## Проход 19 — OTA полного APK и нижняя строка на сплэше (`V19`)

- **Почему раньше качались только ассеты:** `OtaAssets`/`OtaDownloader` работали только с `ota-manifest.json` и файлами `textures/`, `bridges/`, `content/`; `versionCode` установленного APK ни с чем не сравнивался, а `publish-ota` публиковал лишь манифест и `ota-pack.zip`. Новый код игры доставить было нечем.
- **[19-1] Метаданные версии (`publish-ota`):** джоба скачивает подписанный APK из rolling release (`gh release download latest --pattern void-alliances-starlight.apk`), считает его `sha256`/`size` и пишет `ota/version.json` (`versionCode` = `github.run_number`, `versionName` из `androidApp/build.gradle.kts`, `commit`, `apkUrl`, `sha256`, `size`). `version.json` публикуется в тот же release вместе с `ota-manifest.json` и `ota-pack.zip`. Ассет-OTA остаётся быстрым hot-patch, но при смене `versionCode` приоритет — полный APK.
- **[19-2] Клиент (`OtaUpdater.kt`):** сравнивает `BuildConfig.VERSION_CODE` с `versionCode` из `version.json` (URL — `BuildConfig.OTA_VERSION_URL`, дефолт `releases/latest/download/version.json`). Проверка ограничена жёстким бюджетом 2.8 с (connect/read 2.5 с), поэтому офлайн-старт не тормозит. При новой версии APK стримится в `filesDir/ota_update/`, прогресс считается по реальным байтам, затем проверяется размер и `SHA-256` (`core/ota/Sha256`).
- **[19-3] Установка:** `Intent.ACTION_VIEW` + `FileProvider.getUriForFile(..., "<package>.fileprovider")`, MIME `application/vnd.android.package-archive`, `FLAG_GRANT_READ_URI_PERMISSION`. Если установка из этого источника ещё не разрешена, открывается `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` и готовый APK сохраняется для повторного тапа.
- **[19-4] `AndroidManifest.xml` / `file_paths.xml`:** добавлены `REQUEST_INSTALL_PACKAGES`, `<provider androidx.core.content.FileProvider>` с authority `${applicationId}.fileprovider` и `res/xml/file_paths.xml` (`files-path ota_update/`).
- **[19-5] UI сплэша (`VoidAlliancesApp.kt`):** отдельное модальное окно `OtaLoadingOverlay.kt` удалено. `KeyArtSplashOverlay` показывает нижнюю строку на градиенте `Scrim → BgDeep` с `navigationBarsPadding()` и палитрой `VisorStyle`: `ПРОВЕРКА ОБНОВЛЕНИЙ…` с неопределённым циановым индикатором, `ДОСТУПНА ВЕРСИЯ X.Y` + `ОБНОВИТЬ`/`ПОЗЖЕ`, `ЗАГРУЗКА ОБНОВЛЕНИЯ · N%` + тонкий прогресс и `СКРЫТЬ`, `ОБНОВЛЕНИЕ ЗАГРУЖЕНО` + `УСТАНОВИТЬ`. При `NONE`/`ERROR` сплэш гаснет через 1.6 с или по тапу; во время выбора и загрузки тап по фону заблокирован.
- **Проверки:** `gradle test` — `BUILD SUCCESSFUL`, 0 `FAILED`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`; ручная проверка изменённых `.kt`/`.xml`/манифеста (импорты, `FileProvider`, `BuildConfig`, баланс скобок).
- **Границы:** только `androidApp/`, `.github/workflows/` и этот журнал; игровая логика `core/` не менялась.

## Проход 18 — фикс CI и ассеты приложения (`V18`)

- **Этап:** 18 — устранение ошибки `:compileReleaseKotlin` в `PrologueDialog.kt` и подключение иконки приложения и сплэш-экрана. База — `de333c6`, коммит — `43f668a`, ветка `feat/fix-ci-and-app-assets`.
- **[18-1] Компиляция `PrologueDialog.kt`:** `PrologueStepCard` принимает `onClaim: () -> Unit`, а вызов передавал лямбду с параметром `stepId` (`Argument type mismatch` на строке 114 CI). Теперь лямбда без параметров вызывает `onClaim(item.step.id)`.
- **[18-2] `VisorText` (`VisorStyle.kt`):** добавлен параметр `overflow: TextOverflow = TextOverflow.Ellipsis` и прокинут в `BasicText`. После 17c `VisorText` вызывался с `overflow = ...` в `PrologueDialog`, `TechScreen`, `ContractsScreen`, `ActionDrawerPlanet` и `ActionDrawerBuildingSlots`, но параметра не имел — это была скрытая вторая ошибка компиляции.
- **[18-3] Иконка:** `ic_launcher_source.webp` (512×512) подключён как adaptive icon — `mipmap-anydpi-v26/ic_launcher.xml` и `ic_launcher_round.xml` (фон `#080D16`, `foreground` с `@drawable/ic_launcher_source` внутри `<inset>` 13%). Legacy-набор `ic_launcher.webp` / `ic_launcher_round.webp` нарезан через Pillow в `mipmap-mdpi…xxxhdpi` (48/72/96/144/192 px; круглая версия — с круглой маской). В `AndroidManifest.xml` добавлены `android:icon` и `android:roundIcon`.
- **[18-4] Системный сплэш без белой вспышки:** новый `values/themes.xml` — `Theme.VoidAlliances` (parent `@android:style/Theme.Black.NoTitleBar.Fullscreen`) с `android:windowBackground = @color/void_bg_deep` (`#080D16`); `values-v31/themes.xml` добавляет `android:windowSplashScreenBackground`. Манифест ссылается на новую тему.
- **[18-5] Игровой сплэш (`VoidAlliancesApp.kt`):** `KeyArtSplashOverlay` — `Image(painterResource(R.drawable.splash_key_art), ContentScale.Crop)` на фоне `#080D16`, `zIndex(90f)` поверх HUD; держится 1.6 с, затем `AnimatedVisibility(fadeOut(tween(450)))`, тап пропускает сразу.
- **[18-6] Имена ресурсов:** оба файла из `de333c6` лежали с префиксом U+200B (ZERO WIDTH SPACE) перед именем, что делает имя ресурса невалидным; переименованы в `ic_launcher_source.webp` и `splash_key_art.webp`.
- **Тесты:** без изменений логики `core/`; новых тестов нет.
- **Границы:** только `androidApp/` — `core/`, протокол, 3D-рендер и `.agents/skills/` не изменялись.
- **Проверки:** в VM нет JDK/Gradle/Android SDK, поэтому `verify.sh` не запускался; выполнена ручная проверка импортов, баланса скобок/пар и XML-парсинга изменённых файлов. Компиляция ожидает CI (`Build & Sign APK`).

## Проход 17c — чистота HUD и типографика (`V17c`)

- **Этап:** 17c — удаление технического визуального шума из HUD и модальных панелей. База — `2576521`, коммиты — `d64a20f` + `7899659`, ветка `feat/pass-17c-hud-cleanup`.
- **[17c-1] Координаты:** из верхней панели убрана плашка `XY` / `GX/GY` (`VisorCoordsPill` больше не вызывается в `VoidAlliancesApp.kt`), вместе с ней удалены `galaxyCoordsText` / `systemCoordsText` и `onViewportCoordsChange`-обновление. Сырые координаты остались только в `DevMenuDialog`.
- **[17c-2] Разделители и ID:** декоративные `//` в UI-строках заменены на `·` (`ГАЛАКТИКА · N СИСТЕМ`, `СИСТЕМА · <имя>`, `БАЗА · <имя>`, `ВЕРФЬ · ПРОИЗВОДСТВО КОРАБЛЕЙ`, `КАЗАРМЫ · НАЙМ ДЕСАНТА`, `ОРБИТАЛЬНАЯ ОБОРОНА · ТУРЕЛИ`, `ШТУРМ ПОВЕРХНОСТИ · НЕТ ДАННЫХ`, подзаголовок профиля, `VisorToast`). Технические префиксы `ERR` → `ОШИБКА`. Из шапки слота убран номер `#slotId`, из карточек налётов и миссий убраны fallback-подстановки сырых `planetId` (теперь `ПЛАНЕТА`).
- **[17c-3] Регистр:** добавлен хелпер `sentenceCase(...)` в `VisorStyle.kt`; описания построек (`BuildingEffects.describe`), описания технологий, условия и детали контрактов, описания шагов пролога и длинные подсказки (`Флот и десант`, карточка чужой планеты, косметика) переведены в регистр предложений. Короткие кнопки, чипы, вкладки и заголовки секций остались в `UPPERCASE`.
- **[17c-4] Вёрстка:** длинным русским строкам добавлены `maxLines` и `TextOverflow.Ellipsis` (описания построек, технологии, пролог, косметика, заголовок слота), чтобы при `800×360` и `fontScale 1.3f` они не рвали высоту панелей.
- **Проверки:** JDK/Gradle в VM нет — ручная проверка баланса скобок по всем изменённым файлам (расхождений нет), сборка ожидает CI.

## Проход T5 — опциональный 7-шаговый пролог-трекер

- **Этап:** T5 — минимальный пролог на 7 шагов с наградами. База — `2576521`, ветка `feat/t5-prologue-tracker`.
- **[T5-1] Правила (`core`):** в `BalanceConfig.kt` добавлен `PrologueRules` (7 шагов с `id`, заголовком, описанием и наградой `MTL`/`GAS`/`CRY`; финальный шаг даёт ещё `+3 VC`) и поле `balanceConfig.prologue`. Новый `core/tutorial/PrologueTracker.kt` детерминированно вычисляет выполнение шагов из `GameState` (шахта ур. ≥ 2, Верфь, Казарма + 5 десанта, кораблей больше стартовых 8, исследование, флот в миссии, ШТАБ ур. ≥ 2 или выполненный контракт) — старые сейвы получают прогресс автоматически.
- **[T5-2] Профиль и команды:** `PlayerProfile.claimedPrologueSteps: Set<String> = emptySet()` и `prologueDismissed: Boolean = false` (безопасные дефолты). `GameApiService.claimPrologueReward(stepId)`, протокол `ClaimPrologueRewardCommand` / `DismissPrologueCommand`, `LocalServerTransport` и `LocalGameServer` делегируют вызов; `LocalAuthoritativeServer.claimPrologueReward` проверяет выполнение и запрет повтора, начисляет ресурсы на столичную (или первую) колонию и VC в профиль. `dismissPrologue` теперь также выставляет `profile.prologueDismissed`.
- **[T5-3] UI (`androidApp`):** крупная строка-подсказка пролога заменена компактным чипом `ПРОЛОГ · N/7` (`VisorChip`) с яркой точкой при наличии готовой награды; чип скрыт при `prologueDismissed` или после сбора всех 7 наград. Новый `PrologueDialog.kt` (`zIndex(40f)`, `VisorPanelShell`, `BackHandler`, `@Preview` `800x360` при `1.0f` и `1.3f`) с именем связного фракции, `VisorProgressBar`, прокручиваемым списком шагов, `ЗАБРАТЬ` (`VisorPrimaryButton`), `VisorToast` и `СКРЫТЬ ПРОЛОГ` (`VisorSecondaryButton`). Никаких блокировок UI, стрелок и затемнения.
- **Тесты:** новый `core/tutorial/PrologueTrackerTest.kt` — прогресс из состояния, начисление наград, запрет повторного и невыполненного сбора, скрытие пролога, дефолты старого сейва.
- **Границы:** репутация NPC и боевые контракты не менялись; `Math.random()` не добавлялся; публичные контракты `ServerTransport` / `GameServer` / `LocalAuthoritativeServer` не разорваны; `.chunks` не создавались.
- **Проверки:** в этой VM нет JDK/Gradle/Android SDK, поэтому `verify.sh` не запускался; выполнена ручная проверка импортов, дефолтов `@Serializable`, реализаций `GameApiService`/`GameServer` и баланса скобок. Компиляция ожидает CI (`Build & Sign APK`).

## Проход T4+T6 — диагностика тестеров и флаг DEV-меню

- **Этап:** T4 (диагностика) + T6 (флаг DEV-меню) + 5 точечных фиксов по видео-тесту APK `923e878`. База — `7503824`, ветка `feat/t4-t6-test-fixes`.
- **[T6] Флаг:** `androidApp/build.gradle.kts` — `buildConfigField("boolean", "ENABLE_DEV_MENU", ...)`, дефолт `true`, отключение через `-PenableDevMenu=false`; `buildConfig = true` уже включён. Кнопка `ОТЛ` в `TopTelemetryBar` и `DevMenuDialog` в `VoidAlliancesApp` доступны только при `BuildConfig.ENABLE_DEV_MENU`.
- **[T4] Версия и диагностика (`TopTelemetryBar.kt` / `SettingsDialog`):** в `BuildConfig` добавлены `GIT_SHA` и `BUILD_RUN` (из env, дефолт `local`); внизу окна — строка `СБОРКА <VERSION_NAME> (<VERSION_CODE>) · <sha> · RUN <run>`. Блок `ДИАГНОСТИКА`: `СКОПИРОВАТЬ ЛОГ` (`DebugLog/DevLog` → `ClipboardManager`), `ЭКСПОРТ СЕЙВА` (`CreateDocument`) и `ИМПОРТ СЕЙВА` (`OpenDocument`) с проверкой JSON (`player`/`planets`) перед перезаписью `void_alliances_save.json`, затем `Activity.recreate()` для чтения сейва новым сервером; статус — `VisorToast`.
- **[FIX] `ФЛОТ`:** в свёрнутой шапке карточки флагмана — кнопка `ПЕРЕБРОСИТЬ` при наличии другой колонии и исправном носителе; использует существующий `onRelocateFlagship` и раскрывает выбор цели.
- **[FIX] `СИСТЕМА` — варп-маяк:** кликабельный `VisorChip` `ВАРП-МАЯК · АКТИВЕН / ПОВРЕЖДЁН N%` в левом нижнем углу карты; тап открывает карточку колонии системы.
- **[FIX] `ОРБИТА` — читаемость `HOLO-TABLE`:** высота холста 118→156 dp, силуэты 5→8 dp, крупнее ромб носителя, трассеры 2 dp с свечением, добавлены расширяющиеся кольца щитовых попаданий.
- **[FIX] `СИСТЕМА` — подписи планет:** порог коллизии 78→106 dp и 18→22 dp, сдвиг 18 dp до 8 попыток; на дальнем зуме второстепенные подписи скрываются (свои колонии остаются).
- **[FIX] `КОНТРАКТЫ`:** остатки склада в шапке — `maxLines = 2` вместо обрезки `…` при `fontScale 1.3f`.
- **Границы:** `core`, `LocalAuthoritativeServer.kt`, Split-экран 17a и адаптивный рендер T1 не тронуты; новые контролы — только `Visor*`-примитивы; `assembleDebug` не запускался.
- **Проверки:** в этой VM нет JDK/Gradle/Android SDK, поэтому `verify.sh` не запускался; выполнена ручная проверка импортов, `BuildConfig`-полей, видимости и баланса скобок всех изменённых файлов. Компиляция ожидает CI (`Build & Sign APK`).

## Проход T3 — разбиение `ActionDrawer.kt` (`T3`)

- **Этап:** T3 — структурное разбиение монолита `ActionDrawer.kt` (~3455 строк) перед проходом 17a. База — `c24921d`, ветка `refactor/t3-split-action-drawer`; коммиты — `ab40232` (хотфикс T1) и `820f1a2` (разбиение) в `main`.
- **[T3a] Файлы:** один файл разнесён на 6 смысловых модулей в том же пакете `com.voidalliances.app.ui`: `ActionDrawer.kt` (305), `ActionDrawerBuildingSlots.kt` (887), `ActionDrawerPlanet.kt` (1351), `ActionDrawerFleet.kt` (635), `ActionDrawerObjects.kt` (585), `ActionDrawerComponents.kt` (112).
- **[T3b] Видимость:** `CargoStepperRow`, `FleetShipSelectorRow` и `shipStatReadouts` переведены из `private` в `internal` — их используют соседние файлы пакета. Публичные сигнатуры, вызываемые из `VoidAlliancesApp.kt` и других экранов, не менялись; все три `@Preview` (пустой слот, верфь, `ИНФО`) сохранены в `ActionDrawer.kt`.
- **Границы:** поведение, UI и логика не менялись — текст функций перенесён без правок (проверено сравнением строк: единственные отличия — три `private` → `internal`). `core/`, рендер и сейвы не тронуты; `assembleDebug` не запускался.
- **Проверки:** в этой VM нет JDK/Gradle/Android SDK, поэтому `verify.sh` не запускался; проверка ручная — перенос строк без потерь, баланс скобок в каждом файле, единый блок импортов, `internal`-видимость кросс-файловых хелперов. Компиляция ожидает CI (`Build & Sign APK`).

## Проход 17a — Split-экран БАЗЫ (`17a`)

- **Этап:** 17a — единый Split-экран планеты на `БАЗА` и устранение дубля кнопок логистики. База — `c2dac49`, ветка `feat/pass-17a-planet-split`.
- **[17a-1] Split-экран (`VoidAlliancesApp.kt`):** на `БАЗА` открытая 3D-сфера (`Planet3DView` + `PlanetBaseScreen`) занимает левые `44%` ширины (`BASE_SPLIT_3D_FRACTION`) и продолжает вращаться пальцем; справа — закреплённая тактическая панель `PlanetBaseSplitPanel` (`ActionDrawerPlanet.kt`) шириной `56%` с теми же безопасными отступами, что и шторка (`top 52 dp`, `bottom 38 dp`), поэтому нижняя 3-кнопочная навигация и верхний HUD не перекрываются.
- **[17a-2] Панель колонии:** шапка (имя, биом/орбита/ШТАБ, бейдж целостности) + `VisorTabStrip` из трёх вкладок. `ПОСТРОЙКИ` — единый список слотов (`BaseSlotRow`: иконка, русское название или `ПУСТОЙ СЛОТ`, уровень, шкала стройки, бейдж целостности `< 100%`), тап открывает `SlotActionContent` прямо в панели с кнопкой `← СЛОТЫ`; тап по 3D-выноске слева тоже открывает слот. `ФЛОТ` — `StationedFleetFocusContent` (состав, десант, переименование, апгрейд/ремонт), список транспортов `CARGO` и две разные кнопки `ПЕРЕБРОСКА ФЛОТА` / `ТРАНСПОРТ`. `ИНФО` — экономика, ПВО, варп-маяк, сканер, ремонт и повтор боя через `PlanetActionContent`.
- **[17a-3] Дубль логистики:** из карточки колонии `PlanetActionContent` удалены кнопки `ПЕРЕБРОСКА / ГРУЗ` и `ДОСТАВИТЬ ГРУЗ`; обе отправки теперь только во вкладке `ФЛОТ` и открывают карточку своей колонии на нужной вкладке (`initialTabIndex` в `RemotePlanetActionContent`: `0` переброска, `1` транспорт). Чужая/нейтральная планета сохранила табы `ШТУРМ` / `РАЗВЕДКА` / `ТРАНСПОРТ` без изменений.
- **[17a-4] Дровер и `@Preview`:** на `БАЗЕ` слот и ИНФО больше не открывают правую шторку (`drawerOpen` исключает `BASE` для слота и инфо-карточки) — 3D-сфера слева не закрывается. Добавлен `@Preview` `Base Split 800x360` при `1.0x` и `1.3x` шрифте.
- **Границы:** `core/`, `CHANGELOG.md`, `LocalAuthoritativeServer.kt` и рендер-шейдеры не тронуты; нижняя навигация и регистр HUD не менялись (это 17b/17c); `assembleDebug` не запускался.
- **Проверки:** в этой VM нет JDK/Gradle/Android SDK, поэтому `verify.sh` не запускался; выполнена ручная проверка импортов, `internal`-видимости и баланса скобок (`VoidAlliancesApp.kt`, `ActionDrawerPlanet.kt`). Компиляция ожидает CI (`Build & Sign APK`).

## Хотфикс T1 — `compileReleaseKotlin` (`T1-fix`)

- **Симптом:** красная сборка CI: `'public' property exposes its 'internal' type 'AdaptiveRenderLoop'` в `Planet3DView.kt:152` и `StarSystem3DView.kt:179`.
- **Правка:** свойство `loop` переведено из `public` в `internal` в обоих файлах; снаружи классов оно не используется (проверено поиском по репозиторию). Поведение рендера не менялось.

## Проход T1 — адаптивный 3D-рендер (`T1`)

- **Этап:** T1 — устранение нагрева (Galaxy S23) и чёрного кадра при возврате в `СИСТЕМА`. База — `923e878`, ветка `fix/t1-adaptive-render`.
- **[T1a] Управляемый цикл:** `StarSystem3DView.kt` и `Planet3DView.kt` переведены на `RENDERMODE_WHEN_DIRTY`; кадры перерисовывает `AdaptiveRenderLoop` (`Choreographer` + `requestRender()`). Жест/переход камеры — 60 FPS + хвост `1.2 с` (`StarSystemRenderer.markActive`), спокойный обзор — 30 FPS.
- **[T1b] Настройка:** `PlanetLightSettings.renderProfile` в `va_settings`: «ПЛАВНЫЙ» (60/30) и «ЭКОНОМ» (30/20) — `VisorChip` в `SettingsDialog` (`TopTelemetryBar.kt`).
- **[T1c] Пауза `0 FPS`:** при открытой модалке (`modalOpen`) тик останавливается, `GLSurfaceView` и EGL-контекст не пересоздаются; при выходе из паузы и возврате на `СИСТЕМА`/`БАЗА` сразу вызывается `requestRender()`. `ГАЛАКТИКА` рендерится без 3D-вью, поэтому 3D-сцена там не тикает.
- **Границы:** `core/`, `LocalAuthoritativeServer.kt`, `ActionDrawer.kt`, `MapLayers.kt` не тронуты; `Math.random()` не добавлен; `assembleDebug` не запускался.

## Проход 16 — варп-маяки и пиратские цитадели (`V16-01`)

- **Этап:** Проход 16 (`V16-01`). База — `6900d64`, ветка разработки `tmp/pass16-warp-beacons-citadels`.
- **[V16-01a] Модель маяков:** новый `core/model/WarpBeacons.kt` — `@Serializable WarpBeaconState` (`systemId`, `ownerId`, `integrity = 100`, `active = true`, `builtAtMs = 0L`). В `GameState` добавлены `warpBeacons: Map<String, WarpBeaconState>`, `pirateCitadels: List<PirateCitadel>`, `deepScanCooldowns: Map<String, Long>`, `clearedCitadelIds: Set<String>` — все с безопасными дефолтами; поля стоят до `balanceConfig`, поэтому старые JSON-сейвы и тест совместимости читаются как раньше.
- **[V16-01a] Лимит и цена:** в `BalanceConfig` добавлен `WarpBeaconRules`: `1` маяк на систему (`maxPerSystem`), требование `ШТАБ >= 4`, стоимость `12 000 MTL / 8 000 GAS / 2 400 CRY` со склада выбранной колонии, коэффициент времени `0.62` (−38%), порог работоспособности `integrity > 50`, урон налёта `35`, ремонт `+50` за `35%` базовой цены.
- **[V16-01b] Логика:** новый `core/fleet/WarpBeacons.kt` (`WarpBeaconOps`): постройка, ремонт, повреждение и `travelTimeFactor`. Ускорение работает **строго при рабочих маяках в обеих системах** — отправления и назначения; внутри одной системы и при одном или повреждённом маяке множитель `1.0`. Это не мгновенные врата.
- **[V16-01b] Сервер:** `LocalAuthoritativeServer` подключает множитель в `launchFleetLocked` (межсистемный старт) и в `travelSecondsBetween` (обратный рейс), повреждает маяк системы при прорыве обороны налётом (ручным и автоматическим). API `buildWarpBeacon(planetId)` / `repairWarpBeacon(planetId)` добавлен в `GameApiService` (безопасные no-op дефолты), `LocalServerTransport` и сервер.
- **[V16-01c] Модель цитаделей:** новый `core/model/PirateCitadels.kt` — `@Serializable PirateCitadel` (`id`, `name`, `gx`, `gy`, `powerTier`, `discoveredByPlayer = false`, `expiresAtMs`, `cleared = false`, трофеи `rewardMetal` / `rewardGas` / `rewardCrystal` / `rewardVc`, `bonusFlagshipXp`) и `asBattlePlanet(guardFleet)` для `CombatEngine`.
- **[V16-01d] Спавн и разведка:** новый `core/raid/PirateCitadels.kt` (`PirateCitadelOps`): детерминированный спавн от `worldSeed` и номера временного окна (`spawnWindowMs = 6 ч`), `2–3` живые цели (`minActive` / `maxActive`), время жизни `6–12 ч`, точки сдвигаются из систем в межзвёздье. `scanDeepSpace(planetId)` требует построенный Сканер (`requiredScannerLevel = 1`), уважает кулдаун `180 с` и раскрывает ближайшую скрытую цитадель. Зачищенные id попадают в `clearedCitadelIds` и больше не спавнятся. Правила — `BalanceConfig.PirateCitadelRules`.
- **[V16-01e] Штурм:** `attackPirateCitadel(originPlanetId, citadelId, ships, troops)` добавляет миссию `ATTACK` с новым полем `FleetMission.targetCitadelId` (дефолт `null`). Прибытие считает тот же детерминированный `CombatEngine` (`BattleOperationKind.PIRATE_RAID`), охрана — от `powerTier`. Победа выдаёт трофеи на планету-источник, немного `VC` и повышенный опыт флагмана; поражение уводит носитель аварийным варпом, цитадель остаётся.
- **[V16-01f] UI:** в карточке `ИНФО` колонии — блок «ВАРП-МАЯК СИСТЕМЫ» (статус «НЕ ПОСТРОЕН / АКТИВЕН −38% / ПОВРЕЖДЁН N%», кнопка постройки с ценой `MTL/GAS/CRY` или ремонта). В карточке Сканера — кнопка «СКАНИРОВАТЬ МЕЖЗВЁЗДЬЕ» с таймером кулдауна и счётчиком раскрытых целей. На карте `ГАЛАКТИКА` — ромб-индикатор маяка рядом с системой и кликабельные маркеры раскрытых цитаделей с таймером исчезновения; тап открывает `CitadelActionContent` с кнопкой «ШТУРМОВАТЬ ЦИТАДЕЛЬ». Всё на `VisorStyle` / `VisorIcons`, тексты на русском, размеры под `800×360`.
- **Тесты:** новый `Pass16BeaconsCitadelsTest` (9 тестов) — постройка с ценой и требованием ШТАБА, лимит `1` на систему, ремонт, повреждение маяка, ускорение только при двух рабочих маяках (юнит и реальный `launchFleet`), детерминированный спавн и лимит `2–3`, раскрытие Сканером с кулдауном, успешный штурм с лутом, `VC` и XP флагмана.
- **Проверки:** `gradle test --offline` — 370 тестов, 0 падений; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `assembleDebug` не запускался. Кэш плагинов в этой VM был пуст: сделан один прогрев без `--offline`, затем оба шага повторены строго оффлайн.
- **Границы:** 3D-рендер (`StarSystemRenderer`, `PlanetRenderer`, `ObjMesh`, `Shaders`), `TopTelemetryBar.kt` и `.agents/skills/` не тронуты; `Math.random()` не добавлен; ресурсы только `MTL / GAS / CRY / VC`.

## Проход 15 — авто-маршруты грузовых транспортов (`V15-01`)

- **Этап:** Проход 15 (`V15-01`). База — `78c6f05`, ветка разработки `tmp/pass15-cargo-auto-routes`.
- **[V15-01a] Модель:** новый `core/model/CargoRoutes.kt` — `@Serializable CargoAutoRoute` (`id`, `fromPlanetId`, `toPlanetId`, `metalAmount` / `gasAmount` / `crystalAmount`, резервы `keepReserveMetal` / `keepReserveGas` / `keepReserveCrystal`, `enabled`, `pausedReason`, `lastRunAtMs`, `activeMissionId`). Все поля с безопасными дефолтами. В `PlayerProfile` добавлен `cargoAutoRoutes: List<CargoAutoRoute> = emptyList()` — старые сейвы читаются без ошибок.
- **[V15-01a] Лимит:** в `BalanceConfig` добавлен `CargoRouteRules` (`cargoRoutes`): база `2`, `+1` при ШТАБ >= 3, `+1` при ШТАБ >= 5, `+1` при ШТАБ >= 7, `+1` при исследованной логистической технологии (`PLASMA_DRIVES` / `XYLAR_PROPULSION`), потолок `6`; `limitFor(maxHqLevel, hasLogisticsTech)` — единая точка расчёта. `minIntervalMs` (5 мин) ограничивает повторные запуски одного маршрута.
- **[V15-01b] Сервер и тик:** новый `core/fleet/CargoRoutes.kt` (`CargoRouteOps`): создание (обе колонии свои и различаются, лимит, ненулевой груз), переключение, удаление, детерминированный выбор транспортов по `id`, груз сверх резерва в пределах трюма и тик. `LocalAuthoritativeServer` после обработки миссий запускает рейс через тот же `launchFleetLocked`, что и ручной транспорт, и пишет `activeMissionId` / `lastRunAtMs`. Повторные тики не создают вторую миссию.
- **[V15-01b] Челнок:** в ветке `MissionType.TRANSPORT` на своей колонии авто-маршрут выгружает груз и сразу отправляет транспорты порожняком домой (`cargoReturn = Resources.ZERO`). Ручной рейс по-прежнему остаётся на планете назначения.
- **[V15-01b] Мягкая пауза:** нет `CARGO` — «Нет свободного транспорта»; склад не даёт груз сверх резерва — «Недостаточно ресурсов на складе»; колония потеряна — «Колония потеряна». Исключения наружу не летят.
- **[V15-01c] Серверный контракт:** `GameApiService` получил `createCargoAutoRoute`, `toggleCargoAutoRoute`, `deleteCargoAutoRoute` с безопасными no-op дефолтами; `LocalServerTransport` и `LocalAuthoritativeServer` их реализуют. `ServerTransport` не менялся.
- **[V15-01c] UI:** во вкладке `ТРАНСПОРТ` (`FleetTroopScreen`) добавлен сворачиваемый блок «АВТО-МАРШРУТЫ · N / M»: `Откуда → Куда`, состав `MTL / GAS / CRY`, статус `АКТИВЕН` / `В ПУТИ` / `ПАУЗА · причина`, кнопки `ПАУЗА/ПУСК` и `УДАЛИТЬ`. В карточке колонии та же выбранная цель и груз создают маршрут кнопкой «СДЕЛАТЬ АВТО-МАРШРУТОМ» — списки не дублируются. Тексты на русском, компоненты `VisorStyle` / `VisorIcons`, размеры под `800×360` при `fontScale` `1.0` и `1.3`.
- **Тесты:** новый `Pass15CargoRoutesTest` (11 тестов) — создание/переключение/удаление, лимит `CargoRouteRules` по ШТАБУ и технологии, отказ при нулевом грузе / своей же планете / чужой колонии, авто-запуск `CARGO`, доставка и пустой возврат, пауза без транспорта / при нехватке ресурсов / при потере колонии, отсутствие дублирующих миссий при повторных тиках, дефолт старого сейва.
- **Проверки:** `gradle test --offline` — 361 тест, 0 падений; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (только существующее предупреждение `VoidAlliancesApp.kt:914 Condition is always 'true'`). `assembleDebug` не запускался. Кэш плагинов в этой VM был пуст: сделан один прогрев `test` и `compileDebugKotlin` без `--offline`, затем оба шага повторены строго оффлайн.
- **Границы:** 3D-рендер, `MapLayers.kt`, `TopTelemetryBar.kt` и `.agents/skills/` не тронуты; `Math.random()` не добавлен; ресурсы только `MTL / GAS / CRY`.
- **CI:** GitHub Actions `Build & Sign APK` на `94279d7` — **success** (run 48252348054).

## Проход 14 — шаблоны предзагрузки, защита дома, щит и эвакуация (`V14-01`)

- **Этап:** Проход 14 (`V14-01`). База — `4127de1`, коммит прохода — `2c0b0f3` (`main`), ветка разработки `tmp/pass14-templates-home-shield`.
- **[V14-01a] Шаблоны предзагрузки:** новый `core/model/FlagshipTemplates.kt` (`FlagshipLoadoutTemplate`: `id`, `name`, десант `troops`, эскорт `escorts`, безопасные дефолты). В `PlayerProfile` добавлены `flagshipTemplates: List<FlagshipLoadoutTemplate> = emptyList()` и `flagshipReserve: List<FlagshipReserveEntry> = emptyList()` — старые JSON-сейвы читаются без ошибок.
- **[V14-01a] Лимит:** в `BalanceConfig` добавлен `FlagshipTemplateRules`: база `3` шаблона на профиль, `+1` при ШТАБ >= 4, `+1` при ШТАБ >= 7, потолок `5`; `limitFor(maxHqLevel)` — единая точка расчёта.
- **[V14-01a] Сервер и транспорт:** `FlagshipTemplateOps` (`core/fleet/`) — сохранение (по имени: обновление или новый), переименование, удаление и применение шаблона к носителю на орбите колонии в один тап: эскорт догружается с орбиты в пределах слотов ангара, лишний выгружается обратно, десант пишется в новое поле `FlagshipLoad.troops` в пределах гарнизона и вместимости. `GameApiService` получил 4 метода с безопасными no-op дефолтами, `LocalServerTransport` и `LocalAuthoritativeServer` их реализуют.
- **[V14-01a] UI:** в развёрнутой карточке флагмана (`FleetTroopScreen.FlagshipEntryCard`) и в блоке десанта окна штурма (`ActionDrawer.RemotePlanetActionContent.troopsSection`) добавлен прокручиваемый ряд `VisorChip` с шаблонами и кнопка `СОХР. ШАБЛОН` из текущего состава. Тексты на русском, компоненты `VisorStyle` / `VisorIcons`, размеры под `800×360` при `fontScale` `1.0` и `1.3`.
- **[V14-01b] Защита домашней системы:** в `BalanceConfig` добавлен `HomeDefenseRules` (`homeSystemProtected`, `homeLootShare`, `homeStructureDamagePercent`, буфер склада, тайминги щита). Штурм планеты в стартовой системе владельца не меняет `ownerId` и не начисляет трофеи; ограниченный грабёж домашней планеты считает `RaidResolver.homeLootOf`.
- **[V14-01b] Несгораемый буфер склада:** `RaidResolver.protectedShare` = база `protectedStockShare` + `2%` за уровень Склада + `1%` за уровень ШТАБА, потолок `30%`. `lootOf` вывозит только излишки сверх буфера, поэтому склад не обнуляется даже серией налётов.
- **[V14-01b] Щит после налёта:** новое `core/raid/RaidShield.kt` и поля планеты `raidShieldUntilMs` / `lastRaidAtMs` / `raidsInWindow` (дефолт `0L` / `0`). Первый налёт — щит `4 ч`, повторный в сутках — `8 ч`, третий и далее — `12 ч`. Пока щит активен, ручные и автоматические налёты отклоняются, цель не выбирается.
- **[V14-01c] Эвакуация носителей:** `FlagshipOps.evacuateFlagshipsOnOwnershipChange(state, planetId, newOwnerId, now, rules)` срабатывает при смене владельца колонии и обрабатывает даже носитель, не участвовавший в бою: ремонт прерывается, статус остаётся `damaged`, uid/имя/тир/опыт сохраняются; при наличии другой колонии носитель уходит на ближайшую свою (свободный слот `#N`), при `0` колоний — в `PlayerProfile.flagshipReserve` и врагу не достаётся. `FlagshipOps.restoreReserve` возвращает носители из резерва на новой колонии. Хук вызывается в серверной ветке захвата планеты.
- **Тесты:** новый `Pass14GameplayTest` (11 тестов) — сохранение/переименование/применение шаблона, обновление по имени, лимит 3/4/5 и отказ сверх лимита, запрет налёта на домашнюю систему, ограниченный грабёж дома, буфер склада от Склада/ШТАБА, эскалация щита `4 → 8 → 12 ч`, эвакуация повреждённого носителя в ремонте на другую колонию, уход в резерв при `0` колоний и возврат из резерва, no-op при сохранении владельца, дефолты модели.
- **Проверки:** `gradle test --offline` — 350 тестов, 0 падений; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (только существующее предупреждение `VoidAlliancesApp.kt:914 Condition is always 'true'`). `assembleDebug` не запускался. Кэш плагинов в этой VM был пуст: сделан один прогрев `test` и `compileDebugKotlin` без `--offline`, затем оба шага повторены строго оффлайн.
- **Границы:** 3D-рендер, `MapLayers.kt`, `TopTelemetryBar.kt` и `.agents/skills/` не тронуты; `Math.random()` не добавлялся.
- **CI:** GitHub Actions `Build & Sign APK` на `2c0b0f3` — **success** (run 48244416496).

## Проход 13 — фундамент флагманов (`V13-01`)

- **[V13-01a] Глобальный лимит носителей:** в `BalanceConfig` добавлены `FlagshipLimitRules` (`flagshipLimit`). Базовый лимит считается по максимальному уровню ШТАБА среди колоний игрока: 1–2 → `1`, 3–4 → `2`, 5–6 → `3`, 7+ → `4`. Исследованная технология флота (эффект `TechEffect.FLIGHT_SPEED`, например «Плазменные двигатели») даёт `+1`, потолок — `5` носителей на империю. Старое правило `FlagshipRules.maxFlagshipsForEmpire` оставлено без изменений для совместимости.
- **[V13-01a] Верфь и счётчик:** `FleetLoadout.empireFlagshipLimit(state)` — единая точка расчёта; `buildShips` для `ShipClass.CARRIER` считает суммарное число носителей на орбитах всех колоний, в активных миссиях и в очередях верфей и бросает `GameException` «Достигнут лимит флагманов империи (N/M)». В `ActionDrawer` строка `ФЛАГМАНЫ: N / M`, кнопка Носителя блокируется с явной причиной про ШТАБ или технологию флота.
- **[V13-01b] Уникальный `flagshipUid`:** в `FlagshipCondition` добавлено поле `flagshipUid` (безопасный дефолт `""`). `FlagshipUids.uid(profileId, planetId, ship, slot)` строит стабильный FNV-хеш без `Math.random()`. Для двух носителей одного типа на одной планете `FlagshipConditions.keyFor` даёт ключи `planetId:ship` и `planetId:ship#2`, поэтому метаданные не перетираются.
- **[V13-01b] Перенос метаданных:** `DEPLOY` на планету, где уже стоит такой же носитель, переносит имя и состояние в свободный слот `#N` вместе с uid и опытом; `upgradeFlagship` теперь переносит состояние на ключ нового тира (`MK1 -> MK2 -> MK3`) — раньше опыт и ранг терялись; аварийный варп (`applyEmergencyWarp`) и оборона (`applyDefenseLoss`) сохраняют uid, имя, тир и опыт. Публичные контракты `ServerTransport` / `GameServer` не менялись.
- **[V13-01c] Ветеранство 4 ранга:** новый `FlagshipVeterancy` (`core/fleet/`), правила в `BalanceConfig.FlagshipVeteranRules` (`flagshipVeteran`). Ранги: «Новобранец» 0 XP, «Опытный» 100 XP (ремонт −10%, варп +10%, лут +15%), «Ветеран» 300 XP (−20% / +18% / +30%, эскорт при отступлении −15%), «Ас» 650 XP (−30% / +25% / +45%, эскорт −25%). Прямых бафов HP/DMG нет.
- **[V13-01c] Применение бонусов:** `FlagshipOps.startRepair` умножает таймер ремонта на множитель ранга (цена не меняется); `launchMission` сокращает время перелёта через `FlagshipVeterancy.travelSecondsFor`; лут с мирных и боевых аномалий умножается на `lootMultiplier` (с округлением вниз); `applyEmergencyWarp` возвращает долю потерянного эскорта по `escortSave`.
- **[V13-01c] Опыт:** `+35 XP` за победу в бою/боевой аномалии, `+60 XP` за захват планеты, `+15 XP` за аварийный варп (отступление). Опыт и ранг пишутся в `FlagshipCondition.veteranXp` / `veteranRank`.
- **[V13-01d] UI:** в карточке флагмана (`FleetTroopScreen.FlagshipEntryCard`) и в орбитальной карточке (`ActionDrawer.StationedFleetFocusContent`) добавлены бейдж `ВЕТЕРАН · 340/650 XP`, полоса `VisorProgressBar` до следующего ранга и строка бонусов (`РЕМОНТ -20% · ВАРП +18% · ЛУТ +30%`). Всё на `VisorStyle` / `VisorIcons`, тексты на русском.
- **Тесты:** новый `FlagshipProgressionTest` (13 тестов) — пороги 4 рангов, отсутствие HP/DMG-бафов, лимит по ШТАБУ и технологии, блокировка заказа сверх лимита, учёт очередей, детерминированный uid и ключи `#N`, сохранение uid/XP при варпе, сохранение эскорта, ускорение ремонта без изменения цены, начисление опыта, `DEPLOY` на планету с таким же носителем. В `FlagshipEmergencyTest` ожидания ранга приведены к 4-ранговой шкале (ранг 3 = 650 XP).
- **Проверки:** `gradle test --offline` — 339 тестов, 0 падений; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL. `assembleDebug` не запускался, `Math.random()` не добавлялся.
- **Границы:** 3D-рендер, `MapLayers.kt`, `TopTelemetryBar.kt` и `.agents/skills/` не тронуты.

## Проход 15 — дюзы без квадрата, `.obj`-корпус, `Σ` (`V12-01c`)

- **[V12-01c] Причина квадрата у дюзы:** `GLOW_VERT` передавал во фрагмент `vUv = aPos.xy * 0.5 + 0.5`, а радиус считался из `vUv * 2.0 - 1.0`. Затухание уходило в ноль только при `r = 1.0`, то есть радиус зависел от упаковки UV: при любом расхождении (меш не `±1`, другой пересчёт UV) `r` почти не меняется по кваду, и весь билборд пишется сплошным цветом с резкой границей. Теперь во фрагмент идут сырые локальные координаты квада: `vLocal = aPos.xy`, `r = length(vLocal)` — ровно `1.0` на середине стороны и `~1.414` в углу. Ядро: `core = pow(clamp(1.0 - r, 0.0, 1.0), 2.5)`, плюс жёсткий срез `edge = 1.0 - smoothstep(0.86, 1.0, r)`. За `0.86` радиуса и альфа, и цвет равны нулю, поэтому при `GL_SRC_ALPHA, GL_ONE` граница квада не даёт вклада ни в одном пикселе.
- **[V12-01c] GL-состояние дюз:** `drawEngines` сам включает `GL_BLEND`, ставит `glDepthMask(false)` и `glBlendFunc(GL_SRC_ALPHA, GL_ONE)` до первого `glDrawElements`, а на время билбордов выключает `GL_POLYGON_OFFSET_FILL` (он нужен корпусу и сдвигал глубину свечения) и восстанавливает его после. Билборд звезды, свечение аномалий и варп-маркер на границе системы теперь тоже вызывают `glEnable(GL_BLEND)` явно: раньше они ставили только `glBlendFunc` и зависели от состояния предыдущего слоя.
- **[V12-01c] Билборд был наклонён:** `drawGlowBillboard` брал оси камеры из СТРОК `viewMatrix` (`m[0],m[4],m[8]` / `m[1],m[5],m[9]`). Это обратный поворот (мир → вид), а не камера в мире, поэтому квад уходил в глубь экрана, растягивался по перспективе и вставал не перед камерой. Теперь берутся столбцы (`m[0..2]` и `m[4..6]`), то есть реальные оси right/up камеры: дюза — круг перед камерой, без сдвига и искажения.
- **[V12-01e] Блик корпуса:** в `SHIP_FRAG` вместо `min(color, 1.0)` стоит мягкий срез: до `0.8` цвет не меняется, выше плавно поджимается (`over / (1 + over * 4)`). Плоские кормовые плиты атласа давали ровное белое пятно с резкими краями вокруг сопла; теперь блик сохраняет детали и не заливается в чистый белый.
- **[V12-01d] Масштаб дюзы:** координаты сопел и радиус остаются в `EngineGlowCatalog` (корма `x ≈ -0.40…-0.42` юнит-куба), на орбите `glowScale = 0.7`, в полёте `1.2`. Квад компактный относительно кормы: `size = radius * shipScale * glowScale`.
- **[V12-01e] Модель корабля:** `drawShipModel` берёт `ShipAssetCatalog.forCombatant(faction, type)` и ключ `<faction>_<class>`, а `StarSystem3DView` передаёт в рендер `ObjAssetMeshProvider(context.assets)` и `AssetTextureProvider(context.assets)` — значит рисуется загруженный `.obj` и его карты, а не процедурный фоллбэк (фоллбэк остаётся только для наземных юнитов без меша). `uHasTexture = 1`, diffuse в юнит `0`, emissive в юнит `1`, `uEmissiveBoost = 1.15`; освещение полусферическое (`AMBIENT_SKY`/`AMBIENT_GROUND`) плюс half-Lambert, теневая сторона не проваливается в чёрный. Правок не потребовалось.
- **[V12-01f] Пометка `Σ`:** `TopTelemetryBar` рисует `Σ` при `empireStock`, `VoidAlliancesApp` передаёт `empireStock = scale != MapScale.BASE` и `state.empireResources()`. Орбитальный фокус — это `SystemCameraFocus`, а не `MapScale`, поэтому в `СИСТЕМА` и `ГАЛАКТИКА` пометка слева от `MTL` есть, на `БАЗА` вместо неё локальный склад планеты. Проверено чтением, правок не потребовалось.
- **Проверки:** `gradle test --offline` — BUILD SUCCESSFUL, `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `assembleDebug` не запускался.

## Проход 14 — полоса ресурсов по центру, суммарный склад (`V12-02`)

- **[V12-02a] Дрожание склада:** в `TopTelemetryBar` три кластера раскладывались как `left.width + free / 2`, поэтому капсула `MTL / GAS / CRY / VC` смещалась при смене ширины ника и иконок. Теперь `SubcomposeLayout` ставит склад по `(width - middle.width) / 2`, ник — по левому краю, иконки меню — по правому. Выбор тира (`LONG / SHORT / DENSE`) по-прежнему идёт по измеренной сумме кластеров, так что бар по-прежнему влезает в `800×360` при `fontScale` `1.0` и `1.3`.
- **[V12-02a] Цифры:** `HudResourceReadout` пишет значение стилем `VisorType.micro.copy(fontFeatureSettings = "tnum")` и держит слот числом `widthIn(min = 24..26 dp)`, поэтому тик добычи `999 → 1000` не сдвигает соседние иконки.
- **[V12-02b] Режим склада:** у `TopTelemetryBar` два новых параметра — `empireStock: Boolean` и `onResourcesClick: (() -> Unit)?`. На экране `БАЗА` передаётся локальный склад `ownPlanet.resources` (с него списывается стоимость), в `СИСТЕМА` и `ГАЛАКТИКА` — `state.empireResources()` (сумма всех подконтрольных колоний). В режиме империи слева от `MTL` стоит компактная `Σ` цветом акцента.
- **[V12-02b] Сводка «Империя»:** капсула склада собрана через `VisorPressableBox` (сжатие `0.96f`, haptic, акцентная рамка). Тап в любом режиме выставляет `showEmpireOverview = true` и открывает существующий `EmpireOverviewDialog`; закрытие и переход в `БАЗА` не менялись.
- **Границы:** изменены только `TopTelemetryBar.kt`, `VoidAlliancesApp.kt` (аргументы вызова) и этот файл. `core/`, 3D-рендер, `MapLayers.kt`, `.agents/skills/` не тронуты, `Math.random()` не добавлен, `assembleDebug` не запускался.
- **Проверки:** `gradle test --offline` — BUILD SUCCESSFUL; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (только существующее предупреждение `VoidAlliancesApp.kt:911 Condition is always 'true'`). Кэш плагинов в этой VM был пуст, поэтому сделан один прогрев без `--offline`, затем оба шага повторены строго оффлайн. Сборка шла с `--no-daemon`: общий Gradle-демон падал от нехватки памяти (соседние worktree держат свои демоны).

## Проход 13 — чистые `.obj`-корпуса, дюзы (`V12-01`)

- **[V12-01a] Удалено ядро `hullCore`:** `ObjParser.parse` больше не добавляет к каждой модели процедурную эллиптическую трубу на `CORE_INSET = 0.88` габарита срезов. Труба перекрывала тонкие и рельефные панели `.obj` и на экране давала гладкий тёмный брусок вместо корабля. Удалены вызов, `CoreMesh`, `hullCore`, константы `CORE_SLICES` / `CORE_SEGMENTS` / `CORE_INSET` и импорты `cos` / `sin`.
- **[V12-01a] Сохранено:** двусторонний рендер без `GL_CULL_FACE` и дедупликация копланарных треугольников с допуском `WELD_EPS = 1e-4` работают как раньше. Просветы между панелями снова возможны — это принято как меньшая проблема, чем скрытые модели.
- **[V12-01b] Причина квадрата:** `drawShipModel` выключает `GL_BLEND` для непрозрачного корпуса, а `drawEngines` включал только `glDepthMask(false)` и `glBlendFunc`. Без `GL_BLEND` аддитивное смешивание не работало, и весь квад билборда писал сплошной цвет с резкой прямоугольной границей.
- **[V12-01b] Смешивание:** `drawEngines` теперь включает `GL_BLEND` (`GL_SRC_ALPHA`, `GL_ONE`), держит `glDepthMask(false)` и возвращает `GL_SRC_ALPHA` / `GL_ONE_MINUS_SRC_ALPHA` + `glDisable(GL_BLEND)` в конце, как ожидает `drawShipModel`.
- **[V12-01b] Размер:** масштаб билборда снижен с `radius * shipScale * 2.6` до `0.7` на орбите (в 3.7 раза компактнее) и `1.2` в полёт (в 2.2 раза); шлейф сокращён с `2.2` до `1.4` длины корпуса.
- **[V12-01b] Затухание:** `GLOW_FRAG` считает `core = 1.0 - smoothstep(0.0, 1.0, r)` и отдаёт `color * core` с `alpha = pow(core, uFalloff) * uIntensity` — к краю квада и цвет, и альфа равны нулю, поэтому границы прямоугольника нет. Текстуры у спрайта нет, фильтрация `GL_LINEAR` из `TextureProvider` действует только на карты корпуса и планет.
- **[V12-01b] Факел в полёте:** `BEAM_FRAG` получил продольное затухание `smoothstep` по `vUv.y`, поэтому у шлейфа нет прямоугольных торцов; на `ORBIT` шлейф не рисуется, только компактное тление дюз.
- **Проверки:** `gradle test --offline` — 326 тестов, 0 падений; `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (единственное предупреждение — существующее `VoidAlliancesApp.kt:904 Condition is always 'true'`). `Math.random()` не добавлялся, `assembleDebug` не запускался.

## Проход 12 — старт Xylar, переименование, двигатели (`V11-10`)

- **[V11-10] Чужая стартовая планета:** `initializeProfile` в `LocalAuthoritativeServer.kt` менял только `player.faction`, а столица из сида оставалась `capitalFaction = VESPERA` с биомом `TERRAN`. Поэтому новый сейв XYLAR (и AEGIS) получал домашнюю планету, тему и текстуру Весперы. Теперь при создании профиля столица игрока (`ownerId == player.id && capitalFaction != null`) получает `capitalFaction = выбрана фракция` и `biome = Faction.startBiome`; `PlayerProfile` и `homeSystemIdOf` не менялись, `capitalFaction` остаётся единственным признаком столицы.
- **[V11-10] Биом старта:** в `Faction` добавлено поле `startBiome` — `AEGIS/TERRAN`, `VESPERA/TERRAN`, `XYLAR/TOXIC` (био-улей), `PIRATES/BARREN`. Текстура столицы по-прежнему выбирается по имени фракции (`PlanetTextureCatalog`: `planet_<faction>_homeworld.png`), то есть XYLAR получает `planet_xylar_homeworld.png`.
- **[V11-10] Тест:** в `ProfileSessionFixTest` добавлен `new save binds start capital to the chosen faction` — для всех трёх фракций проверяет фракцию профиля, `capitalFaction`, `biome == startBiome` и что столица лежит в родной системе.
- **Переименование Kryos → Xylar Hive:** `Faction.KRYOS` → `XYLAR` (`displayName = "Xylar Hive"`), `FactionBonus.KRYOS_DAMAGE_MULTIPLIER` → `XYLAR_DAMAGE_MULTIPLIER`, `NpcBroker.KRYOS_DOMINION` → `XYLAR_HIVE` (`XYLAR HIVE`, «Улей Ксилар» в `ContractsScreen`), `TechTree` `XYLAR_PROPULSION` «Двигатели Xylar», `UiThemeMode.XYLAR`, палитра `XylarAccent`, иконка `FactionXylar`, короткий тег «Ксилар», ИИ-альянс `alliance_xylar` / тег `XYLR`, косметика `atmo_xylar_amber` «Янтарный туман Ксилара».
- **Ассеты:** `git mv` 18 моделей `assets/models/kryos_*.obj|_diffuse.png|_emissive.png` → `xylar_*`, `ota-assets/textures/planets/planet_kryos_{homeworld,emissive}.png` → `planet_xylar_*`, `res/drawable-nodpi/bridge_kryos.png` → `bridge_xylar.png`; `ota/ota-manifest.json` перегенерирован по путям (размеры и SHA не менялись). `ShipAssetCatalog.factionPrefix(XYLAR) = "xylar"`. Старых путей `kryos` в коде и ассетах не осталось (кроме исторических записей `CHANGELOG.md` / `docs/HISTORY.md`).
- **[V11-10 не требуется] Сейвы:** обратная совместимость не поддерживается — старое значение `KRYOS` в JSON больше не читается, как и просил проход.
- **Двигатели 3D-кораблей:** в `ShipAssets.kt` добавлен `EngineGlowCatalog` — локальные координаты сопел в юнит-кубе (нос `+X`, корма `x ≈ -0.4…-0.42`) и радиус факела для носителя (3 дюзы), истребителя, перехватчика, бомбардировщика и транспорта; у орбитальной турели двигателей нет. Цвет плазмы по фракции: AEGIS — циан `(0.55, 0.92, 1.0)`, VESPERA — янтарь `(1.0, 0.72, 0.32)`, XYLAR — изумрудная био-плазма `(0.30, 1.0, 0.62)`.
- **Двигатели, режимы:** `ShipPose.flying` выставляется в `computeMissionPose` (`true` для TRANSIT/RETURNING, `false` для патруля ARRIVED) и `false` для stationed-патруля. `drawEngines` в `StarSystemRenderer.kt` позиционирует дюзы той же матрицей, что и корпус: на орбите — мягкое тление `0.4` яркости с детерминированной пульсацией от игрового времени и позиции корабля, в полёте — аддитивный факел `0.95` плюс тонкий полупрозрачный шлейф (`drawBeam`, `0.22`). `Math.random()` не используется, `.obj`-модели и `Shaders.kt` не тронуты.
- **Документация:** `README.md`, `ForAgents.md`, `repo-map.md`, `UI_ART_AND_ADAPTIVE_PLAN.md` и `void_alliances_starlight 0512.md` переведены на `Xylar Hive` / `XYLAR`.

## Проход 11C — корпус флагмана, ПВО, звезда, метка флота (`V11-03`, `V11-11`, `V11-12`, `V11-13`)

- **[V11-03] Причина просветов:** меши `assets/models/<faction>_<class>.obj` — не замкнутая оболочка, а набор панелей (у `xylar_carrier.obj` 6000 треугольников и **11098 граничных рёбер** при 0 немногообразных; у `aegis_carrier` — 9860, у истребителей 3.9–4.9 тыс.). Код и шейдер чистые: индексы грузятся как `GL_UNSIGNED_INT` (`MeshProvider.kt`), дедупликация `ObjParser` убирает только точные копии треугольников, в `SHIP_FRAG` нет `discard`, альфа всегда `1.0`. Значит фон/звезда/планета видны через реальные щели между панелями.
- **[V11-03] Исправление (отменено в проходе 13):** в `ObjParser.parse` (`ObjMesh.kt`) к каждой модели добавлялось замкнутое **внутреннее ядро** `hullCore` (труба по 24 срезам, эллипс на `CORE_INSET = 0.88`). В `V12-01a` оно удалено: труба скрывала реальные `.obj`-панели.
- **[V11-11] Площадка ПВО на сфере:** `drawSurfaceBuildings` (`PlanetRenderer.kt`) больше не пропускает орбитальный слот: ПВО рисуется на том же якоре `GEOSTATIONARY_LOCAL_DIR`, что и его выноска (поверхность шара, вдавливание `0.985`), мешем `MeshKeys.TURRET`, цветом `(0.66, 0.74, 0.86)` и общим масштабом слота (`0.08f + (level-1)*0.005f`). Цикл идёт по всем слотам (11-й слот раньше отрезался `slotFractions.size`).
- **[V11-12] Радиус звезды:** `STAR_RENDER_RADIUS` 0.42f → **0.55f** (+31%). Корона не тронута (`glowSize = 1.75f`, интенсивность `0.65`). Зазор до первой орбиты `OrbitalMotion.radius(1) = 1.4f` — 0.85f до поверхности звезды, 0.51f до поверхности планеты (`PLANET_RENDER_RADIUS = 0.34f`), наезда нет.
- **[V11-13] Метка флота на корабле:** `stationedFleetPlanets` в `MapLayers.kt` использует кадр проекции самой stationed-позы корабля (`planets + anomalies + missions + i`, публикуется в `StarSystemRenderer`), а не `compactOrbitArcPos(planetScreenRadiusPx + 14dp)`. Фиксированное смещение и пустой круг под бейджем удалены; зона тапа следует за бейджем (`posX/posY`). Дуга `compactOrbitArcPos` осталась только для прибывших миссий.
- **Сборка:** `PlanetRenderer` переведён на `when` без субъекта с `||` вместо запятых (Kotlin 2.1, ошибка `Use '||' instead of commas in conditions of 'when' without a subject`).

## Проход 11B — UI-полировка (`V11-05..V11-08`)

- **[V11-05] Шапка `КОНТРАКТЫ` и нули в наградах:** вторая строка шапки разделена на две непересекающиеся зоны — слева прокручиваемый ряд (`weight(1f)`) с `АКТИВ`/`РЕП` и чипами колоний-складов, справа закреплённый блок `СКЛАД <ресурсы>` (`maxLines = 1`, `widthIn(max = 190.dp)`); наезд чипа колонии и остатков склада убран при `1.0×` и `1.3×` (`ContractsScreen.kt`). Карточка награды аномалии собирает только ненулевые части (`MTL/GAS/CRY/VC`), как уже делали карточки контрактов (`ActionDrawer.kt`).
- **[V11-06] Единый формат бесплатного ускорения:** `formatSpeedupLabel` всегда пишет `ЗАВЕРШИТЬ (0 VC)` при `cost == 0` (прежнее `compact`-сокращение `ЗАВЕРШИТЬ` убрано); `УСКОР.` заменён на `УСКОРИТЬ` в широких кнопках (`VisorStyle.kt`). Причина расхождения `00:59 / 01:00 -> 1 VC`: `SpeedupRules.costForMs` округлял мс вверх, а таймер HUD отбрасывал дробную часть — теперь цена считается по тем же целым секундам (`remainingMs / 1000`), в `SpeedupRulesTest.kt` добавлены проверки `60 001` и `60 999 мс -> 0 VC`, `61 000 мс -> 1 VC` (`BalanceConfig.kt`, `SpeedupRulesTest.kt`).
- **[V11-06] Строки `ОПЕРАЦИИ`:** панель расширена до `240..320 dp`, название операции переносится на две строки вместо обрезки, таймер стал компактным слева, кнопки прижаты вправо (`Spacer(weight(1f))`) и получили минимум `78 dp` (`ActiveOperationsHud.kt`).
- **[V11-07] `ПУСТОЙ СЛОТ` на `800×360`:** номер слота ушёл в закреплённую шапку дровера (`ПУСТОЙ СЛОТ · #N`, тип постройки — как раньше), из тела удалены дублирующие строки `СЛОТ NN` и `СКЛАД ПЛАНЕТЫ` (склад виден в верхнем HUD), чипы построек уплотнены до `26 dp` — предпросмотр с ценой и кнопка `ПОСТРОИТЬ` влезают без прокрутки (`ActionDrawer.kt`, `VoidAlliancesApp.kt`).
- **[V11-08] Контраст и пустой десант:** у `VisorPrimaryButton` заблокированное состояние поднято до `disabledAlpha = 0.95`, рамка `TextSecondary @60%`, текст `TextPrimary @95%`; у `VisorSecondaryButton` — `0.92` и `TextSecondary @45%`; у `VisorButton` общий `disabledAlpha` поднят с `0.45` до `0.72`, подпись по умолчанию `TextSecondary` (`VisorStyle.kt`). В обмене десантом строки `− / + / ВСЁ` скрываются, когда и на планете, и на борту нет войск — остаётся одна подсказка `ДЕСАНТА НЕТ — НАЙМИТЕ В КАЗАРМЕ` (`FleetTroopScreen.kt`).

## Последние коммиты в `main`

- `eb6c65a` — `ui(hud): pass 14 V12-02 — centered resource capsule, empire stock off-base, tap opens Empire`
- `9bbc4dc` — `docs(status): record pass 13 hull-core removal and engine glow fix`
- `c607d09` — `fix(render): pass 13 — drop procedural hull core, compact soft engine glow`
- `5b38333` — `fix(core,render)!: pass 12 — Xylar start planet, full Kryos→Xylar rename, engine glow`
- `4cfe91e` — `fix(render): pass 11C build — || instead of commas in subject-less when`
- `5300895` — `fix(render): pass 11C — closed hull core, surface AA site, bigger star, ship-bound fleet badge`
- `e14ad76` — `docs(status): record pass 11B UI polish and CI run 202`
- `d47057a` — `ui(hud): pass 11B — contracts header, free speedup label, ops rows, empty slot, disabled contrast`
- `cd2cecf` — `docs(status): record pass 11A render fixes and CI run 200`
- `d1ab06a` — `fix(render): declare PLANET_RENDER_RADIUS before dependent constants`
- `330f340` — `fix(render): pass 11A — opaque planets, orbit depth, Kryos hull, star light, fleet markers`
- `000a8a8` — `docs(status): record pass 10 exit confirmation`

## Открытый фокус следующего шага

- Проверить на устройстве/эмуляторе проход 12: новый сейв с XYLAR стартует на изумрудной токсичной столице с текстурой `planet_xylar_homeworld`, AEGIS и VESPERA — на своих; дюзы читаются на орбите как тление, в полёте виден факел и шлейф; координаты сопел на реальных моделях (носитель, транспорт) не выходят за корпус.
- Проверить проход 11C, если он ещё не смотрелся: корпус носителя без просветов, площадка ПВО под выноской, звезда не наезжает на первую орбиту, метка флота на корабле.

## Шаг 0 ночного прохода — мердж `wip/v27-07` в `main`

- **Статус:** выполнен. Gradle в облачной среде нет: проверка только статическая (скобки, импорты, маркеры конфликта, `git diff --check`).
- Ветка `origin/wip/v27-07` (`8bfd11a`) смержена в `main` (`9e7d8d5`) с флагом `--no-ff`.
- Конфликты в `ui/TopTelemetryBar.kt` и `ui/hud/HudWidgets.kt` были закоммичены в WIP-ветке как текст маркеров. Разрешено вручную:
  - `HudWidgets.kt` — оставлены фиксы `9e7d8d5`: все кнопки, чипы, карточки, вкладки `NavDock`/`HudTabs` и `HudProgressRow` идут через `HudPressSurface` с откликом и haptic; вариант `hudClickable` внутри этих виджетов отброшен, у `NavDock`/`HudTabs` сохранён `TapThrottle`.
  - `TopTelemetryBar.kt` — взят HUD v2.1 каркас модалки `[V27-07]` (`VisorPanelShell`, `VisorStatWell`, `VisorPressableBox`), при этом сохранены фиксы `9e7d8d5`: диагностика/OTA спрятана за сворачиваемой плашкой `ДИАГНОСТИКА И ОБНОВЛЕНИЯ (OTA)` и раскрывается по тапу.
- `git diff --check` чист, маркеров конфликта в репозитории нет.

## Ночной проход V33 — флот, карта, дровер и тексты (шаги 1–4)

- **Статус:** выполнен. Gradle в облачной среде нет: проверки только статические — баланс скобок и `git diff --check`, чтение сигнатур и импортов.
- **Шаг 1 (флот):** в `FleetTroopScreen.kt` и `ActionDrawerFleet.kt` добавлен блок `ЭСКОРТ / АНГАР` со списком свободных боевых кораблей и содержимого ангара (без `CARGO` и носителей), шагами `− / + / МАКС`, кнопками `ПОГРУЗИТЬ АВТО` и `ВЫГРУЗИТЬ ВСЁ` и короткой причиной отказа. Новый метод `GameApiService.transferFlagshipEscort(planetId, flagship, ship, delta)` имеет безопасную дефолтную реализацию, в `LocalAuthoritativeServer` переносит ровно `abs(delta)` кораблей с проверкой слотов ангара. `FlagshipEntry.troopUsed/troopUsedText` — один источник для свёрнутой шапки и раскрытого тела. Лимит флагманов считается одним `empireFlagshipCount` (орбиты + очереди + миссии) в `Верфи` и `ФЛОТ`, строящиеся носители показаны строкой `СТРОИТСЯ`.
- **Шаг 2 (карта и HUD):** хит-тест систем `Галактики` не меньше `48 dp`, `touchSlop` не отменяет тап, `galaxyPanLimits` держит карту в кадре с безопасным запасом. Окно `ОПЕРАЦИИ` шире (`380 dp`), выше, с крупным текстом и кнопкой `ВЕРНУТЬ` на `38 dp`; угловые кнопки `ФЛОТ НОСИТЕЛЬ` / `ЛОГ` выросли до `48 dp` зоны нажатия.
- **Шаг 3 (геометрия):** правый дровер на `СИСТЕМЕ` начинается ниже верхнего ряда чипов (`top = 66 dp`), выноска выбранного слота скрыта при открытой панели, подписи планет получили подложку `#080D16 @0.72`, в прокрутке дровера добавлен нижний отступ. В `Контрактах` чипы колоний компактнее, блок склада переносится и не уходит за край.
- **Шаг 4 (тексты):** из `DEV MENU` убран `STL`, `ТРАНСПОРТЫ CARGO` заменены на `ГРУЗОВЫЕ ТРАНСПОРТЫ`, в `TechTree` фракции переведены (`Пакт Весперы`, `Улей Ксилар`, `Двигатели Ксилара`), список переброски показывает полное `VESTA OUTPOST`, диалог выхода получил игровую формулировку.

## Исправление HUD: явная высота контейнеров верхнего бара и дока

- **Статус:** выполнен. `gradle test` — BUILD SUCCESSFUL (все тесты пройдены); `gradle -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL.
- В `HudChrome.kt` заменены 6 `.heightIn(min = ...)` на явный `.height(...)` у строки верхнего бара, плашки профиля, трапеции ресурсов, кнопок бара, строки дока и трапеции дока. Строка верхнего бара: `.height(maxOf(tuner.topBarHeightDp, tuner.resHeightDp, tuner.topButtonsSizeDp).dp)`; строка дока: `.height(maxOf(tuner.dockHeightDp, tuner.dockWingHeightDp, tuner.dockOrbSizeDp).dp)`. В `HudTunerConfig` добавлен псевдоним `resHeightDp`.

## Проход V27-10..V27-13 — стартовый гейт OTA, карта, колонии и тесты

- **Статус:** выполнен. Gradle в облачной среде нет: проверки только статические — баланс скобок (дельта с `HEAD` = 0), импорты, сигнатуры composable, `git diff --check`, разбор XML `file_paths.xml`. Сборка и запуск на устройстве не выполнялись.
- **[V27-10] Стартовый гейт APK и очистка OTA.** Причина пропуска сплэша по тапу: у Key Art стоял `.clickable(enabled = quiet || tapToContinue)`, а `tapToContinue` включался через 2.6 с, поэтому любое нажатие в любом месте скрывало сплэш и возвращало игрока на главный экран, даже когда обновление уже найдено или качалось. Теперь слой сплэша перехватывает касания пустым `detectTapGestures` и закрывается сам только при `NONE` или `ERROR` без подтверждённой версии. Подтверждённое обновление — жёсткий гейт: `ОБНОВИТЬ`, прогресс, `УСТАНОВИТЬ`, `ПОВТОРИТЬ` при сбое; кнопки `ПОЗЖЕ` и `СКРЫТЬ` удалены, `BackHandler` удерживается, состояние `DOWNLOADED` переживает возврат из системного установщика. `ApkOtaState.updateConfirmed` (дефолт `false`) хранит факт найденной версии, поэтому сбой загрузки не открывает вход.
- **[V27-10] Где лежит OTA APK.** Загрузка идёт в `cacheDir/ota_updates/void-alliances-starlight.apk` — один файл, перезаписывается перед каждой попыткой. `file_paths.xml` переведён на `<cache-path name="ota_updates" path="ota_updates/"/>`. При старте `OtaUpdater.initialize` вызывает `cleanupStaleApks`: удаляет `.apk` из `cacheDir/ota_updates` и старый каталог `filesDir/ota_update`. Сейв `filesDir/void_alliances_save.json` и кэш ассетов не затрагиваются.
- **[V27-11] Кромки прокрутки и подписи карт.** Новый `Modifier.scrollEdgeFade` рисует вертикальный градиент поверх кромок списка (`drawWithContent`), применён в `TechScreen`, обоих списках `FleetTroopScreen`, грузовой колонке и теле `ActionDrawer`. На `СИСТЕМЕ` подпись планеты поднята до 12 dp над диском, ромб аномалии ушёл под планету. На `ГАЛАКТИКЕ` подписи `СЕКТОР` скрыты на ближнем зуме и подняты на 14 dp, метка зоны альянса перенесена под круг, демо на 300 систем не показывает имена на дальнем зуме, а телеметрия FPS переехала в правый нижний угол на собственную подложку.
- **[V27-12] «Колонии / Поиск» на карте.** В `GalaxyMapActions` добавлен `openColonies()`, в HUD — компактный чип `КОЛОНИИ · N` в левом нижнем углу (ряд `ДОМ / КОЛОНИИ / ИМПЕРИЯ` переведён на `compact`). Панель навигации получила вкладку `Колонии`: свои планеты по системам с ШТАБОМ, фильтр по системе или колонии, тап центрирует камеру на системе (1.6×) и закрывает панель.
- **[V27-13] Тесты и отклик на отказы.** Новый `FlagshipLimitTest`: один активный носитель + один в верфи занимают лимит, следующий заказ получает `GameException` с причиной; завершение по таймеру оставляет счётчик, снятие заказа освобождает слот; автопогрузка шаблона детерминирована, `CARGO` не грузится. Тост ошибок поднят с `zIndex(16f)` до `42f`: отказы из модалок (`ФЛОТ`, верфь, контракты) больше не прячутся под модальным слоем (`40f`) и видны как короткое сообщение с причиной.

### Ревью V27-10..V27-13 — исправления после статической проверки

- **Статус:** выполнен. Gradle в облачной среде нет: баланс скобок (дельта с `HEAD` = 0), импорты, сигнатуры, `git diff --check`, `git grep` по удалённым параметрам. Сборка и тесты не запускались.
- **Ошибка компиляции в `FlagshipLimitTest`:** `FleetLoadout.remainingFlagshipSlots(state, rules)` принимает старое `BalanceConfig.FlagshipRules`, а тест передавал `FlagshipLimitRules` — тип не совпадал. Добавлен локальный `freeFlagshipSlots(state)` = `empireFlagshipLimit(state, config().flagshipLimit) - empireFlagshipCount(state)`; это та же формула, что у сервера в `buildShips`. Допущения теста сверены с кодом: стартовый сейв даёт 1 носитель, 2 истребителя, 4 перехватчика и 1 `CARGO`; носитель MK1 стоит `2400/1100/240` при складе `5000/2500/600`; лимит `2` при `hq1To2 = 2`; заказ завершается через `now = completesAt + 1000` и `getPlayerState()`; отказ содержит слово «лимит».
- **`OtaUpdater`, гейт после установки:** состояние `DOWNLOADED` создавалось без `updateConfirmed`, поэтому сбой системного установщика (`install` → `ERROR`) открывал вход в игру. Теперь готовый APK тоже подтверждает версию: `ERROR` после него держит вход и предлагает `ПОВТОРИТЬ`.
- **`OtaUpdater`, уборка:** `cleanupStaleApks` больше не удаляет файл дважды (отдельный `delete` + обход каталога) и стал `private` — вызывается только из `initialize`.
- **`KeyArtSplashOverlay`:** убраны мёртвые `checking`, `blocking` и `LaunchedEffect(blocking)`. Гейт держится тем, что `visible = false` ставит только `quiet`; при найденной версии, проверке, загрузке и готовом APK таймера закрытия нет.
- **`VisorStyle`:** KDoc `VisorPanelShell` оказался над `scrollEdgeFade` (две KDoc подряд, подпись описывала чужую функцию). Документация возвращена к `VisorPanelShell`.
- **`MapLayers`:** вкладка `Колонии` сбрасывает строку поиска, иначе координаты из «Поиска» показывали «НИЧЕГО НЕ НАЙДЕНО»; список закладок рисуется по явному условию `navTab == BOOKMARKS` вместо `!= COLONIES`.

## `[V45]` — Live-тюнер: перетаскивание блоков пальцем, X/Y-сдвиги, edge-to-edge под вырез

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **Edge-to-edge (`MainActivity.kt`, `VoidAlliancesApp.kt`, `HudChrome.kt`):** `WindowCompat.setDecorFitsSystemWindows(window, false)` + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS/SHORT_EDGES` + `WindowInsetsControllerCompat` со `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` и скрытием системных баров. Убраны `safeDrawingPadding()`/`windowInsetsPadding(WindowInsets.safeDrawing)` с корневых контейнеров HUD; отступ слева только через `tuner.safeLeftDp` (дефолт `8f`).
- **Смещения (`HudTunerConfig.kt`):** добавлены `profileOffsetX/Y`, `resOffsetX/Y`, `topButtonsOffsetX/Y`, `opsOffsetX/Y`, `fleetOffsetX/Y`, `planetDrawerOffsetX/Y`, `galaxyTabsOffsetX/Y`, `dockOffsetX/Y`, `dockOrbOffsetX/Y`, `dockLeftWingOffsetX/Y`, `dockRightWingOffsetX/Y`, `dockWingGapDp`, `dockOrbScale`, `dockWingScale` (диапазоны `-250..250`, `-40..80`, `0.5..2.0`). Все поля в каталоге, `SharedPreferences` и JSON.
- **Применение (`HudChrome.kt`, `ActionDrawerPlanet.kt`, `MapLayers.kt`):** `.offset(...)` к блокам профиля, ресурсов, кнопок верха, ОПЕРАЦИЙ, дока (целиком, шар, крылья, зазор, масштабы), карточки ФЛОТ, панели БАЗЫ, вкладок галактики.
- **Drag-режим (`HudTunerPick.kt`, `HudTunerOverlay.kt`):** кнопка `✋ ДВИГАТЬ` рядом с `🎯 ВЫБОР` на чипе `TUNER` и в шапке панели. В режиме перетаскивания блоки подсвечиваются тонкой рамкой, `detectDragGestures` меняет `offsetX/Y` с учётом `Density`; короткий тап открывает ползунки.

## `[V60a]` — Гибридный Visor HUD на реальных PNG-ассетах, спокойные кромки и шторка БАЗЫ

- **Проверка:** `gradle test` — `BUILD SUCCESSFUL`; `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`. Без `clean`, без `--offline`, `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **HudChrome.kt:** плашка профиля ECHO — на `hud_top_profile_bg`, трапеция ресурсов — на `hud_top_resources_bg` (осталось только мягкое нижнее свечение), правые кнопки — на `hud_top_btn_*` без Compose-рамки, нижние кнопки `ДОМ` / `ОПЕРАЦИИ` / `🔧` — на `hud_home_btn_bg` / `hud_ops_btn_bg` / `hud_util_square_bg`, карточка `ФЛОТ` — на `hud_fleet_card_bg` (чертёж внутри ассета). Сняты кислотно-циановые stroke и ореолы с этих элементов; у крыльев дока, шара дока и `Σ` — стальная кромка `#3D5B70 @0.38` и мягкий блик. Сетка `referenceHeight = 640f` и габариты V59a сохранены.
- **BasePlanetMedallionOverlay.kt:** медальоны — на `hud_orbital_pin_occupied` / `hud_orbital_pin_empty`, иконки построек — на `ic_bldg_*` (`hudBuildingIconRes`), капсула уровня — со стальной кромкой.
- **ActionDrawerPlanet.kt:** шторка БАЗЫ — на `hud_panel_frame_bg` без циановой обводки; строки `BaseSlotRow` — утопленные карточки `#0A1926 @0.78` с кромкой `#3D5B70 @0.32` и спокойной кнопкой действия; в детальной карточке информация прокручивается в `Column(weight(1f).verticalScroll(...))`, закреплённая кнопка `УЛУЧШИТЬ` — на `hud_btn_action_normal` / `hud_btn_action_muted` с `maxLines = 1`.
- **Не менялись:** `HudTunerConfig.kt`, `HudTunerOverlay.kt`, 3D-рендер, `MapLayers.kt`, `VisorStyle.kt`, `ContractsScreen.kt`, `VoidAlliancesApp.kt`, `core/`. Новые ресурсы не добавлялись: все ассеты уже есть в `drawable-nodpi`.

## `[V60b]` — Live-инспектор HUD: 10 блоков `HudElementTune`, PNG дока и визора, экспорт JSON

- **Проверка:** `gradle -p androidApp compileDebugKotlin` — `BUILD SUCCESSFUL`; `gradle test` — `BUILD SUCCESSFUL` (все тесты пройдены). `assembleDebug` не запускался. На устройстве и в Preview не смотрел.
- **`HudTunerConfig.kt`:** `DEFAULTS_VERSION = 9`. Добавлена сериализуемая модель `HudElementTune` (`offsetX/Y`, `width`, `height`, `scale`, `alpha`, `bgAlpha`, `borderAlpha`, `glowAlpha`, `iconScale`, `textScale`, `gap`, `useAsset`), `HudBlock` на 10 блоков, `HudElementSpec`; в `HudTunerConfig` добавлены `globalHudScale` и 10 полей `HudElementTune` с сохранением старых полей. Плоская карта, JSON-экспорт/импорт и `SharedPreferences` сериализуют новые поля.
- **`HudChrome.kt`:** реально подключены все параметры блоков: ресурсная трапеция (`hud_top_resources_bg` / стекло), профиль (`hud_top_profile_bg` / стекло), верхние правые кнопки (`hud_top_btn_*` / стекло), шар дока, крылья дока (`hud_bottom_dock_bg` при `useAsset = true` / параметрические крылья при `false`), нижние левые кнопки (`hud_home_btn_bg` / `hud_ops_btn_bg` / `hud_util_square_bg` / стекло), карточка `ФЛОТ` (`hud_fleet_card_bg` / стекло), визор (`hud_visor_edge_*`, `hud_visor_rail_*`, `hud_visor_top_connector` при `useAsset = true` / параметрический контур при `false`). `V41ActionButton` переключает `hud_btn_action_*` / стекло через `planetDrawer.useAsset`.
- **`ActionDrawerPlanet.kt`:** шторка БАЗЫ подключает `planetDrawer` целиком: ширина, высота, сдвиг, масштаб, прозрачность, фон, обводка, свечение, иконки, шрифт, зазор и `useAsset` (`hud_panel_frame_bg` / стекло).
- **`BasePlanetMedallionOverlay.kt`:** медальоны и пустые слоты `+` используют `planetMedallions`: позиция, размер, масштаб, прозрачность, фон, обводка, свечение, иконки, шрифт и `useAsset` (`hud_orbital_pin_occupied/empty` / стекло), добавлена цель `TunerTarget.MEDALLIONS`.
- **`HudTunerOverlay.kt`:** переписан в live-инспектор: боковая панель `36%` без scrim, кнопки `⇄` (перенос края), `🎯` (выбор блока тапом), `👁` (сворачивание в одну плавающую кнопку), `✕` (закрыть); чипы `Общее`, `Ресурсы`, `Профиль`, `Кнопки верх`, `Док: шар`, `Док: крылья`, `Низ слева`, `Флот`, `Визор`, `Шторка`, `Медальоны`; группы «Позиция и размер», «Стиль и прозрачность», «Контент»; строки со значением, `↺`, слайдером и `−`/`+`; внизу `Сброс блока`, `Сброс всего` (2 тапа, `Точно?` на 3 с) и `📋 Копировать` (JSON в `LocalClipboardManager`, `Скопировано!` на 2 с).
- **`HudTunerPick.kt`:** добавлена цель `MEDALLIONS`, состояние подсветки `highlighted` и тонкая пунктирная рамка выбранного блока.
- **Не менялись:** `StarSystemRenderer.kt`, `StarSystem3DView.kt`, `SystemCameraController.kt`, `MapLayers.kt`, `VisorStyle.kt`, `VoidAlliancesApp.kt`, `core/`.
