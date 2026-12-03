package com.voidalliances.app.render

import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.model.Faction

/**
 * One drawable ship: where its geometry and maps live in the APK assets and how
 * large one unit-cube mesh should appear in scene units.
 *
 * @property key mesh key for [ObjAssetMeshProvider] (`aegis_carrier`).
 * @property classScale multiplies a normalised (unit-cube) mesh into the scene.
 */
data class ShipAsset(
    val key: String,
    val modelPath: String,
    val diffusePath: String?,
    val emissivePath: String?,
    val classScale: Float,
)

/**
 * Binding between `(Faction, CombatantType)` and the files under
 * `assets/models`.
 *
 * Naming convention produced by the art pipeline:
 * `models/<faction>_<class>.obj`, `_diffuse.png`, `_emissive.png` — so the 18
 * currently shipped models cover the whole matrix and a replacement set is a
 * drop-in file swap. Ground units have no mesh yet and return null, which makes
 * the renderer keep its procedural marker.
 */
object ShipAssetCatalog {

    private const val DIRECTORY = "models"

    /** Model + maps for this combatant, or null when the class has no mesh. */
    fun forCombatant(faction: Faction, type: CombatantType): ShipAsset? {
        val hull = hullName(type) ?: return null
        val base = "${factionPrefix(faction)}_$hull"
        return ShipAsset(
            key = base,
            modelPath = "$DIRECTORY/$base.obj",
            diffusePath = "$DIRECTORY/${base}_diffuse.png",
            emissivePath = "$DIRECTORY/${base}_emissive.png",
            classScale = scaleOf(type),
        )
    }

    /** `Faction` → file prefix of the model set. */
    fun factionPrefix(faction: Faction): String = when (faction) {
        Faction.AEGIS -> "aegis"
        Faction.KRYOS -> "kryos"
        Faction.VESPERA -> "vespera"
        Faction.PIRATES -> "kryos"
    }

    /** `CombatantType` → file hull name, null for units without a mesh. */
    fun hullName(type: CombatantType): String? = when (type) {
        CombatantType.INTERCEPTOR -> "interceptor"
        CombatantType.FIGHTER -> "fighter"
        CombatantType.BOMBER -> "bomber"
        CombatantType.CARRIER -> "carrier"
        CombatantType.CARGO -> "cargo"
        CombatantType.ORBITAL_DEFENSE -> "orbital"
        CombatantType.INFANTRY, CombatantType.MECH, CombatantType.SIEGE_TANK -> null
    }

    /**
     * Unit-cube mesh → scene units. Roughly matches the old procedural silhouettes
     * (fighter ≈ 1.1 scene units long) while keeping carriers visibly heavier.
     */
    fun scaleOf(type: CombatantType): Float = when (type) {
        CombatantType.INTERCEPTOR -> 0.95f
        CombatantType.FIGHTER -> 1.1f
        CombatantType.BOMBER -> 1.45f
        CombatantType.CARRIER -> 2.4f
        CombatantType.CARGO -> 1.9f
        CombatantType.ORBITAL_DEFENSE -> 2.1f
        CombatantType.INFANTRY, CombatantType.MECH, CombatantType.SIEGE_TANK -> 1.1f
    }

    /**
     * Procedural mesh used when `<faction>_<class>.obj` is not in the APK yet:
     * the silhouette stays readable instead of the ship disappearing.
     */
    fun proceduralKey(type: CombatantType): String = when (type) {
        CombatantType.INTERCEPTOR -> MeshKeys.SHIP_INTERCEPTOR
        CombatantType.FIGHTER -> MeshKeys.SHIP_FIGHTER
        CombatantType.BOMBER -> MeshKeys.SHIP_BOMBER
        CombatantType.CARRIER -> MeshKeys.SHIP_CARRIER
        CombatantType.CARGO -> MeshKeys.SHIP_CARGO
        CombatantType.ORBITAL_DEFENSE -> MeshKeys.TURRET
        CombatantType.INFANTRY, CombatantType.MECH, CombatantType.SIEGE_TANK -> MeshKeys.SHIP_FIGHTER
    }

    /** Maps an arbitrary mesh key back to its procedural twin. */
    fun proceduralKeyFor(meshKey: String): String = when {
        MeshKeys.isProceduralPrimitive(meshKey) -> meshKey
        meshKey.endsWith("_interceptor") -> MeshKeys.SHIP_INTERCEPTOR
        meshKey.endsWith("_fighter") -> MeshKeys.SHIP_FIGHTER
        meshKey.endsWith("_bomber") -> MeshKeys.SHIP_BOMBER
        meshKey.endsWith("_carrier") -> MeshKeys.SHIP_CARRIER
        meshKey.endsWith("_cargo") -> MeshKeys.SHIP_CARGO
        meshKey.endsWith("_orbital") -> MeshKeys.TURRET
        else -> MeshKeys.SHIP_FIGHTER
    }
}
