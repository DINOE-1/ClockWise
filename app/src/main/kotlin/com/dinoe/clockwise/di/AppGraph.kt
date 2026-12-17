package com.dinoe.clockwise.di

import android.content.Context
import com.dinoe.clockwise.ClockwiseApp
import com.dinoe.clockwise.ai.AiImageProcessor
import com.dinoe.clockwise.ai.AiRepository
import com.dinoe.clockwise.alarm.ReminderRestorationCoordinator
import com.dinoe.clockwise.alarm.ReminderScheduler
import com.dinoe.clockwise.alarm.SystemAlarmScheduler
import com.dinoe.clockwise.alarm.SystemReminderScheduler
import com.dinoe.clockwise.data.AppDatabase
import com.dinoe.clockwise.data.RoomTransactionRunner
import com.dinoe.clockwise.data.ScheduleWriter
import com.dinoe.clockwise.data.WidgetRefreshPort
import com.dinoe.clockwise.ui.ExtensionsPreferences
import com.dinoe.clockwise.ui.LanguagePreferences
import com.dinoe.clockwise.ui.OnboardingPreferences
import com.dinoe.clockwise.ui.ThemePreferences
import com.dinoe.clockwise.update.AndroidApkVerifier
import com.dinoe.clockwise.update.ApkVerifier
import com.dinoe.clockwise.update.UpdateDownloader
import com.dinoe.clockwise.update.UpdateRepository
import com.dinoe.clockwise.update.UpdateStateStore
import com.dinoe.clockwise.update.UpdatesDataStore
import com.dinoe.clockwise.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/**
 * The one composition root of the app: every shared dependency is constructed here, lazily,
 * against the application context only so nothing in the graph can outlive or leak an Activity.
 */
class AppGraph(context: Context) {
    private val appContext: Context = context.applicationContext

    /**
     * Process-wide scope for work that must outlive the caller that started it, such as a broadcast
     * receiver's `goAsync()` attempt or a reminder restoration shared by several callers.
     */
    val applicationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }
    val languagePreferences: LanguagePreferences by lazy { LanguagePreferences(appContext) }
    val onboardingPreferences: OnboardingPreferences by lazy { OnboardingPreferences(appContext) }
    val extensionsPreferences: ExtensionsPreferences by lazy { ExtensionsPreferences(appContext) }

    val aiRepository: AiRepository by lazy { AiRepository(appContext) }
    val aiImageProcessor: AiImageProcessor by lazy { AiImageProcessor(appContext) }

    /**
     * Composition root for the schedule writer: the writer itself is Android-free; this is the
     * one place that connects it to Room and the system schedulers.
     */
    val scheduleWriter: ScheduleWriter by lazy {
        ScheduleWriter(
            eventDao = database.eventDao(),
            alarmDao = database.alarmDao(),
            tagDao = database.tagDao(),
            transactions = RoomTransactionRunner(database),
            alarms = SystemAlarmScheduler(appContext),
            reminders = SystemReminderScheduler(appContext),
            widget = object : WidgetRefreshPort {
                // Application context, not the lazy `scheduleWriter` receiver: this object can
                // outlive an Activity and would otherwise hold it.
                override fun onScheduleChanged() = WidgetRefresh.requestUpdate(appContext)
            },
        )
    }

    /**
     * Single owner of the reminder restoration scan. Boot, package replacement, clock/time-zone
     * changes, and the explicit recovery paths all request restoration through it, so at most one
     * scan runs at a time.
     */
    val reminderRestoration: ReminderRestorationCoordinator by lazy {
        ReminderRestorationCoordinator(applicationScope) {
            ReminderScheduler.restoreAllUpcomingReminders(appContext)
        }
    }

    val okHttpClient: OkHttpClient by lazy { OkHttpClient() }

    val updateStateStore: UpdateStateStore by lazy { UpdatesDataStore(appContext) }

    val updateRepository: UpdateRepository by lazy {
        UpdateRepository(
            client = okHttpClient,
            baseUrl = GITHUB_API_BASE_URL,
            store = updateStateStore,
        )
    }

    val updateDownloader: UpdateDownloader by lazy { UpdateDownloader(client = okHttpClient) }

    /** Verifies a downloaded update APK against the installed app before it is installed. */
    val apkVerifier: ApkVerifier by lazy { AndroidApkVerifier(appContext) }

    private companion object {
        const val GITHUB_API_BASE_URL = "https://api.github.com"
    }
}

/** The single cast from an Android context to the application graph. */
val Context.appGraph: AppGraph
    get() = (applicationContext as ClockwiseApp).graph
