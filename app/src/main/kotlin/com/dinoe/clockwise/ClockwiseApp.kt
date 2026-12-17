package com.dinoe.clockwise

import android.app.Application
import com.dinoe.clockwise.ai.AiRepository
import com.dinoe.clockwise.alarm.AlarmNotifier
import com.dinoe.clockwise.alarm.ReminderNotifier
import com.dinoe.clockwise.alarm.ReminderRestorationCoordinator
import com.dinoe.clockwise.data.AppDatabase
import com.dinoe.clockwise.data.ScheduleWriter
import com.dinoe.clockwise.di.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class ClockwiseApp : Application() {
    /** The application's single composition root. */
    val graph: AppGraph by lazy { AppGraph(this) }

    // Compatibility delegates for code and tests that still read these off the Application.
    val applicationScope: CoroutineScope get() = graph.applicationScope
    val database: AppDatabase get() = graph.database
    val aiRepository: AiRepository get() = graph.aiRepository
    val scheduleWriter: ScheduleWriter get() = graph.scheduleWriter
    val reminderRestoration: ReminderRestorationCoordinator get() = graph.reminderRestoration

    override fun onCreate() {
        super.onCreate()
        AlarmNotifier.createChannel(this)
        ReminderNotifier.createChannel(this)
        // Do not reschedule alarms here. A process can start because an alarm is firing; doing a
        // restore at that moment races the receiver and can disable the alarm that is about to
        // ring. BootReceiver handles boot, package updates, and clock/time-zone changes instead.
        //
        // Reminders are not restored here either. Reminder alarms belong to AlarmManager and
        // survive while the process is dead, so a cold start only had to repair them after a
        // force-stop. Every process start used to scan the complete event table for that, including
        // process starts caused by an unrelated alarm delivery. Boot, package replacement, clock
        // changes, and the explicit recovery paths now request a restoration through
        // [reminderRestoration] instead, which runs at most one scan at a time.
        graph.applicationScope.launch {
            runCatching { graph.scheduleWriter.repairOrphanedAlarms() }
        }
    }
}
