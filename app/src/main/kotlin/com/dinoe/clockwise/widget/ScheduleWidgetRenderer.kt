package com.dinoe.clockwise.widget

import com.dinoe.clockwise.data.Event
import java.time.LocalDate
import java.time.LocalTime

/** What an empty agenda means: nothing on the planned day, or nothing in the database at all. */
internal enum class EmptyStateKind { NONE, NO_EVENTS, NO_DATA }

/**
 * One agenda line. [startSecondOfDay] is the event's start clamped to the planned day, so the
 * composition can format it without knowing which day the row landed on.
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
 * Everything the widget draws, decided once.
 *
 * There is no `title` string: a locale-aware label needs a `Context`, and the planner has none.
 * [targetDate] plus [showTomorrowLabel] carry the same fact, and the composition resolves the text.
 *
 * [nowLineIndex] is how many rows sit above the now-line, so 0 puts it above every row. It is null
 * when no line belongs on this plan at all: tomorrow has no "now" in it, and a line that would land
 * below the last row separates nothing.
 */
internal data class WidgetPlan(
    val targetDate: LocalDate,
    val showTomorrowLabel: Boolean,
    val rows: List<WidgetRow>,
    val emptyState: EmptyStateKind,
    val nowLineIndex: Int? = null,
)

/**
 * Decides which day the widget shows and which rows it holds.
 *
 * Pure by construction: the caller injects [today] and [now], so the same input always yields the
 * same plan and the tests need no clock.
 */
internal object ScheduleWidgetRenderer {
    internal fun plan(
        events: List<Event>,
        today: LocalDate,
        now: LocalTime,
        isDatabaseEmpty: Boolean,
        tagColors: Map<Long, Int> = emptyMap(),
    ): WidgetPlan {
        // Nothing was ever added: no day is worth guessing at, so say so on today.
        if (isDatabaseEmpty) {
            return WidgetPlan(
                targetDate = today,
                showTomorrowLabel = false,
                rows = emptyList(),
                emptyState = EmptyStateKind.NO_DATA,
            )
        }

        val nowSecond = now.toSecondOfDay()
        val todayRows = rowsFor(events, today, nowSecond, tagColors)
        // Today keeps the widget only while something on it is still running or ahead. A day whose
        // every event has finished has nothing left to say, so the plan moves to tomorrow.
        if (todayRows.any { !it.isPast }) {
            val kept = keepOnePastAsContext(todayRows)
            return WidgetPlan(
                targetDate = today,
                showTomorrowLabel = false,
                rows = kept,
                emptyState = EmptyStateKind.NONE,
                nowLineIndex = nowLineIndex(kept),
            )
        }

        val tomorrow = today.plusDays(1)
        // Tomorrow is entirely ahead of [now], so none of its rows can be past.
        val tomorrowRows = rowsFor(events, tomorrow, -1, tagColors)
        return WidgetPlan(
            targetDate = tomorrow,
            showTomorrowLabel = true,
            rows = tomorrowRows,
            emptyState = if (tomorrowRows.isEmpty()) EmptyStateKind.NO_EVENTS else EmptyStateKind.NONE,
        )
    }

    /**
     * Rows occupying [day], ordered all-day first and then by start.
     *
     * [nowSecond] is the second of day to judge "past" against; passing a negative value means the
     * whole day is still ahead, which is how tomorrow is rendered.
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
     * The agenda is anchored to now: finished events are history except the latest one, which stays
     * as the context the day is read against. An all-day event never counts as finished while its
     * day is running.
     */
    private fun keepOnePastAsContext(rows: List<WidgetRow>): List<WidgetRow> {
        val lastPastIndex = rows.indexOfLast { it.isPast }
        return rows.filterIndexed { index, row -> !row.isPast || index == lastPastIndex }
    }

    /**
     * Where the now-line belongs: directly under the one past row the agenda keeps, so it separates
     * what has happened from what has not. With nothing finished yet it sits above the first row,
     * which is the same statement read from the other side.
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
