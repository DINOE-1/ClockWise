package com.dinoe.clockwise.ui

import kotlin.math.floor

/**
 * The layout decisions the app makes from the window it is given: pure Kotlin, plain numbers in and
 * named arrangements out, so a decision can be tested on the JVM instead of read off a screenshot.
 *
 * Everything here is expressed in dp as a [Float] and in whole counts; no Compose or Android type
 * appears in a signature. Composables measure the environment (the window, the IME, the widths of
 * the labels they will actually render) and ask this file what to do with it.
 */

/** The smallest square an interaction may occupy, in dp. A drawing may be smaller; its tap target may not. */
internal const val TouchFloorDp = 48f

/** Where the "today" control sits when the three view-mode labels and their neighbours are measured. */
internal enum class ControlRowArrangement {
    /** All four controls share one line: the three segments and "today" beside them. */
    SingleLine,

    /** "today" leaves the row for the header, so the segment labels keep their full width. */
    TodayInHeader,
}

/**
 * Chooses whether "today" keeps its place in the control row.
 *
 * Each segment costs its measured label plus [segmentHorizontalPaddingDp] on both sides, and the four
 * controls are separated by [spacingDp] in three gaps. When that total exceeds [availableWidthDp],
 * "today" moves out first — the labels are what tell a reader which view they are in, so they are
 * never the thing that clips.
 */
internal fun decideControlRowArrangement(
    availableWidthDp: Float,
    segmentLabelWidthsDp: List<Float>,
    todayWidthDp: Float,
    segmentHorizontalPaddingDp: Float = 24f,
    spacingDp: Float = 8f,
): ControlRowArrangement {
    val segmentsWidthDp = segmentLabelWidthsDp.sum() +
        segmentLabelWidthsDp.size * 2f * segmentHorizontalPaddingDp

    // Three segments and "today" make four controls, so the row spends one gap per segment.
    val neededWidthDp = segmentsWidthDp + todayWidthDp + segmentLabelWidthsDp.size * spacingDp
    return if (neededWidthDp > availableWidthDp) {
        ControlRowArrangement.TodayInHeader
    } else {
        ControlRowArrangement.SingleLine
    }
}

/** Whether a bottom-bar tab shows its label or falls back to its icon alone. */
internal enum class TabLabelMode { Labels, IconsOnly }

/**
 * Chooses between a tab's label and its icon.
 *
 * A tab cell is [cellWidthDp] wide and the label costs [widestLabelWidthDp] plus
 * [horizontalPaddingDp] on both sides. A label that would not fit whole is dropped rather than
 * clipped: at that scale the word is unreadable anyway, and the icon still names the destination.
 */
internal fun decideTabLabelMode(
    cellWidthDp: Float,
    widestLabelWidthDp: Float,
    horizontalPaddingDp: Float = 8f,
): TabLabelMode =
    if (widestLabelWidthDp + 2f * horizontalPaddingDp > cellWidthDp) {
        TabLabelMode.IconsOnly
    } else {
        TabLabelMode.Labels
    }

/**
 * The month grid's shape: how many week rows it draws, how tall each day cell may be, and whether the
 * minimum-height grid still leaves the selected day its floor. [fits] is false when even the minimum
 * cell height would overrun the window; the calendar then keeps the month and scrolls its grid
 * instead of leaving the month unreachable.
 */
internal data class MonthGridMetrics(val weekRows: Int, val cellHeightDp: Float, val fits: Boolean)

/**
 * Measures the month grid against the height it has.
 *
 * The window gives [availableHeightDp]; the fixed chrome above the grid ([chromeHeightDp]), the
 * weekday header and the [selectedDayFloorDp] a selected day's events need come off the top, and what
 * is left is divided over [weekRows]. The result never drops below [minCellHeightDp] — a smaller
 * drawing is no longer a day a thumb can hit — nor rises above [maxCellHeightDp].
 */
internal fun decideMonthGridMetrics(
    availableHeightDp: Float,
    chromeHeightDp: Float,
    weekdayHeaderHeightDp: Float,
    weekRows: Int,
    selectedDayFloorDp: Float,
    minCellHeightDp: Float = 44f,
    maxCellHeightDp: Float = 48f,
): MonthGridMetrics {
    val rows = weekRows.coerceAtLeast(1)
    val rawCellHeightDp =
        (availableHeightDp - chromeHeightDp - weekdayHeaderHeightDp - selectedDayFloorDp) / rows
    return MonthGridMetrics(
        weekRows = weekRows,
        cellHeightDp = rawCellHeightDp.coerceIn(minCellHeightDp, maxCellHeightDp),
        fits = rawCellHeightDp >= minCellHeightDp,
    )
}

/**
 * The page margin each side of the month grid may take.
 *
 * Seven cells at the [minCellWidthDp] floor are what the width has to buy first; the margin gets
 * what is left over, up to [preferredPaddingDp]. A window too narrow for seven floors gets none, so
 * the cells keep as much room as the window has instead of being squeezed further by the margin.
 */
internal fun monthGridHorizontalPaddingDp(
    availableWidthDp: Float,
    preferredPaddingDp: Float = 16f,
    minCellWidthDp: Float = TouchFloorDp,
): Float = ((availableWidthDp - 7f * minCellWidthDp) / 2f).coerceIn(0f, preferredPaddingDp)

/** How much room the week's hour axis takes: every hour label, or a compact form of it. */
internal enum class HourGutterMode { Full, Compact }

/**
 * The week's column decision: how many days share the width, what the hour axis costs, and whether
 * the readers page sideways to reach the rest.
 */
internal data class WeekColumnFit(
    val visibleDays: Int,
    val hourGutter: HourGutterMode,
    val paging: Boolean,
)

private const val WeekDayCount = 7

/**
 * Fits the week's day columns into [availableWidthDp].
 *
 * Columns are [minColumnWidthDp] at the floor, so the hour axis is given up in stages rather than the
 * columns: first the full gutter, then the compact one. When even that leaves a column under the
 * floor, the week shows as many whole days as the floor allows and pages for the rest.
 */
internal fun decideWeekColumnFit(
    availableWidthDp: Float,
    fullGutterWidthDp: Float,
    compactGutterWidthDp: Float,
    pageMarginDp: Float,
    minColumnWidthDp: Float = TouchFloorDp,
): WeekColumnFit {
    val floor = minColumnWidthDp.coerceAtLeast(1f)

    fun columnWidthDp(gutterWidthDp: Float): Float =
        (availableWidthDp - gutterWidthDp - pageMarginDp) / WeekDayCount

    if (columnWidthDp(fullGutterWidthDp) >= floor) {
        return WeekColumnFit(WeekDayCount, HourGutterMode.Full, paging = false)
    }
    if (columnWidthDp(compactGutterWidthDp) >= floor) {
        return WeekColumnFit(WeekDayCount, HourGutterMode.Compact, paging = false)
    }
    val visibleDays = floor(
        (availableWidthDp - compactGutterWidthDp - pageMarginDp) / floor,
    ).toInt().coerceIn(1, WeekDayCount)
    return WeekColumnFit(visibleDays, HourGutterMode.Compact, paging = visibleDays < WeekDayCount)
}

/**
 * The height a sheet may take: a [fraction] of the window, measured against the space the keyboard
 * leaves. A sheet that keeps its action row above the keyboard is a sheet whose action row can be
 * reached; the result never goes negative, so a keyboard taller than the window still yields a
 * usable window rather than an inverted one.
 *
 * The window is the whole display, but a sheet may not use all of it: the clock at the top
 * ([topInsetDp]) stays readable, and the drag handle the sheet draws above its content
 * ([sheetChromeDp]) is height the content cannot spend. Both come off before the fraction is
 * taken, so on a short window — a phone in landscape, a 3-button navigation bar taking another
 * 48 dp — the sheet's top edge stops at the status bar instead of sliding under it.
 */
internal fun sheetMaxHeightDp(
    windowHeightDp: Float,
    imeVisible: Boolean,
    imeHeightDp: Float = 0f,
    topInsetDp: Float = 0f,
    sheetChromeDp: Float = 0f,
    fraction: Float = 0.92f,
): Float {
    val freeHeightDp = windowHeightDp - topInsetDp - sheetChromeDp -
        if (imeVisible) imeHeightDp else 0f
    return (freeHeightDp * fraction).coerceAtLeast(0f)
}

/**
 * How much of the month's grid a viewport shows: whole week rows only, and the height they take.
 *
 * A grid that is shorter than its rows draws a partly clipped week — half a numeral, half a tap
 * target — which is what a short window (3-button navigation, landscape, split screen) produces
 * when the viewport is whatever height happens to be left. The viewport is therefore measured in
 * whole rows and the remainder goes to the day list below it; the reader scrolls the grid for the
 * weeks that no longer fit, and every week they land on is whole.
 *
 * [visibleRows] never falls below [minRows] while there is room for it, so a window too short for
 * the whole grid still shows a month to pick from rather than a single row.
 */
internal data class GridRowFit(val visibleRows: Int, val viewportHeightDp: Float)

internal fun fitWholeGridRows(
    availableHeightDp: Float,
    rowHeightDp: Float,
    weekRows: Int,
    minRows: Int = 2,
): GridRowFit {
    val rows = weekRows.coerceAtLeast(1)
    val rowHeight = rowHeightDp.coerceAtLeast(1f)
    val rowsThatFit = floor(availableHeightDp / rowHeight).toInt()
    val visibleRows = rowsThatFit.coerceIn(minOf(minRows, rows), rows)
    return GridRowFit(visibleRows = visibleRows, viewportHeightDp = visibleRows * rowHeight)
}

/** The type step a screen title uses: the display size, or one size down. */
internal enum class TitleScaleStep { Normal, Reduced }

/**
 * Chooses whether a title keeps its display size.
 *
 * A title that fits at its [normalWidthDp] stays there; otherwise it steps down once. There is no
 * third step — past that the caller ellipsizes, which is a decision about honest truncation rather
 * than another layout. The result does not depend on [reducedWidthDp]: the caller measures the step
 * it is choosing between, and a reduced title that still overflows is still the reduced one.
 */
internal fun decideTitleScale(
    availableWidthDp: Float,
    normalWidthDp: Float,
    reducedWidthDp: Float,
): TitleScaleStep {
    val normalFits = normalWidthDp <= availableWidthDp
    return if (normalFits) TitleScaleStep.Normal else TitleScaleStep.Reduced
}

/** The window's width class, derived from the window rather than from the kind of device. */
internal enum class WidthSizeClass { Compact, Medium, Expanded }

/** The window's height class: a short window is one where a full-height phone layout does not fit. */
internal enum class HeightSizeClass { Short, Regular }

private const val MediumWidthDp = 600f
private const val ExpandedWidthDp = 840f
private const val ShortHeightDp = 480f

/** Compact below 600 dp, Medium below 840 dp, Expanded from there up — the Material breakpoints. */
internal fun widthSizeClass(widthDp: Float): WidthSizeClass = when {
    widthDp < MediumWidthDp -> WidthSizeClass.Compact
    widthDp < ExpandedWidthDp -> WidthSizeClass.Medium
    else -> WidthSizeClass.Expanded
}

/** Short below 480 dp of height (split screen, a small phone in landscape), Regular above. */
internal fun heightSizeClass(heightDp: Float): HeightSizeClass =
    if (heightDp < ShortHeightDp) HeightSizeClass.Short else HeightSizeClass.Regular

/**
 * The width content may occupy on a wide window: the window itself, or a readable column when the
 * window is wider than [readableWidthDp]. Rows stretched across a tablet read worse than rows held
 * to a comfortable measure.
 */
internal fun constrainedContentWidthDp(
    availableWidthDp: Float,
    readableWidthDp: Float = 720f,
): Float = minOf(availableWidthDp, readableWidthDp)

/**
 * How the shell arranges itself around the keyboard: who pads for the tab bar, whether the bar is on
 * screen, and who owns the keyboard inset.
 */
internal data class KeyboardLayout(
    val shellPadsForTabBar: Boolean,
    val tabBarVisible: Boolean,
    val composerConsumesIme: Boolean,
)

/**
 * Hands the keyboard one owner. With the IME up the tab bar gets out of the way, the shell stops
 * reserving its height, and the composer takes the keyboard inset itself — otherwise the composer
 * would sit a tab bar's height above the keys the reader is typing on.
 */
internal fun decideKeyboardLayout(imeVisible: Boolean): KeyboardLayout =
    if (imeVisible) {
        KeyboardLayout(shellPadsForTabBar = false, tabBarVisible = false, composerConsumesIme = true)
    } else {
        KeyboardLayout(shellPadsForTabBar = true, tabBarVisible = true, composerConsumesIme = false)
    }

/**
 * The inset below the composer: the full keyboard height while the IME is up, and the navigation bar
 * inset when it is not. One of the two is always spent — never both, which is what leaves the
 * composer floating.
 */
internal fun composerBottomInsetDp(
    imeVisible: Boolean,
    imeInsetDp: Float,
    navigationBarInsetDp: Float,
): Float = if (imeVisible) imeInsetDp else navigationBarInsetDp
