package com.voidalliances.core.combat

import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.serialization.Serializable

/**
 * Событие боевого таймлайна для 3D-реплея.
 *
 * Все события неизменяемы и имеют [timestampMs] от начала боя. Клиент сортирует
 * их по времени и проигрывает как дорожку анимации: манёвр → выстрел → попадание
 * → взрыв. Сервер и клиент с одинаковым seed получают идентичный список.
 */
@Serializable
sealed class BattleVisualEvent {
    abstract val timestampMs: Long
}

/**
 * Манёвр отряда по кубической кривой Безье.
 *
 * [trajectoryControlPoints] — ровно 4 точки: старт, две контрольные, финиш.
 * Если точек меньше, клиент обязан подставить прямую линию.
 *
 * Манёвр описывает любой отряд: корабли ([shipType]), десант ([troopType])
 * и орбитальную оборону (оба поля `null`). Раньше событие создавалось только
 * для кораблей, из-за чего турели и наземные войска стояли в одной точке
 * и выглядели слипшимися.
 */
@Serializable
data class SquadManeuver(
    override val timestampMs: Long,
    val squadId: String,
    val side: BattleSide,
    val shipType: ShipType? = null,
    val trajectoryControlPoints: List<TrajectoryPoint>,
    val durationMs: Long,
    val faction: Faction? = null,
    val troopType: TroopType? = null,
    /**
     * Этот отряд — флагман (авианосец) атакующего.
     *
     * Флагман всегда существует как реальный боевой юнит: с его мостика идёт
     * вид «BRIDGE COCKPIT», и он должен оставаться на карте при переключении
     * на вид от третьего лица. В строю он держится в тылу.
     */
    val flagship: Boolean = false
) : BattleVisualEvent()

/**
 * Выстрел по цели.
 *
 * @property weaponStyle выбор лазера/плазмы/ракеты/зенитки для VFX.
 * @property vfxSkinId косметический ключ оружия атакующего (weaponVfxId),
 *   с fallback на shipSkinId. Сервер только передаёт ключ, бонусов он не даёт.
 */
@Serializable
data class WeaponFire(
    override val timestampMs: Long,
    val attackerSquadId: String,
    val targetSquadId: String,
    val weaponStyle: WeaponStyle,
    val vfxSkinId: String? = null
) : BattleVisualEvent()

/**
 * Попадание в щит: клиент рисует гексагональную вспышку.
 *
 * @property hitIntensity нормализованный урон (0..1) для силы вспышки.
 * @property remainingShieldRatio остаток щита от начального (0..1).
 */
@Serializable
data class ShieldImpact(
    override val timestampMs: Long,
    val targetSquadId: String,
    val hitIntensity: Double,
    val remainingShieldRatio: Double
) : BattleVisualEvent()

/**
 * Уничтожение части отряда.
 * @property explosionScale масштаб взрыва 0..1 относительно размера отряда.
 */
@Serializable
data class UnitDestroyed(
    override val timestampMs: Long,
    val squadId: String,
    val unitsLost: Int,
    val explosionScale: Double
) : BattleVisualEvent()

/**
 * Переход между фазами боя. Для ORBITAL_BATTLE → GROUND_ASSAULT клиент
 * запускает анимацию десантных капсул, входящих в атмосферу.
 */
@Serializable
data class PhaseTransition(
    override val timestampMs: Long,
    val newPhase: BattlePhase
) : BattleVisualEvent()
