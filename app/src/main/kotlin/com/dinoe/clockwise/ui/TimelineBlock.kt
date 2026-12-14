package com.dinoe.clockwise.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dinoe.clockwise.R
import com.dinoe.clockwise.data.Event
import com.dinoe.clockwise.data.Tag
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.pressScale
import com.dinoe.clockwise.ui.design.rememberClockwisePress
import java.time.LocalTime

/** The tag stripe printed at the left edge of a timeline block. */
internal val TimelineStripeWidth = 3.dp

/**
 * The height a block is drawn at even when its minutes are worth less: a five-minute event still
 * reads as a card. The touch target is measured from the same floor, so a block's finger area
 * always covers the card the reader can see.
 */
internal val TimelineMinBlockHeight = 20.dp

/** Below this height a block has room for its title and nothing else. */
private const val TimeLabelSeconds = 1_800

/** A narrow column only fits the start hour, so it shows earlier than a full-width block. */
private const val CompactTimeLabelSeconds = 900

/**
 * One event on an hour axis. The day view draws it at full width and the week view draws it in a
 * narrow column with only its start hour.
 *
 * Neither view asks the block to withhold a gesture: an event is not draggable, so a press on it
 * belongs to the timeline and scrolls it. A block shorter than the touch floor keeps its drawn
 * height: the caller hands in the grown span as [modifier]'s size and states how much taller that
 * is through [touchInsetTop] and [touchInsetBottom], so the card itself stays where it was drawn
 * while the finger gets the floor. The insets are never negative, and only the card is clipped: the
 * interaction box may be taller than the drawing, but it can never cut it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TimelineEventBlock(
    event: Event,
    startSeconds: Int,
    endSeconds: Int,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    touchInsetTop: Dp = 0.dp,
    touchInsetBottom: Dp = 0.dp,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val haptics = LocalHapticFeedback.current
    // A block is only a control when it was given something to do; a block the timeline keeps for
    // scrolling must not answer a press with a scale, or the paper under the finger would look held.
    val press = rememberClockwisePress()
    val tagColors = tags.mapNotNull { tag -> if (tag.color == 0) null else Color(tag.color) }
    val durationSeconds = (endSeconds - startSeconds).coerceAtLeast(0)
    val timeRange = eventTimeRangeLabel(event)
    val startHour = rememberHourLabelFormatter()
        .format(LocalTime.ofSecondOfDay(startSeconds.toLong()))
    val label = if (compact) startHour else timeRange
    val showsLabel = durationSeconds >= if (compact) CompactTimeLabelSeconds else TimeLabelSeconds
    val description = buildString {
        append(event.title)
        if (timeRange != null) append(", ").append(timeRange)
    }

    val topInset = touchInsetTop.coerceAtLeast(0.dp)
    val bottomInset = touchInsetBottom.coerceAtLeast(0.dp)

    val base = modifier
        .semantics(mergeDescendants = true) { contentDescription = description }
    val interactive = when {
        onClick != null || onLongClick != null -> base
            // The scale is a layer over the whole block, so it shrinks the card that was drawn and
            // leaves the grown touch span that made it reachable exactly as tall as it was.
            .pressScale(press = press, pressedScale = 0.98f)
            .combinedClickable(
                interactionSource = press.interactionSource,
                indication = LocalIndication.current,
                onClick = onClick ?: {},
                // A long press is the app's hidden delete; the buzz says the press registered.
                onLongClick = onLongClick?.let { longClick ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        longClick()
                    }
                },
            )

        else -> base
    }

    Box(modifier = interactive) {
        Box(
            modifier = Modifier
                .padding(top = topInset, bottom = bottomInset)
                .fillMaxSize()
                // The card carries its own shape and its own bounds: it is drawn here, at the
                // height the block really has, and the taller interaction box around it cannot
                // round off or cut this ink.
                .clip(MaterialTheme.shapes.small)
                .background(colors.wash),
        ) {
            if (tagColors.isNotEmpty()) {
                val blockShape = MaterialTheme.shapes.small
                TagColorStripe(
                    colors = tagColors,
                    modifier = Modifier
                        .width(TimelineStripeWidth)
                        .fillMaxHeight()
                        // Only the leading edge of the stripe meets the block's rounded corner.
                        .clip(
                            RoundedCornerShape(
                                topStart = blockShape.topStart,
                                topEnd = CornerSize(0.dp),
                                bottomEnd = CornerSize(0.dp),
                                bottomStart = blockShape.bottomStart,
                            ),
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = TimelineStripeWidth + if (compact) 5.dp else 9.dp,
                        end = if (compact) 4.dp else 8.dp,
                        top = if (compact) 3.dp else 6.dp,
                        bottom = 4.dp,
                    ),
            ) {
                if (!compact) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                            maxLines = if (durationSeconds >= TimeLabelSeconds) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (event.isRecurring) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.series_row_label),
                                tint = colors.inkMuted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
                if (showsLabel && label != null) {
                    Text(
                        text = label,
                        style = type.monoMicro,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * The interaction area of every block in [slots], keyed back to its instance, in dp down the day.
 *
 * Expansion runs per lane: blocks sharing a lane never overlap in time, so a grown span can only
 * meet its own neighbours, while blocks in other lanes keep their own vertical claim and stay
 * reachable side by side.
 *
 * Each span starts from the block's drawn bounds rather than its raw seconds: a block shorter than
 * [minDrawnSpanDp] is drawn [minDrawnSpanDp] tall, so its target has to start there too or the
 * grown area would sit off its own card.
 */
internal fun timelineTouchSpans(
    slots: List<TimelineEventSlot>,
    hourHeight: Dp,
    minDrawnSpanDp: Dp,
): Map<TimelineInstance, TouchSpan> {
    val hour = hourHeight.value
    val minDrawn = minDrawnSpanDp.value
    return slots.groupBy { it.lane }.values.flatMap { lane ->
        val grown = expandTouchSpans(
            spans = lane.map { slot ->
                val start = hour * (slot.instance.start / 3_600f)
                TouchSpan(
                    startDp = start,
                    endDp = maxOf(hour * (slot.instance.end / 3_600f), start + minDrawn),
                )
            },
            upperBoundDp = hour * 24f,
        )
        lane.mapIndexed { index, slot -> slot.instance to grown[index] }
    }.toMap()
}
