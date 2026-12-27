package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.R
import com.voidalliances.app.ota.ApkOtaPhase
import com.voidalliances.app.ota.ApkOtaState
import com.voidalliances.app.ota.OtaUpdater
import kotlinx.coroutines.delay

/**
 * Сплэш холодного запуска: Key Art на фоне `#080D16` и нижняя OTA-строка.
 *
 * [V27-10] Тап по фону больше ничего не пропускает. Раньше у картинки стоял
 * `.clickable(enabled = quiet || tapToContinue)`, где `tapToContinue` включался
 * через 2.6 с: любое нажатие в любом месте скрывало сплэш и сбрасывало игрока
 * на главный экран — в том числе при найденном или скачиваемом обновлении.
 * Теперь корневой слой сплэша перехватывает касания без побочных действий,
 * окно закрывается само только когда проверка закончилась без обновления,
 * а при подтверждённой новой версии оно держит вход до установки.
 */
@Composable
internal fun KeyArtSplashOverlay(
    modifier: Modifier = Modifier,
    /** [A1-fix] Сообщает наружу, держит ли сплэш вход: тюнер на это время скрыт. */
    onVisibilityChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val otaState by OtaUpdater.state.collectAsState()
    var visible by remember { mutableStateOf(true) }
    var artVisible by remember { mutableStateOf(true) }
    var showStatusText by remember { mutableStateOf(true) }
    LaunchedEffect(visible) { onVisibilityChange(visible) }

    LaunchedEffect(Unit) {
        OtaUpdater.initialize(context)
        OtaUpdater.checkForUpdates(scope)
    }

    // Проверка закончилась без обновления или сеть недоступна и версия не
    // подтверждена — офлайн-исключение: штатный вход. Остальные фазы гейт
    // держат, таймера у них нет: сплэш закрывает только `quiet`.
    val quiet = otaState.phase == ApkOtaPhase.NONE ||
        (otaState.phase == ApkOtaPhase.ERROR && !otaState.updateConfirmed)

    LaunchedEffect(quiet) {
        if (quiet) {
            // [V58] Гасим текст версии сплэша до начала fade-out, чтобы он не просвечивал поверх БАЗЫ.
            delay(1_350L)
            showStatusText = false
            delay(250L)
            // [V62e-4b] Сначала арт гаснет на непрозрачной подложке `BgDeep`,
            // и только потом сплэш-слой снимается мгновенно: полупрозрачный
            // логотип STARLIGHT больше не накладывается поверх нижнего дока.
            artVisible = false
            delay(200L)
            visible = false
        } else {
            artVisible = true
            showStatusText = true
        }
    }

    // Пока гейт держит вход, системная кнопка «Назад» тоже ничего не делает.
    BackHandler(enabled = visible && !quiet) { }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)),
        // [V62e-4b] Чистое снятие слоя: арт уже погашен на сплошном фоне,
        // поэтому исчезновение без fade-out не оставляет «призрака» над HUD.
        exit = ExitTransition.None,
        modifier = modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
            AnimatedVisibility(
                visible = artVisible,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Image(
                    painter = painterResource(R.drawable.splash_key_art),
                    contentDescription = null,
                    // `Fit` вместо `Crop`: на 20:9 логотип STARLIGHT виден целиком.
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Прозрачный перехватчик касаний: жесты гасятся здесь и не доходят
            // до карты под сплэшем, но состояние игры не меняется.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // [V37-01] `detectTapGestures` сам гасит down и up, поэтому
                        // нажатие не доходит до карты под сплэшем. Своего
                        // `consume()` у `PressGestureScope` нет (только
                        // `awaitRelease` / `tryAwaitRelease`) — сборка релиза
                        // падала именно на этом вызове.
                        detectTapGestures(onTap = {})
                    },
            )
            // [V58] Текст версии гаснет до начала fade-out сплэша.
            AnimatedVisibility(
                visible = showStatusText,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .zIndex(1f),
            ) {
                // [V62e-3] Статус OTA закреплён у верхнего края с safeDrawingPadding:
                // логотип STARLIGHT в нижней части арта остаётся полностью открытым.
                OtaSplashStatusBar(
                    state = otaState,
                    onUpdate = { OtaUpdater.startDownload(scope) },
                    onRetry = { OtaUpdater.retry(scope) },
                    onInstall = { OtaUpdater.install(context) },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

/** Компактная нижняя полоса OTA на сплэше: проверка, оффер, загрузка, установка. */
@Composable
private fun OtaSplashStatusBar(
    state: ApkOtaState,
    onUpdate: () -> Unit,
    onRetry: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Строка видна с первого кадра: `IDLE` до первого отчёта показываем как проверку.
    val phase = if (state.phase == ApkOtaPhase.IDLE) ApkOtaPhase.CHECKING else state.phase
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        VisorColors.BgDeep.copy(alpha = 0.78f),
                        VisorColors.Scrim.copy(alpha = 0.40f),
                        Color.Transparent,
                    ),
                ),
            )
            // [V62e-3] Верхний край с учётом системных панелей и выреза:
            // статус не касается логотипа «STARLIGHT» внизу сплэш-арта.
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (phase) {
            ApkOtaPhase.CHECKING -> {
                VisorText(
                    "ПРОВЕРКА ОБНОВЛЕНИЙ…",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                OtaIndeterminateLine()
            }

            ApkOtaPhase.AVAILABLE -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    VisorText(
                        "ДОСТУПНА ВЕРСИЯ ${state.versionName}",
                        style = VisorType.telemetry,
                        color = VisorColors.TextPrimary,
                    )
                    VisorText(
                        "Полное обновление игры",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                }
                // Обновление обязательно: у гейта только рабочее действие.
                VisorPrimaryButton(
                    label = "ОБНОВИТЬ",
                    onClick = onUpdate,
                    modifier = Modifier.height(26.dp),
                )
            }

            ApkOtaPhase.DOWNLOADING -> {
                VisorText(
                    "ЗАГРУЗКА ОБНОВЛЕНИЯ · ${(state.progress.coerceIn(0f, 1f) * 100f).toInt()}%",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                val trackShape = remember { RoundedCornerShape(999.dp) }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.40f)
                            .height(3.dp)
                            .clip(trackShape)
                            .background(VisorColors.BorderSubtle),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(trackShape)
                                .background(VisorColors.AccentHighlight),
                        )
                    }
                }
            }

            ApkOtaPhase.NONE -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VisorText(
                    "ВЕРСИЯ АКТУАЛЬНА · ${BuildConfig.VERSION_NAME}",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                // [V62e-3] Технический отладочный счётчик (`manifest=... · 2D=... · 3D=...`)
                // скрыт из пользовательского сплэша: остаётся только статус версии.
            }

            ApkOtaPhase.ERROR -> if (state.updateConfirmed) {
                // Обновление найдено, но загрузка/проверка сорвалась: вход закрыт.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        VisorText(
                            "ОБНОВЛЕНИЕ НЕ ЗАГРУЖЕНО",
                            style = VisorType.telemetry,
                            color = VisorColors.TextPrimary,
                        )
                        state.detail?.let {
                            VisorText(it, style = VisorType.micro, color = VisorColors.Warning, maxLines = 2)
                        }
                    }
                    VisorPrimaryButton(
                        label = "ПОВТОРИТЬ",
                        onClick = onRetry,
                        modifier = Modifier.height(26.dp),
                    )
                }
            } else Column {
                VisorText(
                    "ОБНОВЛЕНИЕ НЕ ПРОВЕРЕНО",
                    style = VisorType.telemetry,
                    color = VisorColors.TextSecondary,
                )
                // Причина видна сразу: таймаут, HTTP-код или разбор version.json.
                state.detail?.let {
                    VisorText(it, style = VisorType.micro, color = VisorColors.Warning)
                }
            }

            ApkOtaPhase.DOWNLOADED -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    VisorText(
                        "ОБНОВЛЕНИЕ ЗАГРУЖЕНО",
                        style = VisorType.telemetry,
                        color = VisorColors.TextPrimary,
                    )
                    state.detail?.let { detail ->
                        VisorText(detail, style = VisorType.micro, color = VisorColors.Warning)
                    }
                }
                VisorPrimaryButton(
                    label = "УСТАНОВИТЬ",
                    onClick = onInstall,
                    modifier = Modifier.height(26.dp),
                )
            }

            else -> Unit
        }
    }
}

/** Тонкий неопределённый циановый индикатор проверки обновлений. */
@Composable
private fun OtaIndeterminateLine() {
    val transition = rememberInfiniteTransition(label = "ota-splash")
    val sweep by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ota-splash-sweep",
    )
    val trackShape = remember { RoundedCornerShape(999.dp) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth(0.40f)
                .height(2.5.dp)
                .clip(trackShape)
                .background(VisorColors.BorderSubtle.copy(alpha = 0.75f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(sweep)
                    .height(2.5.dp)
                    .clip(trackShape)
                    .background(VisorColors.AccentHighlight),
            )
        }
    }
}
