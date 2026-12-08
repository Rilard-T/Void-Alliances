# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез состояния проекта. Полная история изменений: см. [CHANGELOG.md](CHANGELOG.md) (и более ранние записи в [docs/HISTORY.md](docs/HISTORY.md)).

## Текущий этап и состояние

- **Этап:** Проход 11A (`V11-01..V11-04, V11-09`) — 3D-рендер планет, орбит, корпус Kryos, солнечный свет и маркеры флота на карте системы. Предыдущий — проход 10 (`V10-01`, подтверждение выхода).
- **База:** `000a8a8`; код прохода — `330f340` и хотфикс `d1ab06a` (ветка `tmp/pass11a-3d-and-map`).
- **Проверки:** `verify.sh` в облачной VM локально не запускался (нет JDK/Gradle/Android SDK и нет root). Проверка — `Build & Sign APK` #200 в GitHub Actions на `d1ab06a`: `BUILD SUCCESSFUL` (`gradle test`, `assembleRelease`, подпись). Первый прогон #199 упал на `Variable 'PLANET_RENDER_RADIUS' must be initialized` — константа объявлена до зависимых от неё (`d1ab06a`).

## Проход 11A — 3D-рендер, освещение и маркеры (`V11-01..V11-04, V11-09`)

- **[V11-01] Непрозрачные планеты и орбиты:** перед сферами планет жёстко сбрасывается GL-состояние (`glDisable(GL_BLEND)`, `glEnable(GL_DEPTH_TEST)`, `glDepthMask(true)`, `glEnable(GL_CULL_FACE)`, `glCullFace(GL_BACK)`, `glFrontFace(GL_CCW)`); сфера планет в `MeshProvider.sphere` перевёрнута в CCW-снаружи. Атмосфера/ось вращения и орбитальные кольца рисуются после сфер с `GL_DEPTH_TEST` и `glDepthMask(false)` — диск планеты перекрывает орбиту (`StarSystemRenderer.kt`, `MeshProvider.kt`).
- **[V11-02] Патруль и зум:** `SAFE_ORBIT_RADIUS` и радиусы патрулей привязаны к `PLANET_RENDER_RADIUS` (1.75×/1.85×/1.90×), `MIN_ZOOM_DISTANCE` = 4×, `FOCUS_ZOOM_DISTANCE` = 6×, `SHIP_FOCUS_ZOOM_DISTANCE` = 5× радиуса; при `zNear = 0.30` сфера в фокусе не срезается ближней плоскостью (`StarSystemRenderer.kt`).
- **[V11-03] Корпус Kryos:** у 3D-кораблей отключено `GL_CULL_FACE` (двусторонний рендер, нормаль разворачивается по `gl_FrontFacing` в `SHIP_FRAG`), включены `glDepthMask(true)` и `alpha = 1.0`; в `ObjMesh.kt` добавлена дедупликация дублирующихся/встречных копланарных треугольников по вершинам с допуском `1e-4` (`ObjMesh.kt`, `StarSystemRenderer.kt`).
- **[V11-09] Свет звезды:** `uLightDir` для планет системы теперь `normalize(starPos - planetPos)` вместо фиксированного наклона — дневная сторона обращена к звезде, ночные огни на теневой. Пресеты освещения `БАЗА` (`PlanetLightSettings`) и свет 3D-кораблей не тронуты (`StarSystemRenderer.kt`).
- **Якорь ПВО на `БАЗА`:** выноска слота ПВО проецируется на поверхность шара через `modelMatrix`, как остальные слоты, а не на геостационарную орбиту (`PlanetRenderer.kt`).
- **[V11-04] Маркеры флотов и подписи:** `ScreenProjection` публикует `planetScreenRadiusPx` под текущий зум; маркеры флота выносятся за диск (`радиус + 14 dp`, внешние кольца шире), подпись планеты — над верхним краем диска (`радиус + 8 dp`); при уходе планеты-якоря за экран или за камеру маркеры скрываются вместо `coerceIn` к краю (`ScreenProjection.kt`, `StarSystemRenderer.kt`, `MapLayers.kt`).

## Последние коммиты в `main`

- `000a8a8` — `docs(status): record pass 10 exit confirmation`
- `33a602b` — `ui(hud): pass 10 — confirm exit on root Back press`
- `790be53` — `fix(ui): add missing verticalScroll import in FleetTroopScreen`
- `67f6a93` — `feat(core,ui): pass 8B — empire overview, assault troop load, base info repair, SpeedupRules`

## Открытый фокус следующего шага

- Проверить на устройстве/эмуляторе проход 11A: непрозрачные планеты, орбиты за диском, корпус Kryos без просветов, дневная сторона к звезде, маркеры флотов вне дисков.
