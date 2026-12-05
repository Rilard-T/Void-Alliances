# Void Alliances: Starlight — Выводы, дизайн-гайд и план развития UI/Арта

> Документ объединяет аудит текущей реализации (`core` + `androidApp`), дизайн-систему в духе *Galaxy on Fire: Alliances*, правила адаптации под разные экраны Android и пошаговый план внедрения.

---

## 1. Жёсткие архитектурные ограничения (не нарушать)

1. **Никакого 3D-рендера боя и кокпитов:** бои отображаются только через тактический Compose UI (`BattleReplayHud.kt`, `GroundAssaultPanel` / `HOLO-TABLE`, `BattleSummaryDialog`).
2. **Косметика — только планеты и звёзды:** в профиле и OTA развиваются скины планет (атмосферы, ночные огни городов, орбитальные кольца/лифты) и звёзд (спектры, короны, двойные звёзды, свечение туманностей), без косметики кораблей.
3. **Неприкосновенность контрактов `core`:** не разрывать `ServerTransport`, `GameServer`, `LocalAuthoritativeServer`, сохранять `@Serializable` с безопасными дефолтами и детерминизм по `seed`.
4. **Структура файлов:** не дробить `.kt`-файлы на `.chunks`.
5. **Дисциплина сборки и статуса:** перед коммитом прогонять `gradle clean test --offline` и `gradle -p androidApp clean assembleDebug --offline`, после крупных правок обновлять `PROJECT_STATUS.md`.

---

## 2. Выводы по текущей реализации UI и адаптивности

### Что уже сделано хорошо
* **Шапка (`TopTelemetryBar`):** переведена на `BoxWithConstraints` с единым `Row` из 3 секций и порогом компактного режима (`560dp`).
* **Модальные окна:** ограничены процентно (`fillMaxWidth(0.84f..0.94f)` + `widthIn/heightIn`) с плотной подложкой (`alpha 0.97f`), чтобы не просвечивали и не прокликивались нижние кнопки.
* **`ActiveOperationsHud`:** ширина ограничена `fillMaxWidth(0.62f).widthIn(max = 248.dp)`, высота контента вычисляется динамически.
* **Полоса колоний:** переведена в горизонтальную прокручиваемую полосу вместо вертикальной колонки.

### Главные уязвимости на реальных устройствах
Сейчас вёрстка настроена под эталонный телефон в `sensorLandscape` (~360dp высоты). На парке реальных Android-устройств (особенно с учётом того, что визуальная проверка на девайсах ещё не проводилась) есть 5 рисков:

1. **Жёсткие «магические» отступы вместо связного каркаса:**
   Фиксированные смещения (`top = 44.dp`, `bottom = 40.dp`, `end = 180.dp`, `(maxHeight - 217.dp).coerceIn(48.dp, 195.dp)`) не связаны между собой.
   * При системном `fontScale = 1.2–1.3` шапка станет выше `44.dp` и HUD начнёт наезжать на неё.
   * На планшетах/складных экранах (`600–800dp`) `ACTIVE OPS` останется зажатым в `195.dp × 248.dp`.
   * В split-screen или на компактных экранах (`< 320dp` высоты) формула сожмёт `ACTIVE OPS` до нечитаемых `48.dp`.
2. **Нет учёта `WindowInsets` (`DisplayCutout` и жестовой панели):**
   В `sensorLandscape` фронтальная камера и системные жесты находятся слева/справа (`30–50dp`). Без `safeDrawingPadding()` крайние кнопки и левая колонка рискуют попасть под «чёлку» или закругление экрана.
3. **Плавающие `Box`-слои с абсолютным `Alignment`:**
   На разных соотношениях сторон (`16:9` vs `20:9` vs `4:3`) зазоры между полосой колоний (`end = 180.dp`) и правыми кнопками ведут себя непредсказуемо.
4. **Отсутствие адаптации узких/многооконных режимов для панелей:**
   Выдвижная шторка `ActionDrawer` при ширине окна `< 560dp` в 2-колоночном виде станет слишком узкой для степперов `[-1] [ N ] [+1] [MAX]`.
5. **Нет визуального прогона `@Preview` под матрицу экранов:**
   Ошибки вёрстки отлавливаются только постфактум.

---

## 3. Дизайн-система `VisorStyle` (в стиле GoF: Alliances)

### Цветовая палитра и фракции
* **Глубокий фон панелей:** `#070B14` (`alpha 0.95–0.97` для модалок, `0.90–0.92` для HUD).
* **Фракционные акценты (рамки, скобки, сетка, подсветка активных чипов):**
  * **Aegis Union:** `#38BDF8` (тактический циан) + `#94A3B8` (сталь).
  * **Vespera Pact:** `#2DD4BF` (изумруд) + `#F59E0B` (янтарь).
  * **Kryos Dominion:** `#818CF8` (крио-индиго) + `#E0F2FE` (ледяной белый).
* **Семантика (единая для всех фракций):**
  * `MTL`: `#CBD5E1` · `GAS`: `#34D399` · `CRY`: `#A78BFA` · `VC`: `#FBBF24`
  * Угроза / Атака / `PIRATE_RAID`: `#FB7185`
  * Текст: `#E2E8F0` (основной), `#94A3B8` (вторичный), цифры таймеров — с `fontFeatureSettings = "tnum"` (чтобы не «прыгали» при тике).

### Фирменная геометрия контейнеров (`VisorPanel`)
Все карточки HUD, `ActionDrawer`, `FleetTroopScreen` и диалоги сводки стоит перевести на единый контейнер `VisorPanel`:
* Скошенные под `45°` углы (`TacticalChamferShape`, верхний левый + нижний правый на `8–10dp`).
* Тонкая техническая сетка/сканлайны на фоне (`alpha = 0.04f`).
* Яркие угловые скобки (HUD brackets) по диагональным углам.

---

## 4. Советы по UI ключевых экранов

### 4.1. Главный экран (`SYSTEM` / `BASE`)
* **Центр должен «дышать»:** вся сцена (`StarSystem3DView` / `Planet3DView`) рендерится edge-to-edge под HUD, а HUD располагается строго по периметру через связный `Column`/`Row`-каркас с прозрачным `Spacer(Modifier.weight(1f))` в центре.
* **Прицел выбранной планеты:** вокруг активной планеты на орбите — тонкая пунктирная окружность с 4 медленно вращающимися засечками + мини-бейдж статуса (`HQ3 · 🛡`).
* **Траектории флотов (`StarSystemRenderer` / `MapLayers`):**
  * Градиентный след маршрута (от тусклого хвоста к яркому носу маркера).
  * Чёткие теги: `ATT`, `TRAN`, `DEPL`, `COL`, `SPY`, `RET`.
  * Для `ARRIVED` — статичная точка парковки + мягкое пульсирующее кольцо (без орбитального кружения).
* **Бейджи уведомлений в правом столбце:** счётчик непрочитанных на `АЛЬЯНС` и точка нового события (бой/`PIRATE_RAID`) на `ЖУРНАЛ`.

### 4.2. Шторка вылета (`ActionDrawer`) и «Флот и десант» (`FleetTroopScreen`)
* **Адаптивная сетка внутри шторки:**
  * На экранах шириной `>= 600dp` — **2 колонки** (слева: источник, `★ ФЛАГМАН` и состав кораблей; справа: десант, груз, вместимость и запуск), чтобы всё помещалось в `360dp` высоты без длинного скролла.
  * На экранах `< 600dp` — автоматическое переключение в **1 колонку** со скроллом.
* **Читаемость состава:**
  * Явная цветовая плашка роли юнита (`[ПЕРЕХВАТ]`, `[ШТУРМ]`, `[НОСИТЕЛЬ]`, `[ТРАНСПОРТ]`).
  * Сегментированный индикатор загрузки ангара/десанта (кубиками) + явная строка причины, если отправка заблокирована (нет авианосца-флагмана, превышен лимит веса, недостаточно десанта для захвата).
  * Золотая/фракционная рамка у выбранного `★ ФЛАГМАНА`.

### 4.3. Тактический экран боя (`BattleReplayHud` / `HOLO-TABLE` / `BattleSummaryDialog`)
* **Тактическая 2D-голограмма в `GroundAssaultPanel`:** лёгкая `Canvas`-схема планеты с секторами (`A / B / C`), прогресс-барами захвата и живыми счётчиками `Атакующий / Гарнизон` (полностью в рамках Compose, без 3D-рендера боя).
* **Сводка боя (`BattleSummaryDialog`):** чёткое цветовое разделение исходов — `ПОБЕДА // ПЛАНЕТА ЗАХВАЧЕНА`, `ПЛАНЕТА НЕ ЗАХВАЧЕНА · ДЕСАНТ НЕ ВЫСАЖЕН`, `ПЛАНЕТА НЕ ЗАХВАЧЕНА · РОДНАЯ СИСТЕМА ЗАЩИЩЕНА` (при `homeSystemProtected = true`).

---

## 5. Советы по артам, текстурам и OTA-пайплайну (`ota-assets`)

### 5.1. Скины планет (`PlanetRenderer` / `PlanetTextureCatalog`)
Чтобы не раздувать `OtaManifest.json` и `ota-pack.zip`, используйте **композитный слоевой подход**:
1. **Базовая текстура поверхности (`albedo`):** `512×256` или `1024×512` equirectangular (лава, лёд, пустыня, океан, техно-мир).
2. **Ночные огни городов (`emissive`):** отдельная ч/б маска, которая светится только на теневой стороне планеты (можно включать/усиливать по уровню HQ или косметическому скину).
3. **Облака:** полупрозрачный слой, вращающийся с небольшим сдвигом скорости относительно поверхности.
4. **Атмосфера:** шейдерный ободок (Fresnel glow) по краю сферы, цвет которого задаётся параметром скина в `CosmeticCatalog`.
5. **Орбитальные кольца и лифты:** одна компактная текстура кольца/дуги с альфа-каналом на диске вокруг планеты.

### 5.2. Скины звёзд и систем (`StarSystemRenderer`)
* Разные **спектры и короны звёзд** (голубой гигант, жёлтый карлик, красный карлик, пульсар) через параметризованный шейдер короны и bloom-ореола.
* **Двойные звёзды:** орбитальная пара в центре системы с общим барицентром.
* **Фоновые туманности:** 3–4 лёгких бесшовных градиентно-шумовых фона в `ota-assets` для привязки к секторам/фракциям.

### 5.3. Технические стандарты под Android OTA
* **UI-иконки (классы кораблей, ресурсы, бейджи):** вектор (`ImageVector`/SVG) — идеально чёткие на любом DPI (`mdpi`..`xxxhdpi`) и минимальный вес.
* **Текстуры планет/туманностей:** сжатый `WebP` (или `KTX2 / Basis Universal`, если подключён в рендерере) — экономит RAM/VRAM на бюджетных Android-устройствах.
* **Иконки кораблей и десанта:** единый силуэтный стиль (вид сверху/изометрия 2D) с чётким различием классов: *Разведчик* (игла), *Перехватчик* (дельта-крыло), *Бомбардировщик* (тяжёлый широкий корпус), *Фрегат/Крейсер* (вытянутый силуэт), *Авианосец/Флагман* (массивный двойной корпус/палуба), *Транспорт* (модульные контейнеры).

---

## 6. Архитектурный шаблон адаптивного HUD (код для внедрения)

### 6.1. Централизованные метрики экрана (`HudLayoutSpec.kt`)
```kotlin
package com.voidalliances.android.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class HudHeightClass { COMPACT, MEDIUM, EXPANDED }
enum class HudWidthClass { NARROW, STANDARD, WIDE }

@Immutable
data class HudLayoutSpec(
    val widthClass: HudWidthClass,
    val heightClass: HudHeightClass,
    val showFullTelemetry: Boolean,
    val leftColumnMaxWidth: Dp,
    val drawerMaxWidthFraction: Float,
    val drawerTwoColumns: Boolean,
    val modalMaxWidth: Dp
) {
    companion object {
        fun from(maxWidth: Dp, maxHeight: Dp): HudLayoutSpec {
            val widthClass = when {
                maxWidth < 600.dp -> HudWidthClass.NARROW
                maxWidth < 900.dp -> HudWidthClass.STANDARD
                else -> HudWidthClass.WIDE
            }
            val heightClass = when {
                maxHeight < 380.dp -> HudHeightClass.COMPACT
                maxHeight < 560.dp -> HudHeightClass.MEDIUM
                else -> HudHeightClass.EXPANDED
            }
            return HudLayoutSpec(
                widthClass = widthClass,
                heightClass = heightClass,
                showFullTelemetry = maxWidth >= 560.dp,
                leftColumnMaxWidth = when (widthClass) {
                    HudWidthClass.NARROW -> maxWidth * 0.42f
                    HudWidthClass.STANDARD -> 260.dp
                    HudWidthClass.WIDE -> 320.dp
                },
                drawerMaxWidthFraction = when (widthClass) {
                    HudWidthClass.NARROW -> 0.92f
                    HudWidthClass.STANDARD -> 0.66f
                    HudWidthClass.WIDE -> 0.48f
                },
                drawerTwoColumns = maxWidth >= 600.dp,
                modalMaxWidth = if (widthClass == HudWidthClass.WIDE) 640.dp else 560.dp
            )
        }
    }
}
```

### 6.2. Связный каркас `VoidAlliancesApp.kt` (без наездов и с `safeDrawingPadding`)
```kotlin
Box(modifier = Modifier.fillMaxSize()) {
    // Слой 0: Сцена планеты/системы всегда на весь экран
    SceneLayer(...)

    // Слой 1: Адаптивный HUD с защитой от вырезов и навбара
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        val spec = remember(maxWidth, maxHeight) {
            HudLayoutSpec.from(maxWidth, maxHeight)
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Шапка занимает естественную высоту (учитывает fontScale)
            TopTelemetryBar(compact = !spec.showFullTelemetry, ...)

            Spacer(Modifier.height(6.dp))

            // 2. Средняя рабочая область: лево (OPS/баннер/ERR) + центр + право (кнопки)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LeftHudColumn(
                    modifier = Modifier
                        .widthIn(min = 172.dp, max = spec.leftColumnMaxWidth)
                        .fillMaxHeight(),
                    compact = spec.heightClass == HudHeightClass.COMPACT
                )

                // Прозрачный центр оставляет сцену полностью кликабельной
                Spacer(modifier = Modifier.weight(1f))

                RightUtilityColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                )
            }

            Spacer(Modifier.height(4.dp))

            // 3. Нижняя полоса: колонии + навигация GALAXY/SYSTEM/BASE + VISOR
            BottomNavigationBlock(...)
        }
    }
}
```

---

## 7. Пошаговый план действий (Roadmap)

### Этап 1. Железобетонная адаптивность HUD (приоритет 1)
1. Добавить `safeDrawingPadding()` в корень HUD в `VoidAlliancesApp.kt` (проверить `WindowCompat.setDecorFitsSystemWindows(window, false)` в `MainActivity.kt`, если ещё не включено).
2. Вынести расчёт порогов в `HudLayoutSpec.kt` и убрать жёсткие `top = 44.dp`, `bottom = 40.dp`, `end = 180.dp`, `maxHeight - 217.dp`, заменив их на `Column`/`Row` + `weight(1f)`.
3. Адаптировать `ActionDrawer.kt` и `FleetTroopScreen.kt` под `spec.drawerTwoColumns` (2 колонки на `>= 600dp`, 1 колонка со скроллом на узких экранах/split-screen).
4. Добавить набор Compose `@Preview` для 4 конфигураций:
   * `640×360dp` (компактный `16:9`),
   * `890×390dp` (вытянутый `20:9`),
   * `800×360dp` с `fontScale = 1.3f` (крупный системный шрифт),
   * `1280×800dp` (планшет).

### Этап 2. Единый стиль `VisorStyle` и доводка UI
5. Внедрить `VisorPanel` + `TacticalChamferShape` в `VisorStyle.kt` с привязкой акцентов к фракциям (`Aegis Union`, `Vespera Pact`, `Kryos Dominion`).
6. Перевести на `VisorPanel` ключевые блоки: `ActiveOperationsHud`, `ActionDrawer`, `FleetTroopScreen`, `BattleSummaryDialog`, `Empire Log` и диалог альянса.
7. В `ActionDrawer` и `FleetTroopScreen` добавить:
   * сегментированную полосу вместимости десанта/груза,
   * бейджи ролей кораблей,
   * выделение карточки `★ ФЛАГМАН`,
   * явные текстовые подсказки причин блокировки кнопки вылета.
8. В `BattleReplayHud.kt` (`GroundAssaultPanel`) добавить лёгкую `Canvas`-голограмму секторов планеты (`A/B/C`) синхронно с `GroundProgress`.

### Этап 3. Визуальный апгрейд карты и `ota-assets`
9. В `StarSystemRenderer` и `MapLayers`: добавить прицел с засечками вокруг выбранной планеты, градиентные шлейфы маршрутов миссий и явные мини-маркеры (`ATT/TRAN/DEPL/COL/SPY/RET`).
10. В `PlanetRenderer` / `PlanetTextureCatalog` и `ota-assets/textures/planets`: стандартизировать слоевой формат скинов (albedo + emissive ночных огней + облака + Fresnel-атмосфера + кольца/орбитальные лифты) с проверкой размеров и хешей через `OtaManifest.json`.
11. Подготовить векторные силуэтные иконки для всех классов кораблей и типов десанта (для карточек в верфи, `ActionDrawer` и отчётах).

### Этап 4. Верификация и релизная гигиена
12. Прогнать `gradle clean test --offline` и `gradle -p androidApp clean assembleDebug --offline`.
13. Провести ручной визуальный прогон на эмуляторах/устройствах по чек-листу:
    * поворот `sensorLandscape` (вырез камеры слева и справа),
    * `TopTelemetryBar` + `PROTECTORATE` + `ACTIVE OPS` без перекрытий,
    * `ActionDrawer` (`±1`, `MAX`, `★ ФЛАГМАН`, отправка миссии),
    * `BattleSummaryDialog` (обычный бой, бой без десанта, `homeSystemProtected`),
    * `Empire Log`, чат альянса и `DEV`-меню.
14. Зафиксировать результаты и визуальные проверки в `PROJECT_STATUS.md`.