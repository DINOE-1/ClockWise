package com.dinoe.clockwise.update

/** What the update page says about the check it last made. */
enum class UpdateStatus {
    /** No check has run in this process yet. */
    IDLE,

    /** The installed build is the newest release that channel offers. */
    UP_TO_DATE,

    /** A newer release is published and the page offers to install it. */
    AVAILABLE,

    /** A check or a download is running; the page only shows that it is working. */
    CHECKING,

    /** The APK is downloading; the page shows how far it got. */
    DOWNLOADING,

    /** The check produced no answer; the page offers to try again. */
    CHECK_FAILED,

    /** The APK download failed; the page offers to retry it. */
    DOWNLOAD_FAILED,

    /** The downloaded APK failed the security check; the page offers to retry it. */
    VERIFY_FAILED,

    /** The system refused the install; the page offers the release page instead. */
    INSTALL_FAILED,

    /** A development build never checks, so it only says it is one. */
    DEV_BUILD,
    ;

    /** True when the page is reporting that something did not work. */
    val isFailure: Boolean
        get() = this == CHECK_FAILED ||
            this == DOWNLOAD_FAILED ||
            this == VERIFY_FAILED ||
            this == INSTALL_FAILED
}

/** The one action the page offers beside its status. */
enum class UpdateAction {
    CHECK,
    DOWNLOAD_INSTALL,

    /** Nothing can be tapped while the page is working. */
    NONE,

    /** The install was refused, so the release page in a browser is the only way forward. */
    OPEN_RELEASE_PAGE,
}

/** The state of the update check, as the page keeps it. */
sealed interface UpdatePhase {
    /** Nothing has been checked in this process yet. */
    data object IDLE : UpdatePhase

    /** The check finished and the installed build is current. */
    data object UP_TO_DATE : UpdatePhase

    /** The check found [version], a release newer than the installed build. */
    data class AVAILABLE(val version: String) : UpdatePhase

    /** A check is in flight. */
    data object CHECKING : UpdatePhase

    /** The APK of [version] is downloading, [percent] complete. */
    data class DOWNLOADING(val version: String, val percent: Int) : UpdatePhase

    /** The check could not reach GitHub. */
    data object CHECK_FAILED : UpdatePhase

    /** The APK of [version] could not be downloaded. */
    data class DOWNLOAD_FAILED(val version: String) : UpdatePhase

    /**
     * The downloaded APK of [version] failed package-name or signing-certificate verification and
     * was deleted before installation.
     */
    data class VERIFICATION_FAILED(val version: String) : UpdatePhase

    /**
     * The system reported the update as installed. A successful self-update restarts the app, so this
     * phase normally disappears with the old process.
     */
    data object INSTALLED : UpdatePhase

    /**
     * The system refused to install the downloaded APK of [version]. The only way forward is the
     * GitHub release page at [releasePageUrl].
     */
    data class INSTALL_REJECTED(val version: String, val releasePageUrl: String) : UpdatePhase
}

/**
 * The phase a check leaves behind, given the phase the page showed before it.
 *
 * A throttled check answered nothing and a quiet (startup) check must not turn a failed request
 * into a failure state the user never asked for, so both keep [previous]. Every other outcome
 * replaces it.
 */
fun nextPhase(previous: UpdatePhase, result: UpdateCheck, quiet: Boolean): UpdatePhase =
    when (result) {
        is UpdateCheck.Available -> UpdatePhase.AVAILABLE(result.release.version.versionName)
        UpdateCheck.UpToDate -> UpdatePhase.UP_TO_DATE
        UpdateCheck.Throttled -> previous
        UpdateCheck.Failed -> if (quiet) previous else UpdatePhase.CHECK_FAILED
    }

/**
 * What the update page shows: the status line, the version it names, the download progress, and the
 * single action the page offers.
 */
data class UpdatePageState(
    val status: UpdateStatus,
    val action: UpdateAction,
    val version: String? = null,
    val progressPercent: Int = 0,
    val releasePageUrl: String? = null,
)

/**
 * Maps the check's phase to what the page renders. A development build never checks, so
 * [isDevBuild] wins over every phase; everything else is decided by the phase alone.
 */
fun updatePageState(phase: UpdatePhase, isDevBuild: Boolean): UpdatePageState {
    if (isDevBuild) {
        return UpdatePageState(status = UpdateStatus.DEV_BUILD, action = UpdateAction.NONE)
    }
    return when (phase) {
        UpdatePhase.IDLE ->
            UpdatePageState(status = UpdateStatus.IDLE, action = UpdateAction.CHECK)

        UpdatePhase.UP_TO_DATE ->
            UpdatePageState(status = UpdateStatus.UP_TO_DATE, action = UpdateAction.CHECK)

        is UpdatePhase.AVAILABLE -> UpdatePageState(
            status = UpdateStatus.AVAILABLE,
            action = UpdateAction.DOWNLOAD_INSTALL,
            version = phase.version,
        )

        UpdatePhase.CHECKING ->
            UpdatePageState(status = UpdateStatus.CHECKING, action = UpdateAction.NONE)

        is UpdatePhase.DOWNLOADING -> UpdatePageState(
            status = UpdateStatus.DOWNLOADING,
            action = UpdateAction.NONE,
            version = phase.version,
            progressPercent = phase.percent.coerceIn(0, FULL_PROGRESS),
        )

        UpdatePhase.CHECK_FAILED ->
            UpdatePageState(status = UpdateStatus.CHECK_FAILED, action = UpdateAction.CHECK)

        is UpdatePhase.DOWNLOAD_FAILED -> UpdatePageState(
            status = UpdateStatus.DOWNLOAD_FAILED,
            action = UpdateAction.DOWNLOAD_INSTALL,
            version = phase.version,
        )

        is UpdatePhase.VERIFICATION_FAILED -> UpdatePageState(
            status = UpdateStatus.VERIFY_FAILED,
            action = UpdateAction.DOWNLOAD_INSTALL,
            version = phase.version,
        )

        UpdatePhase.INSTALLED ->
            UpdatePageState(status = UpdateStatus.UP_TO_DATE, action = UpdateAction.CHECK)

        is UpdatePhase.INSTALL_REJECTED -> UpdatePageState(
            status = UpdateStatus.INSTALL_FAILED,
            action = UpdateAction.OPEN_RELEASE_PAGE,
            version = phase.version,
            releasePageUrl = phase.releasePageUrl,
        )
    }
}

private const val FULL_PROGRESS = 100

/**
 * Whether the startup banner may announce [availableVersion].
 *
 * A version is announced once: dismissing or opening the banner records it as
 * [lastNotifiedVersion], and nothing is announced while no update is available.
 */
fun isUpdateBannerVisible(
    lastNotifiedVersion: String?,
    availableVersion: String?,
): Boolean = availableVersion != null && availableVersion != lastNotifiedVersion

/**
 * The version the banner has to announce after a check, given the one it had to announce before it.
 *
 * This is kept apart from [UpdatePhase] on purpose: a re-check runs through [UpdatePhase.CHECKING],
 * and a banner read off the phase would be withdrawn and shown again around every check. Only a
 * completed check that found nothing newer forgets the version, because a throttled or failed check
 * answered nothing and what the banner says still stands.
 */
fun nextAvailableVersion(previous: String?, result: UpdateCheck): String? = when (result) {
    is UpdateCheck.Available -> result.release.version.versionName
    UpdateCheck.UpToDate -> null
    UpdateCheck.Throttled, UpdateCheck.Failed -> previous
}
