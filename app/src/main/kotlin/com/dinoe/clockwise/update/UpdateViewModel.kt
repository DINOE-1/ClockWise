package com.dinoe.clockwise.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dinoe.clockwise.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the update check, the download, the verification and the install for the whole process.
 *
 * Trust chain, in order:
 * 1. [UpdateRepository] reads release metadata from GitHub over HTTPS; that metadata (including the
 *    APK URL and declared size) is trusted to come from the release.
 * 2. [UpdateDownloader] fetches the asset URL over HTTPS and rejects an HTTP error or a byte count
 *    that disagrees with Content-Length / the declared asset size.
 * 3. [ApkVerifier] pins the downloaded APK's package name and signing certificate SHA-256 set to
 *    the currently installed app. Only [ApkVerificationResult.Verified] reaches the installer; any
 *    other result deletes the APK and ends in [UpdatePhase.VERIFICATION_FAILED].
 * 4. [UpdateInstaller] hands the verified file to Android's PackageInstaller, which independently
 *    enforces the signing certificate. GitHub releases publish no separate checksum, so HTTPS to
 *    GitHub plus the signature pin are the integrity check against a substituted binary.
 *
 * A process checks on its own at most once: release builds do it when the main shell first appears
 * ([checkOnStartup]), development builds never do, and the automatic check is always throttled so
 * that a restart within a day costs no request. Opening the update page alone starts nothing, which
 * is why nothing here checks in `init`.
 */
class UpdateViewModel(
    private val context: Context,
    private val store: UpdateStateStore,
    private val repository: UpdateRepository,
    private val downloader: UpdateDownloader,
    private val apkVerifier: ApkVerifier,
) : ViewModel() {

    private val _phase = MutableStateFlow<UpdatePhase>(UpdatePhase.IDLE)
    private val lastNotifiedVersion = MutableStateFlow<String?>(null)
    private val _autoCheck = MutableStateFlow(true)
    private val _includeBeta = MutableStateFlow(false)

    /** The release the page works with: its APK to download and its page to fall back to. */
    private var release: GitHubRelease? = null

    /** True between a refused install permission and the resume that follows the user's answer. */
    private var awaitingInstallPermission = false

    /** The running build, as the page prints it. */
    val currentVersion: String = BuildConfig.VERSION_NAME

    /**
     * A build outside the release order never checks; it only says so. That is a debug build, and
     * also a build whose versionName is outside the tag grammar (a local `1.2.0-dev`), because the
     * page cannot report on a check it could not compare against the published releases.
     */
    val isDevBuild: Boolean = isDevelopmentBuild(
        debuggable = BuildConfig.DEBUG,
        versionName = BuildConfig.VERSION_NAME,
    )

    /** The running build the check compares against, taken from what the build itself packaged. */
    private val installedVersion = installedAppVersion(
        versionCode = BuildConfig.VERSION_CODE,
        versionName = BuildConfig.VERSION_NAME,
    )

    val autoCheck: StateFlow<Boolean> = _autoCheck.asStateFlow()

    val includeBeta: StateFlow<Boolean> = _includeBeta.asStateFlow()

    val pageState: StateFlow<UpdatePageState> = _phase
        .map { phase -> updatePageState(phase = phase, isDevBuild = isDevBuild) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            updatePageState(phase = UpdatePhase.IDLE, isDevBuild = isDevBuild),
        )

    /** The version the last completed check found newer, or null once one found nothing newer. */
    private val availableVersion = MutableStateFlow<String?>(null)

    /**
     * The version the startup banner announces, or null while there is nothing new to announce.
     *
     * It reads [availableVersion] rather than the phase, so a check in flight neither withdraws the
     * strip nor gives the pages below it their status-bar inset back.
     */
    val bannerVersion: StateFlow<String?> = combine(
        availableVersion,
        lastNotifiedVersion,
    ) { available, notified ->
        available.takeIf {
            isUpdateBannerVisible(lastNotifiedVersion = notified, availableVersion = it)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The one read of the stored preferences. It is a job rather than a bare launch because every
     * check joins it: until it lands, what is in memory is the defaults, not the user's choices.
     */
    private val preferencesLoaded: Job = viewModelScope.launch {
        lastNotifiedVersion.value = store.lastNotifiedVersion()
        _autoCheck.value = store.autoCheck()
        _includeBeta.value = store.includeBeta()
    }

    /**
     * The automatic check of a release build, run once per process. Development builds and installs
     * with the automatic check turned off skip it entirely.
     */
    fun checkOnStartup() {
        if (isDevBuild) return
        if (!startupCheckRequested.compareAndSet(false, true)) return
        viewModelScope.launch {
            // The gate reads the stored choice, so the load is joined here as well as in [check].
            preferencesLoaded.join()
            if (!_autoCheck.value) return@launch
            check(throttle = true, quiet = true)
        }
    }

    /** The check the user asked for: never throttled, so it always reaches GitHub. */
    fun checkNow() {
        viewModelScope.launch { check(throttle = false, quiet = false) }
    }

    fun setAutoCheck(enabled: Boolean) {
        _autoCheck.value = enabled
        viewModelScope.launch { store.setAutoCheck(enabled) }
    }

    fun setIncludeBeta(enabled: Boolean) {
        _includeBeta.value = enabled
        viewModelScope.launch { store.setIncludeBeta(enabled) }
    }

    /**
     * Downloads the available release, verifies it and hands it to the system installer.
     *
     * The trust chain is enforced here: after the download completes, [apkVerifier] runs off the
     * main thread and must return [ApkVerificationResult.Verified] before [UpdateInstaller.install]
     * can be called. A failed check, or any exception while checking, deletes the downloaded APK and
     * moves to [UpdatePhase.VERIFICATION_FAILED], which the page shows as a retryable failure.
     *
     * Without the "install unknown apps" permission the system installer would refuse the APK, so
     * this opens that one system setting and stops: the answer arrives with the next [onResumed],
     * which continues the same tap without the user tapping again.
     *
     * The outcome reaches this call through [PendingInstall], which is in-memory only: a status
     * delivered to a fresh process is dropped. That is intended, since a successful self-update
     * restarts the process, so [UpdatePhase.INSTALLED] is the last thing an old process shows.
     */
    fun downloadAndInstall() {
        val release = release ?: return
        if (!UpdateInstaller.canInstall(context)) {
            openUnknownSourcesSettings()
            return
        }
        _phase.value = UpdatePhase.DOWNLOADING(release.version.versionName, percent = 0)
        viewModelScope.launch {
            val apk = downloader.download(
                asset = release.asset,
                destDir = File(context.cacheDir, DOWNLOAD_DIRECTORY),
                onProgress = { percent ->
                    _phase.value = UpdatePhase.DOWNLOADING(release.version.versionName, percent)
                },
            ).getOrElse {
                _phase.value = UpdatePhase.DOWNLOAD_FAILED(release.version.versionName)
                return@launch
            }
            val verification = try {
                withContext(Dispatchers.IO) { apkVerifier.verify(apk) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (verification !is ApkVerificationResult.Verified) {
                apk.delete()
                _phase.value = UpdatePhase.VERIFICATION_FAILED(release.version.versionName)
                return@launch
            }
            // Suspending: the session body streams the APK off the main thread, and the outcome
            // still arrives through the receiver this call registers before it returns.
            UpdateInstaller.install(context, apk) { result ->
                _phase.value = when (result) {
                    InstallResult.INSTALLED -> UpdatePhase.INSTALLED
                    InstallResult.REJECTED -> UpdatePhase.INSTALL_REJECTED(
                        version = release.version.versionName,
                        releasePageUrl = release.pageUrl,
                    )
                }
            }
        }
    }

    /** Continues an install that waited for the user to allow it, once the app is back on screen. */
    fun onResumed() {
        if (!awaitingInstallPermission) return
        if (!UpdateInstaller.canInstall(context)) return
        awaitingInstallPermission = false
        downloadAndInstall()
    }

    /** Opens the GitHub page of the release: the fallback when the system refuses the install. */
    fun openReleasePage() {
        val url = pageState.value.releasePageUrl ?: release?.pageUrl ?: return
        UpdateInstaller.openReleasePage(context, url)
    }

    /** Records that the banner was seen, so this version is announced once and never again. */
    fun markBannerSeen() {
        val version = bannerVersion.value ?: return
        lastNotifiedVersion.value = version
        viewModelScope.launch { store.setLastNotifiedVersion(version) }
    }

    private fun openUnknownSourcesSettings() {
        awaitingInstallPermission = true
        val settings = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(settings)
    }

    private suspend fun check(throttle: Boolean, quiet: Boolean) {
        // Every check joins the load of the stored choices, not only the startup one: a tap in the
        // first milliseconds of the process would otherwise read the defaults for includeBeta, and
        // for the automatic check it would also read the default autoCheck.
        preferencesLoaded.join()
        val previous = _phase.value
        _phase.value = UpdatePhase.CHECKING
        // The in-memory beta choice is the one the user just made; re-reading it from DataStore
        // could answer with the value the write has not replaced yet.
        val result = repository.check(
            installed = installedVersion,
            includeBeta = _includeBeta.value,
            throttle = throttle,
        )
        // The release the page works with follows the phase: a phase that kept the previous answer
        // (throttled, or a failure the user did not ask for) keeps that answer's release too.
        when (result) {
            is UpdateCheck.Available -> release = result.release
            UpdateCheck.UpToDate -> release = null
            UpdateCheck.Throttled, UpdateCheck.Failed -> Unit
        }
        // The banner keeps its version across the check the same way: only a completed check that
        // found nothing newer clears it.
        availableVersion.value = nextAvailableVersion(
            previous = availableVersion.value,
            result = result,
        )
        _phase.value = nextPhase(previous = previous, result = result, quiet = quiet)
    }

    private companion object {
        const val DOWNLOAD_DIRECTORY = "updates"

        /** The process-wide latch behind [checkOnStartup]; a restart is a new process. */
        val startupCheckRequested = AtomicBoolean(false)
    }
}
