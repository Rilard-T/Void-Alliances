package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.ui.hud.HudIcons
import kotlinx.coroutines.delay

@Composable
fun DebugLogOverlay(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val entries by DevLog.entries.collectAsState()
    val lastCrash by DevLog.lastCrash.collectAsState()
    val clipboard = LocalClipboardManager.current
    var copiedBanner by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        DevLog.refreshCrashLog()
    }
    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1600L)
            copiedBanner = false
        }
    }
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty() && lastCrash == null) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            val nearBottom = lastVisible == null || lastVisible >= entries.lastIndex - 2
            if (nearBottom) {
                listState.animateScrollToItem(entries.lastIndex)
            }
        }
    }

    VisorModalBackdrop(
        onDismiss = onClose,
        modifier = modifier.zIndex(45f),
    ) {
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "DEBUG LOG",
                subtitle = buildString {
                    append("СТРОК: ${entries.size}")
                    if (!lastCrash.isNullOrBlank()) append(" · ЕСТЬ КРАШ")
                    if (copiedBanner) append(" · СКОПИРОВАНО")
                },
                hudIcon = HudIcons.Codex,
                onClose = onClose,
                accent = VisorColors.AccentPrimary,
                trailingExtra = {
                    Row(
                        modifier = Modifier.widthIn(max = 210.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VisorSecondaryButton(
                            label = if (copiedBanner) "СКОПИРОВАНО" else "КОПИРОВАТЬ",
                            accent = VisorColors.AccentHighlight,
                            onClick = {
                                clipboard.setText(AnnotatedString(DevLog.buildExportText()))
                                copiedBanner = true
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                        )
                        VisorSecondaryButton(
                            label = "ОЧИСТИТЬ",
                            accent = VisorColors.Danger,
                            onClick = {
                                DevLog.clearAll()
                                copiedBanner = false
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                        )
                    }
                },
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .scrollEdgeFade(),
            ) {
                val crashText = lastCrash
                if (!crashText.isNullOrBlank()) {
                    item(key = "last_crash") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .background(VisorColors.BgDeep, RoundedCornerShape(6.dp))
                                .border(1.dp, VisorColors.Danger.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                .padding(8.dp),
                        ) {
                            VisorText(
                                "ПОСЛЕДНИЙ КРАШ (СОХРАНЁН ЛОКАЛЬНО)",
                                style = VisorType.label,
                                color = VisorColors.Danger,
                            )
                            Spacer(Modifier.height(4.dp))
                            VisorText(
                                crashText.trim(),
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 40,
                            )
                        }
                    }
                }
                if (entries.isEmpty() && crashText.isNullOrBlank()) {
                    item(key = "empty") {
                        VisorText(
                            "Записей лога и сохранённых крашей нет.",
                            style = VisorType.body,
                            color = VisorColors.TextSecondary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                } else {
                    items(entries) { line ->
                        VisorText(
                            line,
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 4,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }
        }
    }
}
