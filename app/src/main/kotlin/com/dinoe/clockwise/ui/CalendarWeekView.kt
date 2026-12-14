package com.dinoe.clockwise.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dinoe.clockwise.R
import com.dinoe.clockwise.data.Event
import com.dinoe.clockwise.data.Tag
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseMotion
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val WeekDayCount = 7

/** Two rows of all-day pills fit above the hour axis; anything beyond collapses into a count. */
private const val WeekAllDayRows = 2

private val WeekPageMargin = 16.dp
private val WeekDayMarkSize = 22.dp
private val WeekAllDayPillSpacing = 4.dp

/** How much air the week leaves above the first event it scrolls to. */
private val WeekScrollLead = 48.dp

/** The hour axis' full height: one row per hour of the day. */
private val WeekHoursHeight = HourHeight * 24

/**
 * Seven day columns sharing one hour axis. The week answers how crowded the days are and where the
 * gaps sit: blocks carry their tag stripe and start hour only, and opening a day's column header
 * shows that day at a readable width.
 *
 * How many days share the width is a decision, not an assumption: the measured hour gutter and the
 * 48 dp column floor are weighed in [decideWeekColumnFit], which asks for the compact gutter first
 * and pages the week only when even that leaves a column too narrow to hit.
 */
@Composable
internal fun WeekView(
    selectedDate: LocalDate,
    eventsByDay: Map<Long, List<Event>>,
    eventTags: Map<Long, List<Tag>>,
    onDayOpened: (LocalDate) -> Unit,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Clockwise.colors
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val week = remember(selectedDate) { weekRange(selectedDate.toEpochDay()) }
    val days = remember(week) { week.map(LocalDate::ofEpochDay) }
    val today = LocalDate.now()
    val fullGutterWidth = rememberHourGutterWidth()
    val compactGutterWidth = rememberCompactHourGutterWidth()
    val weekdayLabels = rememberWeekdayLabels()

    val timedByDay = remember(eventsByDay, week) {
        week.associateWith { epochDay ->
            layoutTimelineEvents(
                eventsByDay[epochDay].orEmpty()
                    .filterNot { it.allDay }
                    .mapNotNull { timelineInstance(it, epochDay) },
            )
        }
    }
    val allDayByDay = remember(eventsByDay, week) {
        week.associateWith { epochDay ->
            eventsByDay[epochDay].orEmpty().filter { it.allDay }
        }
    }
    val eventCountByDay = remember(eventsByDay, week) {
        week.associateWith { epochDay -> eventsByDay[epochDay].orEmpty().size }
    }

    LaunchedEffect(week) {
        val firstStart = timedByDay.values
            .flatten()
            .minOfOrNull { it.instance.start }
            ?: if (today in days) LocalTime.now().toSecondOfDay() else 8 * 3_600
        val targetPx = with(density) { (HourHeight * (firstStart / 3_600f)).roundToPx() }
        val leadPx = with(density) { WeekScrollLead.roundToPx() }
        scrollState.scrollTo((targetPx - leadPx).coerceAtLeast(0))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fit = remember(maxWidth, fullGutterWidth, compactGutterWidth) {
            decideWeekColumnFit(
                availableWidthDp = maxWidth.value,
                fullGutterWidthDp = fullGutterWidth.value,
                compactGutterWidthDp = compactGutterWidth.value,
                pageMarginDp = WeekPageMargin.value,
            )
        }
        val gutterWidth = if (fit.hourGutter == HourGutterMode.Full) {
            fullGutterWidth
        } else {
            compactGutterWidth
        }
        // The column maths the week always used, over the days one page shows instead of all seven.
        val columnWidth = (maxWidth - gutterWidth - WeekPageMargin) / fit.visibleDays
        val pageWidth = columnWidth * fit.visibleDays
        val pageCount = (WeekDayCount + fit.visibleDays - 1) / fit.visibleDays
        val pagerState = rememberPagerState(pageCount = { pageCount })

        // Paging is a way to reach the rest of the week, not a way to lose it: the page the reader
        // is standing on follows the day they add to, edit or open.
        LaunchedEffect(selectedDate, fit.visibleDays, fit.paging) {
            if (!fit.paging) return@LaunchedEffect
            val selectedIndex = days.indexOf(selectedDate)
            if (selectedIndex >= 0) pagerState.animateScrollToPage(selectedIndex / fit.visibleDays)
        }
        // The headers and the all-day band sit outside the pager so they stay tappable, so they
        // follow its scroll themselves rather than being paged twice. A week that has stopped
        // paging shows all seven days again, wherever the pager was left.
        val horizontalOffset = if (fit.paging) {
            -pageWidth * (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        } else {
            0.dp
        }

        Column(modifier = Modifier.fillMaxSize()) {
            WeekDayHeaderRow(
                days = days,
                weekdayLabels = weekdayLabels,
                selectedDate = selectedDate,
                today = today,
                eventCountByDay = eventCountByDay,
                gutterWidth = gutterWidth,
                dayWidth = columnWidth,
                horizontalOffset = horizontalOffset,
                onDayOpened = onDayOpened,
            )
            if (allDayByDay.values.any { it.isNotEmpty() }) {
                WeekAllDayBand(
                    days = days,
                    allDayByDay = allDayByDay,
                    gutterWidth = gutterWidth,
                    dayWidth = columnWidth,
                    horizontalOffset = horizontalOffset,
                    onDayOpened = onDayOpened,
                    onEditRequested = onEditRequested,
                    onDeleteRequested = onDeleteRequested,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                ) {
                    WeekHourGutter(gutterWidth = gutterWidth, mode = fit.hourGutter)
                    if (fit.paging) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .width(pageWidth)
                                .height(WeekHoursHeight),
                        ) { page ->
                            WeekColumns(
                                days = days,
                                // The last page holds its whole stretch of days too: it starts
                                // where the week ends rather than leaving half a page empty.
                                startIndex = minOf(
                                    page * fit.visibleDays,
                                    WeekDayCount - fit.visibleDays,
                                ),
                                dayCount = fit.visibleDays,
                                today = today,
                                timedByDay = timedByDay,
                                eventTags = eventTags,
                                columnWidth = columnWidth,
                                onEditRequested = onEditRequested,
                                onDeleteRequested = onDeleteRequested,
                            )
                        }
                    } else {
                        WeekColumns(
                            days = days,
                            startIndex = 0,
                            dayCount = WeekDayCount,
                            today = today,
                            timedByDay = timedByDay,
                            eventTags = eventTags,
                            columnWidth = columnWidth,
                            onEditRequested = onEditRequested,
                            onDeleteRequested = onDeleteRequested,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The hour axis and one stretch of day columns: hour rules, day separators, the events laid into
 * their lanes, and today's line. It draws [dayCount] columns starting at [startIndex], so the same
 * body serves a whole week and a single paged stretch of one.
 */
@Composable
private fun WeekColumns(
    days: List<LocalDate>,
    startIndex: Int,
    dayCount: Int,
    today: LocalDate,
    timedByDay: Map<Long, List<TimelineEventSlot>>,
    eventTags: Map<Long, List<Tag>>,
    columnWidth: Dp,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
) {
    val colors = Clockwise.colors
    Box(
        modifier = Modifier
            .width(columnWidth * dayCount)
            .height(WeekHoursHeight),
    ) {
        for (hour in 1..23) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = HourHeight * hour)
                    .height(1.dp)
                    .background(colors.rule),
            )
        }
        for (column in 1 until dayCount) {
            Box(
                modifier = Modifier
                    .offset(x = columnWidth * column)
                    .width(1.dp)
                    .height(WeekHoursHeight)
                    .background(colors.rule),
            )
        }
        for (index in startIndex until startIndex + dayCount) {
            val day = days[index]
            val localIndex = index - startIndex
            val epochDay = day.toEpochDay()
            val daySlots = timedByDay[epochDay].orEmpty()
            // Each column expands its own blocks: the day's bounds are its own.
            val touchSpans = timelineTouchSpans(daySlots, HourHeight, TimelineMinBlockHeight)
            daySlots.forEach { slot ->
                val instance = slot.instance
                val drawnTop = HourHeight * (instance.start / 3_600f)
                val blockHeight = (HourHeight * ((instance.end - instance.start) / 3_600f))
                    .coerceAtLeast(TimelineMinBlockHeight)
                val touch = touchSpans[instance]
                    ?: TouchSpan(drawnTop.value, (drawnTop + blockHeight).value)
                val touchTop = touch.startDp.dp
                val touchHeight = (touch.endDp - touch.startDp).dp
                val laneWidth = columnWidth / slot.laneCount
                TimelineEventBlock(
                    event = instance.event,
                    startSeconds = instance.start,
                    endSeconds = instance.end,
                    tags = eventTags[instance.event.id].orEmpty(),
                    compact = true,
                    onClick = { onEditRequested(instance.event) },
                    onLongClick = { onDeleteRequested(instance.event) },
                    touchInsetTop = (drawnTop - touchTop).coerceAtLeast(0.dp),
                    touchInsetBottom =
                        (touchTop + touchHeight - (drawnTop + blockHeight)).coerceAtLeast(0.dp),
                    modifier = Modifier
                        .offset(
                            x = columnWidth * localIndex + laneWidth * slot.lane + 1.dp,
                            y = touchTop,
                        )
                        .width(laneWidth - 2.dp)
                        .height(touchHeight),
                )
            }
        }
        val todayIndex = days.indexOf(today)
        if (todayIndex in startIndex until startIndex + dayCount) {
            Row(
                modifier = Modifier
                    .offset(
                        x = columnWidth * (todayIndex - startIndex),
                        y = HourHeight * (LocalTime.now().toSecondOfDay() / 3_600f),
                    )
                    .width(columnWidth),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = (-3).dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.signal),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(colors.signal),
                )
            }
        }
    }
}

@Composable
private fun WeekDayHeaderRow(
    days: List<LocalDate>,
    weekdayLabels: List<String>,
    selectedDate: LocalDate,
    today: LocalDate,
    eventCountByDay: Map<Long, Int>,
    gutterWidth: Dp,
    dayWidth: Dp,
    horizontalOffset: Dp,
    onDayOpened: (LocalDate) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, end = WeekPageMargin),
        verticalAlignment = Alignment.Top,
    ) {
        Spacer(Modifier.width(gutterWidth))
        // One header per day of the week, shifted with the pages: a header is only ever as wide as
        // the column it names, and it is never cut off from the column it belongs to. The clip sits
        // on the day area alone, so a page in flight is cut at the gutter's right edge instead of
        // drawing a stale column over the hour labels.
        Box(
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            Row(modifier = Modifier.offset(x = horizontalOffset)) {
                days.forEach { day ->
                    WeekDayHeader(
                        day = day,
                        weekdayLabel = weekdayLabels[day.dayOfWeek.value - 1],
                        isSelected = day == selectedDate,
                        isToday = day == today,
                        eventCount = eventCountByDay[day.toEpochDay()] ?: 0,
                        onOpen = { onDayOpened(day) },
                        modifier = Modifier.width(dayWidth),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekDayHeader(
    day: LocalDate,
    weekdayLabel: String,
    isSelected: Boolean,
    isToday: Boolean,
    eventCount: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val fullDateFormatter = rememberLocalizedDateFormatter(FormatStyle.FULL)
    val todayLabel = stringResource(R.string.today)
    val selectedLabel = stringResource(R.string.day_cell_selected)
    val eventsLabel = if (eventCount > 0) {
        pluralStringResource(R.plurals.day_event_count, eventCount, eventCount)
    } else {
        stringResource(R.string.empty_day)
    }
    val description = remember(
        day,
        isToday,
        isSelected,
        eventsLabel,
        fullDateFormatter,
        todayLabel,
        selectedLabel,
    ) {
        buildString {
            append(fullDateFormatter.format(day))
            if (isToday) append(", ").append(todayLabel)
            if (isSelected) append(", ").append(selectedLabel)
            append(", ").append(eventsLabel)
        }
    }
    // The wash answers the gesture that opened this day, so it grows under the numeral instead of
    // being painted in the frame the page settled. Nothing here changes a size, so the seven columns
    // stay on their widths, and the numeral itself keeps the ink every other day is printed in:
    // today is already marked by the signal dot below it.
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = ClockwiseMotion.snappy(),
        label = "weekDaySelection",
    )
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = description }
            // The whole cell is the target, so the cell itself carries the floor.
            .heightIn(min = TouchFloorDp.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = weekdayLabel,
            style = type.monoMicro,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(WeekDayMarkSize),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(WeekDayMarkSize)
                    .graphicsLayer {
                        scaleX = selectionScale
                        scaleY = selectionScale
                    }
                    .clip(CircleShape)
                    .background(colors.wash),
            )
            Text(
                text = day.dayOfMonth.toString(),
                style = type.monoSmall,
                color = colors.ink,
                maxLines = 1,
            )
        }
        if (isToday) {
            Box(
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(colors.signal),
            )
        }
    }
}

@Composable
private fun WeekAllDayBand(
    days: List<LocalDate>,
    allDayByDay: Map<Long, List<Event>>,
    gutterWidth: Dp,
    dayWidth: Dp,
    horizontalOffset: Dp,
    onDayOpened: (LocalDate) -> Unit,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
) {
    val colors = Clockwise.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, end = WeekPageMargin, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Spacer(Modifier.width(gutterWidth))
        // The pills page with the columns, so they are clipped by the day area they belong to and
        // never by the weekday's hour gutter.
        Box(
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            Row(modifier = Modifier.offset(x = horizontalOffset)) {
                days.forEach { day ->
                    val items = allDayByDay[day.toEpochDay()].orEmpty()
                    Column(
                        modifier = Modifier
                            .width(dayWidth)
                            .padding(horizontal = 1.dp),
                        verticalArrangement = Arrangement.spacedBy(WeekAllDayPillSpacing),
                    ) {
                        if (items.size <= WeekAllDayRows) {
                            items.forEach { event ->
                                AllDayPill(
                                    text = event.title,
                                    container = colors.surfaceLow,
                                    textColor = colors.ink,
                                    modifier = Modifier.fillMaxWidth(),
                                    dense = true,
                                    onClick = { onEditRequested(event) },
                                    onLongClick = { onDeleteRequested(event) },
                                )
                            }
                        } else {
                            AllDayPill(
                                text = items.first().title,
                                container = colors.surfaceLow,
                                textColor = colors.ink,
                                modifier = Modifier.fillMaxWidth(),
                                dense = true,
                                onClick = { onEditRequested(items.first()) },
                                onLongClick = { onDeleteRequested(items.first()) },
                            )
                            AllDayPill(
                                text = stringResource(R.string.cal_more_events, items.size - 1),
                                container = colors.surfaceContainer,
                                textColor = colors.inkMuted,
                                modifier = Modifier.fillMaxWidth(),
                                dense = true,
                                onClick = { onDayOpened(day) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The hour axis. A compact gutter prints the numerals alone — the day-period marker costs width the
 * seven columns cannot spare once the measured full labels have been ruled out.
 */
@Composable
private fun WeekHourGutter(gutterWidth: Dp, mode: HourGutterMode) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val hourFormatter = rememberHourLabelFormatter()
    val compactHourFormatter = rememberCompactHourLabelFormatter()
    Column(modifier = Modifier.width(gutterWidth)) {
        for (hour in 0..23) {
            val time = LocalTime.ofSecondOfDay(hour * 3_600L)
            Box(
                modifier = Modifier.height(HourHeight),
                contentAlignment = Alignment.TopStart,
            ) {
                Text(
                    text = if (mode == HourGutterMode.Compact) {
                        compactHourFormatter.format(time)
                    } else {
                        hourFormatter.format(time)
                    },
                    style = type.monoMicro,
                    color = colors.inkMuted,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = WeekPageMargin, end = 4.dp, top = 2.dp),
                )
            }
        }
    }
}

/**
 * The day view's fixed 64 dp gutter fits every locale; seven columns cannot afford that, so the
 * week gutter is measured from the labels this locale will actually print.
 */
@Composable
private fun rememberHourGutterWidth(): Dp {
    val style = Clockwise.type.monoMicro
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hourFormatter = rememberHourLabelFormatter()
    return remember(style, measurer, density, hourFormatter) {
        val widest = (0..23).maxOf { hour ->
            measurer.measure(
                hourFormatter.format(LocalTime.ofSecondOfDay(hour * 3_600L)),
                style,
            ).size.width
        }
        with(density) { (widest + (WeekPageMargin + 4.dp).roundToPx()).toDp() }
    }
}

/**
 * The compact gutter, measured the same way: the hour numerals without the locale's day-period
 * marker, which is what the compact mode prints.
 */
@Composable
private fun rememberCompactHourGutterWidth(): Dp {
    val style = Clockwise.type.monoMicro
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hourFormatter = rememberCompactHourLabelFormatter()
    return remember(style, measurer, density, hourFormatter) {
        val widest = (0..23).maxOf { hour ->
            measurer.measure(
                hourFormatter.format(LocalTime.ofSecondOfDay(hour * 3_600L)),
                style,
            ).size.width
        }
        with(density) { (widest + (WeekPageMargin + 4.dp).roundToPx()).toDp() }
    }
}

/** The hour numeral alone, in the device's 12- or 24-hour convention and the current locale. */
@Composable
private fun rememberCompactHourLabelFormatter(): DateTimeFormatter {
    val context = LocalContext.current
    val locale = rememberLocale()
    val is24Hour = DateFormat.is24HourFormat(context)
    return remember(locale, is24Hour) {
        DateTimeFormatter.ofPattern(if (is24Hour) "H" else "h", locale)
    }
}
