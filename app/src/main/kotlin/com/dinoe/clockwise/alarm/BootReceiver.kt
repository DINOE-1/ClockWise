package com.dinoe.clockwise.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dinoe.clockwise.di.appGraph
import com.dinoe.clockwise.widget.WidgetRefresh
import kotlinx.coroutines.launch

/**
 * Restores alarms and reminders after boot, a package replacement, a clock/date/time-zone/locale
 * change, or an exact-alarm permission change.
 *
 * The broadcast actions are mapped to a [ReminderRestorationTrigger], so an action that cannot
 * invalidate scheduled reminders never starts a scan. The work runs on the application scope and the
 * `goAsync()` result stays pending until the coordinated reminder restoration - whether this
 * receiver started it or joined one that was already running - has finished.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val trigger = ReminderRestorationTrigger.fromAction(action) ?: return
        val appContext = context.applicationContext
        val graph = appContext.appGraph
        val pendingResult = goAsync()
        graph.applicationScope.launch {
            try {
                try {
                    AlarmScheduler.rescheduleAllEnabled(appContext)
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to restore alarms for $action", e)
                }
                graph.reminderRestoration.restore(trigger).onFailure { error ->
                    Log.e(TAG, "Unable to restore event reminders for $action", error)
                }
                // Boot, a package replacement, a clock change and a date change all invalidate what
                // the widget was showing: "today" may be a different day than when it drew.
                WidgetRefresh.requestUpdate(appContext)
                // Armed from the day's real events, not from the empty default: midnight is the
                // fallback, so arming blind would leave every remaining row of today uncovered.
                // This read failing must not break the alarm restoration above, hence the guard
                // inside [WidgetRefresh.scheduleNextRefreshFromToday].
                WidgetRefresh.scheduleNextRefreshFromToday(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
