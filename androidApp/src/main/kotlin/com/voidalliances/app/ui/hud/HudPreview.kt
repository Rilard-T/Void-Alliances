package com.voidalliances.app.ui.hud

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.app.R

/**
 * Превью базовых компонентов HUD (Промпт 2).
 * Игровой код не использует этот файл: он нужен только для визуальной проверки в Android Studio.
 */
@Preview(
    name = "HUD компоненты 915x412",
    device = "spec:width=915dp,height=412dp",
    showBackground = true,
    backgroundColor = 0xFF040913,
)
@Composable
fun HudComponentsPreview() {
    SpaceBackground {
        HudOverlay(
            topStart = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerCard(initial = "E", title = "ECHO · Эгида", subtitle = "Система · SOL")
                    HudChip("Империя · 4")
                }
            },
            topCenter = {
                ResourceBar(
                    items = listOf(
                        ResourceUi(R.drawable.ic_metal, "151K", HudColors.TextPrimary),
                        ResourceUi(R.drawable.ic_gas, "62K", HudColors.TextPrimary),
                        ResourceUi(R.drawable.ic_crystal, "34K", HudColors.TextPrimary),
                        ResourceUi(R.drawable.ic_core, "352", HudColors.TextPrimary),
                    ),
                )
            },
            topEnd = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudIconButton(
                        onClick = {},
                        badge = HudColors.Warning,
                        badgeText = "3",
                    ) {
                        Image(
                            painterResource(R.drawable.ic_settings),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(HudColors.Accent),
                        )
                    }
                    HudIconButton(
                        onClick = {},
                        badge = HudColors.Alert,
                        badgeText = "!",
                    ) {
                        Image(
                            painterResource(R.drawable.ic_tasks),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(HudColors.Accent),
                        )
                    }
                    HudIconButton(onClick = {}) {
                        Image(
                            painterResource(R.drawable.ic_science),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(HudColors.Accent),
                        )
                    }
                }
            },
            bottomStart = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudChip("Операции · 0")
                    HudStatusStrip("Варп-маяк · Активен")
                }
            },
            bottomCenter = {
                NavDock(
                    selected = HudTab.SYSTEM,
                    icons = mapOf(
                        HudTab.GALAXY to R.drawable.ic_nav_galaxy,
                        HudTab.SYSTEM to R.drawable.ic_nav_system,
                        HudTab.BASE to R.drawable.ic_nav_base,
                    ),
                    onSelect = {},
                )
            },
            bottomEnd = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudFleetCard(
                        title = "Флот",
                        subtitle = "Носитель",
                        icon = R.drawable.ic_nav_system,
                        onClick = {},
                    )
                    HudChip("Лог")
                }
            },
        )
    }
}
