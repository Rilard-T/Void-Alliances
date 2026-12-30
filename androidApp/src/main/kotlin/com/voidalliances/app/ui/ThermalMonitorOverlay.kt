package com.voidalliances.app.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.render.RenderTelemetry
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

private data class ThermalSample(
    val tempC: Float? = null,
    val baselineTempC: Float? = null,
    val currentMa: Int? = null,
    val glActive: Boolean = false,
    val glFps: Int = 0,
    val profileLabel: String = "ПЛАВНЫЙ 60",
    val qualityLabel: String = "СР",
)

/**
 * [V67c] Изолированный хост `Термо / FPS монитора`: при выключенном тумблере
 * [PlanetLightSettings.showThermalMonitorFlow] не монтирует контент и даёт 0 нагрузки на CPU.
 */
@Composable
internal fun ThermalMonitorHost(
    suppressed: Boolean,
    modifier: Modifier = Modifier,
) {
    val enabled by PlanetLightSettings.showThermalMonitorFlow.collectAsState()
    if (!enabled || suppressed) return
    ThermalMonitorOverlay(modifier = modifier)
}

/**
 * [V67c] Компактная стеклянная пилюля без перехвата тапов:
 * температура батареи + дельта с момента включения, ток разряда (если поддерживается),
 * статус 3D GL (`ON/PAUSE`), профиль рендера и измеренный FPS.
 */
@Composable
private fun ThermalMonitorOverlay(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var sample by remember { mutableStateOf(ThermalSample()) }
    // [V70a-2] Подписка на реальный статус паузы GL: `GL: ON` -> `GL: PAUSE` без 2.5 с лага опроса.
    val liveGlActive by RenderTelemetry.glActiveFlow.collectAsState()

    LaunchedEffect(Unit) {
        var baseline: Float? = null
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        while (true) {
            val intent = runCatching { context.registerReceiver(null, batteryFilter) }.getOrNull()
            val rawTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                ?: Int.MIN_VALUE
            val tempC = if (rawTenths in -200..1500) rawTenths / 10f else null
            if (baseline == null && tempC != null) {
                baseline = tempC
            }
            val rawCurrent = runCatching {
                batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            }.getOrNull() ?: Int.MIN_VALUE
            val currentMa = when {
                rawCurrent == 0 || rawCurrent == Int.MIN_VALUE -> null
                abs(rawCurrent) >= 10_000 -> rawCurrent / 1000
                else -> rawCurrent
            }
            val profileLabel = if (PlanetLightSettings.renderProfile == PlanetLightSettings.RENDER_PROFILE_ECONOMY) {
                "ЭКОНОМ 30"
            } else {
                "ПЛАВНЫЙ 60"
            }
            val qualityLabel = when (PlanetLightSettings.graphicsQuality) {
                0 -> "НИЗ"
                2 -> "ВЫС"
                else -> "СР"
            }
            sample = ThermalSample(
                tempC = tempC,
                baselineTempC = baseline,
                currentMa = currentMa,
                glActive = RenderTelemetry.glActive,
                glFps = RenderTelemetry.measuredGlFps,
                profileLabel = profileLabel,
                qualityLabel = qualityLabel,
            )
            delay(2_500L)
        }
    }

    val pillShape = remember { RoundedCornerShape(4.dp) }
    val pillBg = remember { VisorColors.BgDeep.copy(alpha = 0.80f) }
    val pillBorder = remember { VisorColors.BorderSubtle.copy(alpha = 0.85f) }
    val monoStyle = remember { VisorType.micro.copy(fontFeatureSettings = "tnum") }

    val tempText = sample.tempC?.let { t ->
        val delta = sample.baselineTempC?.let { b -> t - b } ?: 0f
        val sign = if (delta >= 0f) "+" else ""
        String.format(Locale.US, "%.1f°C (%s%.1f°C)", t, sign, delta)
    } ?: "—°C"
    val currentText = sample.currentMa?.let { ma -> " · ${ma} мА" } ?: ""
    val glText = if (liveGlActive) {
        if (sample.glFps > 0) "GL: ON ${sample.glFps} FPS" else "GL: ON"
    } else {
        "GL: PAUSE"
    }
    val tempColor = when {
        sample.tempC == null -> VisorColors.TextDim
        sample.tempC!! >= 42.0f -> VisorColors.Danger
        sample.tempC!! >= 39.0f -> VisorColors.Warning
        else -> VisorColors.AccentHighlight
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 38.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .background(pillBg, pillShape)
                .border(1.dp, pillBorder, pillShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VisorText(
                text = "БАТ $tempText$currentText",
                style = monoStyle,
                color = tempColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp),
            )
            VisorText(
                text = "$glText · ${sample.profileLabel} · ${sample.qualityLabel}",
                style = monoStyle,
                color = VisorColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}
