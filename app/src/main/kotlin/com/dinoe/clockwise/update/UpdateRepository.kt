package com.dinoe.clockwise.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Outcome of one update check. */
sealed interface UpdateCheck {
    /** The installed version is current. */
    data object UpToDate : UpdateCheck

    /** A newer release is published. */
    data class Available(val release: GitHubRelease) : UpdateCheck

    /** The automatic 24h throttle suppressed the request. */
    data object Throttled : UpdateCheck

    /** The check produced no answer; the caller decides whether to tell the user. */
    data object Failed : UpdateCheck
}

/**
 * Fetches the GitHub releases of this repository and decides whether a newer build is published.
 *
 * Trust boundary: the release list (tags, asset URL, declared asset size) is trusted to come from
 * GitHub over HTTPS; GitHub releases publish no separate checksum, and this layer never sees the
 * APK bytes. The binary is later size-checked by [UpdateDownloader] and pinned to the installed app
 * by [ApkVerifier], then enforced again by Android's PackageInstaller.
 *
 * GitHub requires a User-Agent and serves a stable ETag, so repeated checks revalidate with
 * If-None-Match instead of re-downloading the list. Nothing here touches Android beyond the
 * [OkHttpClient] and [UpdateStateStore] it is given, so the whole decision is testable on the JVM.
 *
 * [check] answers every way it can go wrong with [UpdateCheck.Failed]: the caller runs it in a
 * `viewModelScope` that has no exception handler, so anything thrown out of here would crash the
 * process instead of leaving the page on its failure state.
 */
class UpdateRepository(
    private val client: OkHttpClient,
    baseUrl: String,
    private val store: UpdateStateStore,
) {
    private val releasesUrl = baseUrl.trimEnd('/') + RELEASES_PATH

    /**
     * @param installed the running build; only a greater remote versionCode is offered.
     * @param includeBeta whether prerelease builds may be offered.
     * @param throttle whether a check within the last 24h is answered with [UpdateCheck.Throttled].
     * @param nowMillis the current time, injected so the throttle is deterministic in tests.
     */
    suspend fun check(
        installed: AppVersion,
        includeBeta: Boolean = false,
        throttle: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
    ): UpdateCheck {
        val lastCheck = store.lastCheckMillis()
        if (throttle && lastCheck != null && nowMillis - lastCheck < CHECK_INTERVAL_MILLIS) {
            return UpdateCheck.Throttled
        }
        val storedEtag = store.etag()
        val response = try {
            fetch(
                Request.Builder()
                    .url(releasesUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", USER_AGENT)
                    .apply { if (storedEtag != null) header("If-None-Match", storedEtag) }
                    .get()
                    .build(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not only IOException: OkHttp also refuses to run a call on a shut-down client.
            return UpdateCheck.Failed
        }
        if (response.code == NOT_MODIFIED) {
            if (!record(nowMillis = nowMillis, etag = null)) return UpdateCheck.Failed
            return UpdateCheck.UpToDate
        }
        if (response.code != OK) {
            return UpdateCheck.Failed
        }
        val releases = try {
            parseReleases(response.body)
        } catch (e: IllegalArgumentException) {
            return UpdateCheck.Failed
        }
        if (!record(nowMillis = nowMillis, etag = response.etag)) return UpdateCheck.Failed
        val release = selectUpdate(releases, installed.versionCode, includeBeta)
            ?: return UpdateCheck.UpToDate
        return UpdateCheck.Available(release)
    }

    /**
     * Records what the check learned, and reports false when the store refused the write. A store
     * that cannot write (a full disk, an unreadable file) is a failed check, not a crashed one.
     */
    private suspend fun record(nowMillis: Long, etag: String?): Boolean = try {
        if (etag != null) store.setEtag(etag)
        store.setLastCheckMillis(nowMillis)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private suspend fun fetch(request: Request): HttpResponse = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            HttpResponse(
                code = response.code,
                etag = response.header("ETag"),
                body = response.body.string(),
            )
        }
    }

    private data class HttpResponse(val code: Int, val etag: String?, val body: String)

    private companion object {
        const val RELEASES_PATH = "/repos/DINOE-1/ClockWise/releases?per_page=20"
        const val USER_AGENT = "ClockWise-Android"
        const val OK = 200
        const val NOT_MODIFIED = 304
        const val CHECK_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
    }
}
