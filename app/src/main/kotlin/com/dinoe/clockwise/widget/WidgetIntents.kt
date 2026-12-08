package com.dinoe.clockwise.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import com.dinoe.clockwise.BuildConfig
import com.dinoe.clockwise.MainActivity

private const val TAG = "ScheduleWidget"

/**
 * The intent a row opens: the app, carrying the event's id so `MainActivity` can jump to it.
 *
 * The log line is the observable half of the click pipeline. The widget is a static sheet with no
 * visible reaction to a tap, so a marker in logcat is what proves the tap arrived at the right
 * event rather than at the calendar's default day.
 */
internal fun intentForEvent(eventId: Long, context: Context): Intent {
    // Build-only: a release build has no use for a per-row log, and the composition calls this for
    // every row on every redraw.
    if (BuildConfig.DEBUG) Log.d(TAG, "widget row click -> event $eventId")
    return Intent(context, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_OPEN_EVENT_ID, eventId)
        // A tap must reach the existing task rather than stacking a second calendar on top.
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}
