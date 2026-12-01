package com.dinoe.clockwise.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExtensionsViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = ExtensionsPreferences(application)

    val enabled: StateFlow<Set<Extension>> = preferences.enabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setEnabled(extension: Extension, enabled: Boolean) {
        viewModelScope.launch {
            preferences.setEnabled(extension, enabled)
        }
    }
}
