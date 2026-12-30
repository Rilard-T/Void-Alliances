package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.TroopType
import java.util.Locale

fun formatEventTime(timestamp: Long, now: Long): String {
    if (timestamp <= 0L) return "—"
    val diff = (now - timestamp).coerceAtLeast(0L)
    val hasWallClock = timestamp >= 1_000_000_000_000L
    val clock = if (hasWallClock) {
        java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(timestamp))
    } else {
        null
    }
    return when {
        diff < 60_000L -> if (clock != null) "только что · $clock" else "только что"
        diff < 3_600_000L -> {
            val mins = (diff / 60_000L).coerceAtLeast(1L)
            if (clock != null) "${mins}м назад · $clock" else "${mins}м назад"
        }
        diff < 86_400_000L -> {
            val hours = (diff / 3_600_000L).coerceAtLeast(1L)
            if (clock != null) "${hours}ч назад · $clock" else "${hours}ч назад"
        }
        hasWallClock -> java.text.SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault()).format(java.util.Date(timestamp))
        else -> "${(diff / 3_600_000L).coerceAtLeast(1L)}ч назад"
    }
}

private val PRESERVED_UPPER_CODES = setOf("MTL", "GAS", "CRY", "VC", "MK1", "MK2", "MK3", "ПВО", "ШТАБ")

/** Заменяет сырые имена enum построек, корпусов, войск, фракций и технических кодов в журнале на чистый русский язык. */
private fun localizeEmpireEventText(raw: String): String {
    if (raw.isBlank()) return raw
    var result = localizeAllianceText(raw)
    result = result.replace(Regex("""ФЛАГМАН\s+ФЛАГМАН\b""", RegexOption.IGNORE_CASE), "ФЛАГМАН")
    result = result.replace(Regex("""\bHQ\b""", RegexOption.IGNORE_CASE), "ШТАБ")
    result = result.replace(Regex("""\bvoidCores\b""", RegexOption.IGNORE_CASE), "VC")
    result = result.replace(Regex("""([+\-]?\d+)\s*SC\b""", RegexOption.IGNORE_CASE), "$1 звёзд")
    result = result.replace(Regex("""([+\-]?\d+)\s*XP\b""", RegexOption.IGNORE_CASE), "$1 оп.")
    Faction.entries.forEach { faction ->
        if (result.contains(faction.displayName, ignoreCase = true)) {
            result = result.replace(faction.displayName, faction.displayNameRu, ignoreCase = true)
        }
        if (result.contains(faction.name)) {
            result = result.replace(Regex("\\b${Regex.escape(faction.name)}\\b"), faction.displayNameRu)
        }
    }
    MissionType.entries
        .sortedByDescending { it.name.length }
        .forEach { mType ->
            if (result.contains(mType.name)) {
                result = result.replace(Regex("\\b${Regex.escape(mType.name)}\\b"), mType.displayName)
            }
        }
    BuildingType.entries
        .sortedByDescending { it.name.length }
        .forEach { type ->
            if (result.contains(type.name)) {
                result = result.replace(Regex("\\b${Regex.escape(type.name)}\\b"), type.displayName)
            }
        }
    ShipClass.entries
        .sortedByDescending { it.name.length }
        .forEach { hull ->
            if (result.contains(hull.name)) {
                result = result.replace(Regex("\\b${Regex.escape(hull.name)}\\b"), hull.displayName)
            }
        }
    TroopType.entries
        .sortedByDescending { it.name.length }
        .forEach { troop ->
            if (result.contains(troop.name)) {
                result = result.replace(Regex("\\b${Regex.escape(troop.name)}\\b"), troop.displayName)
            }
        }
    return result
}

/** Приводит тело события журнала к спокойному регистру предложения без тотального ALL CAPS. */
private fun formatJournalBody(raw: String): String {
    if (raw.isBlank()) return raw
    val tokens = raw.trim().split(Regex("\\s+"))
    val transformed = tokens.map { token ->
        val core = token.trim(',', '.', ':', ';', '!', '?', '«', '»', '(', ')', '—', '·', '"', '+')
        when {
            core.isEmpty() -> token
            core.uppercase(Locale.US) in PRESERVED_UPPER_CODES ->
                token.replace(core, core.uppercase(Locale.US))
            // Единицы с цифрой вроде `45С` -> `45с`, `УР.3` -> `ур. 3`.
            Regex("""^\d+[А-ЯЁ]+$""").matches(core) -> token.lowercase(Locale("ru"))
            core.uppercase(Locale("ru")).startsWith("УР.") ->
                token.lowercase(Locale("ru")).replace("ур.", "ур. ").replace("  ", " ")
            // Кириллические слова в КАПСЕ (включая короткие ИЗ, НА, КОР., ДЕС., ШТ., МИН).
            core.any { it in 'А'..'Я' || it == 'Ё' } && core.none { it in 'а'..'я' || it == 'ё' } ->
                token.lowercase(Locale("ru"))
            // Латинские имена планет/систем в КАПСЕ (`HELIOS`, `PRIME`) -> `Helios`, `Prime`.
            core.length >= 2 && core.all { it in 'A'..'Z' } ->
                token.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            else -> token
        }
    }.joinToString(" ")
    return transformed.replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale("ru")) else ch.toString()
    }
}

private val ZERO_MIN_REGEX = Regex("""\b0\s*МИН\b""", RegexOption.IGNORE_CASE)
private val NON_ZERO_DIGIT_REGEX = Regex("""[1-9]""")
private val OFFLINE_REPORT_TITLE_REGEX = Regex("""(ОФ+ЛАЙН|ОНЛАЙН\s*:\s*ОФ+ЛАЙН)""", RegexOption.IGNORE_CASE)
private val ZERO_BUILDINGS_REGEX = Regex("""ПОСТРОЙКИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_SHIPS_REGEX = Regex("""КОРАБЛИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_TROOPS_REGEX = Regex("""ДЕСАНТ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_MISSIONS_REGEX = Regex("""МИССИИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_RAIDS_REGEX = Regex("""НАЛ[ЕЁ]ТЫ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)

internal fun isEmptyOfflineSummaryEvent(event: EmpireEvent): Boolean {
    val isOfflineReport = event.kind == EmpireEventKind.OFFLINE_SUMMARY ||
        OFFLINE_REPORT_TITLE_REGEX.containsMatchIn(event.title)
    if (!isOfflineReport) return false
    if (event.detail.isBlank()) return true
    if (!NON_ZERO_DIGIT_REGEX.containsMatchIn(event.detail)) return true
    val allZeroCounters = ZERO_BUILDINGS_REGEX.containsMatchIn(event.detail) &&
        ZERO_SHIPS_REGEX.containsMatchIn(event.detail) &&
        ZERO_TROOPS_REGEX.containsMatchIn(event.detail) &&
        ZERO_MISSIONS_REGEX.containsMatchIn(event.detail) &&
        ZERO_RAIDS_REGEX.containsMatchIn(event.detail)
    if (allZeroCounters) return true
    return ZERO_MIN_REGEX.containsMatchIn(event.title) &&
        !NON_ZERO_DIGIT_REGEX.containsMatchIn(event.detail)
}

private enum class EmpireLogFilter(val label: String) {
    ALL("ВСЕ"),
    COMBAT("БОИ"),
    BUILD("СТРОЙКА"),
    FLEET("ФЛОТ"),
}

private fun matchesLogFilter(kind: EmpireEventKind, filter: EmpireLogFilter): Boolean = when (filter) {
    EmpireLogFilter.ALL -> true
    EmpireLogFilter.COMBAT -> kind in setOf(
        EmpireEventKind.BATTLE_WON,
        EmpireEventKind.BATTLE_LOST,
        EmpireEventKind.PLANET_CAPTURED,
        EmpireEventKind.PIRATE_RAID,
        EmpireEventKind.PIRATE_RAID_WARNING,
        EmpireEventKind.AI_SKIRMISH,
        EmpireEventKind.AI_PIRATE_CLASH,
        EmpireEventKind.AI_RAID_WARNING,
        EmpireEventKind.AI_RAID,
        EmpireEventKind.ANOMALY_RAIDED,
        EmpireEventKind.ANOMALY_FAILED,
        EmpireEventKind.ALLIANCE_SUPPORT,
    )
    EmpireLogFilter.BUILD -> kind in setOf(
        EmpireEventKind.BUILDING_COMPLETED,
        EmpireEventKind.SHIP_BUILT,
        EmpireEventKind.TROOP_BUILT,
        EmpireEventKind.ORBITAL_DEFENSE_BUILT,
        EmpireEventKind.COLONY_REPAIRED,
    )
    EmpireLogFilter.FLEET -> kind in setOf(
        EmpireEventKind.FLEET_LAUNCHED,
        EmpireEventKind.FLEET_RETURNED,
        EmpireEventKind.DEPLOY_COMPLETED,
        EmpireEventKind.TRANSPORT_COMPLETED,
        EmpireEventKind.COLONIZATION_COMPLETED,
        EmpireEventKind.SPY_COMPLETED,
        EmpireEventKind.ANOMALY_SCOUTED,
        EmpireEventKind.MISSION_CANCELLED,
    )
}

private fun empireEventIcon(kind: EmpireEventKind): Int = when (kind) {
    EmpireEventKind.BUILDING_COMPLETED,
    EmpireEventKind.COLONY_REPAIRED,
    EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    EmpireEventKind.SHIP_BUILT,
    EmpireEventKind.TROOP_BUILT,
    -> HudIcons.Wrench
    EmpireEventKind.FLEET_RETURNED,
    EmpireEventKind.FLEET_LAUNCHED,
    EmpireEventKind.DEPLOY_COMPLETED,
    EmpireEventKind.MISSION_CANCELLED,
    -> HudIcons.Fleet
    EmpireEventKind.BATTLE_WON,
    EmpireEventKind.BATTLE_LOST,
    EmpireEventKind.PLANET_CAPTURED,
    EmpireEventKind.PIRATE_RAID,
    EmpireEventKind.PIRATE_RAID_WARNING,
    EmpireEventKind.AI_PIRATE_CLASH,
    EmpireEventKind.AI_RAID,
    EmpireEventKind.ANOMALY_RAIDED,
    EmpireEventKind.ANOMALY_FAILED,
    -> HudIcons.Target
    EmpireEventKind.AI_SKIRMISH,
    EmpireEventKind.AI_RAID_WARNING,
    -> HudIcons.Bolt
    EmpireEventKind.ANOMALY_SCOUTED,
    EmpireEventKind.SPY_COMPLETED,
    -> HudIcons.Search
    EmpireEventKind.TRANSPORT_COMPLETED -> HudIcons.Box
    EmpireEventKind.COLONIZATION_COMPLETED -> HudIcons.NavBase
    EmpireEventKind.ALLIANCE_MEMBER_JOINED,
    EmpireEventKind.ALLIANCE_SUPPORT,
    -> HudIcons.Emblem
    EmpireEventKind.CONTRACT_COMPLETED,
    EmpireEventKind.CONTRACT_DECLINED,
    EmpireEventKind.PROLOGUE_STEP,
    -> HudIcons.Tasks
    EmpireEventKind.OFFLINE_SUMMARY -> HudIcons.Codex
}

/** [V62e-8] Акцентный цвет левой полоски журнала по категории: Стройка/Верфь, Флот, Бой. */
private fun empireEventAccent(kind: EmpireEventKind): Color = when (kind) {
    EmpireEventKind.PIRATE_RAID,
    EmpireEventKind.PIRATE_RAID_WARNING,
    EmpireEventKind.AI_RAID,
    EmpireEventKind.AI_RAID_WARNING,
    EmpireEventKind.BATTLE_LOST,
    EmpireEventKind.ANOMALY_FAILED,
    -> VisorColors.Danger
    EmpireEventKind.AI_SKIRMISH -> VisorColors.RivalAccent
    EmpireEventKind.BATTLE_WON,
    EmpireEventKind.PLANET_CAPTURED,
    EmpireEventKind.ANOMALY_RAIDED,
    EmpireEventKind.AI_PIRATE_CLASH,
    -> VisorColors.Warning
    EmpireEventKind.BUILDING_COMPLETED,
    EmpireEventKind.SHIP_BUILT,
    EmpireEventKind.TROOP_BUILT,
    EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    EmpireEventKind.COLONY_REPAIRED,
    -> VisorColors.Gas
    else -> VisorColors.AccentPrimary
}

private val LOG_UNITS_REGEX = Regex("""(\d+)\s*ШТ\.""", RegexOption.IGNORE_CASE)
private val RAID_THREAT_DUPLICATE_PREFIX_REGEX = Regex("""^УГРОЗА\s+ОБНАРУЖЕНА\s*·\s*""", RegexOption.IGNORE_CASE)

private data class GroupedEmpireEvent(
    val event: EmpireEvent,
    val count: Int = 1,
    val totalUnits: Int? = null,
)

/** [V63e] Схлопываем подряд идущие одинаковые записи постройки/ускорения кораблей и юнитов (`×N`) с реальной суммой `ШТ.`. */
private fun groupConsecutiveLogEvents(events: List<EmpireEvent>): List<GroupedEmpireEvent> {
    if (events.isEmpty()) return emptyList()
    val groupableKinds = setOf(
        EmpireEventKind.SHIP_BUILT,
        EmpireEventKind.TROOP_BUILT,
        EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    )
    val result = mutableListOf<GroupedEmpireEvent>()
    for (evt in events) {
        val last = result.lastOrNull()
        val evtUnits = LOG_UNITS_REGEX.find(evt.detail)?.groupValues?.get(1)?.toIntOrNull()
        val lastUnits = last?.event?.let { LOG_UNITS_REGEX.find(it.detail)?.groupValues?.get(1)?.toIntOrNull() }
        val sameDetailOrUnits = last != null && (
            (evtUnits != null && lastUnits != null) ||
                last.event.detail == evt.detail
            )
        val canMerge = last != null &&
            evt.kind in groupableKinds &&
            last.event.kind == evt.kind &&
            last.event.title == evt.title &&
            last.event.planetId == evt.planetId &&
            last.event.battleId == null && evt.battleId == null &&
            sameDetailOrUnits
        if (canMerge) {
            val mergedUnits = if (evtUnits != null && (last.totalUnits != null || lastUnits != null)) {
                (last.totalUnits ?: lastUnits ?: 0) + evtUnits
            } else {
                last.totalUnits
            }
            result[result.lastIndex] = last.copy(count = last.count + 1, totalUnits = mergedUnits)
        } else {
            result += GroupedEmpireEvent(evt, 1, evtUnits)
        }
    }
    return result
}

/**
 * [V27-07] Модальное окно «ЖУРНАЛ СОБЫТИЙ» в едином тёмном скошенном стиле HUD v2.1.
 */
@Composable
internal fun EmpireLogDialog(
    events: List<EmpireEvent>,
    now: Long,
    onOpenBattleReport: (String) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var filter by remember { mutableStateOf(EmpireLogFilter.ALL) }
    val nonEmptyEvents = remember(events) {
        events.filterNot(::isEmptyOfflineSummaryEvent)
    }
    val visibleEvents = remember(nonEmptyEvents, filter) {
        val filtered = nonEmptyEvents.filter { matchesLogFilter(it.kind, filter) }.reversed()
        groupConsecutiveLogEvents(filtered).take(24)
    }
    VisorModalBackdrop(onDismiss = onClose) {
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorModalHeader(
                    title = "ЖУРНАЛ СОБЫТИЙ",
                    subtitle = "Записей в ленте: ${visibleEvents.size}",
                    hudIcon = HudIcons.Codex,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EmpireLogFilter.entries.forEach { option ->
                        VisorChip(
                            label = option.label,
                            selected = filter == option,
                            accent = VisorColors.AccentPrimary,
                            onClick = { filter = option },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }
                }
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (visibleEvents.isEmpty()) {
                        item(key = "empty-events") {
                            VisorStatWell(Modifier.fillMaxWidth()) {
                                HudGlyph(HudIcons.Codex, 15.dp, HudColors.TextSecondary)
                                VisorText("Событий в выбранной категории пока нет", style = VisorType.micro, color = VisorColors.TextSecondary)
                            }
                        }
                    } else {
                        items(visibleEvents, key = { it.event.id }) { grouped ->
                            val event = grouped.event
                            val isDanger = event.kind == EmpireEventKind.PIRATE_RAID ||
                                event.kind == EmpireEventKind.PIRATE_RAID_WARNING ||
                                event.kind == EmpireEventKind.AI_RAID ||
                                event.kind == EmpireEventKind.AI_RAID_WARNING ||
                                event.kind == EmpireEventKind.BATTLE_LOST ||
                                event.kind == EmpireEventKind.ANOMALY_FAILED
                            val eventColor = empireEventAccent(event.kind)
                            val rowShape = CutCornerShape(4.dp)
                            val baseTitle = localizeEmpireEventText(event.title)
                            val displayMultiplier = if (grouped.count > 1) (grouped.totalUnits ?: grouped.count) else 1
                            val displayTitle = if (grouped.count > 1) "$baseTitle ×$displayMultiplier" else baseTitle
                            val clickableBattleId = event.battleId
                            val rawDetail = localizeEmpireEventText(event.detail)
                            val mergedDetail = if (grouped.count > 1 && grouped.totalUnits != null) {
                                LOG_UNITS_REGEX.replace(rawDetail) { "${grouped.totalUnits} шт." }
                            } else {
                                rawDetail
                            }
                            val cleanedDetail = if (
                                event.kind == EmpireEventKind.PIRATE_RAID_WARNING ||
                                event.kind == EmpireEventKind.AI_RAID_WARNING
                            ) {
                                mergedDetail.replace(RAID_THREAT_DUPLICATE_PREFIX_REGEX, "")
                            } else {
                                mergedDetail
                            }
                            val rawSubtitle = when {
                                cleanedDetail.isNotBlank() && baseTitle.startsWith(event.kind.displayName, ignoreCase = true) -> cleanedDetail
                                cleanedDetail.isNotBlank() -> "${event.kind.displayName} · $cleanedDetail"
                                else -> event.kind.displayName
                            }
                            val formattedBody = formatJournalBody(rawSubtitle)

                            val rowContent: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .width(3.dp)
                                            .height(28.dp)
                                            .background(eventColor.copy(alpha = 0.88f), RoundedCornerShape(2.dp)),
                                    )
                                    HudGlyph(
                                        icon = empireEventIcon(event.kind),
                                        size = 15.dp,
                                        tint = eventColor,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            VisorText(
                                                displayTitle,
                                                style = VisorType.label.copy(
                                                    fontSize = 9.5.sp,
                                                    lineHeight = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = if (isDanger) Color(0xFFFFC2C2) else VisorColors.TextPrimary,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f),
                                            )
                                            VisorText(
                                                formatEventTime(event.timestamp, now),
                                                style = VisorType.micro,
                                                color = VisorColors.HudTextSoft,
                                                maxLines = 1,
                                            )
                                        }
                                        VisorText(
                                            formattedBody,
                                            style = VisorType.body.copy(fontSize = 8.5.sp, lineHeight = 11.sp),
                                            color = VisorColors.TextSecondary,
                                            maxLines = 2,
                                        )
                                    }
                                    if (clickableBattleId != null) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            VisorBadge(text = "ОТЧЁТ", color = VisorColors.AccentPrimary)
                                            VisorText(
                                                "›",
                                                style = VisorType.title.copy(fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
                                                color = VisorColors.AccentHighlight,
                                            )
                                        }
                                    }
                                }
                            }

                            val rowFill = if (isDanger) {
                                Color(0xFF1F0D14).copy(alpha = 0.90f)
                            } else {
                                VisorColors.HudCard.copy(alpha = if (clickableBattleId != null) 0.90f else 0.86f)
                            }
                            val rowBorder = if (isDanger) {
                                VisorColors.Danger.copy(alpha = 0.58f)
                            } else if (clickableBattleId != null) {
                                VisorColors.ActionBorder.copy(alpha = 0.65f)
                            } else {
                                VisorColors.BorderSubtle.copy(alpha = 0.85f)
                            }
                            if (clickableBattleId != null) {
                                VisorPressableBox(
                                    onClick = { onOpenBattleReport(clickableBattleId) },
                                    accent = if (isDanger) VisorColors.Danger else VisorColors.AccentPrimary,
                                    shape = rowShape,
                                    fill = rowFill,
                                    border = rowBorder,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    rowContent()
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(rowShape)
                                        .background(rowFill, rowShape)
                                        .border(1.dp, rowBorder, rowShape)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    rowContent()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Empire Log 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Empire Log 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewEmpireLogDialog() {
    val now = 1_700_000_000_000L
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        EmpireLogDialog(
            events = listOf(
                EmpireEvent(
                    id = "e1",
                    timestamp = now - 45_000L,
                    kind = EmpireEventKind.BUILDING_COMPLETED,
                    title = "СТРОЙКА ЗАВЕРШЕНА: ШТАБ УР. 3",
                    detail = "Колония Гелиос Прайм получила новый уровень управления.",
                ),
                EmpireEvent(
                    id = "e2",
                    timestamp = now - 180_000L,
                    kind = EmpireEventKind.BATTLE_WON,
                    title = "ПОБЕДА У АНОМАЛИИ",
                    detail = "Добыча: MTL 650 · GAS 300 · CRY 75",
                    battleId = "b1",
                ),
            ),
            now = now,
            onOpenBattleReport = {},
            onClose = {},
        )
    }
}
