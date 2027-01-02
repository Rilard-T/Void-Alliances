# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `6ef7f7a` (`V71a`, `saveSchemaVersion = 2`) + `V71b` (3 кольца сложности, правила одновременных вылетов, честный офлайн ИИ и захваты колоний с 5 предохранителями, «Избегать боя» и локальные Android-уведомления, без `UNLOCK=`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 16`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V71b]` — 3-слойная сложность мира, одновременные вылеты, честный офлайн ИИ/захваты, «Избегать боя» и Push-уведомления (`core/` + `androidApp/`, без `UNLOCK=`):**
  - **A. 3 кольца сложности и маркеры риска (`WorldDifficulty.kt`, `BalanceConfig.kt`, `ServerStateHelpers.kt`, `PirateCitadels.kt`, `SystemAnomalyHoloLayer.kt`, `SystemOverlays.kt`):** Кольцо 1 (`SOL`/ядро — мягкий потолок `Tier 1–2`, `<= 0.88×` / `1450`), Кольцо 2 (граница/цитадели — `+15…+35%`), Кольцо 3 (фронтир, пульсары `Vela X-1`/`Cygni-PSR`, элитные цитадели — `+60…+120%`); на карте `СИСТЕМЫ` мирные аномалии окрашены в циан/изумруд, боевые — янтарь/красный с 1–3 точками/шевронами риска (**0 аллокаций в `DrawScope`**).
  - **B. Одновременные вылеты на одну цель (`MissionResolutionResolver.kt`):** обычные аномалии — гонка за финиш по `(orbitEndsAt, missionId)`, проигравший в тот же тик получает «Цель уже зачищена» и без потерь уходит в `RETURNING`; пульсары — орбитальный перехват враждебных флотов через `CombatEngine` с трофеями по `salvageCapacity`; планеты — строгое разрешение в порядке `(arrivalTime, missionId)` против нового владельца и оставшегося гарнизона.
  - **C. Честный офлайн ИИ и захваты с 5 предохранителями (`AiWorldOps.kt`, `ActiveRaid.kt`, `RaidIntel.kt`, `OfflineProgress.kt`, `OfflineSummaryDialog.kt`):** летящие атаки ИИ не отменяются в офлайне, долетают с `BattleReport` и отражаются в «Пока вас не было» (включая потерянные колонии), не более 1 новой атаки за офлайн; захват колоний ИИ только при `>= 3` колониях, снятом `RookieShield` и `HQ >= 4` (`SOL` неприкосновенна всегда, марш `45–90 мин` при `1x`, щит передышки `8–12 ч` в `postAssaultShieldUntilMs`, повреждённые здания `CaptureDamage` и скромный стартовый гарнизон в окне реванша).
  - **D. «Избегать боя» и Android-уведомления (`Flagship.kt`, `FlagshipOps.kt`, `GameApiService.kt`, `FleetFlagshipCard.kt`, `AttackNotificationScheduler.kt`, `AttackNotificationReceiver.kt`, `TopTelemetryBar.kt`, `AndroidManifest.xml`):** флаг `avoidCombat` уводит флагман с ангаром целым на ближайшую безопасную колонию (или в резерв) до боя; локальные уведомления об атаках через `AlarmManager` + `BroadcastReceiver` с запросом `POST_NOTIFICATIONS` на Android 13+ и тумблером в `НАСТРОЙКИ`.
  - **Тесты и проверки:** обновлены `AiOfflineSettlementV69Test`, `AiPlayerFairnessV69Test`, `Pass16BeaconsCitadelsTest` и добавлен `V71bLivingWorldAndOfflineAiTest`; `test --offline --rerun-tasks` — **580 PASSED, 0 FAILED**; `-p androidApp compileDebugKotlin --offline --rerun-tasks` — **BUILD SUCCESSFUL, 0 предупреждений**; `git diff --check` и `python scripts/check_locks.py` OK.
- **`[V71a]` — системный ребаланс экономики/боя и 4 P2-фикса QA `0.1.454-afb03f3` (`6ef7f7a`, `core/` + `androidApp/`, без `UNLOCK=`):**
  - Явные трюмы `CARGO` и трофейный отсек (`QA-12`: `cargoCapacity(CARRIER) == 0`), межзвёздное топливо `GAS`, анти-инфляция наград и кривая цен `1.72×` с ур. 4+, контр-матрица `×1.45`, `30 FPS` в покое на `БАЗЕ`, тост `ТРОФЕИ`. **572 PASSED, 0 FAILED**.
- **`[V70e]` — структурная декомпозиция `VoidAlliancesApp.kt` + QA **GO** `0.1.454-afb03f3` (`afb03f3`, `androidApp/`, без `UNLOCK=`):**
  - Монолит `VoidAlliancesApp.kt` (`2 179` строк) разбит на 6 модулей; живой QA-прогон `0.1.454-afb03f3` подтвердил **GO** (0 крашей, 0 `GL_ERROR`).

## Следующий шаг
- Живой QA-прогон `V71b` (проверить маркеры риска аномалий в `СИСТЕМЕ`, тумблер «Избегать боя» в `ФЛОТ → ФЛАГМАНЫ`, тумблер «Уведомления об атаках» в `НАСТРОЙКИ` и офлайн-сводку при налётах ИИ).
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
