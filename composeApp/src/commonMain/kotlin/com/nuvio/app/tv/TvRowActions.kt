package com.nuvio.app.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester

/**
 * Focus targets of a clickable row that has its own buttons (favorite, delete, record…).
 * The D-pad only searches among siblings, so it never enters a focused row: on TV, Right goes from
 * the row to its first button and Left goes back to the row.
 */
class TvRowFocus internal constructor() {
    internal val row = FocusRequester()
    internal val action = FocusRequester()
}

@Composable
fun rememberTvRowFocus(): TvRowFocus = remember { TvRowFocus() }

/**
 * The clickable row: apply it before the clickable modifier. [hasActions] must be true only while
 * the first [tvRowAction] is on screen. No-op without a [TvShell].
 */
@Composable
fun Modifier.tvRowWithActions(focus: TvRowFocus, hasActions: Boolean = true): Modifier {
    if (LocalTvShell.current == null) return this
    return this
        .focusRequester(focus.row)
        .focusProperties { if (hasActions) right = focus.action }
}

/** A button inside the row: apply it before the clickable modifier. No-op without a [TvShell]. */
@Composable
fun Modifier.tvRowAction(focus: TvRowFocus, isFirst: Boolean = true): Modifier {
    if (LocalTvShell.current == null) return this
    return this
        .then(if (isFirst) Modifier.focusRequester(focus.action) else Modifier)
        .focusProperties { left = focus.row }
}
