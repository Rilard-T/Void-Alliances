package com.voidalliances.core.combat

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BattleChoreographyTest {

    private fun simpleTrack(): ChoreoTrack = ChoreoTrack(
        squadId = "t1",
        side = BattleSide.ATTACKER,
        combatantType = CombatantType.FIGHTER,
        trajectory = listOf(
            Vec3(0.0, 0.0, 0.0),
            Vec3(10.0, 0.0, 0.0),
            Vec3(20.0, 0.0, 0.0),
            Vec3(30.0, 0.0, 0.0)
        ),
        maneuverStartMs = 100L,
        maneuverDurationMs = 200L,
        isFlagship = false,
        phaseSeed = 0.5
    )

    @Test
    fun `smoothstep boundary values`() {
        assertEquals(0.0, BattleChoreography.smoothstep(-1.0), 1e-9)
        assertEquals(0.0, BattleChoreography.smoothstep(0.0), 1e-9)
        assertEquals(0.5, BattleChoreography.smoothstep(0.5), 1e-9)
        assertEquals(1.0, BattleChoreography.smoothstep(1.0), 1e-9)
        assertEquals(1.0, BattleChoreography.smoothstep(2.0), 1e-9)
    }

    @Test
    fun `position before maneuver start is at trajectory start`() {
        val track = simpleTrack()
        val pos = BattleChoreography.positionAt(track, 50.0)
        assertEquals(0.0, pos.x, 1e-9)
        assertEquals(0.0, pos.y, 1e-9)
        assertEquals(0.0, pos.z, 1e-9)
    }

    @Test
    fun `position at maneuver end equals anchor`() {
        val track = simpleTrack()
        val pos = BattleChoreography.positionAt(track, 300.0)
        assertEquals(30.0, pos.x, 1e-9)
    }

    @Test
    fun `position mid maneuver is between start and end (smoothstep approach)`() {
        val track = simpleTrack()
        val mid = BattleChoreography.positionAt(track, 200.0)
        assertTrue(mid.x > 0.0 && mid.x < 30.0, "mid x should be between 0 and 30, got ${mid.x}")
        assertTrue(mid.x > 10.0, "smoothstep approach should push past linear midpoint")
    }

    @Test
    fun `drift appears after arrival`() {
        val track = simpleTrack()
        val atArrival = BattleChoreography.positionAt(track, 300.0)
        val after = BattleChoreography.positionAt(track, 500.0)
        val moved = abs(after.x - atArrival.x) + abs(after.y - atArrival.y) + abs(after.z - atArrival.z)
        assertTrue(moved > 0.0, "drift should displace unit after arrival, moved=$moved")
    }

    @Test
    fun `trajectory is continuous over small dt`() {
        val track = simpleTrack()
        var maxJump = 0.0
        var t = 0.0
        var prev = BattleChoreography.positionAt(track, t)
        while (t < 1000.0) {
            t += 10.0
            val cur = BattleChoreography.positionAt(track, t)
            val jump = BattleChoreography.distance(prev, cur)
            if (jump > maxJump) maxJump = jump
            prev = cur
        }
        // No sudden jumps larger than a sane bound over a 10ms step.
        assertTrue(maxJump < 5.0, "max jump over 10ms too large: $maxJump")
    }

    @Test
    fun `position is deterministic and independent of query step size`() {
        val track = simpleTrack()
        val direct = BattleChoreography.positionAt(track, 250.0)
        // Querying the same instant repeatedly yields identical result.
        val again = BattleChoreography.positionAt(track, 250.0)
        assertEquals(direct.x, again.x, 0.0)
        assertEquals(direct.y, again.y, 0.0)
        assertEquals(direct.z, again.z, 0.0)
        // Endpoint consistency: position at maneuver end equals anchor regardless of path.
        val endPos = BattleChoreography.positionAt(track, 300.0)
        assertEquals(30.0, endPos.x, 1e-9)
    }

    @Test
    fun `ground shift absent when groundStartMs is null`() {
        val track = simpleTrack()
        val without = BattleChoreography.positionAt(track, 500.0, null)
        // groundStartMs far in the future -> ramp 0 -> same as null
        val future = BattleChoreography.positionAt(track, 500.0, 10_000L)
        assertEquals(without.x, future.x, 1e-9)
        assertEquals(without.y, future.y, 1e-9)
        assertEquals(without.z, future.z, 1e-9)
    }

    @Test
    fun `ground shift ramps smoothly when groundStartMs active`() {
        val track = simpleTrack()
        // track.advancesInGroundAssault is true for FIGHTER
        assertTrue(track.advancesInGroundAssault)
        val base = BattleChoreography.positionAt(track, 200.0, null).x
        val early = BattleChoreography.positionAt(track, 200.0, 100L).x
        val late = BattleChoreography.positionAt(track, 2000.0, 100L).x
        // Active ground shift should move x away from base (smoothly, no NaN)
        assertTrue(early.isFinite() && late.isFinite())
        // Ramp increases over time: shift magnitude at later time >= earlier (monotonic-ish)
        val shiftEarly = abs(early - base)
        val shiftLate = abs(BattleChoreography.positionAt(track, 2000.0, 100L).x - base)
        assertTrue(shiftLate >= shiftEarly - 1e-9, "ground shift should not decrease: early=$shiftEarly late=$shiftLate")
    }

    @Test
    fun `flagshipSeparationOk basic checks`() {
        val a = Vec3(-60.0, 0.0, 0.0)
        val d = Vec3(60.0, 0.0, 0.0)
        assertTrue(BattleChoreography.flagshipSeparationOk(a, d), "opposite flagships far apart should be ok")
        // Same side -> not ok
        assertTrue(!BattleChoreography.flagshipSeparationOk(Vec3(10.0, 0.0, 0.0), Vec3(20.0, 0.0, 0.0)))
        // Too close -> not ok
        assertTrue(!BattleChoreography.flagshipSeparationOk(Vec3(-1.0, 0.0, 0.0), Vec3(1.0, 0.0, 0.0)))
    }

    @Test
    fun `flagshipSeparationOk with fronts`() {
        val a = Vec3(-60.0, 0.0, 0.0)
        val d = Vec3(60.0, 0.0, 0.0)
        // fronts far enough from opposite flagships
        assertTrue(BattleChoreography.flagshipSeparationOk(a, d, -8.5, 8.5))
        // front too close to opposite flagship -> not ok
        assertTrue(!BattleChoreography.flagshipSeparationOk(a, d, 59.0, -59.0))
    }

    @Test
    fun `flagships are separated on opposite sides`() {
        val planet = Planet(
            id = "planet_target",
            systemId = "target_system",
            ownerId = "defender",
            name = "Target",
            biome = Biome.TERRAN,
            resources = Resources(),
            garrison = mapOf(TroopType.INFANTRY to 10),
            stationedFleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
        )
        val attacker = BattleForce(
            playerId = "attacker",
            faction = Faction.AEGIS,
            ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3),
            troops = mapOf(TroopType.INFANTRY to 10),
        )
        val engine = CombatEngine()
        val resolution = engine.resolve(
            BattleSetup(
                planet = planet,
                attacker = attacker,
                defenderPlayerId = "defender",
                defenderFaction = Faction.KRYOS,
                seed = 42L,
            )
        )
        val tracks = BattleChoreography.buildTracks(resolution.report.events)
        val attackerFlagship = tracks.firstOrNull { it.isFlagship && it.side == BattleSide.ATTACKER }
        val defenderFlagship = tracks.firstOrNull { it.isFlagship && it.side == BattleSide.DEFENDER }
        assertTrue(attackerFlagship != null, "attacker flagship track missing")
        assertTrue(defenderFlagship != null, "defender flagship track missing")

        val lateT = 10_000.0
        val aPos = BattleChoreography.positionAt(attackerFlagship!!, lateT)
        val dPos = BattleChoreography.positionAt(defenderFlagship!!, lateT)
        assertTrue(aPos.x * dPos.x < 0, "flagships must be on opposite sides, got ${aPos.x} and ${dPos.x}")
        val dist = abs(dPos.x - aPos.x)
        assertTrue(dist > BattleScene.FLAGSHIP_MIN_SEPARATION, "flagships too close: $dist")
        assertTrue(
            BattleChoreography.flagshipSeparationOk(aPos, dPos),
            "flagshipSeparationOk should pass for real battle flagships"
        )
    }
}
