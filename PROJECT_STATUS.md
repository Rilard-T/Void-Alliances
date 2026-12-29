# PROJECT_STATUS.md — Void Alliances: Starlight

Актуальный срез проекта. Полная история проходов — в `CHANGELOG.md` (ранняя — `docs/HISTORY.md`).
Лимит файла (`<= 75` строк и `<= 10 240` байт) контролирует `scripts/check_locks.py`.

## Текущее состояние (`main`)
- **База `main`:** `770b8ef` + **`V66a-1`**; ранее: `bb0bfc8` (`V65f`) + **`V65h-1`** (фикс 3D-фона `SPACE_BG_FRAG` на Adreno FP16, полосы `X=50%`, двойного отскока `[X]`, вспышки звезды/соседних планет на входе в БАЗУ, 1-кадрового пробоя 3D на ГАЛАКТИКЕ и пересвета звезды при близком зуме; синхронный атомарный автосейв `onPause`/`onStop` + ключевых мутаций; видимость `ИМПЕРИИ` на БАЗЕ и в карточках; фикс `+5ч` часов в `ОПЕРАЦИЯХ`) + **`V65g`** (хотфикс ядра: выравнивание оффлайн-часов после 24ч-капа и устранение дубля `+10 VC`, бесплатное ускорение `<= 60с` только для строек `> 2 мин`, хелперы видимых слотов и склонение лимита, доходные фракционные контракты, `summarizeBarracksQueue` и чистый текст доставки транспорта). **) + **`V65h-2`** (UI-хотфиксы после `bb0bfc8`: слоты/ускорение, казармы, флагман, транспорт, тексты, настройки; хелперы `V65g` в UI). Ранее: `de7c125` (`V65d-1`), `037ae14` (`V65e`), `bb0b89e` (`V65d-2`), `1612c9b` (`V65c`), `7de090f` (`V65b`).
- **Активный HUD:** стеклянный пак V63 (`NineSliceImage`, `androidApp/NINE_SLICE_INSETS.txt`), полноэкранные меню (`0.96f × 0.94f`), `HudTunerConfig DEFAULTS_VERSION = 15`, постоянный док `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
- **Замки регрессий:** `.agents/locked_files.txt` (`StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt`) и `// @LOCKED` в `HudChrome.kt`.

## Последние этапы
- **`[V66a-1]` — Большая Галактика на 24 системы, гиперсеть с чокпоинтами, `StarClass`, смешанные ИИ-альянсы и GOFA-газовые гиганты (`core/` + тесты + доки, без `UNLOCK`; минимальная ветка `GAS_ANOMALY` в `androidApp/.../MapLayers.kt`):**
  - Генератор `GalaxyGenerator`: 24 системы в сетке `A1..P24` (ядро `SOL`/`Kepler`/`Vega`/`Orion` сохранено), связная гиперсеть с 100% достижимостью из `SOL`, 3–5 планет на систему, градиент ценности к фронтиру; чокпоинты — варп-реле `Kepler Reach` и `Vega Drift`, пиратская цитадель `Deneb Expanse`; пиратский фронтир: `deneb`, `betelgeuse`, `regulus`, `fomalhaut`, `tarazed`, `mira`.
  - `StarClass` (Вариант A): `G`, `A`, `K`, `M`, `F`, `PULSAR`, `BINARY` влияет только на биомы и таблицу/редкость аномалий (`GAS_ANOMALY`), без скрытых боевых/экономических штрафов.
  - Смешанные ИИ-альянсы: 6 ботов в 3 межрасовых альянсах — `Vespera Compact` (`Nyx Ardent` VESPERA + `Brann Holt` AEGIS), `Aegis Accord` (`Iris Vale` AEGIS + `Krios Dain` XYLAR), `Xylar Vanguard` (`Mimir Ash` XYLAR + `Sable Vex` VESPERA); `AiEmpireExpansion.tick` (30-мин окна, детерминизм) отстраивает базы и расширяется только на свободные твёрдые планеты, соблюдая `RookieShield` и неприкосновенность домашней системы игрока.
  - Пираты строго вне альянсов: инвариант `Alliance` + отказы `PIRATES_FORBIDDEN` при создании/вступлении/приёме заявки.
  - GOFA: `Biome.GAS_GIANT` неколонизируем/незахватываем, без орбитальных слотов и построек; у газовых гигантов детерминированно повышен шанс богатых мирных газовых аномалий (разовый пакет `GAS` за вылет без складов/перевозок).
  - Сейвы: `CURRENT_SAVE_SCHEMA_VERSION = 2`; старые 4-системные сейвы схемы 1 и JSON без поля версии чисто сбрасываются в новый 24-системный сид; новые `@Serializable`-поля имеют безопасные дефолты.
  - Тесты: `Galaxy24GeneratorTest`, `AiAlliancesAndPiratesTest`, `GasGiantGofaRulesTest`, `SaveSchemaResetTest`; проверки: `./gradlew test --rerun-tasks` — **523 PASSED, 0 FAILED**; `./gradlew -p androidApp compileDebugKotlin` — BUILD SUCCESSFUL; `git diff --check` чисто; `check_locks.py` OK.
## Следующий шаг
- `V66a-2`/`V66b`: UI большой карты на 24 системы (`StarClass`, чокпоинты, кластеры альянсов) и полевая проверка на S23.
- `V65d`: масштабный рефакторинг плотности/вёрстки экранов и визуальная приёмка на устройстве.
- Правки в `StarSystemRenderer.kt`, `SystemCameraController.kt`, `Shaders.kt` выполнять только с явным `UNLOCK`.
