package com.dinoe.clockwise.update

import org.junit.Assert.assertEquals
import org.junit.Test

class NextPhaseTest {
    @Test
    fun anAvailableResultBecomesTheAvailablePhase() {
        val phase = nextPhase(
            previous = UpdatePhase.IDLE,
            result = availableCheck(versionName = "1.3.0"),
            quiet = false,
        )

        assertEquals(UpdatePhase.AVAILABLE(version = "1.3.0"), phase)
    }

    @Test
    fun anUpToDateResultBecomesTheUpToDatePhase() {
        val phase = nextPhase(
            previous = UpdatePhase.IDLE,
            result = UpdateCheck.UpToDate,
            quiet = false,
        )

        assertEquals(UpdatePhase.UP_TO_DATE, phase)
    }

    @Test
    fun aThrottledResultKeepsWhatThePageAlreadyShowed() {
        val phase = nextPhase(
            previous = UpdatePhase.AVAILABLE(version = "1.3.0"),
            result = UpdateCheck.Throttled,
            quiet = true,
        )

        assertEquals(UpdatePhase.AVAILABLE(version = "1.3.0"), phase)
    }

    @Test
    fun aFailedQuietCheckKeepsWhatThePageAlreadyShowed() {
        val phase = nextPhase(
            previous = UpdatePhase.IDLE,
            result = UpdateCheck.Failed,
            quiet = true,
        )

        assertEquals(UpdatePhase.IDLE, phase)
    }

    @Test
    fun aFailedCheckTheUserAskedForBecomesTheFailurePhase() {
        val phase = nextPhase(
            previous = UpdatePhase.IDLE,
            result = UpdateCheck.Failed,
            quiet = false,
        )

        assertEquals(UpdatePhase.CHECK_FAILED, phase)
    }

    private fun availableCheck(versionName: String) = UpdateCheck.Available(
        GitHubRelease(
            tag = "v$versionName",
            version = AppVersion.parse("v$versionName")!!,
            isPrerelease = false,
            asset = ReleaseAsset(
                name = "Clockwise-v$versionName.apk",
                downloadUrl = "https://download.example/Clockwise-v$versionName.apk",
                size = 1L,
            ),
        ),
    )
}
