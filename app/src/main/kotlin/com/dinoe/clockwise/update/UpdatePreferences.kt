package com.dinoe.clockwise.update

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * Progress of the update check across app starts. The repository depends on this interface so its
 * tests stay on the JVM; [UpdatesDataStore] is the Android adapter.
 */
interface UpdateStateStore {
    /** Epoch milliseconds of the last successful check, or null before the first one. */
    suspend fun lastCheckMillis(): Long?

    suspend fun setLastCheckMillis(millis: Long)

    /** ETag of the last releases payload, or null when no conditional request can be made. */
    suspend fun etag(): String?

    /** Stores [etag], or clears the stored one when [etag] is null. */
    suspend fun setEtag(etag: String?)

    /** Whether the app checks for updates on its own at startup. */
    suspend fun autoCheck(): Boolean = true

    suspend fun setAutoCheck(enabled: Boolean) = Unit

    /** Whether prerelease builds may be offered as an update. */
    suspend fun includeBeta(): Boolean = false

    suspend fun setIncludeBeta(enabled: Boolean) = Unit

    /** The version the banner already told the user about, or null when it never did. */
    suspend fun lastNotifiedVersion(): String? = null

    suspend fun setLastNotifiedVersion(version: String?) = Unit
}

private val Context.updatesDataStore by preferencesDataStore(name = "updates")

private val LAST_CHECK_MILLIS = longPreferencesKey("last_check_millis")
private val ETAG = stringPreferencesKey("etag")
private val AUTO_CHECK = booleanPreferencesKey("auto_check")
private val INCLUDE_BETA = booleanPreferencesKey("include_beta")
private val LAST_NOTIFIED_VERSION = stringPreferencesKey("last_notified_version")

class UpdatesDataStore(private val context: Context) : UpdateStateStore {
    override suspend fun lastCheckMillis(): Long? =
        read { preferences -> preferences[LAST_CHECK_MILLIS] }

    override suspend fun setLastCheckMillis(millis: Long) {
        context.updatesDataStore.edit { preferences -> preferences[LAST_CHECK_MILLIS] = millis }
    }

    override suspend fun etag(): String? = read { preferences -> preferences[ETAG] }

    override suspend fun setEtag(etag: String?) {
        context.updatesDataStore.edit { preferences ->
            if (etag == null) {
                preferences.remove(ETAG)
            } else {
                preferences[ETAG] = etag
            }
        }
    }

    override suspend fun autoCheck(): Boolean =
        read { preferences -> preferences[AUTO_CHECK] } ?: true

    override suspend fun setAutoCheck(enabled: Boolean) {
        context.updatesDataStore.edit { preferences -> preferences[AUTO_CHECK] = enabled }
    }

    override suspend fun includeBeta(): Boolean =
        read { preferences -> preferences[INCLUDE_BETA] } ?: false

    override suspend fun setIncludeBeta(enabled: Boolean) {
        context.updatesDataStore.edit { preferences -> preferences[INCLUDE_BETA] = enabled }
    }

    override suspend fun lastNotifiedVersion(): String? =
        read { preferences -> preferences[LAST_NOTIFIED_VERSION] }

    override suspend fun setLastNotifiedVersion(version: String?) {
        context.updatesDataStore.edit { preferences ->
            if (version == null) {
                preferences.remove(LAST_NOTIFIED_VERSION)
            } else {
                preferences[LAST_NOTIFIED_VERSION] = version
            }
        }
    }

    /** An unreadable file degrades to "nothing stored" instead of failing the check. */
    private suspend fun <T> read(block: (Preferences) -> T): T? = try {
        block(context.updatesDataStore.data.first())
    } catch (e: IOException) {
        null
    }
}
