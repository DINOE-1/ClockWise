package com.dinoe.clockwise.ui

import androidx.compose.ui.unit.dp
import com.dinoe.clockwise.data.Event
import java.time.LocalTime
import kotlin.math.roundToInt

internal val HourHeight = 96.dp
internal val TimelineLabelWidth = 56.dp
internal const val TimelineEndOfDaySeconds = 86_340
internal const val MinEventDurationSeconds = 300
internal const val DefaultDraftDurationSeconds = 3_600
internal const val MinLaneDurationSeconds = 60

internal data class TimelineInstance(val event: Event, val start: Int, val end: Int)

internal data class TimelineEventSlot(val instance: TimelineInstance, val lane: Int, val laneCount: Int)

/** The part of [event] that falls on [epochDay], clamped to that day's midnight boundaries. */
internal fun timelineInstance(event: Event, epochDay: Long): TimelineInstance? {
    if (event.allDay || !event.occursOn(epochDay)) return null
    val dayOffset = epochDay - event.date
    val daySeconds = (dayOffset * Event.SECONDS_PER_DAY).toInt()
    val start = (event.start - daySeconds).coerceAtLeast(0)
    if (start >= Event.SECONDS_PER_DAY) return null
    val rawEnd = if (event.hasEndTime) event.end else event.start
    val end = (rawEnd - daySeconds).coerceIn(start, Event.SECONDS_PER_DAY)
    return TimelineInstance(event, start, end)
}

internal enum class TimelineDragMode { MOVE, RESIZE_START, RESIZE_END }

internal fun snapSeconds(seconds: Int, snapMinutes: Int): Int {
    val step = (snapMinutes * 60).coerceAtLeast(60)
    return (seconds.toFloat() / step).roundToInt() * step
}

internal fun defaultDraftTimes(snapMinutes: Int): Pair<Int, Int> {
    val (defaultStart, _) = defaultTimeRange()
    val start = snapSeconds(defaultStart, snapMinutes)
        .coerceIn(0, TimelineEndOfDaySeconds - DefaultDraftDurationSeconds)
    return start to (start + DefaultDraftDurationSeconds)
}

internal fun resolveDrag(
    mode: TimelineDragMode,
    start: Int,
    end: Int,
    deltaSeconds: Int,
    snapMinutes: Int,
): Pair<Int, Int> {
    val duration = (end - start).coerceAtLeast(MinEventDurationSeconds)
    return when (mode) {
        TimelineDragMode.MOVE -> {
            val newStart = snapSeconds(start + deltaSeconds, snapMinutes)
                .coerceIn(0, TimelineEndOfDaySeconds - duration)
            newStart to (newStart + duration)
        }

        TimelineDragMode.RESIZE_START -> {
            val newStart = snapSeconds(start + deltaSeconds, snapMinutes)
                .coerceIn(0, end - MinEventDurationSeconds)
            newStart to end
        }

        TimelineDragMode.RESIZE_END -> {
            val newEnd = snapSeconds(end + deltaSeconds, snapMinutes)
                .coerceIn(start + MinEventDurationSeconds, TimelineEndOfDaySeconds)
            start to newEnd
        }
    }
}

internal fun autoScrollDelta(
    pointerY: Float,
    viewportHeight: Float,
    margin: Float,
    maxStep: Float,
): Float = when {
    pointerY < margin -> -maxStep * ((margin - pointerY) / margin).coerceIn(0f, 1f)
    pointerY > viewportHeight - margin ->
        maxStep * ((pointerY - (viewportHeight - margin)) / margin).coerceIn(0f, 1f)

    else -> 0f
}

internal fun layoutTimelineEvents(instances: List<TimelineInstance>): List<TimelineEventSlot> {
    if (instances.isEmpty()) return emptyList()
    val sorted = instances.sortedWith(compareBy({ it.start }, { it.end }))
    val result = mutableListOf<TimelineEventSlot>()
    val laneEnds = mutableListOf<Int>()
    val cluster = mutableListOf<Pair<TimelineInstance, Int>>()
    var clusterEnd = -1

    fun flushCluster() {
        val laneCount = laneEnds.size
        cluster.forEach { (instance, lane) ->
            result += TimelineEventSlot(instance, lane, laneCount)
        }
        cluster.clear()
        laneEnds.clear()
        clusterEnd = -1
    }

    for (instance in sorted) {
        // An event without an end time is zero-length; give it a lane so simultaneous entries
        // are still shown side by side instead of stacking on top of each other.
        val laneEnd = maxOf(instance.end, instance.start + MinLaneDurationSeconds)
        if (cluster.isNotEmpty() && instance.start >= clusterEnd) flushCluster()
        val lane = laneEnds.indexOfFirst { it <= instance.start }
        if (lane == -1) {
            laneEnds += laneEnd
            cluster += instance to (laneEnds.size - 1)
        } else {
            laneEnds[lane] = laneEnd
            cluster += instance to lane
        }
        clusterEnd = maxOf(clusterEnd, laneEnd)
    }
    if (cluster.isNotEmpty()) flushCluster()
    return result
}

/** A vertical band of the day, in dp from its top, that a finger may land in. */
internal data class TouchSpan(val startDp: Float, val endDp: Float)

/**
 * Grows each of [spans] around its own centre until it is at least [minSpanDp] tall, clamped to
 * `[lowerBoundDp, upperBoundDp]`, and then hands each shared gap to the neighbour whose centre is
 * nearest it: where two grown spans overlap, they meet at the midpoint between the earlier span's
 * end and the later span's start.
 *
 * This is the difference between a drawing a thumb can see and a target a thumb can hit: a
 * fifteen-minute block stays fifteen minutes of ink, but the finger gets the floor. The result
 * keeps the input's order, so a caller can pair it back up with the elements it passed in.
 *
 * A split never takes a span back inside its own original bounds: the meeting point is the midpoint
 * only where that midpoint still covers both drawings, so a span whose neighbour grew over it keeps
 * all of its own ink. Two originals that themselves overlap therefore still share a patch after the
 * split, and drawing order decides who wins there — a target smaller than its own drawing is the one
 * failure this function will not produce.
 */
internal fun expandTouchSpans(
    spans: List<TouchSpan>,
    minSpanDp: Float = TouchFloorDp,
    lowerBoundDp: Float = 0f,
    upperBoundDp: Float = Float.MAX_VALUE,
): List<TouchSpan> {
    val grown = spans.map { span ->
        val centre = (span.startDp + span.endDp) / 2f
        val half = maxOf(minSpanDp, span.endDp - span.startDp) / 2f
        val start = (centre - half).coerceIn(lowerBoundDp, upperBoundDp)
        val end = (centre + half).coerceIn(lowerBoundDp, upperBoundDp)
        TouchSpan(start, end.coerceAtLeast(start))
    }
    val ordered = grown.indices.sortedWith(compareBy({ grown[it].startDp }, { grown[it].endDp }))
    val separated = grown.toMutableList()
    for (index in 1 until ordered.size) {
        val previousIndex = ordered[index - 1]
        val currentIndex = ordered[index]
        val previous = separated[previousIndex]
        val current = separated[currentIndex]
        if (current.startDp < previous.endDp) {
            val midpoint = (previous.endDp + current.startDp) / 2f
            separated[previousIndex] = previous.copy(
                endDp = maxOf(spans[previousIndex].endDp, midpoint)
                    .coerceIn(lowerBoundDp, upperBoundDp),
            )
            separated[currentIndex] = current.copy(
                startDp = minOf(spans[currentIndex].startDp, midpoint)
                    .coerceIn(lowerBoundDp, upperBoundDp),
            )
        }
    }
    return separated
}

// Defaults for a new event: the next half hour and one hour after that.
internal fun defaultTimeRange(now: LocalTime = LocalTime.now()): Pair<Int, Int> {
    val rounded = now.withSecond(0).withNano(0)
    val start = if (rounded.minute < 30) rounded.withMinute(30) else rounded.plusHours(1).withMinute(0)
    return start.toSecondOfDay() to start.plusHours(1).toSecondOfDay()
}
