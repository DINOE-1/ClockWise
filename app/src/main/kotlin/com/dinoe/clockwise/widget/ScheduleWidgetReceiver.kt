package com.dinoe.clockwise.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.dinoe.clockwise.ClockwiseApp
import kotlinx.coroutines.launch

/**
 * The widget provider.
 *
 * Receiving the first placement and the last removal is how the refresh alarm knows whether it is
 * needed: an alarm that outlives the last widget wakes the process for nothing.
 */
class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // `super` refreshes the widget on its own coroutine; the arming read is a database query,
        // which a broadcast receiver's main thread must not run. Arm from the application scope
        // instead, with the day's real events — arming from the default empty list would put the
        // first alarm at midnight and leave the rest of today uncovered.
        (context.applicationContext as ClockwiseApp).applicationScope.launch {
            WidgetRefresh.scheduleNextRefreshFromToday(context)
        }
    }

    override fun onDisabled(context: Context) {
        // onDisabled fires when the last instance is removed, so the alarm has nothing left to serve.
        WidgetRefresh.cancelScheduledRefresh(context)
        super.onDisabled(context)
    }
}
