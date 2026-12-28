package com.voidalliances.app.ui.hud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Превью компонентов и 22 иконок HUD (Промпт B).
 * Игровой код не использует этот файл: он нужен только для визуальной проверки в Android Studio.
 */
@Composable
private fun HudPreviewContent() {
    HudOverlay(
        topStart = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerCard(
                    title = "ECHO · Эгида",
                    subtitle = "Система · SOL",
                    leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                    trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                )
                HudChip("Империя · 4")
                HudIconGallery()
            }
        },
        topCenter = {
            ResourceBar(
                items = listOf(
                    ResourceUi(HudIcons.Metal, "151K", HudColors.TextPrimary),
                    ResourceUi(HudIcons.Fuel, "62K", HudColors.TextPrimary),
                    ResourceUi(HudIcons.Crystal, "34K", HudColors.TextPrimary),
                    ResourceUi(HudIcons.Core, "352", HudColors.Warning),
                ),
                onSigmaClick = {},
            )
        },
        topEnd = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudIconButton(onClick = {}, badge = HudColors.Warning, badgeText = "3") {
                    HudGlyph(HudIcons.Tasks, 24.dp)
                }
                HudIconButton(onClick = {}, badge = HudColors.Alert, badgeText = "!") {
                    HudGlyph(HudIcons.Science, 24.dp)
                }
                HudIconButton(onClick = {}) {
                    HudGlyph(HudIcons.Settings, 24.dp)
                }
            }
        },
        bottomStart = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HudChip("Операции ·", accent = "0", badge = HudColors.Warning, leading = { HudGlyph(HudIcons.Bolt, 16.dp) })
                HudStatusStrip("Варп-маяк · Активен")
            }
        },
        bottomCenter = {
            NavDock(
                selected = HudTab.SYSTEM,
                icons = mapOf(
                    HudTab.GALAXY to HudIcons.NavGalaxy,
                    HudTab.SYSTEM to HudIcons.NavSystem,
                    HudTab.BASE to HudIcons.NavBase,
                ),
                onSelect = {},
            )
        },
        bottomEnd = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudFleetCard(
                    title = "Флот",
                    subtitle = "Носитель",
                    icon = HudIcons.Fleet,
                    onClick = {},
                )
                HudChip("Лог", leading = { HudGlyph(HudIcons.Codex, 16.dp) })
            }
        },
    )
}

/** Все 22 иконки: два ряда по 11. */
@Composable
private fun HudIconGallery() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        HudIcons.all.chunked(11).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { HudGlyph(it, 24.dp, HudColors.TextPrimary) }
            }
        }
    }
}

@Preview(
    name = "HUD 800x360 · fontScale 1.0",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.0f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun HudComponentsPreview100() {
    HudPreviewContent()
}

@Preview(
    name = "HUD 800x360 · fontScale 1.3",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun HudComponentsPreview130() {
    HudPreviewContent()
}

/** Крупный план: все 22 иконки по 24 dp без масштаба HUD. */
@Preview(
    name = "HUD иконки 22 · 24dp",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.0f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun HudIconsPreview() {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(24.dp),
    ) {
        HudIcons.all.chunked(11).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { HudGlyph(it, 24.dp, HudColors.Accent) }
            }
        }
    }
}

@Composable
private fun SciFiTopBarPreviewContent(maxActions: Int = 4) {
    val galaxy = maxActions > 4
    HudOverlay(
        topCenter = {
            SciFiTopBar(
                contextLabel = if (galaxy) "ГАЛАКТИКА · СЕКТОР ORION" else "СИСТЕМА · SOL",
                playerTitle = "COMMANDER · Веспера",
                resources = listOf(
                    HudChromeResource(HudAssets.ResMetal, "117K", "MTL", untinted = true),
                    HudChromeResource(HudAssets.ResGas, "43K", "GAS", untinted = true),
                    HudChromeResource(HudAssets.ResCrystal, "28K", "CRY", untinted = true),
                    HudChromeResource(HudAssets.ResVc, "319", "VC", HudTokens.BadgeAmber, untinted = true),
                ),
                actions = buildList {
                    add(HudChromeAction(HudAssets.TopQuest, onClick = {}, alert = !galaxy, counter = if (!galaxy) "3" else null, untinted = true))
                    add(HudChromeAction(HudAssets.TopAtom, onClick = {}, alert = !galaxy, active = false, untinted = true))
                    add(HudChromeAction(HudAssets.TopLog, onClick = {}, alert = true, untinted = true))
                    if (galaxy) {
                        add(HudChromeAction(HudAssets.TopSearch, onClick = {}, untinted = true))
                        add(HudChromeAction(HudAssets.TopBookmark, onClick = {}, untinted = true))
                    }
                    add(HudChromeAction(HudAssets.TopSettings, onClick = {}, alert = galaxy, untinted = true))
                },
                showSigma = true,
                maxActions = maxActions,
            )
        },
    )
}

@Preview(
    name = "V64g-fix SciFiTopBar 4-btn 800x360 · fontScale 1.0",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.0f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun SciFiTopBarPreview100() {
    SciFiTopBarPreviewContent(maxActions = 4)
}

@Preview(
    name = "V64g-fix SciFiTopBar 4-btn 800x360 · fontScale 1.3",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun SciFiTopBarPreview130() {
    SciFiTopBarPreviewContent(maxActions = 4)
}

@Preview(
    name = "V64g-fix SciFiTopBar 6-btn Galaxy 800x360 · fontScale 1.0",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.0f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun SciFiTopBarGalaxyPreview100() {
    SciFiTopBarPreviewContent(maxActions = 6)
}

@Preview(
    name = "V64g-fix SciFiTopBar 6-btn Galaxy 800x360 · fontScale 1.3",
    device = "spec:width=800dp,height=360dp",
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun SciFiTopBarGalaxyPreview130() {
    SciFiTopBarPreviewContent(maxActions = 6)
}
