package com.dinoe.clockwise.widget

import com.dinoe.clockwise.data.Event
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM tests for the moment the widget re-arms its own alarm to.
 *
 * The choice between the next row start, the next row end and midnight is pure arithmetic over
 * `(now, todayEvents)`, so it is pinned here. What these tests cannot show is whether
 * `AlarmManager` really receives that instant with the right flags: that needs a device.
 */
class WidgetRefreshTest {
    private val day = LocalDate.of(2026, 1, 15)

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = day.atTime(hour, minute)

    private fun event(start: Int, end: Int, allDay: Boolean = false) = Event(
        title = "E",
        note = "",
        date = day.toEpochDay(),
        start = start,
        end = end,
        allDay = allDay,
    )

    private fun seconds(hour: Int, minute: Int = 0): Int = hour * 3_600 + minute * 60

    @Test
    fun earliestFutureBoundaryAmongTheDaysEventsWins() {
        // 08:30: the running event ends first, before any later event even starts.
        val events = listOf(
            event(start = seconds(8), end = seconds(9)),
            event(start = seconds(9, 30), end = seconds(10, 30)),
            event(start = seconds(12), end = seconds(13)),
        )

        val next = WidgetRefresh.nextBoundary(now = at(8, 30), todayEvents = events)

        assertEquals(at(9, 0), next)
    }

    @Test
    fun aBoundaryAlreadyInThePastIsSkipped() {
        // 11:00 sits after one event's start and end, so only the afternoon row is left.
        val events = listOf(
            event(start = seconds(7), end = seconds(8)),
            event(start = seconds(12), end = seconds(13)),
        )

        val next = WidgetRefresh.nextBoundary(now = at(11, 0), todayEvents = events)

        assertEquals(at(12, 0), next)
    }

    @Test
    fun midnightIsReturnedWhenNoBoundaryIsLeftToday() {
        val events = listOf(
            event(start = seconds(7), end = seconds(8)),
            event(start = seconds(9), end = seconds(10)),
        )

        val next = WidgetRefresh.nextBoundary(now = at(20, 0), todayEvents = events)

        assertEquals(day.plusDays(1).atStartOfDay(), next)
    }

    @Test
    fun aBoundaryPastMidnightLosesToMidnight() {
        // `Event.end` counts seconds from the start date's midnight, so 23:00 to 01:00 is stored
        // as start 82800 / end 90000: a real end boundary on tomorrow. The day change at 00:00 is
        // nearer and already makes today's agenda wrong, so it wins.
        val overnight = event(start = seconds(23), end = seconds(25))

        val next = WidgetRefresh.nextBoundary(now = at(23, 30), todayEvents = listOf(overnight))

        assertEquals(day.plusDays(1).atStartOfDay(), next)
    }

    @Test
    fun aDayWithLaterRowsArmsTheirNextBoundaryNotMidnight() {
        // The day shape the device smoke test recorded (agenda-widget-t4-evidence.md, F1): at 16:24
        // the next row boundary is 17:00, the end of the running "Sprint planning" row; the
        // evidence file calls it 18:00 and names the start of the last event, but 17:00 is the
        // earlier of the two boundaries and is what the arithmetic returns. Either way the point
        // stands: midnight is not the next boundary, and midnight is what the widget armed,
        // because the arming call sites handed `scheduleNextRefresh` no events at all.
        //
        // Both sides are pinned here so the delta the fix depends on cannot drift: with the day's
        // events the alarm lands on the next row, and with the empty default it lands on midnight.
        // The JVM suite cannot see the call sites themselves (no Robolectric, no mock framework),
        // so "a receiver armed from the empty list" is only observable on the device, from
        // `dumpsys alarm`.
        val events = listOf(
            event(start = 0, end = 0, allDay = true),
            event(start = seconds(8), end = seconds(9)),
            event(start = seconds(9), end = seconds(10)),
            event(start = seconds(15), end = seconds(17)),
            event(start = seconds(18), end = seconds(19)),
        )
        val now = at(16, 24)

        assertEquals(at(17, 0), WidgetRefresh.nextBoundary(now = now, todayEvents = events))
        assertEquals(
            day.plusDays(1).atStartOfDay(),
            WidgetRefresh.nextBoundary(now = now, todayEvents = emptyList()),
        )
    }
}
