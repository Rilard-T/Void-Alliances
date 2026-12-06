package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloat
import com.voidalliances.app.ota.OtaPhase
import com.voidalliances.app.ota.OtaUiState

@Composable
fun OtaLoadingOverlay(
    state: OtaUiState,
    onRetry: () -> Unit,
    onEnterWithoutDownload: () -> Unit,
    onMinimize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = state.progress ?: 0f
    val percent = (fraction.coerceIn(0f, 1f) * 100f).toInt()
    val status = when (state.phase) {
        OtaPhase.CHECKING -> "Проверка манифеста"
        OtaPhase.DOWNLOADING -> "Загрузка ассетов"
        OtaPhase.VERIFYING -> "Проверка SHA-256"
        OtaPhase.UPDATED, OtaPhase.UP_TO_DATE -> "Готово"
        OtaPhase.FAILED -> "Нет сети / Ошибка"
        else -> "Пропущено"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VisorColors.Void.copy(alpha = 0.96f))
            .safeDrawingPadding()
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        VisorPanel(
            accent = VisorColors.AegisAccent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(18.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 380.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            VisorText("ЗАГРУЗКА АССЕТОВ", style = VisorType.title, color = VisorColors.TextPrimary)
            Spacer(Modifier.height(4.dp))
            VisorText(status, style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(12.dp))

            // Use a simple indeterminate sweep when no concrete progress yet.
            if (state.progress == null && state.busy) {
                val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "ota")
                val sweep by transition.animateFloat(
                    initialValue = 0.15f,
                    targetValue = 0.85f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        animation = androidx.compose.animation.core.tween(900),
                        repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
                    ),
                    label = "ota-sweep",
                )
                Box(Modifier.fillMaxWidth().height(6.dp).background(VisorColors.Hairline)) {
                    Box(
                        Modifier
                            .fillMaxWidth(sweep.coerceIn(0.05f, 0.95f))
                            .height(6.dp)
                            .background(VisorColors.AegisAccent),
                    )
                }
            } else {
                Box(Modifier.fillMaxWidth().height(6.dp).background(VisorColors.Hairline)) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .height(6.dp)
                            .background(VisorColors.AegisAccent),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            VisorText("$percent%", style = VisorType.title, color = VisorColors.TextPrimary)
            Spacer(Modifier.height(4.dp))

            val filesLine = if (state.filesTotal > 0) {
                "Файлы: ${state.filesCompleted}/${state.filesTotal}"
            } else {
                "Файлы: —"
            }
            val bytesLine = if (state.totalBytes > 0) {
                "${formatCacheSize(state.downloadedBytes)} / ${formatCacheSize(state.totalBytes)}"
            } else if (state.storedBytes > 0) {
                formatCacheSize(state.storedBytes)
            } else {
                "—"
            }
            VisorText(filesLine, style = VisorType.micro, color = VisorColors.TextDim)
            VisorText(bytesLine, style = VisorType.micro, color = VisorColors.TextDim)
            state.currentAsset?.let { asset ->
                Spacer(Modifier.height(4.dp))
                VisorText(
                    asset,
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
            }
            state.detail?.let { detail ->
                Spacer(Modifier.height(4.dp))
                VisorText(
                    detail,
                    style = VisorType.micro,
                    color = if (state.phase == OtaPhase.FAILED) VisorColors.ProgressAttack else VisorColors.TextDim,
                    maxLines = 3,
                )
            }

            Spacer(Modifier.height(12.dp))
            if (state.phase == OtaPhase.FAILED) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VisorButton(
                        label = "ПОВТОРИТЬ",
                        accent = VisorColors.AegisAccent,
                        onClick = onRetry,
                        modifier = Modifier.weight(1f).height(28.dp),
                    )
                    VisorButton(
                        label = "ВОЙТИ БЕЗ ЗАГРУЗКИ",
                        accent = VisorColors.TextDim,
                        onClick = onEnterWithoutDownload,
                        modifier = Modifier.weight(1f).height(28.dp),
                    )
                }
            } else {
                VisorButton(
                    label = "СВЕРНУТЬ",
                    accent = VisorColors.TextDim,
                    onClick = onMinimize,
                    modifier = Modifier.fillMaxWidth().height(26.dp),
                )
            }
            }
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(java.util.Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}
