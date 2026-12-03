package com.dinoe.clockwise.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The tallest a sheet's content may be: a fraction of the window, measured against the space the
 * keyboard leaves, so the action row at its foot stays above the keys while the reader types. A
 * sheet is its own window, so the window's height comes from the configuration and the keyboard
 * from the insets this composition can see.
 *
 * This is a cap on the content, not on the sheet: the keyboard inset is a modifier of its own, so a
 * caller writes `.imePadding().heightIn(max = rememberSheetMaxHeightDp())` — the padding outside
 * the cap, the content inside it. Total height is then `0.92 × (H − ime) + ime`, which stays under
 * `H` for any keyboard. Applying the cap outside the padding instead charges the keyboard twice and
 * collapses the sheet's action row.
 *
 * The fraction itself is [sheetMaxHeightDp]'s decision; this only feeds it what the sheet can
 * measure. Shared by the calendar, alarm and tag sheets so no sheet re-invents a fixed cap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberSheetMaxHeightDp(): Dp {
    val density = LocalDensity.current
    val windowHeightDp = LocalConfiguration.current.screenHeightDp.toFloat()
    val imeVisible = WindowInsets.isImeVisible
    val imeHeightDp = with(density) { WindowInsets.ime.getBottom(this).toDp().value }
    return sheetMaxHeightDp(
        windowHeightDp = windowHeightDp,
        imeVisible = imeVisible,
        imeHeightDp = imeHeightDp,
    ).dp
}
