package com.nuvio.app.features.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.tv.LocalTvShell

internal val LiveTvTileColor = Color.White.copy(alpha = 0.09f)

/**
 * One piece of a card made of several list items: the rows of a league look like a single card
 * while the list still builds only the ones on screen. The gap of the list is closed between them.
 */
@Composable
internal fun Modifier.liveTvCardSegment(isFirst: Boolean = true, isLast: Boolean = true): Modifier {
    val tokens = MaterialTheme.nuvio
    val gap = tokens.spacing.listGap
    val radius = NuvioTokens.Radius.card
    val shape = RoundedCornerShape(
        topStart = if (isFirst) radius else 0.dp,
        topEnd = if (isFirst) radius else 0.dp,
        bottomStart = if (isLast) radius else 0.dp,
        bottomEnd = if (isLast) radius else 0.dp,
    )
    val joined = if (isFirst) {
        this
    } else {
        this.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val overlap = gap.roundToPx().coerceAtMost(placeable.height)
            layout(placeable.width, placeable.height - overlap) { placeable.place(0, -overlap) }
        }
    }
    return joined.clip(shape).background(tokens.colors.surface)
}

/**
 * TV: text without actions takes the focus, so the D-pad can scroll through the game details.
 * Nothing changes elsewhere.
 */
@Composable
internal fun Modifier.sportsTvStop(): Modifier {
    if (LocalTvShell.current == null) return this
    var isFocused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { isFocused = it.isFocused }
        .clip(MaterialTheme.nuvio.shapes.compactCard)
        .background(if (isFocused) MaterialTheme.nuvio.colors.overlaySelected else Color.Transparent)
        .focusable()
}
