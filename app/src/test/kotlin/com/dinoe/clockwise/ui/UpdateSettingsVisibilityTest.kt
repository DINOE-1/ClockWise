package com.dinoe.clockwise.ui

import com.dinoe.clockwise.update.UpdatePhase
import com.dinoe.clockwise.update.updatePageState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSettingsVisibilityTest {
    @Test
    fun aPageThatCanCheckOffersTheUpdateSettings() {
        val state = updatePageState(phase = UpdatePhase.IDLE, isDevBuild = false)

        assertTrue(updateSettingsVisible(state))
    }

    @Test
    fun aDevelopmentBuildHidesTheUpdateSettings() {
        val state = updatePageState(phase = UpdatePhase.IDLE, isDevBuild = true)

        assertFalse(updateSettingsVisible(state))
    }
}
