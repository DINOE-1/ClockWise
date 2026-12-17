package com.dinoe.clockwise.di

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dinoe.clockwise.ai.AiChatSessionStore
import com.dinoe.clockwise.ui.AiChatViewModel
import com.dinoe.clockwise.ui.AiSettingsViewModel
import com.dinoe.clockwise.ui.AlarmDeps
import com.dinoe.clockwise.ui.AlarmViewModel
import com.dinoe.clockwise.ui.CalendarDeps
import com.dinoe.clockwise.ui.CalendarViewModel
import com.dinoe.clockwise.ui.SettingsViewModel
import com.dinoe.clockwise.ui.TagsViewModel
import com.dinoe.clockwise.update.UpdateViewModel

/** One factory for every active ViewModel; all dependencies come from [AppGraph]. */
object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer<CalendarViewModel> {
            CalendarViewModel(CalendarDeps.from(requireApplication().appGraph))
        }
        initializer<AlarmViewModel> {
            AlarmViewModel(AlarmDeps.from(requireApplication().appGraph))
        }
        initializer<TagsViewModel> {
            val graph = requireApplication().appGraph
            TagsViewModel(
                database = graph.database,
                tagDao = graph.database.tagDao(),
            )
        }
        initializer<SettingsViewModel> {
            val graph = requireApplication().appGraph
            SettingsViewModel(
                preferences = graph.themePreferences,
                languagePreferences = graph.languagePreferences,
                aiRepository = graph.aiRepository,
            )
        }
        initializer<AiChatViewModel> {
            val app = requireApplication()
            val graph = app.appGraph
            AiChatViewModel(
                context = app.applicationContext,
                database = graph.database,
                repository = graph.aiRepository,
                writer = graph.scheduleWriter,
                tagDao = graph.database.tagDao(),
                alarmDao = graph.database.alarmDao(),
                eventDao = graph.database.eventDao(),
                sessionStore = AiChatSessionStore(graph.database.chatSessionDao()),
                imageProcessor = graph.aiImageProcessor,
                preferences = graph.themePreferences,
            )
        }
        initializer<AiSettingsViewModel> {
            val app = requireApplication()
            AiSettingsViewModel(
                context = app.applicationContext,
                repository = app.appGraph.aiRepository,
            )
        }
        initializer<UpdateViewModel> {
            val app = requireApplication()
            val graph = app.appGraph
            UpdateViewModel(
                context = app.applicationContext,
                store = graph.updateStateStore,
                repository = graph.updateRepository,
                downloader = graph.updateDownloader,
                apkVerifier = graph.apkVerifier,
            )
        }
    }
}

private fun CreationExtras.requireApplication(): Application = checkNotNull(
    this[ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY],
)
