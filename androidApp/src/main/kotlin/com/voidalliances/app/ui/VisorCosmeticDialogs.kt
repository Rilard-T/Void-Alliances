package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import com.voidalliances.app.ui.hud.LocalHudTuner
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.voidalliances.app.R
import com.voidalliances.app.render.PlanetLightSettings
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.economy.ColonySummary
import com.voidalliances.core.economy.CommanderBonus
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticCategory
import com.voidalliances.core.model.CosmeticItem
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.PlayerProfile
import java.util.Locale

/**
 * Отдельный экран косметики планет и звёзд.
 *
 * Профиль командира больше не перегружен витриной: покупки и надевание
 * живут здесь и открываются из верхнего HUD. Косметика кораблей сюда не
 * попадает — [CosmeticCatalog.profileItems] отдаёт только планеты и звёзды.
 */
@Composable
fun CosmeticsDialog(
    player: PlayerProfile,
    ownedCosmetics: Set<String>,
    onEquip: (String) -> Unit,
    themeAccent: Color = player.faction.visorAccent(),
    onDismiss: () -> Unit,
) {
    val accent = themeAccent
    val lightCtx = LocalContext.current
    var lightPreset by remember { mutableStateOf(PlanetLightSettings.preset) }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    VisorModalBackdrop(
        onDismiss = onDismiss,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "КОСМЕТИКА ПЛАНЕТ И ЗВЁЗД",
                subtitle = "ЗВЁЗДЫ: ${player.stellarCredits} · КУПЛЕНО ${ownedCosmetics.size}",
                accent = VisorColors.AccentPrimary,
                hudIcon = HudIcons.Crystal,
                onClose = onDismiss,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .scrollEdgeFade()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorPanelShell(accent = VisorColors.AccentPrimary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HudGlyph(HudIcons.Bolt, 16.dp, HudColors.Accent)
                        VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        PlanetLightSettings.Preset.entries.forEach { preset ->
                            VisorChip(
                                label = when (preset) {
                                    PlanetLightSettings.Preset.DAY -> "ДЕНЬ"
                                    PlanetLightSettings.Preset.SIDE -> "БОК"
                                    PlanetLightSettings.Preset.NIGHT -> "НОЧЬ"
                                    PlanetLightSettings.Preset.AUTO -> "АВТО"
                                },
                                selected = lightPreset == preset,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    lightPreset = preset
                                    PlanetLightSettings.savePreset(lightCtx, preset)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                        }
                    }
                }
                CosmeticCatalog.profileItems.groupBy { it.category }.forEach { (category, items) ->
                    val sectionIcon = when (category) {
                        CosmeticCategory.PLANET_ATMOSPHERE,
                        CosmeticCategory.PLANET_NIGHT_LIGHTS,
                        CosmeticCategory.PLANET_ORBITAL_RING,
                        -> HudIcons.NavBase
                        else -> HudIcons.NavSystem
                    }
                    VisorPanelShell(accent = VisorColors.AccentPrimary) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HudGlyph(sectionIcon, 16.dp, HudColors.Accent)
                            VisorText(category.visorTitle(), style = VisorType.label, color = VisorColors.AccentHighlight)
                        }
                        items.forEach { cosmetic ->
                            CosmeticRow(
                                cosmetic = cosmetic,
                                owned = ownedCosmetics.contains(cosmetic.id),
                                equipped = player.cosmetics.isEquipped(cosmetic),
                                accent = VisorColors.AccentPrimary,
                                onToggle = { onEquip(cosmetic.id) },
                            )
                        }
                    }
                }
                VisorStatWell(Modifier.fillMaxWidth()) {
                    HudGlyph(HudIcons.Crystal, 14.dp, HudColors.TextSecondary)
                    VisorText(
                        "Косметика применяется только к планетам и звёздам и не влияет на бой, добычу и таймеры.",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            }
        }
}

private fun CosmeticCategory.visorTitle(): String = when (this) {
    CosmeticCategory.PLANET_ATMOSPHERE -> "АТМОСФЕРА ПЛАНЕТ"
    CosmeticCategory.PLANET_NIGHT_LIGHTS -> "НОЧНЫЕ ОГНИ"
    CosmeticCategory.PLANET_ORBITAL_RING -> "ОРБИТАЛЬНЫЕ КОЛЬЦА"
    CosmeticCategory.STAR_SPECTRUM -> "СПЕКТР ЗВЁЗД"
    CosmeticCategory.STAR_CORONA -> "КОРОНЫ ЗВЁЗД"
    CosmeticCategory.BINARY_SYSTEM -> "ДВОЙНЫЕ СИСТЕМЫ"
    CosmeticCategory.NEBULA_GLOW -> "ТУМАННОСТИ"
    CosmeticCategory.SHIP_SKIN,
    CosmeticCategory.TRAIL_VFX,
    CosmeticCategory.SHIELD_VFX,
    CosmeticCategory.WEAPON_VFX,
    CosmeticCategory.AVATAR_FRAME,
    CosmeticCategory.MONUMENT,
    -> name
}

private fun CosmeticLoadout.isEquipped(item: CosmeticItem): Boolean = when (item.category) {
    CosmeticCategory.SHIP_SKIN -> shipSkinId
    CosmeticCategory.TRAIL_VFX -> engineTrailId
    CosmeticCategory.SHIELD_VFX -> shieldVfxId
    CosmeticCategory.WEAPON_VFX -> weaponVfxId
    CosmeticCategory.AVATAR_FRAME -> avatarFrameId
    CosmeticCategory.MONUMENT -> planetMonumentId
    CosmeticCategory.PLANET_ATMOSPHERE -> planetAtmosphereId
    CosmeticCategory.PLANET_NIGHT_LIGHTS -> planetNightLightsId
    CosmeticCategory.PLANET_ORBITAL_RING -> planetOrbitalRingId
    CosmeticCategory.STAR_SPECTRUM -> starSpectrumId
    CosmeticCategory.STAR_CORONA -> starCoronaId
    CosmeticCategory.BINARY_SYSTEM -> binarySystemId
    CosmeticCategory.NEBULA_GLOW -> nebulaGlowId
} == item.id

/**
 * Стартовый экран нового профиля: имя командира и выбор расы.
 *
 * Показывается, только если сервер ещё не инициализировал профиль
 * (`GameState.profileInitialized == false`). В DEV-панели те же данные можно
 * переключить повторно.
 */
private fun doctrineShortPercent(multiplier: Double): String {
    val pct = kotlin.math.round((multiplier - 1.0) * 100.0).toInt()
    return "+$pct%"
}

private fun Faction.doctrineShortBonus(): String = when (this) {
    Faction.AEGIS -> {
        val shield = doctrineShortPercent(FactionBonus.shieldMultiplier(this))
        val armour = doctrineShortPercent(FactionBonus.armourMultiplier(this))
        "${if (shield == armour) shield else "$shield/$armour"} щит и броня"
    }
    Faction.XYLAR ->
        "${doctrineShortPercent(FactionBonus.damageMultiplier(this))} урон оружия"
    Faction.VESPERA -> {
        val production = doctrineShortPercent(FactionBonus.productionMultiplier(this))
        val speed = doctrineShortPercent(FactionBonus.speedMultiplier(this))
        "${if (production == speed) production else "$production/$speed"} добыча и полёт"
    }
    Faction.PIRATES -> ""
}

@Composable
fun StartProfileDialog(
    initialFaction: Faction,
    onConfirm: (String, Faction) -> Unit,
) {
    var nickname by remember { mutableStateOf("") }
    var faction by remember { mutableStateOf(initialFaction) }
    val accent = VisorColors.AccentPrimary
    val canStart = nickname.trim().length >= 2
    androidx.activity.compose.BackHandler(enabled = true) { }
    VisorModalBackdrop(
        onDismiss = null,
        applyImePadding = true,
    ) {
        val tuner = LocalHudTuner.current
        val headerShape = remember { CutCornerShape(6.dp) }
        val titleScale = tuner.panelTitleTextScale.coerceIn(0.4f, 2.5f)
        val bodyScale = tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f)
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .heightIn(max = (maxHeight * 0.91f).coerceAtLeast(220.dp)),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(headerShape)
                        .background(VisorColors.HudGlass.copy(alpha = (0.94f * tuner.panelBgAlpha).coerceIn(0f, 1f)), headerShape)
                        .border(0.8.dp, VisorColors.HudSteel.copy(alpha = 0.38f * tuner.panelBorderAlpha.coerceIn(0f, 1f)), headerShape)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudGlyph(icon = HudIcons.Emblem, size = 18.dp, tint = HudColors.Accent)
                    CompositionLocalProvider(LocalVisorModalBodyScale provides 1f) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            VisorText(
                                "НОВЫЙ КОМАНДИР",
                                style = VisorType.title.copy(
                                    fontSize = 13.5.sp * titleScale,
                                    lineHeight = 16.sp * titleScale,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = VisorColors.TextPrimary,
                                maxLines = 2,
                            )
                            VisorText(
                                "ВВЕДИТЕ ИМЯ И ВЫБЕРИТЕ ВИД / ПРОИСХОЖДЕНИЕ",
                                style = VisorType.micro.copy(
                                    fontSize = 10.sp * bodyScale,
                                    lineHeight = 12.sp * bodyScale,
                                ),
                                color = VisorColors.HudTextSoft,
                                maxLines = 2,
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .background(VisorColors.Void.copy(alpha = 0.8f), CutCornerShape(4.dp))
                        .border(1.dp, VisorColors.Hairline, CutCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = nickname,
                        onValueChange = { nickname = it.take(18) },
                        singleLine = true,
                        textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (nickname.isEmpty()) {
                        VisorText("ИМЯ КОМАНДИРА", style = VisorType.micro, color = VisorColors.TextDim)
                    }
                }
                VisorText("ВИД / ПРОИСХОЖДЕНИЕ", style = VisorType.micro, color = VisorColors.TextDim)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Faction.AEGIS, Faction.XYLAR, Faction.VESPERA).forEach { option ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            VisorChip(
                                label = option.shortTag(),
                                selected = option == faction,
                                accent = accent,
                                onClick = { faction = option },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                            )
                            VisorText(
                                option.doctrineShortBonus(),
                                style = VisorType.micro.copy(
                                    fontSize = 9.sp * bodyScale,
                                    lineHeight = 11.sp * bodyScale,
                                ),
                                color = if (option == faction) VisorColors.TextPrimary else VisorColors.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                VisorPrimaryButton(
                    label = "НАЧАТЬ СЛУЖБУ",
                    accent = accent,
                    enabled = canStart,
                    onClick = { onConfirm(nickname.trim(), faction) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp),
                )
            }
        }
    }
}

@Composable
fun BonusRow(bonus: CommanderBonus, accent: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            VisorText(bonus.label, style = VisorType.label, color = VisorColors.TextPrimary, maxLines = 2)
            if (bonus.detail.isNotEmpty()) {
                VisorText(bonus.detail, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
            }
        }
        val displayValue = formatCommanderBonusValue(bonus.value)
        VisorText(displayValue, style = VisorType.telemetry, color = VisorColors.HudTextSoft)
    }
}

/** [V67b] Приводит сырые множители (`×1.00`, `×1.15`, `+1.07`) к чистому `%`-формату (`+0%`, `+15%`, `+7%`). */
private fun formatCommanderBonusValue(raw: String): String {
    val trimmed = raw.trim()
    val multStr = when {
        trimmed.startsWith("×") -> trimmed.removePrefix("×")
        trimmed.startsWith("+") && trimmed.contains('.') && !trimmed.endsWith("%") && !trimmed.contains(' ') ->
            trimmed.removePrefix("+")
        else -> return raw
    }
    val mult = multStr.toDoubleOrNull() ?: return raw
    val pct = kotlin.math.round((mult - 1.0) * 100.0).toInt()
    return if (pct >= 0) "+$pct%" else "$pct%"
}

@Composable
fun ColonyRow(
    colony: ColonySummary,
    accent: Color,
    incomingRaidRemainingMs: Long? = null,
    onClick: () -> Unit,
) {
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        fill = VisorColors.BgDeep,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    colony.name.uppercase(Locale.US),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                if (incomingRaidRemainingMs != null) {
                    VisorBadge(
                        text = "НАЛЁТ ${formatDuration(incomingRaidRemainingMs)}",
                        color = VisorColors.PirateRaid,
                    )
                }
                VisorBadge(
                    text = "ШТАБ ${colony.hqLevel}",
                    color = accent,
                )
            }
            VisorText(
                "${colony.systemName} · ${colony.biomeName}" +
                    (if (colony.isUpgrading) " · В РАБОТЕ" else "") +
                    " · ФЛОТ ${colony.fleetCount}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
            // [V62e-3] Структурированные строки колонии вместо плотной стены
            // моноширинного текста: склад и добыча с иконками ресурсов.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("СКЛАД", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
                HudStatTag(
                    icon = HudIcons.Metal,
                    text = formatAmount(colony.resources.metal),
                    tint = VisorColors.Metal,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
                HudStatTag(
                    icon = HudIcons.Fuel,
                    text = formatAmount(colony.resources.gas),
                    tint = VisorColors.Gas,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
                HudStatTag(
                    icon = HudIcons.Crystal,
                    text = formatAmount(colony.resources.crystals),
                    tint = VisorColors.Crystals,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(HudIcons.Pickaxe, 10.dp, accent)
                VisorText("ДОБЫЧА", style = VisorType.micro, color = accent, maxLines = 1)
                HudStatTag(
                    icon = HudIcons.Metal,
                    text = "+${formatEchoRatePerHour(colony.production.metal)}/ч",
                    tint = VisorColors.Metal,
                    textColor = VisorColors.Metal,
                    iconSize = 10.dp,
                )
                HudStatTag(
                    icon = HudIcons.Fuel,
                    text = "+${formatEchoRatePerHour(colony.production.gas)}/ч",
                    tint = VisorColors.Gas,
                    textColor = VisorColors.Gas,
                    iconSize = 10.dp,
                )
                HudStatTag(
                    icon = HudIcons.Crystal,
                    text = "+${formatEchoRatePerHour(colony.production.crystals)}/ч",
                    tint = VisorColors.Crystals,
                    textColor = VisorColors.Crystals,
                    iconSize = 10.dp,
                )
            }
            // Бонусы зданий этой планеты: они не переносятся на другие колонии.
            colony.bonuses.forEach { bonus ->
                VisorText(
                    "${bonus.label}: ${bonus.value}",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
fun CosmeticRow(
    cosmetic: CosmeticItem,
    owned: Boolean,
    equipped: Boolean,
    accent: Color,
    onToggle: () -> Unit,
) {
    VisorStatWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            VisorText(cosmetic.name, style = VisorType.label, color = VisorColors.TextPrimary, maxLines = 2)
            VisorText(
                "${cosmeticRarityLabel(cosmetic.rarity)} · ${cosmeticCategoryLabel(cosmetic.category)}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }
        when {
            equipped -> VisorSecondaryButton(
                label = "АКТИВНО",
                accent = accent,
                enabled = false,
                onClick = {},
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
            owned -> VisorPrimaryButton(
                label = "НАДЕТЬ",
                accent = VisorColors.AccentPrimary,
                onClick = onToggle,
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
            else -> VisorSecondaryButton(
                label = "${cosmetic.priceStellarCredits} ЗВЁЗД",
                accent = VisorColors.AccentPrimary,
                leading = { HudGlyph(HudIcons.Crystal, 12.dp, HudColors.Accent) },
                onClick = onToggle,
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
        }
    }
}


/** Человекочитаемая редкость косметики вместо сырого имени enum. */
private fun cosmeticRarityLabel(rarity: com.voidalliances.core.model.CosmeticRarity): String = when (rarity) {
    com.voidalliances.core.model.CosmeticRarity.COMMON -> "ОБЫЧНЫЙ"
    com.voidalliances.core.model.CosmeticRarity.RARE -> "РЕДКИЙ"
    com.voidalliances.core.model.CosmeticRarity.EPIC -> "ЭПИЧЕСКИЙ"
    com.voidalliances.core.model.CosmeticRarity.LEGENDARY -> "ЛЕГЕНДАРНЫЙ"
}

/** Человекочитаемая категория косметики вместо `SHIP_SKIN`-подобных кодов. */
private fun cosmeticCategoryLabel(
    category: com.voidalliances.core.model.CosmeticCategory,
): String = when (category) {
    com.voidalliances.core.model.CosmeticCategory.SHIP_SKIN -> "КОРПУС"
    com.voidalliances.core.model.CosmeticCategory.TRAIL_VFX -> "СЛЕД"
    com.voidalliances.core.model.CosmeticCategory.SHIELD_VFX -> "ЩИТ"
    com.voidalliances.core.model.CosmeticCategory.WEAPON_VFX -> "ОРУЖИЕ"
    com.voidalliances.core.model.CosmeticCategory.AVATAR_FRAME -> "АВАТАР"
    com.voidalliances.core.model.CosmeticCategory.MONUMENT -> "МОНУМЕНТ"
    com.voidalliances.core.model.CosmeticCategory.PLANET_ATMOSPHERE -> "АТМОСФЕРА"
    com.voidalliances.core.model.CosmeticCategory.PLANET_NIGHT_LIGHTS -> "ОГНИ"
    com.voidalliances.core.model.CosmeticCategory.PLANET_ORBITAL_RING -> "КОЛЬЦА"
    com.voidalliances.core.model.CosmeticCategory.STAR_SPECTRUM -> "СПЕКТР"
    com.voidalliances.core.model.CosmeticCategory.STAR_CORONA -> "КОРОНА"
    com.voidalliances.core.model.CosmeticCategory.BINARY_SYSTEM -> "ДВОЙНАЯ"
    com.voidalliances.core.model.CosmeticCategory.NEBULA_GLOW -> "НЕБУЛА"
}
