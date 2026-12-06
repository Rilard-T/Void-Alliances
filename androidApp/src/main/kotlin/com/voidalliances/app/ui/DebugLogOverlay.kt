package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.voidalliances.app.debug.DevLog

@Composable
fun DebugLogOverlay(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries by DevLog.entries.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) listState.animateScrollToItem(entries.lastIndex)
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(VisorColors.Void.copy(alpha = 0.96f))
            .safeDrawingPadding()
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            accent = VisorColors.VesperaAccent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = spec.modalMaxWidth)
                .heightIn(max = (maxHeight * 0.88f).coerceAtLeast(220.dp)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("DEBUG LOG", style = VisorType.title, color = VisorColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorButton(
                        label = "ОЧИСТИТЬ",
                        accent = VisorColors.TextDim,
                        onClick = { DevLog.clear() },
                        modifier = Modifier.width(92.dp).height(22.dp),
                    )
                    VisorButton(
                        label = "×",
                        accent = VisorColors.TextDim,
                        onClick = onClose,
                        modifier = Modifier.width(28.dp).height(22.dp),
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp),
            ) {
                items(entries) { line ->
                    VisorText(
                        line,
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
    }
}
