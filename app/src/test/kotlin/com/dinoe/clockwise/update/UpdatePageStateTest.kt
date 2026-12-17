package com.dinoe.clockwise.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatePageStateTest {
    @Test
    fun aPageThatHasNotCheckedYetOffersTheCheckAction() {
        val state = updatePageState(phase = UpdatePhase.IDLE, isDevBuild = false)

        assertEquals(UpdateStatus.IDLE, state.status)
        assertEquals(UpdateAction.CHECK, state.action)
    }

    @Test
    fun aCurrentInstallationSaysItIsUpToDate() {
        val state = updatePageState(phase = UpdatePhase.UP_TO_DATE, isDevBuild = false)

        assertEquals(UpdateStatus.UP_TO_DATE, state.status)
        assertEquals(UpdateAction.CHECK, state.action)
    }

    @Test
    fun anAvailableUpdateNamesItsVersionAndOffersToInstallIt() {
        val state = updatePageState(
            phase = UpdatePhase.AVAILABLE(version = "1.3.0"),
            isDevBuild = false,
        )

        assertEquals(UpdateStatus.AVAILABLE, state.status)
        assertEquals("1.3.0", state.version)
        assertEquals(UpdateAction.DOWNLOAD_INSTALL, state.action)
    }

    @Test
    fun aRunningCheckWithdrawsEveryAction() {
        val state = updatePageState(phase = UpdatePhase.CHECKING, isDevBuild = false)

        assertEquals(UpdateStatus.CHECKING, state.status)
        assertEquals(UpdateAction.NONE, state.action)
    }

    @Test
    fun aDownloadInFlightShowsItsPercentage() {
        val state = updatePageState(
            phase = UpdatePhase.DOWNLOADING(version = "1.3.0", percent = 42),
            isDevBuild = false,
        )

        assertEquals(UpdateStatus.DOWNLOADING, state.status)
        assertEquals("1.3.0", state.version)
        assertEquals(42, state.progressPercent)
        assertEquals(UpdateAction.NONE, state.action)
    }

    @Test
    fun aFailedCheckOffersTheCheckAgain() {
        val state = updatePageState(phase = UpdatePhase.CHECK_FAILED, isDevBuild = false)

        assertEquals(UpdateStatus.CHECK_FAILED, state.status)
        assertEquals(UpdateAction.CHECK, state.action)
    }

    @Test
    fun aFailedDownloadOffersToRetryTheSameVersion() {
        val state = updatePageState(
            phase = UpdatePhase.DOWNLOAD_FAILED(version = "1.3.0"),
            isDevBuild = false,
        )

        assertEquals(UpdateStatus.DOWNLOAD_FAILED, state.status)
        assertEquals("1.3.0", state.version)
        assertEquals(UpdateAction.DOWNLOAD_INSTALL, state.action)
    }

    @Test
    fun aFailedVerificationOffersToRetryTheSameVersion() {
        val state = updatePageState(
            phase = UpdatePhase.VERIFICATION_FAILED(version = "1.3.0"),
            isDevBuild = false,
        )

        assertEquals(UpdateStatus.VERIFY_FAILED, state.status)
        assertEquals("1.3.0", state.version)
        assertEquals(UpdateAction.DOWNLOAD_INSTALL, state.action)
    }

    @Test
    fun aRejectedInstallOffersTheReleasePageInstead() {
        val state = updatePageState(
            phase = UpdatePhase.INSTALL_REJECTED(
                version = "1.3.0",
                releasePageUrl = "https://github.com/DINOE-1/ClockWise/releases/tag/v1.3.0",
            ),
            isDevBuild = false,
        )

        assertEquals(UpdateStatus.INSTALL_FAILED, state.status)
        assertEquals("1.3.0", state.version)
        assertEquals(UpdateAction.OPEN_RELEASE_PAGE, state.action)
        assertEquals(
            "https://github.com/DINOE-1/ClockWise/releases/tag/v1.3.0",
            state.releasePageUrl,
        )
    }

    @Test
    fun aFinishedInstallSettlesOnTheUpToDateState() {
        val state = updatePageState(phase = UpdatePhase.INSTALLED, isDevBuild = false)

        assertEquals(UpdateStatus.UP_TO_DATE, state.status)
        assertEquals(UpdateAction.CHECK, state.action)
    }

    @Test
    fun aDebugBuildNeverChecksWhateverThePhaseIs() {
        val idle = updatePageState(phase = UpdatePhase.IDLE, isDevBuild = true)
        val available = updatePageState(
            phase = UpdatePhase.AVAILABLE(version = "1.3.0"),
            isDevBuild = true,
        )

        assertEquals(UpdateStatus.DEV_BUILD, idle.status)
        assertEquals(UpdateAction.NONE, idle.action)
        assertEquals(UpdateStatus.DEV_BUILD, available.status)
        assertNull(available.version)
        assertEquals(UpdateAction.NONE, available.action)
    }
}
