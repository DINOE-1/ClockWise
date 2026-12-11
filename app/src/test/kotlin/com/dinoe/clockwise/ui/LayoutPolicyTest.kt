package com.dinoe.clockwise.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the layout policy: each test states a window in domain terms and asserts the
 * arrangement a reader would notice — where "today" sits, whether tab labels survive, how tall a
 * month cell is, how many week columns fit, where the create action lives, what the keyboard costs.
 */
class LayoutPolicyTest {
    // The calendar's real chrome: the heights a month grid has to leave alone.
    private val headerHeightDp = 88f
    private val controlRowHeightDp = 58f
    private val weekdayHeaderHeightDp = 30f
    private val tabBarHeightDp = 80f
    private val selectedDayFloorDp = 96f
    private val calendarChromeDp = headerHeightDp + controlRowHeightDp + tabBarHeightDp

    // The week's real widths.
    private val fullGutterDp = 64f
    private val compactGutterDp = 32f
    private val weekPageMarginDp = 16f

    // Measured label widths from the bundled type face (Archivo), per the spec.
    private val monthLabelEnDp = 65f
    private val weekLabelEnDp = 48f
    private val dayLabelEnDp = 40f
    private val todayLabelEnDp = 80f

    private fun monthMetrics(
        availableHeightDp: Float,
        weekRows: Int,
    ) = decideMonthGridMetrics(
        availableHeightDp = availableHeightDp,
        chromeHeightDp = calendarChromeDp,
        weekdayHeaderHeightDp = weekdayHeaderHeightDp,
        weekRows = weekRows,
        selectedDayFloorDp = selectedDayFloorDp,
    )

    private fun weekFit(availableWidthDp: Float) = decideWeekColumnFit(
        availableWidthDp = availableWidthDp,
        fullGutterWidthDp = fullGutterDp,
        compactGutterWidthDp = compactGutterDp,
        pageMarginDp = weekPageMarginDp,
    )

    @Test
    fun controlRowKeepsTodayWhenTheLabelsFit() {
        // zh-TW at scale 1.0: 月 / 週 / 日 are a single glyph each, and 今天 is short.
        val arrangement = decideControlRowArrangement(
            availableWidthDp = 360f,
            segmentLabelWidthsDp = listOf(16f, 16f, 16f),
            todayWidthDp = 72f,
        )
        assertEquals(ControlRowArrangement.SingleLine, arrangement)
    }

    @Test
    fun controlRowMovesTodayToTheHeaderWhenTheLabelsDoNotFit() {
        // English on a 360 dp phone: "Month" alone needs 65 dp, and the row has 59 dp per segment.
        val arrangement = decideControlRowArrangement(
            availableWidthDp = 360f,
            segmentLabelWidthsDp = listOf(monthLabelEnDp, weekLabelEnDp, dayLabelEnDp),
            todayWidthDp = todayLabelEnDp,
        )
        assertEquals(ControlRowArrangement.TodayInHeader, arrangement)
    }

    @Test
    fun tabLabelsStayWhenTheyFit() {
        val mode = decideTabLabelMode(cellWidthDp = 72f, widestLabelWidthDp = 40f)
        assertEquals(TabLabelMode.Labels, mode)
    }

    @Test
    fun tabLabelsFallBackToIconsWhenTheLabelDoesNotFit() {
        // "Calendar" at text scale 2.0 is 99 dp against a ~64 dp cell.
        val mode = decideTabLabelMode(cellWidthDp = 64f, widestLabelWidthDp = 99f)
        assertEquals(TabLabelMode.IconsOnly, mode)
    }

    @Test
    fun monthGridCompressesToFiveRowsOf44DpOnAShortWindow() {
        // The spec's short phone is 640 dp tall; 68 dp of status and gesture bars leave 572 dp of
        // app. A five-week month gets 572 - 226 (chrome) - 30 (weekday) - 96 (selected day) = 220 dp,
        // so each cell compresses from its preferred 48 dp to the 44 dp floor.
        val metrics = monthMetrics(availableHeightDp = 640f - 68f, weekRows = 5)
        assertEquals(5, metrics.weekRows)
        assertEquals(44f, metrics.cellHeightDp, 0.01f)
        assertTrue(metrics.fits)
    }

    @Test
    fun monthReportsWhenEvenTheMinimumGridDoesNotFit() {
        // A 480 dp-tall window leaves 480 - 226 - 30 - 96 = 128 dp: 25.6 dp a row, under the floor.
        val metrics = monthMetrics(availableHeightDp = 480f, weekRows = 5)
        assertFalse(metrics.fits)
        // The grid still reports the floor rather than a cell no thumb could hit.
        assertEquals(44f, metrics.cellHeightDp, 0.01f)
    }

    @Test
    fun monthCellsGrowNoFurtherThanThePreferredHeight() {
        // A tall window leaves 89.6 dp a row; the cell stops at the preferred 48 dp.
        val metrics = monthMetrics(availableHeightDp = 800f, weekRows = 5)
        assertEquals(48f, metrics.cellHeightDp, 0.01f)
        assertTrue(metrics.fits)
    }

    @Test
    fun weekKeepsSevenColumnsAndTheFullGutterWhenItFits() {
        // A phone in landscape: (480 - 64 - 16) / 7 gives every day 57 dp.
        val fit = weekFit(availableWidthDp = 480f)
        assertEquals(7, fit.visibleDays)
        assertEquals(HourGutterMode.Full, fit.hourGutter)
        assertFalse(fit.paging)
    }

    @Test
    fun weekUsesTheCompactGutterBeforeDroppingDays() {
        // A 412 dp phone: the full gutter leaves 47.4 dp a column, the compact one leaves 52 dp.
        val fit = weekFit(availableWidthDp = 412f)
        assertEquals(7, fit.visibleDays)
        assertEquals(HourGutterMode.Compact, fit.hourGutter)
        assertFalse(fit.paging)
    }

    @Test
    fun weekShowsFivePagedDaysWhenColumnsWouldFallBelowTheFloor() {
        // A 320 dp split-screen pane: 272 dp of column space is five whole 54 dp days, and the rest
        // of the week is reached by paging.
        val fit = weekFit(availableWidthDp = 320f)
        assertEquals(5, fit.visibleDays)
        assertEquals(HourGutterMode.Compact, fit.hourGutter)
        assertTrue(fit.paging)
    }

    @Test
    fun sheetsKeepTheirActionRowAboveTheKeyboard() {
        // An 800 dp window with a 320 dp keyboard leaves 480 dp, of which a sheet takes 92%.
        val height = sheetMaxHeightDp(windowHeightDp = 800f, imeVisible = true, imeHeightDp = 320f)
        assertEquals(441.6f, height, 0.01f)
    }

    @Test
    fun aSheetNeverMeasuresNegative() {
        val height = sheetMaxHeightDp(windowHeightDp = 300f, imeVisible = true, imeHeightDp = 400f)
        assertEquals(0f, height, 0.01f)
    }

    @Test
    fun titlesStepDownASizeBeforeEllipsizing() {
        // Beside two 48 dp actions a 360 dp phone leaves 236 dp; "September" is 271 dp at scale 1.3.
        val step = decideTitleScale(
            availableWidthDp = 236f,
            normalWidthDp = 271f,
            reducedWidthDp = 208f,
        )
        assertEquals(TitleScaleStep.Reduced, step)
    }

    @Test
    fun aTitleThatFitsKeepsItsDisplaySize() {
        // "September" at scale 1.0 is 222 dp, inside the same 236 dp.
        val step = decideTitleScale(
            availableWidthDp = 236f,
            normalWidthDp = 222f,
            reducedWidthDp = 170f,
        )
        assertEquals(TitleScaleStep.Normal, step)
    }

    @Test
    fun expandedWindowsConstrainContentToAReadableWidth() {
        assertEquals(720f, constrainedContentWidthDp(availableWidthDp = 1200f), 0.01f)
        assertEquals(360f, constrainedContentWidthDp(availableWidthDp = 360f), 0.01f)
    }

    @Test
    fun theComposerCarriesTheFullKeyboardHeight() {
        val inset = composerBottomInsetDp(
            imeVisible = true,
            imeInsetDp = 320f,
            navigationBarInsetDp = 48f,
        )
        assertEquals(320f, inset, 0.01f)
    }

    @Test
    fun theComposerFallsBackToTheNavigationBarInsetWithoutAKeyboard() {
        val inset = composerBottomInsetDp(
            imeVisible = false,
            imeInsetDp = 320f,
            navigationBarInsetDp = 48f,
        )
        assertEquals(48f, inset, 0.01f)
    }

    @Test
    fun theShellGivesUpTheTabBarWhileTheKeyboardIsUp() {
        val layout = decideKeyboardLayout(imeVisible = true)
        assertFalse(layout.shellPadsForTabBar)
        assertFalse(layout.tabBarVisible)
        assertTrue(layout.composerConsumesIme)
    }

    @Test
    fun theShellPadsForTheTabBarWhileTheKeyboardIsDown() {
        val layout = decideKeyboardLayout(imeVisible = false)
        assertTrue(layout.shellPadsForTabBar)
        assertTrue(layout.tabBarVisible)
        assertFalse(layout.composerConsumesIme)
    }

    @Test
    fun aWindowIsClassifiedByItsOwnWidth() {
        assertEquals(WidthSizeClass.Compact, widthSizeClass(360f))
        assertEquals(WidthSizeClass.Medium, widthSizeClass(700f))
        assertEquals(WidthSizeClass.Expanded, widthSizeClass(900f))
    }

    @Test
    fun aShortWindowIsClassifiedByItsHeight() {
        assertEquals(HeightSizeClass.Short, heightSizeClass(400f))
        assertEquals(HeightSizeClass.Regular, heightSizeClass(800f))
    }

    @Test
    fun theMonthGridSpendsItsWidthOnTheCellsBeforeThePageMargin() {
        // A 360 dp phone: seven 48 dp days cost 336 dp, so each side may take 12 dp of the 16 it wants.
        assertEquals(12f, monthGridHorizontalPaddingDp(availableWidthDp = 360f), 0.01f)
        // A wide window keeps the full page margin; the spare width stays with the cells.
        assertEquals(16f, monthGridHorizontalPaddingDp(availableWidthDp = 600f), 0.01f)
    }

    @Test
    fun theMonthGridTakesNoMarginWhenTheWindowCannotHoldSevenFloors() {
        assertEquals(0f, monthGridHorizontalPaddingDp(availableWidthDp = 300f), 0.01f)
        assertEquals(0f, monthGridHorizontalPaddingDp(availableWidthDp = 240f), 0.01f)
    }

    @Test
    fun zhTwHourLabelsKeepSevenColumnsWhenTheirMeasuredGutterStillFits() {
        // zh-TW prints 下午11時: 68 dp of full gutter against 34 dp of compact numerals, both measured
        // at the gutter's own style. On a 412 dp phone the full gutter leaves 46.9 dp a column, so
        // the compact one is taken and all seven days stay.
        val fit = decideWeekColumnFit(
            availableWidthDp = 412f,
            fullGutterWidthDp = 68f,
            compactGutterWidthDp = 34f,
            pageMarginDp = weekPageMarginDp,
        )
        assertEquals(7, fit.visibleDays)
        assertEquals(HourGutterMode.Compact, fit.hourGutter)
        assertFalse(fit.paging)
        val columnWidthDp = (412f - 34f - weekPageMarginDp) / 7
        assertTrue(columnWidthDp >= TouchFloorDp)
    }

    @Test
    fun zhTwHourLabelsFallBackToPagingWhenTheGutterEatsTheFloor() {
        // The same measured zh-TW gutter on a 360 dp phone: even the compact one leaves 44.3 dp a
        // column, under the floor, so the week shows six whole days and pages for the seventh.
        val fit = decideWeekColumnFit(
            availableWidthDp = 360f,
            fullGutterWidthDp = 68f,
            compactGutterWidthDp = 34f,
            pageMarginDp = weekPageMarginDp,
        )
        assertEquals(6, fit.visibleDays)
        assertEquals(HourGutterMode.Compact, fit.hourGutter)
        assertTrue(fit.paging)
        val columnWidthDp = (360f - 34f - weekPageMarginDp) / fit.visibleDays
        assertTrue(columnWidthDp >= TouchFloorDp)
    }

    @Test
    fun theMonthGridShowsWholeRowsAndGivesTheRemainderToTheDayList() {
        // Three-button navigation leaves 236 dp for the grid after the weekday header and the day
        // list's floor: four whole 48 dp rows. A viewport of 4.9 rows would clip a numeral in half.
        val fit = fitWholeGridRows(availableHeightDp = 236f, rowHeightDp = 48f, weekRows = 6)
        assertEquals(4, fit.visibleRows)
        assertEquals(192f, fit.viewportHeightDp, 0.01f)
    }

    @Test
    fun aWindowTooShortForTheWholeGridStillShowsTwoRows() {
        // 60 dp holds one 48 dp row and a sliver; the floor of two keeps a month pickable.
        val fit = fitWholeGridRows(availableHeightDp = 60f, rowHeightDp = 48f, weekRows = 6)
        assertEquals(2, fit.visibleRows)
        assertEquals(96f, fit.viewportHeightDp, 0.01f)
    }

    @Test
    fun aGridThatFitsKeepsEveryRow() {
        val fit = fitWholeGridRows(availableHeightDp = 400f, rowHeightDp = 48f, weekRows = 4)
        assertEquals(4, fit.visibleRows)
        assertEquals(192f, fit.viewportHeightDp, 0.01f)
    }

    @Test
    fun aSheetStopsBelowTheStatusBarAndItsOwnHandle() {
        // Landscape on a 411 dp-tall window: the 24 dp clock and the 32 dp drag handle are not the
        // content's to spend, so (411 - 24 - 32) x 0.92 = 326.6 dp of content is what is left.
        val height = sheetMaxHeightDp(
            windowHeightDp = 411f,
            imeVisible = false,
            topInsetDp = 24f,
            sheetChromeDp = 32f,
        )
        assertEquals(326.6f, height, 0.01f)
        // The sheet's whole height — content, handle, clock — still fits the window.
        assertTrue(height + 24f + 32f <= 411f)
    }

    @Test
    fun aSheetCountsTheStatusBarOnceWhileTheKeyboardIsUp() {
        val height = sheetMaxHeightDp(
            windowHeightDp = 800f,
            imeVisible = true,
            imeHeightDp = 300f,
            topInsetDp = 24f,
            sheetChromeDp = 32f,
        )
        assertEquals((800f - 24f - 32f - 300f) * 0.92f, height, 0.01f)
    }
}
