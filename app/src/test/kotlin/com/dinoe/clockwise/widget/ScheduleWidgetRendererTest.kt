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
 * JVM tests for the widget's pure planner: which days the agenda shows, which rows stand on each of
 * them, their order and their past/in-progress classification, and the window the header names.
 * Formatting and layout are the composition's business and are not tested here.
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

    private fun epochDay(daysFromToday: Long): Long = day.plusDays(daysFromToday).toEpochDay()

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

    private fun WidgetPlan.dayAt(daysFromToday: Long): WidgetDay {
        val date = day.plusDays(daysFromToday)
        return days.first { it.date == date }
    }

    @Test
    fun onlyTheDaysThatHoldRowsAppearInCalendarOrder() {
        val plan = planAt(
            events = listOf(
                event(id = 1, title = "Standup", start = seconds(8), end = seconds(9)),
                event(id = 2, title = "Sprint review", date = epochDay(2), start = seconds(9), end = seconds(10)),
                event(id = 3, title = "Dinner", date = epochDay(5), start = seconds(19), end = seconds(21)),
            ),
            now = LocalTime.of(7, 0),
        )

        assertEquals(
            "the quiet days earn no place in the list",
            listOf(day, day.plusDays(2), day.plusDays(5)),
            plan.days.map { it.date },
        )
        assertEquals(EmptyStateKind.NONE, plan.emptyState)
    }

    @Test
    fun aDayWithNoRowsIsLeftOutOfTheList() {
        val plan = planAt(
            events = listOf(
                event(id = 1, title = "Standup", start = seconds(8), end = seconds(9)),
                event(id = 2, title = "Sprint review", date = epochDay(2), start = seconds(9), end = seconds(10)),
            ),
            now = LocalTime.of(7, 0),
        )

        assertTrue(
            "tomorrow holds nothing, so it has no header and no line",
            plan.days.none { it.date == day.plusDays(1) },
        )
        assertEquals(2, plan.days.size)
        assertEquals(2, plan.totalRowCount)
    }

    @Test
    fun theWindowNamesAllSevenDaysEvenWhenOnlyOneDayHasRows() {
        val plan = planAt(
            events = listOf(
                event(id = 1, title = "Sprint review", date = epochDay(3), start = seconds(9), end = seconds(10)),
            ),
            now = LocalTime.of(11, 0),
        )

        assertEquals(1, plan.days.size)
        assertEquals("the fourth day is the only one drawn", day.plusDays(3), plan.days.single().date)
        assertEquals("the header still names the whole window", day, plan.windowStart)
        assertEquals(day.plusDays(6), plan.windowEnd)
    }

    @Test
    fun onlyTodayIsFlaggedAsToday() {
        val plan = planAt(
            events = listOf(
                event(id = 1, title = "Standup", start = seconds(8), end = seconds(9)),
                event(id = 2, title = "Sprint review", date = epochDay(3), start = seconds(9), end = seconds(10)),
            ),
            now = LocalTime.of(7, 0),
        )

        assertEquals(listOf(day, day.plusDays(3)), plan.days.map { it.date })
        assertEquals(listOf(true, false), plan.days.map { it.isToday })
    }

    @Test
    fun allDayEventsComeFirstAndCarryTheAllDayMarker() {
        val morning = event(id = 1, title = "Standup", start = seconds(8), end = seconds(9))
        val allDay = event(id = 2, title = "Holiday", start = 0, end = 0, allDay = true)
        val noon = event(id = 3, title = "Lunch", start = seconds(12), end = seconds(13))

        val today = planAt(listOf(morning, allDay, noon), LocalTime.of(7, 0)).dayAt(0)

        assertEquals(listOf("Holiday", "Standup", "Lunch"), today.rows.map { it.title })
        assertTrue(today.rows[0].allDay)
        assertFalse(today.rows[1].allDay)
        assertEquals(seconds(8), today.rows[1].startSecondOfDay)
    }

    @Test
    fun onlyTheMostRecentFinishedEventSurvivesAsContext() {
        val early = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val later = event(id = 2, title = "Standup", start = seconds(9), end = seconds(10))
        val upcoming = event(id = 3, title = "Lunch", start = seconds(12), end = seconds(13))

        val today = planAt(listOf(early, later, upcoming), LocalTime.of(11, 0)).dayAt(0)

        assertEquals(listOf("Standup", "Lunch"), today.rows.map { it.title })
        assertTrue(today.rows[0].isPast)
        assertFalse(today.rows[1].isPast)
        assertEquals("the line goes under the single kept past row", 1, today.nowLineIndex)
    }

    @Test
    fun inProgressEventIsNotPast() {
        val running = event(id = 1, title = "Workshop", start = seconds(9), end = seconds(11))
        val upcoming = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))

        val today = planAt(listOf(running, upcoming), LocalTime.of(10, 0)).dayAt(0)

        assertEquals(listOf("Workshop", "Lunch"), today.rows.map { it.title })
        assertFalse("10:00 is inside 09:00-11:00", today.rows[0].isPast)
        assertFalse(today.rows[1].isPast)
    }

    @Test
    fun anEventEndingExactlyNowIsPast() {
        val over = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val next = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))

        val today = planAt(listOf(over, next), LocalTime.of(8, 0)).dayAt(0)

        assertEquals(listOf("Breakfast", "Lunch"), today.rows.map { it.title })
        assertTrue(today.rows[0].isPast)
    }

    @Test
    fun anAllDayEventIsNeverPastEvenAtTheEndOfItsDay() {
        val allDay = event(id = 1, title = "Holiday", start = 0, end = 0, allDay = true)

        val today = planAt(listOf(allDay), LocalTime.of(23, 30)).dayAt(0)

        assertEquals(listOf("Holiday"), today.rows.map { it.title })
        assertFalse("an all-day event never counts as past", today.rows[0].isPast)
    }

    @Test
    fun aFinishedTodayKeepsItsLastRowInsteadOfHandingOverToTomorrow() {
        val finishedToday = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val tomorrowRow = event(
            id = 2,
            title = "Sprint review",
            date = epochDay(1),
            start = seconds(9),
            end = seconds(10),
        )

        val plan = planAt(listOf(finishedToday, tomorrowRow), LocalTime.of(11, 0))

        val today = plan.dayAt(0)
        assertTrue(today.isToday)
        assertEquals("today keeps one finished row as context", listOf("Breakfast"), today.rows.map { it.title })
        assertTrue(today.rows[0].isPast)
        assertNull("nothing is left below it to separate", today.nowLineIndex)
        assertEquals(listOf("Sprint review"), plan.dayAt(1).rows.map { it.title })
        assertEquals(EmptyStateKind.NONE, plan.emptyState)
    }

    @Test
    fun laterDaysShowEveryRowAndNoneOfThemIsPast() {
        val early = event(id = 1, title = "Standup", date = epochDay(1), start = seconds(8), end = seconds(9))
        val late = event(id = 2, title = "Dinner", date = epochDay(1), start = seconds(19), end = seconds(21))

        val plan = planAt(listOf(early, late), LocalTime.of(23, 0))

        val tomorrow = plan.dayAt(1)
        assertEquals(listOf("Standup", "Dinner"), tomorrow.rows.map { it.title })
        assertTrue("a day after today holds no 'now'", tomorrow.rows.none { it.isPast })
        assertNull(tomorrow.nowLineIndex)
    }

    @Test
    fun aMultiDayEventStandsOnEachDayItOccupiesWithItsStartClamped() {
        // 22:00 on the 15th until 06:00 on the 17th.
        val long = event(
            id = 1,
            title = "Offsite",
            start = seconds(22),
            end = 2 * Event.SECONDS_PER_DAY + seconds(6),
        )

        val plan = planAt(listOf(long), LocalTime.of(12, 0))

        val days = listOf(0L, 1L, 2L).map { plan.dayAt(it) }
        assertEquals(
            "the span stands on the 15th, 16th and 17th and on no other day",
            listOf(day, day.plusDays(1), day.plusDays(2)),
            plan.days.map { it.date },
        )
        assertEquals(
            "each day starts the event at its own midnight",
            listOf(seconds(22), 0, 0),
            days.map { it.rows[0].startSecondOfDay },
        )
        assertEquals("it began at 22:00 and has not ended yet", false, days[0].rows[0].isPast)
    }

    @Test
    fun anOvernightEventFromYesterdayIsClampedToMidnightAndPastOnceItEnded() {
        // 22:00 on the 14th until 06:00 on the 16th: the 15th is a full day in the middle.
        val overnight = event(
            id = 1,
            title = "Night shift",
            date = epochDay(-1),
            start = seconds(22),
            end = Event.SECONDS_PER_DAY + seconds(6),
        )
        val morning = event(id = 2, title = "Standup", start = seconds(8), end = seconds(9))

        val today = planAt(listOf(overnight, morning), LocalTime.of(7, 30)).dayAt(0)

        assertEquals(listOf("Night shift", "Standup"), today.rows.map { it.title })
        assertEquals("already running at midnight, so it sorts first", 0, today.rows[0].startSecondOfDay)
        assertTrue("it ends at 06:00 today, so it is past at 07:30", today.rows[0].isPast)
    }

    @Test
    fun rowsAreOrderedAllDayThenByStartThenById() {
        val byIdSecond = event(id = 2, title = "Second", start = seconds(9), end = seconds(10))
        val byIdFirst = event(id = 1, title = "First", start = seconds(9), end = seconds(10))
        val allDay = event(id = 3, title = "Holiday", start = 0, end = 0, allDay = true)
        val earlier = event(id = 0, title = "Breakfast", start = seconds(7), end = seconds(8))

        val today = planAt(listOf(byIdSecond, byIdFirst, allDay, earlier), LocalTime.of(6, 0)).dayAt(0)

        assertEquals(listOf("Holiday", "Breakfast", "First", "Second"), today.rows.map { it.title })
    }

    @Test
    fun noEventsInTheWindowSaysNoEvents() {
        val outside = event(id = 1, title = "Too far", date = epochDay(7), start = seconds(9), end = seconds(10))

        val plan = planAt(listOf(outside), LocalTime.of(11, 0), isDatabaseEmpty = false)

        assertEquals(EmptyStateKind.NO_EVENTS, plan.emptyState)
        assertTrue("an empty state takes the days away", plan.days.isEmpty())
        assertEquals(0, plan.totalRowCount)
        assertEquals("the window is named even with nothing in it", day, plan.windowStart)
        assertEquals(day.plusDays(6), plan.windowEnd)
    }

    @Test
    fun anEmptyDatabaseSaysNoData() {
        val plan = planAt(emptyList(), LocalTime.of(11, 0), isDatabaseEmpty = true)

        assertEquals(EmptyStateKind.NO_DATA, plan.emptyState)
        assertTrue(plan.days.isEmpty())
        assertEquals(0, plan.totalRowCount)
        assertEquals(day, plan.windowStart)
        assertEquals(day.plusDays(6), plan.windowEnd)
    }

    @Test
    fun aWeekWithAnythingOnItSaysNone() {
        val plan = planAt(
            events = listOf(event(id = 1, title = "Standup", date = epochDay(6), start = seconds(8), end = seconds(9))),
            now = LocalTime.of(11, 0),
        )

        assertEquals(EmptyStateKind.NONE, plan.emptyState)
        assertEquals("the last day of the window is still inside it", 1, plan.totalRowCount)
        assertEquals(day.plusDays(6), plan.windowEnd)
    }

    @Test
    fun theTotalCountAddsUpEveryRowShown() {
        val finished = event(id = 1, title = "Breakfast", start = seconds(7), end = seconds(8))
        val upcoming = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))
        val tomorrow = event(
            id = 3,
            title = "Sprint review",
            date = epochDay(1),
            start = seconds(9),
            end = seconds(10),
        )

        val plan = planAt(listOf(finished, upcoming, tomorrow), LocalTime.of(11, 0))

        assertEquals("the kept past row, today's one ahead, and tomorrow's", 3, plan.totalRowCount)
        assertEquals(listOf(day, day.plusDays(1)), plan.days.map { it.date })
        assertEquals(2, plan.dayAt(0).rows.size)
        assertEquals(1, plan.dayAt(1).rows.size)
    }

    @Test
    fun tagColorComesFromTheInjectedMapAndIsNullWithoutOne() {
        val tagged = event(id = 1, title = "Standup", start = seconds(8), end = seconds(9))
        val untagged = event(id = 2, title = "Lunch", start = seconds(12), end = seconds(13))
        val red = 0xFFFF0000.toInt()

        val today = planAt(
            events = listOf(tagged, untagged),
            now = LocalTime.of(7, 0),
            tagColors = mapOf(1L to red),
        ).dayAt(0)

        assertEquals(red, today.rows[0].tagColor)
        assertNull(today.rows[1].tagColor)
    }

    @Test
    fun nowLineSitsAboveTheFirstRowWhenNothingHasFinished() {
        val upcoming = event(id = 1, title = "Lunch", start = seconds(12), end = seconds(13))

        assertEquals(0, planAt(listOf(upcoming), LocalTime.of(7, 0)).dayAt(0).nowLineIndex)
    }

    @Test
    fun noNowLineWhenTheOnlyNotFinishedContentIsAllDay() {
        // 09:00 on a holiday: the all-day row is not finished, the only timed event is.
        val allDay = event(id = 1, title = "Holiday", start = 0, end = 0, allDay = true)
        val finished = event(id = 2, title = "Breakfast", start = seconds(7), end = seconds(8))

        val today = planAt(listOf(allDay, finished), LocalTime.of(9, 0)).dayAt(0)

        assertEquals(listOf("Holiday", "Breakfast"), today.rows.map { it.title })
        assertNull(
            "a line under the last row would claim the day is over",
            today.nowLineIndex,
        )
    }

    @Test
    fun laterDaysNeverCarryANowLine() {
        val lateToday = event(id = 1, title = "Late show", start = seconds(23), end = 24 * 3_600)
        val tomorrowRow = event(
            id = 2,
            title = "Sprint review",
            date = epochDay(1),
            start = seconds(9),
            end = seconds(10),
        )

        val plan = planAt(listOf(lateToday, tomorrowRow), LocalTime.of(23, 30))

        assertEquals("today's line sits above its own row", 0, plan.dayAt(0).nowLineIndex)
        assertNull(plan.dayAt(1).nowLineIndex)
        assertTrue(plan.days.filter { !it.isToday }.all { it.nowLineIndex == null })
    }
}
