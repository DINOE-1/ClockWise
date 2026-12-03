package com.dinoe.clockwise.ui

import com.dinoe.clockwise.data.Event
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM tests for the touch floor: a drawing may be smaller than a thumb, the target it sits in may
 * not, and two neighbours must not both claim the same finger.
 */
class TouchSpanTest {
    private fun assertSpan(expectedStart: Float, expectedEnd: Float, span: TouchSpan) {
        assertEquals(expectedStart, span.startDp, 0.001f)
        assertEquals(expectedEnd, span.endDp, 0.001f)
    }

    /** An event with a start and no end at all: the day view draws it [TimelineMinBlockHeight] tall. */
    private fun startOnlyInstance(startSeconds: Int) = TimelineInstance(
        event = Event(
            title = "Standup",
            note = "",
            date = 0L,
            start = startSeconds,
            end = startSeconds,
        ),
        start = startSeconds,
        end = startSeconds,
    )

    @Test
    fun aShortBlockGrowsToTheFloorAroundItsCentre() {
        // A fifteen-minute block at 96 dp/hour is 24 dp tall; it must reach 48 without moving.
        val expanded = expandTouchSpans(listOf(TouchSpan(100f, 124f)))

        assertSpan(expectedStart = 88f, expectedEnd = 136f, span = expanded.single())
    }

    @Test
    fun aTallBlockIsLeftAlone() {
        val expanded = expandTouchSpans(listOf(TouchSpan(100f, 220f)))

        assertSpan(expectedStart = 100f, expectedEnd = 220f, span = expanded.single())
    }

    @Test
    fun expansionStopsAtTheDayBoundary() {
        // An event at midnight would grow above the top of the day; it stops at 0 instead.
        val expanded = expandTouchSpans(
            spans = listOf(TouchSpan(0f, 24f)),
            lowerBoundDp = 0f,
            upperBoundDp = 2_304f,
        )

        assertSpan(expectedStart = 0f, expectedEnd = 36f, span = expanded.single())
    }

    @Test
    fun twoNeighbouringShortBlocksSplitTheGapAtTheirMidpoint() {
        // Expanded spans overlap in [28, 36]; the midpoint of that overlap separates them so the
        // block whose centre is nearest the finger wins.
        val expanded = expandTouchSpans(
            listOf(TouchSpan(0f, 24f), TouchSpan(40f, 64f)),
        )

        assertSpan(expectedStart = 0f, expectedEnd = 32f, span = expanded[0])
        assertSpan(expectedStart = 32f, expectedEnd = 76f, span = expanded[1])
    }

    @Test
    fun theSplitStaysBetweenOriginalsThatDoNotTouch() {
        // Two 20 dp blocks 10 dp apart: growing both to 48 makes them overlap in [216, 234], and the
        // midpoint of that overlap (225) is the line they meet on — outside both drawings, so each
        // block still holds every dp of its own card.
        val expanded = expandTouchSpans(
            listOf(TouchSpan(200f, 220f), TouchSpan(230f, 250f)),
        )

        assertSpan(expectedStart = 186f, expectedEnd = 225f, span = expanded[0])
        assertSpan(expectedStart = 225f, expectedEnd = 264f, span = expanded[1])
    }

    @Test
    fun aNeighbourThatGrewOverASpanDoesNotShrinkIt() {
        // Two start-only events two minutes apart are drawn 20 dp tall, so growing them to the floor
        // leaves a shared patch in [99.2, 116]. The earlier block keeps the whole of its own drawing
        // (its target still ends at 116): a target smaller than the card it sits under is exactly
        // what the split may not do, so the two targets overlap and drawing order decides.
        val expanded = expandTouchSpans(
            listOf(TouchSpan(96f, 116f), TouchSpan(99.2f, 119.2f)),
        )

        assertSpan(expectedStart = 82f, expectedEnd = 116f, span = expanded[0])
        assertSpan(expectedStart = 99.2f, expectedEnd = 133.2f, span = expanded[1])
    }

    @Test
    fun aStartOnlyBlockTargetsTheCardItIsDrawnIn() {
        // Two start-only events two minutes apart land in one lane group. Each is drawn 20 dp tall
        // at 96 dp an hour, so the pair starts from those drawn bounds: 864..884 and 867.2..887.2.
        // Grown to the floor they meet inside the first card, whose target still covers all of it.
        val nine = 9 * 3_600
        val slots = layoutTimelineEvents(
            listOf(startOnlyInstance(nine), startOnlyInstance(nine + 120)),
        )
        val expanded = timelineTouchSpans(slots, HourHeight, TimelineMinBlockHeight)

        assertSpan(
            expectedStart = 850f,
            expectedEnd = 884f,
            span = expanded.getValue(slots[0].instance),
        )
        assertSpan(
            expectedStart = 867.2f,
            expectedEnd = 901.2f,
            span = expanded.getValue(slots[1].instance),
        )
    }
}
