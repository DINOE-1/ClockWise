package com.dinoe.clockwise.ui

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * An optional capability the user turns on from Settings → Extensions. Nothing consumes these flags
 * yet: the page records the choice so the work that follows has somewhere to read it from.
 */
enum class Extension {
    CLOUD_SYNC,
    DEVICE_SUPPORT,
}

private val Context.extensionsDataStore by preferencesDataStore(name = "extensions")

/**
 * One boolean per extension. [enabled] aggregates them so the screen collects the whole set once
 * instead of holding a flow per row, and a feature only has to ask whether its own member is in it.
 */
class ExtensionsPreferences(private val context: Context) {
    val enabled: Flow<Set<Extension>> = context.extensionsDataStore.data.map { preferences ->
        Extension.entries.filterTo(mutableSetOf()) { extension ->
            preferences[enabledKey(extension)] == true
        }
    }

    suspend fun setEnabled(extension: Extension, enabled: Boolean) {
        context.extensionsDataStore.edit { preferences ->
            preferences[enabledKey(extension)] = enabled
        }
    }

    private fun enabledKey(extension: Extension) =
        booleanPreferencesKey("enabled_${extension.name.lowercase()}")
}
