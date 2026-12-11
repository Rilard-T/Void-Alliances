package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import kotlin.random.Random

// ==========================================================================
// [GALAXY-LOD] Демо-галактика на 300 систем для проверки плотности подписей,
// отсечения за экраном и LOD на дальнем зуме (в т.ч. при fontScale 1.3).
// Все данные строятся детерминированно от [seed]: без Math.random().
// ==========================================================================

/** [V25-04] Число систем демо-галактики: один источник для карты и HUD. */
const val GALAXY_DEMO_SYSTEM_COUNT = 300

// [V25-02] Равномерная тактическая сетка в духе GoF:A: 20 x 15 ячеек на 300
// систем. Каждая звезда смещается внутри своей ячейки детерминированным
// джиттером ±27% шага, поэтому соседи не сближаются ближе 0.46 шага
// (≈1.6 усл. ед.) и не слипаются в кашу. Перегруженного центра больше нет.
private const val GALAXY_GRID_COLS = 20
private const val GALAXY_GRID_ROWS = 15
private const val GALAXY_GRID_STEP_X = 4.0
private const val GALAXY_GRID_STEP_Y = 3.4
private const val GALAXY_GRID_JITTER_FRACTION = 0.27

private val demoGalaxyPrefixes = listOf(
    "Гелиос", "Вега", "Ксилар", "Тарсис", "Никс", "Орион", "Циндер", "Хальцион",
    "Рифт", "Дальний", "Атлас", "Селена", "Тау", "Кеплер", "Сирта", "Эрида",
)

private val demoGalaxySuffixes = listOf(
    "Прайм", "Гейт", "Порт", "Спур", "Вершина", "Узел", "Станция", "Край",
    "Сектор", "Врата", "Резерв", "Форт", "Гавань", "Пик", "Дозор", "Тень",
    "Якорь", "Сигнал",
)

private val demoGalaxyBiomes = listOf(
    Biome.TERRAN, Biome.VOLCANIC, Biome.ICE, Biome.GAS_GIANT,
    Biome.DESERT, Biome.TOXIC, Biome.BARREN, Biome.CRYSTAL,
)

/**
 * Демо-состояние карты галактики: [systemCount] систем на равномерной
 * тактической сетке, колонии игрока, две фракции соперников, два альянса,
 * варп-маяки и пиратские цитадели.
 *
 * Нужно для проверки карты на большой галактике: плотность подписей, отсечение
 * невидимых систем и LOD на дальнем зуме. Значения детерминированны от [seed],
 * поэтому один и тот же кадр повторяется при каждом запуске.
 */
fun demoGalaxyGameState(
    systemCount: Int = GALAXY_DEMO_SYSTEM_COUNT,
    seed: Long = 20_261_210L,
    nowMs: Long = 1_700_000_090_000L,
): GameState {
    val count = systemCount.coerceIn(10, 400)
    val rng = Random(seed)

    val player = PlayerProfile(id = "p1", nickname = "Капитан", faction = Faction.AEGIS)
    val rivalA = PlayerProfile(id = "p2", nickname = "Соперник", faction = Faction.XYLAR)
    val rivalB = PlayerProfile(id = "p3", nickname = "Патруль", faction = Faction.VESPERA)
    val ally = PlayerProfile(id = "p4", nickname = "Вектор", faction = Faction.AEGIS)

    val systems = List(count) { index ->
        val col = index % GALAXY_GRID_COLS
        val row = index / GALAXY_GRID_COLS
        val jitterX = (rng.nextDouble() - 0.5) * 2.0 * GALAXY_GRID_JITTER_FRACTION * GALAXY_GRID_STEP_X
        val jitterY = (rng.nextDouble() - 0.5) * 2.0 * GALAXY_GRID_JITTER_FRACTION * GALAXY_GRID_STEP_Y
        val x = (col - (GALAXY_GRID_COLS - 1) * 0.5) * GALAXY_GRID_STEP_X + jitterX
        val y = (row - (GALAXY_GRID_ROWS - 1) * 0.5) * GALAXY_GRID_STEP_Y + jitterY
        val combo = index
        val base = demoGalaxyPrefixes[combo % demoGalaxyPrefixes.size]
        val tail = demoGalaxySuffixes[(combo / demoGalaxyPrefixes.size) % demoGalaxySuffixes.size]
        val unique = if (combo >= demoGalaxyPrefixes.size * demoGalaxySuffixes.size) " ${combo + 1}" else ""
        StarSystem(
            id = "sys_${index + 1}",
            name = "$base $tail$unique",
            x = (x * 10).toInt() / 10.0,
            y = (y * 10).toInt() / 10.0,
        )
    }

    val ownSystemIds = systems.indices.filter { it % 23 == 0 }.map { systems[it].id }.toSet()
        .ifEmpty { setOf(systems.first().id) }

    val planets = buildList {
        systems.forEachIndexed { index, system ->
            val own = system.id in ownSystemIds
            val rivalOwner = when {
                own -> null
                index % 3 == 0 -> rivalA.id
                index % 5 == 0 -> rivalB.id
                else -> null
            }
            val planetCount = if (own || rivalOwner != null) 2 else 1
            repeat(planetCount) { slotIndex ->
                val owner = if (own) player.id else rivalOwner
                val capital = if (own && slotIndex == 0) Faction.AEGIS else null
                add(
                    Planet(
                        id = "${system.id}_pl${slotIndex + 1}",
                        systemId = system.id,
                        ownerId = owner,
                        name = "${system.name} ${if (slotIndex == 0) "I" else "II"}",
                        biome = demoGalaxyBiomes[(index + slotIndex) % demoGalaxyBiomes.size],
                        capitalFaction = capital,
                        slots = if (owner == null) {
                            emptyList()
                        } else {
                            listOf(
                                BuildingSlot(0, BuildingType.HQ, level = 1 + (index + slotIndex) % 5),
                                BuildingSlot(1, BuildingType.METAL_MINE, level = 1 + (index + slotIndex) % 3),
                            )
                        },
                    ),
                )
            }
        }
    }

    val alliances = listOf(
        Alliance(
            id = "al_1",
            name = "Союз Света",
            tag = "AGIS",
            leaderId = player.id,
            members = listOf(
                AllianceMember(playerId = player.id, nickname = player.nickname, faction = Faction.AEGIS, role = AllianceRole.LEADER),
                AllianceMember(playerId = ally.id, nickname = ally.nickname, faction = Faction.AEGIS, ai = true),
            ),
        ),
        Alliance(
            id = "al_2",
            name = "Рой Ксилар",
            tag = "XYLR",
            leaderId = rivalA.id,
            members = listOf(
                AllianceMember(playerId = rivalA.id, nickname = rivalA.nickname, faction = Faction.XYLAR, role = AllianceRole.LEADER),
                AllianceMember(playerId = rivalB.id, nickname = rivalB.nickname, faction = Faction.VESPERA, ai = true),
            ),
        ),
    )

    val warpBeacons = systems.indices
        .filter { it % 37 == 11 && systems[it].id !in ownSystemIds }
        .associate { index ->
            val system = systems[index]
            system.id to WarpBeaconState(
                systemId = system.id,
                ownerId = player.id,
                integrity = 100,
                active = true,
                builtAtMs = nowMs - 3_600_000L,
            )
        }

    val pirateCitadels = listOf(
        PirateCitadel(
            id = "cit_1",
            name = "Редут Мародёров",
            gx = (systems[count / 4].x + systems[count / 3].x) * 0.5,
            gy = (systems[count / 4].y + systems[count / 3].y) * 0.5,
            powerTier = 2,
            discoveredByPlayer = true,
            expiresAtMs = nowMs + 5 * 3_600_000L,
        ),
        PirateCitadel(
            id = "cit_2",
            name = "Гнездо Пустоты",
            gx = (systems[count * 2 / 3].x + systems[count * 3 / 4].x) * 0.5,
            gy = (systems[count * 2 / 3].y + systems[count * 3 / 4].y) * 0.5,
            powerTier = 3,
            discoveredByPlayer = true,
            expiresAtMs = nowMs + 8 * 3_600_000L,
        ),
    )

    return GameState(
        player = player,
        systems = systems,
        planets = planets,
        otherPlayers = listOf(rivalA, rivalB, ally),
        alliances = alliances,
        warpBeacons = warpBeacons,
        pirateCitadels = pirateCitadels,
        worldSeed = seed,
    )
}

@Preview(name = "Карта · демо 300 систем 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Карта · демо 300 систем 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewGalaxyMapDemo300() {
    val now = 1_700_000_090_000L
    val state = remember { demoGalaxyGameState(nowMs = now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        GalaxyMapLayer(
            state = state,
            accent = VisorColors.AccentPrimary,
            now = now,
            showHeaderLabel = true,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
