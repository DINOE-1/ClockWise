package com.dinoe.clockwise.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dinoe.clockwise.di.appGraph
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.launch

/**
 * Fires the widget's own refresh alarm: one exact alarm set for the next row boundary or midnight.
 *
 * The redraw is the whole job, and arming the following alarm is part of it: a widget that fired
 * once and never rearmed would be right for one boundary and wrong for the rest of the day.
 */
class ScheduleWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        val appContext = context.applicationContext
        val graph = appContext.appGraph
        val pendingResult = goAsync()
        graph.applicationScope.launch {
            try {
                WidgetRefresh.requestUpdate(appContext)
                armNext(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Reads just enough of the schedule to pick the next boundary. */
    private suspend fun armNext(context: Context) {
        val today = LocalDate.now()
        // A failed read must not take the process down: the broadcast was already answered and the
        // next refresh (platform tick, or a mutation's port call) will try again. This mirrors the
        // same guard in [WidgetRefresh.scheduleNextRefreshFromToday].
        runCatching {
            val events = context.appGraph.database.eventDao()
                .getBetween(today.toEpochDay(), today.toEpochDay())
            WidgetRefresh.scheduleNextRefresh(
                context = context,
                now = LocalDateTime.now(),
                todayEvents = events,
            )
        }.onFailure { Log.w(TAG, "Unable to arm the widget refresh", it) }
    }

    companion object {
        const val ACTION_REFRESH = "com.dinoe.clockwise.widget.action.REFRESH"

        private const val TAG = "ScheduleWidget"
    }
}
