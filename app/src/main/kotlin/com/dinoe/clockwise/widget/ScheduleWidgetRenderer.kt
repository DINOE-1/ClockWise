package com.dinoe.clockwise.widget

import com.dinoe.clockwise.data.Event
import java.time.LocalDate
import java.time.LocalTime

/** What an empty agenda means: nothing inside the shown window, or nothing in the database. */
internal enum class EmptyStateKind { NONE, NO_EVENTS, NO_DATA }

/**
 * One agenda line. [startSecondOfDay] is the event's start clamped to the day the row landed on,
 * so the composition can format it without knowing which day that was.
 *
 * [tagColor] is the ARGB colour of the event's first tag, or null when it has no coloured tag.
 */
internal data class WidgetRow(
    val eventId: Long,
    val title: String,
    val allDay: Boolean,
    val startSecondOfDay: Int,
    val isPast: Boolean,
    val tagColor: Int? = null,
)

/**
 * One day of the agenda: its date, whether it is today, and the rows standing on it.
 *
 * [nowLineIndex] is today's alone. It is how many rows sit above the now-line, so 0 puts it above
 * every row; null means no line belongs here — a day that is not today holds no "now", and a line
 * that would land below the last row separates nothing.
 */
internal data class WidgetDay(
    val date: LocalDate,
    val isToday: Boolean,
    val rows: List<WidgetRow>,
    val nowLineIndex: Int? = null,
)

/**
 * Everything the widget draws, decided once.
 *
 * There is no label string: a locale-aware one needs a `Context`, and the planner has none. The
 * dates carry the same fact and the composition resolves the text.
 *
 * [days] holds only the days that have at least one row, in calendar order: a day with nothing on it
 * is left out rather than drawn as an empty heading. [windowStart] and [windowEnd] still name the
 * whole seven-day window the widget covers — the header must describe what it looks at, not the
 * first and last days that happen to hold something — and they are set even when an empty state has
 * taken [days] away.
 */
internal data class WidgetPlan(
    val days: List<WidgetDay>,
    val emptyState: EmptyStateKind,
    val windowStart: LocalDate,
    val windowEnd: LocalDate,
) {
    /** The header's count: every row the week shows, today's kept past row included. */
    val totalRowCount: Int get() = days.sumOf { it.rows.size }
}

/**
 * Lays out the coming week's agenda, day by day.
 *
 * Pure by construction: the caller injects [today] and [now], so the same input always yields the
 * same plan and the tests need no clock.
 */
internal object ScheduleWidgetRenderer {
    /** Today plus six: a home-screen glance is a week, not a month. */
    internal const val DAYS_SHOWN = 7

    internal fun plan(
        events: List<Event>,
        today: LocalDate,
        now: LocalTime,
        isDatabaseEmpty: Boolean,
        tagColors: Map<Long, Int> = emptyMap(),
    ): WidgetPlan {
        val windowStart = today
        val windowEnd = today.plusDays((DAYS_SHOWN - 1).toLong())

        // Nothing was ever added: no week is worth drawing, so say so and invite the tap.
        if (isDatabaseEmpty) {
            return WidgetPlan(
                days = emptyList(),
                emptyState = EmptyStateKind.NO_DATA,
                windowStart = windowStart,
                windowEnd = windowEnd,
            )
        }

        val nowSecond = now.toSecondOfDay()
        val days = (0 until DAYS_SHOWN).map { offset ->
            val date = today.plusDays(offset.toLong())
            val isToday = offset == 0
            // Every later day is entirely ahead of [now], so no row on it can be past. A negative
            // second of day is how the planner says "the whole day is still to come".
            val rows = rowsFor(events, date, if (isToday) nowSecond else -1, tagColors)
            if (!isToday) {
                WidgetDay(date = date, isToday = false, rows = rows)
            } else {
                val kept = keepOnePastAsContext(rows)
                WidgetDay(
                    date = date,
                    isToday = true,
                    rows = kept,
                    nowLineIndex = nowLineIndex(kept),
                )
            }
        }

        // A day with nothing on it is not a section: it carries no header and no "no events" line, so
        // it earns no place in the list.
        val shown = days.filter { it.rows.isNotEmpty() }

        // The database holds events, none of them inside the window: there is no week to draw.
        if (shown.isEmpty()) {
            return WidgetPlan(
                days = emptyList(),
                emptyState = EmptyStateKind.NO_EVENTS,
                windowStart = windowStart,
                windowEnd = windowEnd,
            )
        }

        return WidgetPlan(
            days = shown,
            emptyState = EmptyStateKind.NONE,
            windowStart = windowStart,
            windowEnd = windowEnd,
        )
    }

    /**
     * Rows occupying [day], ordered all-day first and then by start.
     *
     * [nowSecond] is the second of day to judge "past" against; passing a negative value means the
     * whole day is still ahead, which is how every day after today is rendered.
     */
    private fun rowsFor(
        events: List<Event>,
        day: LocalDate,
        nowSecond: Int,
        tagColors: Map<Long, Int>,
    ): List<WidgetRow> {
        val epochDay = day.toEpochDay()
        return events
            .filter { it.occursOn(epochDay) }
            .map { event ->
                WidgetRow(
                    eventId = event.id,
                    title = event.title,
                    allDay = event.allDay,
                    startSecondOfDay = startOnDay(event, epochDay),
                    isPast = !event.allDay && endOnDay(event, epochDay) <= nowSecond,
                    tagColor = tagColors[event.id],
                )
            }
            .sortedWith(compareBy({ !it.allDay }, { it.startSecondOfDay }, { it.eventId }))
    }

    /**
     * Today is anchored to now: finished events are history except the latest one, which stays as
     * the context the day is read against. An all-day event never counts as finished while its day
     * is running.
     */
    private fun keepOnePastAsContext(rows: List<WidgetRow>): List<WidgetRow> {
        val lastPastIndex = rows.indexOfLast { it.isPast }
        return rows.filterIndexed { index, row -> !row.isPast || index == lastPastIndex }
    }

    /**
     * Where today's now-line belongs: directly under the one past row the agenda keeps, so it
     * separates what has happened from what has not. With nothing finished yet it sits above the
     * first row, which is the same statement read from the other side.
     *
     * Null when that place would be below the last row. Only an all-day row can put it there: rows
     * are ordered all-day first, so an all-day row is the one kind of not-yet-finished row that can
     * sit *above* the single finished row the agenda keeps, leaving that row last. The line would
     * then hang under the final row with nothing below it to separate, and read as "the day is
     * over" — false at 09:00 on a holiday, where the all-day row says the day is still on.
     */
    private fun nowLineIndex(rows: List<WidgetRow>): Int? {
        val lastPastIndex = rows.indexOfLast { it.isPast }
        val index = if (lastPastIndex == -1) 0 else lastPastIndex + 1
        return index.takeIf { it < rows.size }
    }

    /**
     * The event's start as seconds from [epochDay]'s midnight, clamped to it: an event that began
     * yesterday has already been running all day, so it sorts at 00:00 rather than before it.
     */
    private fun startOnDay(event: Event, epochDay: Long): Int {
        if (event.allDay) return 0
        return (event.start - dayOffsetSeconds(event, epochDay))
            .coerceIn(0, Event.SECONDS_PER_DAY)
    }

    /** Seconds from [epochDay]'s midnight at which the event stops occupying that day. */
    private fun endOnDay(event: Event, epochDay: Long): Int {
        val rawEnd = if (event.hasEndTime) event.end else event.start
        return (rawEnd - dayOffsetSeconds(event, epochDay))
            .coerceIn(0, Event.SECONDS_PER_DAY)
    }

    private fun dayOffsetSeconds(event: Event, epochDay: Long): Int =
        ((epochDay - event.date) * Event.SECONDS_PER_DAY).toInt()
}
