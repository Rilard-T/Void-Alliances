# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез состояния проекта. Полная история изменений: см. [CHANGELOG.md](CHANGELOG.md) (и более ранние записи в [docs/HISTORY.md](docs/HISTORY.md)).

## Текущий этап и состояние

- **Этап:** Проход 11C (`V11-03`, `V11-11`, `V11-12`, `V11-13`) — диагностика просветов корпуса 3D-флагмана, площадка ПВО на сфере, радиус звезды, привязка метки орбитального флота к кораблю. Предыдущий — проход 11B (UI-полировка).
- **База:** `e14ad76`; код прохода — `5300895` + фикс сборки `4cfe91e` (ветка `tmp/pass11c-3d-star-ship-badge`).
- **Проверки:** `verify.sh` в этой VM прошёл после установки JDK 17 + Gradle 8.10.2 + Android SDK 35 в `/tmp` (`Core unit tests` и `compileDebugKotlin --offline` — BUILD SUCCESSFUL, `assembleDebug` не запускался). Первый CI-прогон (`Build & Sign APK` #204) упал на `compileDebugKotlin`: Kotlin 2.1 запрещает запятые в условиях `when` без субъекта — исправлено на `||`. После фикса `Build & Sign APK` на `4cfe91e`: зелёный (`build` + `publish-ota` — SUCCESS).
- **Границы:** `core/`, экраны модалок/меню, `Shaders.kt`, `ScreenProjection.kt`, `MeshProvider.kt` и `.agents/skills/` не тронуты.

## Проход 11C — корпус флагмана, ПВО, звезда, метка флота (`V11-03`, `V11-11`, `V11-12`, `V11-13`)

- **[V11-03] Причина просветов:** меши `assets/models/<faction>_<class>.obj` — не замкнутая оболочка, а набор панелей (у `kryos_carrier.obj` 6000 треугольников и **11098 граничных рёбер** при 0 немногообразных; у `aegis_carrier` — 9860, у истребителей 3.9–4.9 тыс.). Код и шейдер чистые: индексы грузятся как `GL_UNSIGNED_INT` (`MeshProvider.kt`), дедупликация `ObjParser` убирает только точные копии треугольников, в `SHIP_FRAG` нет `discard`, альфа всегда `1.0`. Значит фон/звезда/планета видны через реальные щели между панелями.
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

- `4cfe91e` — `fix(render): pass 11C build — || instead of commas in subject-less when`
- `5300895` — `fix(render): pass 11C — closed hull core, surface AA site, bigger star, ship-bound fleet badge`
- `e14ad76` — `docs(status): record pass 11B UI polish and CI run 202`
- `d47057a` — `ui(hud): pass 11B — contracts header, free speedup label, ops rows, empty slot, disabled contrast`
- `cd2cecf` — `docs(status): record pass 11A render fixes and CI run 200`
- `d1ab06a` — `fix(render): declare PLANET_RENDER_RADIUS before dependent constants`
- `330f340` — `fix(render): pass 11A — opaque planets, orbit depth, Kryos hull, star light, fleet markers`
- `000a8a8` — `docs(status): record pass 10 exit confirmation`

## Открытый фокус следующего шага

- Проверить на устройстве/эмуляторе проход 11C: корпус носителя без просветов на крупном плане (особенно крылья и корма), площадка+турель ПВО на поверхности под выноской `[щит] N`, звезда не наезжает на первую орбиту, метка флота стоит на самом корабле и без пустого круга.
