package com.dinoe.clockwise.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.dinoe.clockwise.ClockwiseApp
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The home-screen agenda widget.
 *
 * `SizeMode.Exact` is what lets the composition see the launcher's real size through
 * `LocalSize`: with the default `Single`, Glance composes once at the widget's minimum size and
 * never re-runs the content when the launcher resizes the widget.
 */
class ScheduleWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // The database is read before `provideContent`, on an IO dispatcher: composing a Glance tree
        // must not suspend, and a query inside the composition would block the frame it draws.
        val plan = withContext(Dispatchers.IO) { loadPlan(context) }
        provideContent { ScheduleWidgetContent(plan) }
    }

    private suspend fun loadPlan(context: Context): WidgetPlan {
        val app = context.applicationContext as ClockwiseApp
        val eventDao = app.database.eventDao()
        val tagDao = app.database.tagDao()

        val today = LocalDate.now()
        // The window the renderer draws, asked for in one query: today through today plus six.
        // getBetween already returns multi-day events that began before the range.
        val lastDay = today.plusDays((ScheduleWidgetRenderer.DAYS_SHOWN - 1).toLong())
        val events = eventDao.getBetween(today.toEpochDay(), lastDay.toEpochDay())
        // A wide but bounded range: the query's `date + (end / 86400)` term would overflow if the
        // bounds were Long.MIN_VALUE/Long.MAX_VALUE, and no event can fall outside this one.
        val isDatabaseEmpty = eventDao.countBetween(
            LocalDate.of(1, 1, 1).toEpochDay(),
            LocalDate.of(9999, 12, 31).toEpochDay(),
        ) == 0

        val tagColors = if (events.isEmpty()) {
            emptyMap()
        } else {
            firstTagColorPerEvent(tagDao, events)
        }

        return ScheduleWidgetRenderer.plan(
            events = events,
            today = today,
            now = LocalTime.now(),
            isDatabaseEmpty = isDatabaseEmpty,
            tagColors = tagColors,
        )
    }

    /**
     * Each event's dot colour: the colour of its first tag in name order, ignoring tags with no
     * colour. One mark is all a 44dp row can carry, so picking a rule beats picking a random tag.
     */
    private suspend fun firstTagColorPerEvent(
        tagDao: com.dinoe.clockwise.data.TagDao,
        events: List<com.dinoe.clockwise.data.Event>,
    ): Map<Long, Int> {
        val refs = tagDao.getEventTagRefsFor(events.map { it.id })
        if (refs.isEmpty()) return emptyMap()
        val tagsById = tagDao.getAll().associateBy { it.id }

        return refs
            .groupBy { it.eventId }
            .mapValues { (_, eventRefs) ->
                eventRefs
                    .mapNotNull { tagsById[it.tagId] }
                    .filter { it.color != 0 }
                    .minByOrNull { it.name }
                    ?.color
            }
            .filterValues { it != null }
            .mapValues { it.value!! }
    }
}
