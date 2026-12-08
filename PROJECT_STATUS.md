# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез состояния проекта. Полная история изменений: см. [CHANGELOG.md](CHANGELOG.md) (и более ранние записи в [docs/HISTORY.md](docs/HISTORY.md)).

## Текущий этап и состояние

- **Этап:** Проход 10 (`V10-01`) — подтверждение выхода по системной кнопке «Назад» на корневом уровне; предыдущий проход 9 (`V9-01..V9-15`) — полировка 3D-рендера, орбит и HUD.
- **База:** `9fc7f7f` (ветка `tmp/pass10-exit-confirm`, fast-forward в `origin/main`).
- **Проверки:**
  - `bash .agents/skills/starlight-verify-and-push/scripts/verify.sh` — `BUILD SUCCESSFUL` (`gradle test --offline` + `gradle -p androidApp compileDebugKotlin --offline`, без `assembleDebug`).

## Последние коммиты в `main`

- `33a602b` — `ui(hud): pass 10 — confirm exit on root Back press`
- `790be53` — `fix(ui): add missing verticalScroll import in FleetTroopScreen` (хотфикс красной сборки APK)
- `ccb2322` — `Temporary`
- `4b94479` — `Fix UI tail`
- `67f6a93` — `feat(core,ui): pass 8B — empire overview, assault troop load, base info repair, SpeedupRules`
- `3a99d24` — `ui(hud): pass 8A — colony slot registry, tabletop system scale`
- `6874f0c` — `ui(hud): pass 7B — resource/stat icons, compact headers, clean map arcs`

## Краткая сводка Прохода 9 (V9-01..V9-15)

- **[V9-12] Защита своих колоний:** определение своих планет по полному списку колоний (`ownedPlanetIds`) в `VoidAlliancesApp.kt` и `ActionDrawer.kt` (только `ПЕРЕБРОСКА ФЛОТА` и `ТРАНСПОРТ`), серверный запрет `ATTACK`/`SPY` на любую свою колонию в `LocalAuthoritativeServer.kt` и unit-тест в `LocalAuthoritativeServerTest.kt`.
- **[V9-01, V9-02, V9-03, V9-04, V9-13] 3D-рендер и орбиты:** согласованный CCW-winding и `glPolygonOffset` + clamp UV без mipmap + полусферический ambient для кораблей (`ObjMesh.kt`, `TextureProvider.kt`, `Shaders.kt`, `StarSystemRenderer.kt`); удаление 3D-станции ПВО с орбиты (`PlanetRenderer.kt`) и расширенное описание ПВО (`BuildingEffects.kt`); безопасный орбитальный радиус торможения `1.55×`, плавный `smoothstep`, тангенциальный полёт на орбите и разворот носом вперёд при возврате; уменьшение радиуса и яркости короны звезды и увеличение масштаба 3D-планет в системе (`MaterialProvider.kt`, `StarSystemRenderer.kt`).
- **[V9-05, V9-06, V9-07] Карта системы и HUD без мёртвых зон:** орбитальные маркеры флотов и миссий по компактной дуге вокруг планеты-якоря, однострочные плавающие подписи планет и доработанные 3D-выноски слотов без префикса `L` с цветовой кодировкой (`MapLayers.kt`); исключение закрытой правой шторки из hit-test и `wrapContentSize()` левой колонки (`VoidAlliancesApp.kt`, `AdaptiveHudScaffold.kt`, `ActiveOperationsHud.kt`).
- **[V9-08, V9-09, V9-10, V9-11, V9-14, V9-15] Вёрстка и локализация (`800×360` при `1.0f`/`1.3f`):** сужение `ActionDrawer` (`330–350 dp`), компактные `30 dp` чипы `ПУСТОЙ СЛОТ`, фикс обрезки `ДАННЫХ РАЗВЕДКИ НЕТ`, удаление англицизмов (`SPY`, `READY`) и `(0 VC)` у завершённых миссий (`ЗАБРАТЬ ОТЧЁТ` / `ЗАВЕРШИТЬ МИССИЮ`), причины блокировки в Верфи, `ДЕМОНТАЖ ПВО НЕДОСТУПЕН`, повышение контраста неактивных кнопок и уплотнение `TopTelemetryBar.kt`, спокойная палитра удержанных секторов `HELD` в `BattleReplayHud.kt` и фильтрация фейковых AI-реплик в `AllianceChatModal.kt`.

## Хотфикс красной сборки (CI #196)

- **Симптом:** прогон `Build & Sign APK` #196 (`main`, `ccb2322`) красный; ядровые unit-тесты (`Core unit tests`) проходят, падает шаг `Build release APK` (`gradle assembleRelease`).
- **Причина:** коммит `4b94479` (`Fix UI tail`) обернул тело `FlagshipRenameDialog` в `Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()))`, но импорт `androidx.compose.foundation.verticalScroll` не добавил (в файле были только `horizontalScroll` и `rememberScrollState`). Задача `:compileReleaseKotlin` падала с `Unresolved reference 'verticalScroll'` в `FleetTroopScreen.kt:428`.
- **Где применено:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/FleetTroopScreen.kt` — добавлен импорт `androidx.compose.foundation.verticalScroll`.
- **Проверки (JDK 17, Gradle 8.9, android-35 / build-tools 35.0.0):**
  - `gradle test` — `BUILD SUCCESSFUL` (весь набор unit-тестов ядра, `0` ошибок).
  - `gradle -p androidApp assembleRelease` — `BUILD SUCCESSFUL` (локальное воспроизведение шага CI, включая `minifyReleaseWithR8` и `lintVitalRelease`; APK собирался только для проверки хотфикса и в репозиторий не попадает).
- **Коммит в `main`:** `790be53`.

## Проход 10 — подтверждение выхода (V10-01)

- **Где:** `androidApp/src/main/kotlin/com/voidalliances/app/ui/VoidAlliancesApp.kt` — состояние `showExitConfirm`, корневой `BackHandler` и диалог `ExitConfirmDialog` (`VisorPanelShell` + `VisorModalHeader`, кнопки `ОСТАТЬСЯ` / `ВЫЙТИ`) в верхнем модальном слое (`zIndex(40f)`); `@Preview` на `800×360` при `1.0f` и `1.3f`.
- **Поведение «Назад»:** пока открыт модальный слой, `ActionDrawer`, стартовый профиль или OTA-оверлей (`overlayOpen`), перехват выключен и «Назад» закрывает эти слои штатным путём; на корневом уровне он открывает подтверждение, а `ВЫЙТИ` завершает текущую `Activity`.
- **Коммит в `main`:** `33a602b`.

## Открытый фокус следующего шага

- Сборка APK Прохода 10 в GitHub Actions и проверка подтверждения выхода на устройстве/эмуляторе.
