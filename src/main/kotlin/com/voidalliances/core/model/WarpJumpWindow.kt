package com.voidalliances.core.model

/**
 * Предпрыжковое окно межсистемного варпа.
 *
 * Межсистемный перелёт делится на внутрисистемный участок и сам варп: первые
 * [LEG_FRACTION] пути флот идёт от планеты к границе системы, затем прыгает.
 * За [LEAD_MS] до прыжка карта показывает предупреждение и метку выхода.
 * Расчёт идёт только от таймеров миссии, поэтому детерминирован и не трогает
 * фазы полёта, орбитальную процедуру и существующие таймеры.
 */
object WarpJumpWindow {

    /** Доля пути межсистемного перелёта до точки варпа (совпадает с рендером). */
    const val LEG_FRACTION = 0.25f

    /** Длина предупреждения: 8 с — внутри требуемого окна 5–10 с. */
    const val LEAD_MS = 8_000L

    const val MIN_LEAD_MS = 5_000L
    const val MAX_LEAD_MS = 10_000L

    /**
     * Момент прыжка в варп (UTC-мс) или `null`, если таймеры миссии пустые.
     *
     * @param departing `true` — флот уходит в варп на границе этой системы;
     *   `false` — флот выходит из варпа на границе (вход в систему).
     */
    fun jumpTimeMs(
        mission: FleetMission,
        departing: Boolean,
        legFraction: Float = LEG_FRACTION,
    ): Long? {
        val duration = mission.arrivalTime - mission.departureTime
        if (duration <= 0L) return null
        val fraction = if (departing) legFraction else 1f - legFraction
        if (fraction <= 0f || fraction >= 1f) return null
        return mission.departureTime + (duration.toDouble() * fraction).toLong()
    }

    /**
     * Остаток предупреждения в мс (`1..LEAD_MS`) или `null` вне окна.
     * В момент прыжка и после него предупреждение выключено.
     */
    fun warningRemainingMs(
        mission: FleetMission,
        now: Long,
        departing: Boolean,
        legFraction: Float = LEG_FRACTION,
    ): Long? {
        val jumpAt = jumpTimeMs(mission, departing, legFraction) ?: return null
        val remaining = jumpAt - now
        return if (remaining in 1..LEAD_MS) remaining else null
    }

    /** Активно ли сейчас предпрыжковое окно. */
    fun isWarningActive(
        mission: FleetMission,
        now: Long,
        departing: Boolean,
        legFraction: Float = LEG_FRACTION,
    ): Boolean = warningRemainingMs(mission, now, departing, legFraction) != null

    /**
     * Тональность варп-индикации.
     *
     * [ROUTINE] — свой, союзный и нейтральный флот: спокойный цвет HUD без
     * тревоги. [ALERT] — только враждебный/пиратский флот.
     */
    enum class Tone { ROUTINE, ALERT }

    /**
     * Готовая индикация варпа для HUD и карты: сколько осталось до прыжка,
     * входим флот в систему или уходит, и нужна ли тревога.
     */
    data class Indication(
        val remainingMs: Long,
        val entering: Boolean,
        val tone: Tone,
    )

    /**
     * Индикация варпа для флота или `null` вне предпрыжкового окна.
     *
     * [entering] считается из направления: вход из варпа — это обратный
     * отсчёт до границы системы, уход — до точки прыжка.
     */
    fun indication(
        mission: FleetMission,
        now: Long,
        departing: Boolean,
        hostile: Boolean,
        legFraction: Float = LEG_FRACTION,
    ): Indication? {
        val remaining = warningRemainingMs(mission, now, departing, legFraction) ?: return null
        return Indication(
            remainingMs = remaining,
            entering = !departing,
            tone = if (hostile) Tone.ALERT else Tone.ROUTINE,
        )
    }

    /**
     * Уходит ли флот в варп из этой системы.
     *
     * У обратной миссии путевые точки `originPlanetId`/`targetPlanetId` не
     * меняются, поэтому направление участка инвертируется вместе с рейсом.
     */
    fun departing(returning: Boolean, leaving: Boolean): Boolean =
        if (returning) !leaving else leaving

    /** Подпись обратного отсчёта: вход и выход из варпа помечены по-разному. */
    fun countdownLabel(remainingMs: Long, entering: Boolean): String {
        val seconds = ((remainingMs + 999L) / 1_000L).toInt()
        return if (entering) "ВАРП ВХОД ${seconds}с" else "ВАРП ${seconds}с"
    }
}
