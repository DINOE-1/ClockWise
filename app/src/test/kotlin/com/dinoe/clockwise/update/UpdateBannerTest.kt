package com.dinoe.clockwise.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateBannerTest {
    @Test
    fun anAvailableVersionIsAnnouncedForTheFirstTime() {
        val visible = isUpdateBannerVisible(
            lastNotifiedVersion = null,
            availableVersion = "1.3.0",
        )

        assertTrue(visible)
    }

    @Test
    fun anAlreadyAnnouncedVersionIsNotAnnouncedAgain() {
        val visible = isUpdateBannerVisible(
            lastNotifiedVersion = "1.3.0",
            availableVersion = "1.3.0",
        )

        assertFalse(visible)
    }

    @Test
    fun aNewerVersionIsAnnouncedEvenAfterAnotherWas() {
        val visible = isUpdateBannerVisible(
            lastNotifiedVersion = "1.3.0",
            availableVersion = "1.4.0",
        )

        assertTrue(visible)
    }

    @Test
    fun nothingIsAnnouncedWithoutAnAvailableVersion() {
        val visible = isUpdateBannerVisible(
            lastNotifiedVersion = null,
            availableVersion = null,
        )

        assertFalse(visible)
    }

    @Test
    fun anAvailableResultIsRememberedForTheBanner() {
        val remembered = nextAvailableVersion(
            previous = null,
            result = availableCheck(versionName = "1.3.0"),
        )

        assertEquals("1.3.0", remembered)
    }

    @Test
    fun aCheckThatFindsNothingNewerForgetsTheBannerVersion() {
        val remembered = nextAvailableVersion(
            previous = "1.3.0",
            result = UpdateCheck.UpToDate,
        )

        assertNull(remembered)
    }

    @Test
    fun aThrottledCheckKeepsTheRememberedVersion() {
        val remembered = nextAvailableVersion(
            previous = "1.3.0",
            result = UpdateCheck.Throttled,
        )

        assertEquals("1.3.0", remembered)
    }

    @Test
    fun aFailedCheckKeepsTheRememberedVersion() {
        val remembered = nextAvailableVersion(
            previous = "1.3.0",
            result = UpdateCheck.Failed,
        )

        assertEquals("1.3.0", remembered)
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
