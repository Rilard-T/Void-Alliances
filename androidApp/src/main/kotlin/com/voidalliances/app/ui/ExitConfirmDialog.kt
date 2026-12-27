package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.app.R

/**
 * [V10-01] Подтверждение выхода из приложения: системная кнопка «Назад» на
 * корневом уровне не закрывает игру без предупреждения.
 */
private val ExitDoorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExitDoor",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(13f, 4f)
            lineTo(6f, 4f)
            lineTo(6f, 20f)
            lineTo(13f, 20f)
            moveTo(10f, 12f)
            lineTo(20f, 12f)
            moveTo(16.5f, 8.5f)
            lineTo(20f, 12f)
            lineTo(16.5f, 15.5f)
        }
    }.build()
}

@Composable
internal fun ExitConfirmDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(onDismiss = onDismiss, compact = true) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .wrapContentHeight()
                .heightIn(max = (maxHeight * 0.72f).coerceAtLeast(180.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorModalHeader(
                    title = "ВЫХОД ИЗ ПРИЛОЖЕНИЯ",
                    leading = {
                        VisorIcon(
                            imageVector = ExitDoorIcon,
                            tint = VisorColors.TextPrimary,
                            size = 15.dp,
                        )
                    },
                    accent = accent,
                    onClose = onDismiss,
                )
                VisorText(
                    "Текущая сессия будет закрыта. Прогресс колоний и флотов сохранён.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 4,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorPrimaryButton(
                        label = "ОСТАТЬСЯ",
                        accent = accent,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                    )
                    VisorSecondaryButton(
                        label = "ВЫЙТИ",
                        accent = accent,
                        labelColor = Color(0xFFFFA2A2),
                        onClick = onExit,
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Exit confirm 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Exit confirm 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewExitConfirmDialog() {
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        ExitConfirmDialog(accent = VisorColors.AccentPrimary, onDismiss = {}, onExit = {})
    }
}
