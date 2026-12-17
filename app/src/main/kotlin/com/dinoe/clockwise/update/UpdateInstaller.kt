package com.dinoe.clockwise.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Outcome of handing a downloaded APK to the system installer. */
enum class InstallResult {
    /** The system reports that the update is installed. */
    INSTALLED,

    /** The system refused the install, or the session could not even be committed. */
    REJECTED,
}

/**
 * Hands a downloaded APK to the Android package installer, and opens the release page when the
 * install cannot happen.
 *
 * Trust boundary: this installer assumes the caller already verified the APK's package name and
 * signing certificate against the installed app ([ApkVerifier]) and does not repeat that check. It
 * relies on Android's PackageInstaller, which independently rejects any APK signed with a different
 * key than the installed app. No checksum is checked here because GitHub releases publish none; the
 * caller must not reach [install] without [ApkVerificationResult.Verified].
 *
 * This is a thin adapter over package-manager APIs and therefore device-only: no session, broadcast
 * or permission state behaves the same on the JVM, so it is deliberately not unit-tested. Every
 * decision (which release to install, asking for the unknown-sources permission, what to show after
 * a rejection) belongs to the caller.
 */
object UpdateInstaller {
    /** True when the user has allowed this app to install packages, i.e. "install unknown apps". */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Installs [apk] through a full-install session and reports the outcome to [onFinished].
     *
     * The session streams the file with [PackageInstaller.Session.openWrite] instead of passing a
     * path, so the APK needs no shared storage and no file-provider permissions. Streaming happens
     * on [Dispatchers.IO] because copying an APK takes long enough to jank, and risk an ANR, on the
     * main thread. The system then answers asynchronously through [UpdateInstallReceiver], on the
     * main thread; a session that cannot start is reported from the IO dispatcher instead.
     * The caller must hold the "install unknown apps" permission, which [canInstall] reports.
     *
     * A failure always leaves nothing behind: the session is abandoned and the caller hears
     * [InstallResult.REJECTED], including for the exceptions the package installer throws rather
     * than returns, which would otherwise crash the caller. Only cancellation is rethrown, since a
     * cancelled install has no outcome left to report.
     */
    suspend fun install(context: Context, apk: File, onFinished: (InstallResult) -> Unit) {
        withContext(Dispatchers.IO) {
            val installer = context.packageManager.packageInstaller
            val sessionId = try {
                installer.createSession(
                    PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFinished(InstallResult.REJECTED)
                return@withContext
            }
            try {
                installer.openSession(sessionId).use { session ->
                    session.openWrite(SESSION_NAME, 0, apk.length()).use { output ->
                        apk.inputStream().use { input -> input.copyTo(output) }
                        session.fsync(output)
                    }
                    PendingInstall.register(onFinished)
                    session.commit(statusIntentSender(context, sessionId))
                }
            } catch (e: CancellationException) {
                abandon(installer, sessionId)
                throw e
            } catch (e: Exception) {
                abandon(installer, sessionId)
                onFinished(InstallResult.REJECTED)
            }
        }
    }

    /** Drops a session that will not commit, and its pending callback, so neither outlives it. */
    private fun abandon(installer: PackageInstaller, sessionId: Int) {
        PendingInstall.clear()
        runCatching { installer.abandonSession(sessionId) }
    }

    /** Opens [url] in a browser: the fallback when the system refuses the install. */
    fun openReleasePage(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun statusIntentSender(context: Context, sessionId: Int): IntentSender {
        val statusIntent = Intent(context, UpdateInstallReceiver::class.java)
        // Android 12+ requires an explicit mutability flag on every PendingIntent. The system fills
        // the install status into the delivered intent, so this one must be mutable; an immutable
        // PendingIntent would swallow EXTRA_STATUS and leave the caller waiting forever. Below
        // Android 12 there is no flag and pending intents are mutable by default.
        val mutableFlag =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            sessionId,
            statusIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag,
        ).intentSender
    }

    private const val SESSION_NAME = "ClockWise-update"
}

/**
 * Bridges the install status broadcast back to the caller of [UpdateInstaller.install].
 *
 * A manifest-declared [UpdateInstallReceiver] is instantiated by the system, so it cannot receive
 * the caller's lambda directly and the outcome has to travel through process state. Only one
 * install runs at a time (there is one app to update), so a single pending callback is enough.
 */
internal object PendingInstall {
    private var callback: ((InstallResult) -> Unit)? = null

    @Synchronized
    fun register(callback: (InstallResult) -> Unit) {
        this.callback = callback
    }

    @Synchronized
    fun clear() {
        callback = null
    }

    /** Delivers [result] to the waiting caller exactly once. */
    @Synchronized
    fun deliver(result: InstallResult) {
        val pending = callback
        callback = null
        pending?.invoke(result)
    }
}
