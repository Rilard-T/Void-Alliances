package com.voidalliances.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.ui.hud.HudIcons

@Composable
fun DebugLogOverlay(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries by DevLog.entries.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (entries.isNotEmpty()) listState.scrollToItem(entries.lastIndex)
    }
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            val nearBottom = lastVisible == null || lastVisible >= entries.lastIndex - 2
            if (nearBottom) {
                listState.animateScrollToItem(entries.lastIndex)
            }
        }
    }
    VisorModalBackdrop(
        onDismiss = onClose,
        modifier = modifier,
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
                subtitle = "СТРОК В БУФЕРЕ: ${entries.size}",
                hudIcon = HudIcons.Codex,
                onClose = onClose,
                accent = VisorColors.AccentPrimary,
                trailingExtra = {
                    VisorSecondaryButton(
                        label = "ОЧИСТИТЬ",
                        accent = VisorColors.AccentPrimary,
                        onClick = { DevLog.clear() },
                        modifier = Modifier.heightIn(min = 32.dp),
                    )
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
                items(entries) { line ->
                    VisorText(
                        line,
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 3,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }
    }
}
