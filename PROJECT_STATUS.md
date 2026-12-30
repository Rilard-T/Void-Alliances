# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `e07d8f7` (`V68`) + гигиена мёртвого кода `V66–V67` (балансный проход `core/`: закрыты эксплойты контрактов/разведки/сканера, 6-часовой детерминированный респавн и ап наград пульсаров, паритет пиратских цитаделей, доктрины видов `8%` и смягчённый `biomeAffinity`, симметрия ИИ-кластеров, логистика `A ↔ B`, единый лимит флагманов по Уровню Командира и ресурсные пакеты вех).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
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
- **`[V67d]` — Устранение 500-мс холостого `persist`, ленивый `ActiveOperationsHud` и дочистка 120 Гц Compose (`2253cfb`, `core/` + `androidApp/`, без `UNLOCK=`):**
  - **A. Тик и троттлинг `persist` (`VoidAlliancesApp.kt`, `MainActivity.kt`, `LocalAuthoritativeServer.kt`, `LocalAuthoritativeServerTest.kt`):** убран дублирующий 500-мс цикл `getPlayerState()` из `VoidAlliancesApp.kt`; единый 1000-мс `startAutoTick` запускается в `MainActivity` строго между `onResume`/`onPause`. В `LocalAuthoritativeServer`: no-op `getPlayerState()` не пересобирает `clientState` и не публикует `_state`; все мутации игрока и значимые завершения пишутся на диск немедленно; чисто ресурсные фоновые тики троттлятся интервалом 15 с + `flushPersist()` в `MainActivity.flushSaveSync()`.
  - **B. Ленивый `ActiveOperationsHud.kt` и `HudChrome.kt` / сцены (`StarSystem3DView.kt`, `BaseHudSection.kt`, `ActionDrawerObjects.kt`, `SystemHudSection.kt`, `GalaxyHudSection.kt`):** в свёрнутом `ActiveOperationsHud` считаются только `totalOps`/`hasThreat`; `PrologueHudChip`/`HudCalmChip` перенесены в `drawBehind`/`graphicsLayer`; `UnifiedBottomDock`/`VisorEdges`/`GlassPanelBg` кэшируют графику; 7+ выборок `scene` и списки верхних баров стабилизированы через `remember`.
  - Проверки: `test --offline --rerun-tasks` — **544 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.

## Следующий шаг
- Полевая проверка `V67d` + `V68` на Galaxy S23 после сборки APK в GitHub Actions.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
