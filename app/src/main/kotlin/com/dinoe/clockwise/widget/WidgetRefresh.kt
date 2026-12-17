package com.dinoe.clockwise.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import androidx.glance.appwidget.updateAll
import com.dinoe.clockwise.alarm.AlarmPermissions
import com.dinoe.clockwise.data.Event
import com.dinoe.clockwise.di.appGraph
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Keeps every placed widget in step with the schedule.
 *
 * There is no way to ask a home-screen widget to redraw on its own: `updatePeriodMillis` is floored
 * at 30 minutes and `ACTION_DATE_CHANGED` stopped reaching manifest receivers in Android 8. So the
 * refresh is driven from the five points where the schedule can have changed, plus one exact alarm
 * at the next moment the widget's own content becomes wrong (a row starting or ending, or
 * midnight).
 */
internal object WidgetRefresh {
    private const val TAG = "ScheduleWidget"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Redraws every placed widget. Safe to call from any thread; work runs off the caller. */
    fun requestUpdate(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { ScheduleWidget().updateAll(app) }
                .onFailure { Log.w(TAG, "Widget update failed", it) }
        }
    }

    /**
     * Arms the one alarm that makes the widget correct again without anybody touching it.
     *
     * The time is the earliest of: the next row boundary, and the next midnight. A boundary is
     * where a row flips from upcoming to running or from running to past; midnight is where today's
     * agenda hands over to tomorrow's. Anything further out is left to the 30-minute platform
     * tick.
     */
    fun scheduleNextRefresh(
        context: Context,
        now: LocalDateTime = LocalDateTime.now(),
        todayEvents: List<Event> = emptyList(),
    ) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val next = nextBoundary(now, todayEvents)
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pending = refreshIntent(app)
        // The same grant the alarm screens check; below API 31 exact alarms are always allowed.
        if (!AlarmPermissions.read(app).exactAlarmsGranted) {
            // Without the grant, an inexact alarm is still better than none: the widget may be
            // late, but it will not be stuck on yesterday forever.
            alarmManager.set(AlarmManager.RTC, millis, pending)
            return
        }
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, millis, pending)
    }

    /**
     * Arms the next refresh from the day's real schedule.
     *
     * The arming decision is only as good as the events it is given, and [scheduleNextRefresh]'s
     * `todayEvents` default is empty — which always lands on midnight, however much of today is
     * still ahead. Every site that arms outside a refresh (a widget being placed, boot, a clock or
     * time-zone change) goes through here instead, so the alarm covers the rest of today's rows.
     */
    internal suspend fun scheduleNextRefreshFromToday(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            val today = LocalDate.now()
            // The same query the refresh receiver arms from: today's rows, plus any multi-day
            // event that started earlier and is still running.
            val events = appContext.appGraph.database.eventDao()
                .getBetween(today.toEpochDay(), today.toEpochDay())
            scheduleNextRefresh(context = appContext, now = LocalDateTime.now(), todayEvents = events)
        }.onFailure { Log.w(TAG, "Unable to arm the widget refresh", it) }
    }

    /**
     * The first moment after [now] at which the widget's content changes: a row starting or
     * ending, or midnight. Mirrors `calculateUpdateTime()` in AOSP's Calendar widget, reduced to the
     * two kinds of boundary this widget draws.
     */
    internal fun nextBoundary(now: LocalDateTime, todayEvents: List<Event>): LocalDateTime {
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
        val boundaries = todayEvents
            .filter { !it.allDay }
            .flatMap { event ->
                val start = LocalDate.ofEpochDay(event.date)
                    .atTime(LocalTime.ofSecondOfDay(event.start.toLong()))
                val end = start.plusSeconds(event.end.toLong() - event.start.toLong())
                listOf(start, end)
            }
            .filter { it.isAfter(now) }
        return boundaries.minOrNull()?.takeIf { it.isBefore(midnight) } ?: midnight
    }

    private fun refreshIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScheduleWidgetRefreshReceiver::class.java).apply {
            action = ScheduleWidgetRefreshReceiver.ACTION_REFRESH
            data = "clockwise://widget/refresh".toUri()
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Cancels the armed refresh, for the case where no widget is placed any more. */
    fun cancelScheduledRefresh(context: Context) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(refreshIntent(app))
    }
}
