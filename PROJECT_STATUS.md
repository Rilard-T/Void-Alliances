# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез состояния проекта. Полная история изменений: см. [CHANGELOG.md](CHANGELOG.md) (и более ранние записи в [docs/HISTORY.md](docs/HISTORY.md)).

## Текущий этап и состояние

- **Этап:** Проход 12 (`V11-10`, переименование Kryos → Xylar Hive, индикация двигателей 3D-кораблей). Предыдущий — проход 11C (просветы корпуса, ПВО, звезда, метка флота).
- **База:** `9ee646e`; код прохода — `5b38333` (ветка `tmp/pass12-xylar-start-engines`).
- **Проверки:** `verify.sh` в этой VM прошёл после JDK 17 + Gradle 8.10.2 + Android SDK 35 из `/tmp/tools` (`gradle test --offline` — 326 тестов PASSED, `gradle -p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL, `assembleDebug` не запускался). Сам скрипт падал только на записи своего лога `/tmp/starlight-verify-test.log` (файл принадлежит другой сессии VM), поэтому те же два шага прогнаны его копией с логом в рабочей папке — «All Starlight offline checks PASSED».
- **Границы:** `.agents/skills/`, `Shaders.kt` и `.obj`-модели не изменялись; шейдеры двигателей не понадобились.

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
- **[V11-03] Исправление:** в `ObjParser.parse` (`ObjMesh.kt`) к каждой модели добавляется замкнутое **внутреннее ядро** `hullCore`: трубчатая оболочка по 24 срезам вдоль оси носа (+X), сечение — эллипс габарита среза на `CORE_INSET = 0.88`, 12 сегментов, торцы закрыты веером. Ядро лежит внутри обшивки и перекрывает щели, поэтому сквозь корпус больше не просвечивает сцена.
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
