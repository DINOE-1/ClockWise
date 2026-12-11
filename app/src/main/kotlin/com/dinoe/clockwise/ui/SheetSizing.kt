package com.dinoe.clockwise.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The height a bottom sheet spends above its content: the drag handle and the sheet's own top
 * padding. It comes off the content's budget so the sheet's top edge — handle included — clears the
 * status bar instead of sliding under the clock on a short window.
 */
private const val SheetTopChromeDp = 32f

/**
 * The tallest a sheet's content may be: a fraction of the window, measured against the space the
 * keyboard and the status bar leave, so the action row at its foot stays above the keys while the
 * reader types and the sheet's top edge stays below the clock.
 *
 * The window is the one this composition is actually in — [LocalWindowInfo]'s container, which is
 * the sheet's own window — not [androidx.compose.ui.platform.LocalConfiguration]'s screen size.
 * The configuration reports the display, which under edge-to-edge includes the areas the system
 * bars own; on a landscape phone with a 3-button navigation bar that difference is the 48 dp row
 * that used to push the sheet under the status bar.
 *
 * This is a cap on the content, not on the sheet: the keyboard inset is a modifier of its own, so a
 * caller writes `.imePadding().heightIn(max = rememberSheetMaxHeightDp())` — the padding outside
 * the cap, the content inside it. Total height is then `0.92 × (H − top − chrome − ime) + ime`,
 * which stays under the window for any keyboard. Applying the cap outside the padding instead
 * charges the keyboard twice and collapses the sheet's action row.
 *
 * The fraction itself is [sheetMaxHeightDp]'s decision; this only feeds it what the sheet can
 * measure. Shared by the calendar, alarm, tag and AI sheets so no sheet re-invents a fixed cap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberSheetMaxHeightDp(): Dp {
    val density = LocalDensity.current
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    // A preview or a detached composition reports no container; the configuration is the only
    // window left to measure against then.
    val windowHeightDp = if (windowHeightPx > 0) {
        with(density) { windowHeightPx.toDp().value }
    } else {
        LocalConfiguration.current.screenHeightDp.toFloat()
    }
    val imeVisible = WindowInsets.isImeVisible
    val imeHeightDp = with(density) { WindowInsets.ime.getBottom(this).toDp().value }
    val topInsetDp = with(density) { WindowInsets.systemBars.getTop(this).toDp().value }
    return sheetMaxHeightDp(
        windowHeightDp = windowHeightDp,
        imeVisible = imeVisible,
        imeHeightDp = imeHeightDp,
        topInsetDp = topInsetDp,
        sheetChromeDp = SheetTopChromeDp,
    ).dp
}
