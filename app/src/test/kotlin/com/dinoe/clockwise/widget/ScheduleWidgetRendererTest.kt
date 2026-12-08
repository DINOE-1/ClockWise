package com.dinoe.clockwise.widget

import com.dinoe.clockwise.data.Event
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the widget's pure planner: which day the agenda shows, which rows it holds, their
 * order and their past/in-progress classification. Formatting and layout are the composition's
 * business and are not tested here.
 */
class ScheduleWidgetRendererTest {
    private val day = LocalDate.of(2026, 1, 15)

    private fun event(
        id: Long = 0,
        title: String = "E",
        date: Long = day.toEpochDay(),
        start: Int,
        end: Int,
        allDay: Boolean = false,
    ) = Event(
        id = id,
        title = title,
        note = "",
        date = date,
        start = start,
        end = end,
        allDay = allDay,
    )

    private fun seconds(hour: Int, minute: Int = 0): Int = hour * 3_600 + minute * 60

    private fun planAt(
        events: List<Event>,
        now: LocalTime,
        isDatabaseEmpty: Boolean = false,
        tagColors: Map<Long, Int> = emptyMap(),
    ) = ScheduleWidgetRenderer.plan(
        events = events,
        today = day,
        now = now,
        isDatabaseEmpty = isDatabaseEmpty,
        tagColors = tagColors,
    )

    @Test
    fun allDayEventsComeFirstAndCarryTheAllDayMarker() {
        val morning = event(id = 1, title = "Standup", start = seconds(8), end = seconds(9))
        val allDay = event(id = 2, title = "Holiday", start = 0, end = 0, allDay = true)
        val noon = event(id = 3, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(morning, allDay, noon), LocalTime.of(7, 0))

        assertEquals(listOf("Holiday", "Standup", "Lunch"), plan.rows.map { it.title })
        assertTrue(plan.rows[0].allDay)
        assertFalse(plan.rows[1].allDay)
        assertEquals(seconds(8), plan.rows[1].startSecondOfDay)
        assertEquals(EmptyStateKind.NONE, plan.emptyState)
        assertEquals(day, plan.targetDate)
        assertFalse(plan.showTomorrowLabel)
    }

    @Test
    fun aMultiDayEventAppearsOnceTodayClampedToMidnight() {
        // Started 23:00 yesterday and ends 07:00 today, so it occupies today until 07:00.
        val overnight = event(
            id = 1,
            title = "Night shift",
            date = day.minusDays(1).toEpochDay(),
            start = seconds(23),
            end = 24 * 3_600 + seconds(7),
        )
        val morning = event(id = 2, title = "Standup", start = seconds(8), end = seconds(9))

        val plan = planAt(listOf(overnight, morning), LocalTime.of(7, 30))

        assertEquals(listOf("Night shift", "Standup"), plan.rows.map { it.title })
        assertEquals(0, plan.rows[0].startSecondOfDay)
        assertTrue("ended at 07:00, so it is past at 07:30", plan.rows[0].isPast)
    }

    @Test
    fun onlyTheMostRecentFinishedEventSurvivesAsContext() {
        val early = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val later = event(id = 2, title = "Standup", start = seconds(9), end = seconds(10))
        val upcoming = event(id = 3, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(early, later, upcoming), LocalTime.of(11, 0))

        assertEquals(listOf("Standup", "Lunch"), plan.rows.map { it.title })
        assertTrue(plan.rows[0].isPast)
        assertFalse(plan.rows[1].isPast)
    }

    @Test
    fun inProgressEventIsNotPast() {
        val running = event(id = 1, title = "Workshop", start = seconds(9), end = seconds(11))
        val upcoming = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(running, upcoming), LocalTime.of(10, 0))

        assertEquals(listOf("Workshop", "Lunch"), plan.rows.map { it.title })
        assertFalse("10:00 is inside 09:00-11:00", plan.rows[0].isPast)
        assertFalse(plan.rows[1].isPast)
    }

    @Test
    fun anEventEndingExactlyNowIsPast() {
        val over = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val next = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(over, next), LocalTime.of(8, 0))

        assertEquals(listOf("Breakfast", "Lunch"), plan.rows.map { it.title })
        assertTrue(plan.rows[0].isPast)
    }

    @Test
    fun anAllDayEventKeepsTheWidgetOnTodayAllDay() {
        val allDay = event(id = 1, title = "Holiday", start = 0, end = 0, allDay = true)

        val plan = planAt(listOf(allDay), LocalTime.of(23, 30))

        assertEquals(day, plan.targetDate)
        assertFalse(plan.showTomorrowLabel)
        assertEquals(listOf("Holiday"), plan.rows.map { it.title })
        assertFalse("an all-day event never counts as past", plan.rows[0].isPast)
    }

    @Test
    fun planTargetsTomorrowWhenTodayHasNoNotYetEndedEvent() {
        val yesterdayRow = event(
            id = 1,
            title = "Sprint review",
            date = day.plusDays(1).toEpochDay(),
            start = seconds(9),
            end = seconds(10),
        )
        val finishedToday = event(id = 2, title = "Breakfast", start = seconds(7), end = seconds(8))

        val plan = planAt(listOf(finishedToday, yesterdayRow), LocalTime.of(11, 0))

        assertEquals(day.plusDays(1), plan.targetDate)
        assertTrue(plan.showTomorrowLabel)
        assertEquals(listOf("Sprint review"), plan.rows.map { it.title })
        assertFalse(plan.rows[0].isPast)
        assertEquals(EmptyStateKind.NONE, plan.emptyState)
    }

    @Test
    fun emptyDatabaseProducesNoDataOnToday() {
        val plan = planAt(emptyList(), LocalTime.of(11, 0), isDatabaseEmpty = true)

        assertEquals(EmptyStateKind.NO_DATA, plan.emptyState)
        assertEquals(day, plan.targetDate)
        assertFalse(plan.showTomorrowLabel)
        assertTrue(plan.rows.isEmpty())
    }

    @Test
    fun emptyRangeWithADatabaseStillSaysNoEventsForTomorrow() {
        val plan = planAt(emptyList(), LocalTime.of(11, 0), isDatabaseEmpty = false)

        assertEquals(EmptyStateKind.NO_EVENTS, plan.emptyState)
        assertEquals(day.plusDays(1), plan.targetDate)
        assertTrue(plan.showTomorrowLabel)
        assertTrue(plan.rows.isEmpty())
    }

    @Test
    fun emptyDatabaseWinsOverAFinishedDayAndItsTomorrow() {
        val plan = planAt(emptyList(), LocalTime.of(23, 0), isDatabaseEmpty = true)

        assertEquals(EmptyStateKind.NO_DATA, plan.emptyState)
        assertEquals("no day swap when the database itself is empty", day, plan.targetDate)
    }

    @Test
    fun nowLineSitsBelowTheOnePastRowTheAgendaKeeps() {
        val finished = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val earlier = event(id = 2, title = "Standup", start = seconds(9), end = seconds(10))
        val upcoming = event(id = 3, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(finished, earlier, upcoming), LocalTime.of(11, 0))

        assertEquals(listOf("Standup", "Lunch"), plan.rows.map { it.title })
        assertEquals("the line goes under the single kept past row", 1, plan.nowLineIndex)
    }

    @Test
    fun nowLineSitsAboveTheFirstRowWhenNothingHasFinished() {
        val upcoming = event(id = 1, title = "Lunch", start = seconds(12), end = seconds(13))

        val plan = planAt(listOf(upcoming), LocalTime.of(7, 0))

        assertEquals(0, plan.nowLineIndex)
    }

    @Test
    fun tomorrowHasNoNowLine() {
        val tomorrowEvent = event(
            id = 1,
            title = "Sprint review",
            date = day.plusDays(1).toEpochDay(),
            start = seconds(9),
            end = seconds(10),
        )

        val plan = planAt(listOf(tomorrowEvent), LocalTime.of(23, 0))

        assertTrue(plan.showTomorrowLabel)
        assertNull("tomorrow holds no 'now'", plan.nowLineIndex)
    }

    @Test
    fun noNowLineWhenTheOnlyNotFinishedContentIsAllDay() {
        // 09:00 on a holiday: the all-day row is not finished, the only timed event is.
        val allDay = event(id = 1, title = "Holiday", start = 0, end = 0, allDay = true)
        val finished = event(id = 2, title = "Breakfast", start = seconds(7), end = seconds(8))

        val plan = planAt(listOf(allDay, finished), LocalTime.of(9, 0))

        assertEquals(day, plan.targetDate)
        assertEquals(listOf("Holiday", "Breakfast"), plan.rows.map { it.title })
        assertNull(
            "a line under the last row would claim the day is over",
            plan.nowLineIndex,
        )
    }

    @Test
    fun tagColorComesFromTheInjectedMapAndIsNullWithoutOne() {
        val tagged = event(id = 1, title = "Standup", start = seconds(8), end = seconds(9))
        val untagged = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))
        val red = 0xFFFF0000.toInt()

        val plan = planAt(
            events = listOf(tagged, untagged),
            now = LocalTime.of(7, 0),
            tagColors = mapOf(1L to red),
        )

        assertEquals(red, plan.rows[0].tagColor)
        assertNull(plan.rows[1].tagColor)
    }
}
