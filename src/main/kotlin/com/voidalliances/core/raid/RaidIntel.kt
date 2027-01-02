package com.voidalliances.core.raid

import com.voidalliances.core.model.Planet

/**
 * Ступень разведданных о налёте, доступная по уровню Сканера.
 *
 * Правило то же, что у остальной разведки проекта ([com.voidalliances.core.economy.Economy]):
 * уровень сканера берётся по лучшему сканеру империи — так же, как активный
 * поиск событий ([com.voidalliances.core.server.LocalAuthoritativeServer.scanForEvent])
 * берёт максимальный сканер среди своих планет. Сканер — здание обзорного
 * профиля, поэтому данные о налёте не зависят от систем, где нет сканера.
 *
 *  - [BASIC] (сканер 0–1): известен только сам факт угрозы. Точного обратного
 *    отсчёта и силы нет — предупреждение общее, позднее.
 *  - [TIMED] (сканер 2–3): раскрывается точный таймер прибытия налёта.
 *  - [DETAILED] (сканер 4+): раскрываются оценка силы и состав эскадры.
 */
enum class RaidIntelTier(val displayName: String) {
    BASIC("БАЗОВЫЙ"),
    TIMED("СРЕДНИЙ"),
    DETAILED("ПОЛНЫЙ");

    /** Доступен ли точный обратный отсчёт до прибытия. */
    val hasTimer: Boolean
        get() = this != BASIC

    /** Доступны ли сила и состав налёта. */
    val knowsStrength: Boolean
        get() = this == DETAILED
}

/** Одна строка состава пиратской эскадры (раскрывается только на [RaidIntelTier.DETAILED]). */
data class RaidCompositionEntry(
    val label: String,
    val count: Int,
)

/**
 * Готовый к показу срез разведданных о конкретном налёте.
 *
 * Модель чистая: собирается из [ActiveRaid] и уровня сканера, поэтому одинаково
 * используется журналом сервера, HUD, карточками планет и картой — UI не решает
 * сам, что игрок «уже знает».
 */
data class RaidIntelReport(
    val raidId: String,
    val targetPlanetId: String,
    val planetName: String,
    val scannerLevel: Int,
    val tier: RaidIntelTier,
    /** Остаток до прибытия; `null`, пока точный таймер не раскрыт. */
    val etaMs: Long? = null,
    /** Точная сила эскадры; `null`, пока не раскрыт полный профиль. */
    val raidPower: Int? = null,
    val composition: List<RaidCompositionEntry> = emptyList(),
    val attackerLabel: String = "ПИРАТЫ",
    val attackerKind: RaidAttackerKind = RaidAttackerKind.PIRATE,
    /** [V71b] Штурм захвата внешней колонии ИИ-альянсом. */
    val isCaptureAssault: Boolean = false,
) {
    /** Строка таймера: либо точный отсчёт, либо честное «срок неизвестен». */
    val timingLabel: String
        get() = etaMs?.let { "ЧЕРЕЗ ${RaidIntel.formatEta(it)}" } ?: "СРОК НЕИЗВЕСТЕН"

    /** Строка силы: численность видна только на полном профиле. */
    val powerLabel: String
        get() = raidPower?.let { "СИЛА $it" } ?: "СИЛА ?"

    /** Состав эскадры одной строкой; `null`, если разведка его не раскрыла. */
    val compositionLabel: String?
        get() = if (composition.isEmpty()) null
        else "СОСТАВ: " + composition.joinToString(" · ") { "${it.label} ×${it.count}" }

    /** Метка угрозы для компактных чипов карты (без таймера на базовом уровне). */
    val threatLabel: String
        get() = when {
            isCaptureAssault && tier.hasTimer -> "ШТУРМ · $timingLabel"
            isCaptureAssault -> "ШТУРМ"
            tier.hasTimer -> timingLabel
            else -> "УГРОЗА"
        }

    /** Подсказка, чего не хватает: до какого уровня Сканера улучшиться. */
    val upgradeHint: String?
        get() = when (tier) {
            RaidIntelTier.BASIC -> "СКАНЕР ${RaidIntel.TIMED_FROM_SCANNER}+ · ТАЙМЕР"
            RaidIntelTier.TIMED -> "СКАНЕР ${RaidIntel.DETAILED_FROM_SCANNER}+ · СИЛА И СОСТАВ"
            RaidIntelTier.DETAILED -> null
        }

    /** Текст для журнала: та же ступень, что и в HUD. */
    fun warnDetail(): String = buildString {
        val kindPrefix = if (isCaptureAssault) "ШТУРМ ЗАХВАТА · " else ""
        when (tier) {
            RaidIntelTier.BASIC -> {
                append("${kindPrefix}УГРОЗА ОБНАРУЖЕНА · СКАНЕР $scannerLevel · ВРЕМЯ И СИЛА НЕИЗВЕСТНЫ · ")
                append("ПЕРЕБРОСЬ ФЛОТ / ПОДКРЕПЛЕНИЕ / ОБОРОНА")
            }

            RaidIntelTier.TIMED -> {
                append("$kindPrefix$attackerLabel · $timingLabel · СКАНЕР $scannerLevel · СИЛА НЕИЗВЕСТНА · ")
                append("ПЕРЕБРОСЬ ФЛОТ / ПОДКРЕПЛЕНИЕ / ОБОРОНА")
            }

            RaidIntelTier.DETAILED -> {
                append("$kindPrefix$attackerLabel ${raidPower ?: 0} · $timingLabel")
                compositionLabel?.let { append(" · $it") }
                append(" · ПЕРЕБРОСЬ ФЛОТ / ПОДКРЕПЛЕНИЕ / ОБОРОНА")
            }
        }
    }
}

/**
 * Чистая модель ступенчатой разведки налётов (без Android и без `Random`).
 *
 * Состав эскадры выводится из силы налёта арифметически, поэтому одинаковый
 * `raidPower` всегда даёт одинаковый профиль — ни один налёт не «переигрывается»
 * при повторном открытии окна.
 */
object RaidIntel {

    /** С этого уровня сканера игрок видит точный таймер прибытия. */
    const val TIMED_FROM_SCANNER = 2

    /** С этого уровня сканера игрок видит силу и состав налёта. */
    const val DETAILED_FROM_SCANNER = 4

    /** Веса кораблей пиратского профиля: сила налёта делится по ним без остатка. */
    private const val FRIGATE_WEIGHT = 12
    private const val RAIDER_WEIGHT = 4

    /** Ступень разведки для уровня сканера (отрицательный уровень — базовая). */
    fun tierFor(scannerLevel: Int): RaidIntelTier {
        val level = scannerLevel.coerceAtLeast(0)
        return when {
            level >= DETAILED_FROM_SCANNER -> RaidIntelTier.DETAILED
            level >= TIMED_FROM_SCANNER -> RaidIntelTier.TIMED
            else -> RaidIntelTier.BASIC
        }
    }

    /**
     * Короткая строка «что даёт разведка налётов на этой ступени».
     *
     * Нужна описаниям зданий ([com.voidalliances.core.economy.BuildingEffects]),
     * чтобы текст у Сканера не расходился с порогами модели.
     */
    fun intelSummary(tier: RaidIntelTier): String = when (tier) {
        RaidIntelTier.BASIC -> "только факт угрозы"
        RaidIntelTier.TIMED -> "точный таймер прибытия"
        RaidIntelTier.DETAILED -> "таймер, сила и состав"
    }

    /**
     * Что откроется в разведке налётов после следующего уровня сканера, или
     * `null`, если следующий уровень новых данных не даёт.
     *
     * Пороги берутся из [TIMED_FROM_SCANNER] и [DETAILED_FROM_SCANNER], поэтому
     * подсказка в описании здания всегда совпадает с фактической ступенью.
     */
    fun nextUnlock(scannerLevel: Int): String? {
        val level = scannerLevel.coerceAtLeast(0)
        return when {
            level + 1 >= DETAILED_FROM_SCANNER -> null
            level + 1 >= TIMED_FROM_SCANNER ->
                "сила и состав — Сканер $DETAILED_FROM_SCANNER"
            else -> "таймер прибытия — Сканер $TIMED_FROM_SCANNER"
        }
    }

    /**
     * Лучший сканер империи: данные о налётах приходят со всей империи,
     * поэтому одна развитая обсерватория усиливает разведку всех колоний.
     */
    fun empireScannerLevel(planets: List<Planet>, ownerId: String?): Int {
        if (ownerId == null) return 0
        return planets
            .filter { it.ownerId == ownerId }
            .maxOfOrNull { it.scannerLevel } ?: 0
    }

    /**
     * Состав пиратской эскадры по её силе.
     *
     * Сумма весов ровно равна [raidPower], минимум один корабль: так численность
     * в HUD сходится с силой, которую использует [RaidResolver.resolveArrival].
     */
    fun compositionOf(raidPower: Int): List<RaidCompositionEntry> {
        val units = raidPower.coerceAtLeast(1)
        val frigates = units / FRIGATE_WEIGHT
        val rest = units % FRIGATE_WEIGHT
        val raiders = rest / RAIDER_WEIGHT
        val interceptors = rest % RAIDER_WEIGHT
        return buildList {
            if (frigates > 0) add(RaidCompositionEntry("ФРЕГАТ", frigates))
            if (raiders > 0) add(RaidCompositionEntry("РЕЙДЕР", raiders))
            if (interceptors > 0) add(RaidCompositionEntry("ПЕРЕХВАТЧИК", interceptors))
        }
    }

    /** Разведданные о налёте для игрока со сканером [scannerLevel] на момент [now]. */
    fun report(
        raid: ActiveRaid,
        scannerLevel: Int,
        now: Long,
        planetName: String? = null,
    ): RaidIntelReport {
        val tier = tierFor(scannerLevel)
        val eta = (raid.arrivesAt - now).coerceAtLeast(0L)
        return RaidIntelReport(
            raidId = raid.id,
            targetPlanetId = raid.targetPlanetId,
            planetName = (planetName ?: raid.targetPlanetId).uppercase(),
            scannerLevel = scannerLevel.coerceAtLeast(0),
            tier = tier,
            etaMs = if (tier.hasTimer) eta else null,
            raidPower = if (tier.knowsStrength) raid.raidPower else null,
            composition = if (tier.knowsStrength) compositionOf(raid.raidPower) else emptyList(),
            attackerLabel = raid.attackerLabel.ifBlank { "ПИРАТЫ" },
            attackerKind = raid.attackerKind,
            isCaptureAssault = raid.isCaptureAssault,
        )
    }

    /** Компактный формат остатка до прибытия: секунды, минуты, часы. */
    fun formatEta(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        if (safe < 60_000L) return "${((safe + 999L) / 1000L).coerceAtLeast(1L)} СЕК"
        val minutes = safe / 60_000L
        return if (minutes < 60L) "$minutes МИН" else "${minutes / 60L} Ч ${minutes % 60L} М"
    }
}
