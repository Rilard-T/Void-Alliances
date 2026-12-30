# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `e07d8f7` (`V68`) + гигиена мёртвого кода `V66–V67` (балансный проход `core/`: закрыты эксплойты контрактов/разведки/сканера, 6-часовой детерминированный респавн и ап наград пульсаров, паритет пиратских цитаделей, доктрины видов `8%` и смягчённый `biomeAffinity`, симметрия ИИ-кластеров, логистика `A ↔ B`, единый лимит флагманов по Уровню Командира и ресурсные пакеты вех).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V68b-1]` — аудит отображения enum/`Resources` и вёрстка под `fontScale = 1.3f` (без `UNLOCK=`):**
  - **A. Ядро (`core/`):** убраны внутренние `GOFA`-термины из пользовательских текстов; `ShipType`/`AnomalyType`/`MissionType`/`BuildingType`/`CommanderXpSource` выводятся через `displayName`; добавлен `Resources.formatCompact()` (`MTL … · GAS … · CRY …`) и применён в ошибках флота, флагмана, стройки, ремонта, технологий и событий; в текстах ошибок вместо id планеты/заказа — имена и понятные подсказки; `voidCores` → `VC (премиум-валюта)`, `stellarCredits` → `SC (кредиты)`.
  - **B. Доктрины и предупреждение:** `+6%/+7%` в профиле и подписи доктрин в стартовом диалоге считаются динамически из `FactionBonus` (`+8%`); устранено предупреждение компилятора в `BattleReplayHud.kt`; fallback названия исследования в `TechScreen.kt`; вкладка/подпись `РАСА` → `ВИД` в `DevMenuDialog.kt`.
  - **C. Вёрстка `fontScale = 1.3f`:** `ActionDrawerPlanet.kt` (кнопки/строки/ellipsis), `FleetTroopScreen.kt` (статус и причина паузы авто-маршрута), `VisorChipsAndWidgets.kt` (тост), `VisorProfileDialog.kt` (вехи), `GalaxySearchFilter.kt` (вкладки, списки, владелец), `DebugLogOverlay.kt` и `ThermalMonitorOverlay.kt` (шапка и строки телеметрии).
  - Проверки: `test --offline --rerun-tasks` — **551 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL (0 предупреждений в `BattleReplayHud.kt`); `git diff --check` чисто; `python scripts/check_locks.py` OK.
- **`[Гигиена VisorStyle]` — чистая декомпозиция `VisorStyle.kt` (3307 строк) на 8 модулей `com.voidalliances.app.ui` (без `UNLOCK=`):**
  - Корень `VisorStyle.kt` (`VisorColors`, `VisorType`, палитры, `UiThemeMode`, локали, `format*`, формы) + 7 файлов: `VisorSurfacePrimitives.kt`, `VisorHeaderAndText.kt`, `VisorProfileDialog.kt`, `VisorCosmeticDialogs.kt`, `VisorPressAndButtons.kt`, `VisorChipsAndWidgets.kt`, `VisorTabStripAndLocalization.kt`.
  - Логика, тексты, цвета, сигнатуры и публичный API не менялись; `private → internal` только для `formatEchoRatePerHour`, `LocalInsideModalBackdrop`, `LocalVisorModalCompact`, `VisorPressSurface`. Обновлены `repo-map.md` и `PROJECT_STATUS.md`.
  - Проверки: `./gradlew test` — **551 PASSED, 0 FAILED**; `./gradlew -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` чисто; `python3 scripts/check_locks.py` OK.
- **`[Гигиена V66–V67]` — удаление подтверждённо мёртвого UI/кода и синхронизация `repo-map.md` (без `UNLOCK=`):**
  - Удалены 3 файла с нулём внешних вызовов: `AdaptiveHudScaffold.kt`, `hud/HudPreview.kt`, `render/PlanetLighting.kt`; из `repo-map.md` убраны их упоминания.
  - Удалены невызываемые хелперы: `BattleReplayHud.kt` (`defaultLinePoint`, `isAttackerSquad`, `holoUnitPosition`, `bezierPoint`), `ContractsScreen.kt` (`BoxDivider`, `brokerFaction`, `formatResources`), `TechScreen.kt` (`formatTechCost`, `formatTechStock`), `HudChrome.kt` вне `@LOCKED` (`TopButtonPng`, `topButtonSrcRect`, `dockIcon`), `HudChromeBits.kt` (`SystemProtectorateBadge`), `CommanderProfile.kt` (`formatMultiplier`).
  - Проверки: `test --offline --rerun-tasks`, `-p androidApp compileDebugKotlin --offline`, `git diff --check`, `python scripts/check_locks.py` — все пройдены.
- **`[V68]` — Баланс-аудит `core/`: закрытие P1-эксплойтов, 6ч респавн пульсаров, доктрины `8%` и паритет ИИ-кластеров (`core/`, без `UNLOCK=`):**
  - **A. Закрытие P1-эксплойтов (`Contracts.kt`, `CommanderProgression.kt`, `MissionResolutionResolver.kt`, `BalanceConfig.kt`, `EventSpawnRules.kt`, `ServerStateHelpers.kt`, `GameStateSeed.kt`):** `REFRESH_WINDOW_MS` 15→60 мин, убран мгновенный авто-рефилл при `issuedCounter > 0`, после `deliver()` выставляется реальный `cooldownUntil` (15–60 мин по тиру/объёму); `RECON` снижен до `2 XP` и `+10 SC` с сохранением телеметрии; `scannerCooldownMs` 120→600 с, `maxActivePerSystem` 5→2, `gasAnomalyReward` 2 400→900 GAS, `ASTEROID_CACHE` 2 500/1 200/400→1 200/600/200.
  - **B. Живые пульсары и паритет цитаделей (`ServerTickResolver.kt`, `ServerStateHelpers.kt`, `GameStateSeed.kt`, `GameState.kt`, `BalanceConfig.kt`):** добавлен детерминированный 6-часовой респавн рейдовых аномалий в `StarClass.PULSAR` (`lastPulsarRespawnAt = 0L` для сейв-совместимости); награды подняты до `Vela X-1` `5 200/2 600/1 300`, `Cygni-PSR` `3 800/1 800/1 000`; базовые награды `PirateCitadelRules` снижены вдвое до `4 500/3 800/1 800`.
  - **C. Доктрины `8%`, биомы и ИИ-кластеры (`Faction.kt`, `Economy.kt`, `GalaxyGenerator.kt`):** все `FactionBonus` приведены к `1.08` (`+8%`); `biomeAffinityMultiplier` смягчён до `1.08 / 1.04 / 0.92`; `system_antares` убран из `alliance_aegis`, `system_spica` добавлен в `alliance_xylar`.
  - **D. Логистика, флагманы и вехи (`BalanceConfig.kt`, `Ship.kt`, `CommanderProgression.kt`):** `CargoRouteRules.minIntervalMs` 300→60 с, трюм `CARGO MK1` 800→1 000; `FlagshipLimitRules.combinedLimitFor` уважает потолок `commanderLimitFor` без обхода через `maxOf`; добавлены ресурсные пакеты вех на уровни `4–8, 10, 12, 15, 18`.
  - Проверки: `test --offline --rerun-tasks` — **551 PASSED, 0 FAILED** (+7 регрессионных тестов в `V68BalanceAuditTest.kt`, обновлены 10 старых тестов); `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
## Следующий шаг
- Полевая проверка `V67d` + `V68` на Galaxy S23 после сборки APK в GitHub Actions.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
