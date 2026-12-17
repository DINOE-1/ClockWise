package com.dinoe.clockwise.ui.navigation

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigatorTest {
    private val acceptsEverything = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    @Test
    fun initialStateIsCalendarWithNoOverlays() {
        val state = NavigationState()

        assertEquals(MainTab.CALENDAR, state.selectedTab)
        assertNull(state.settingsPage)
        assertNull(state.eventEditor)
        assertFalse(state.canHandleBack)
        assertNull(state.pop())
    }

    @Test
    fun selectTabSwitchesTabAndClearsSettingsPageAndEditor() {
        val state = NavigationState(
            selectedTab = MainTab.CALENDAR,
            settingsPage = SettingsPage.Update,
            eventEditor = EventEditorTarget.Edit(7L),
        )

        val next = state.selectTab(MainTab.TAGS)

        assertEquals(MainTab.TAGS, next.selectedTab)
        assertNull(next.settingsPage)
        assertNull(next.eventEditor)
        assertFalse(next.canHandleBack)
    }

    @Test
    fun openAiSettingsForcesSettingsTabAndAiSubpage() {
        val next = NavigationState(selectedTab = MainTab.CALENDAR).openAiSettings()

        assertEquals(MainTab.SETTINGS, next.selectedTab)
        assertEquals(SettingsPage.AiSettings, next.settingsPage)
        assertTrue(next.canHandleBack)
    }

    @Test
    fun openUpdatePageForcesSettingsTabAndUpdateSubpage() {
        val next = NavigationState(selectedTab = MainTab.ALARM).openUpdatePage()

        assertEquals(MainTab.SETTINGS, next.selectedTab)
        assertEquals(SettingsPage.Update, next.settingsPage)
        assertTrue(next.canHandleBack)
    }

    @Test
    fun closeSettingsPageReturnsToSettingsRoot() {
        val next = NavigationState(selectedTab = MainTab.SETTINGS, settingsPage = SettingsPage.AiSettings)
            .closeSettingsPage()

        assertEquals(MainTab.SETTINGS, next.selectedTab)
        assertNull(next.settingsPage)
        assertFalse(next.canHandleBack)
    }

    @Test
    fun openNewEventForcesCalendarAndCarriesDraftTimes() {
        val next = NavigationState(selectedTab = MainTab.AI, settingsPage = SettingsPage.Update)
            .openNewEvent(initialStartSeconds = 3600, initialEndSeconds = 7200)

        assertEquals(MainTab.CALENDAR, next.selectedTab)
        assertEquals(EventEditorTarget.New(3600, 7200), next.eventEditor)
        assertTrue(next.canHandleBack)
    }

    @Test
    fun openNewEventWithoutTimesUsesDefaultNewTarget() {
        val next = NavigationState(selectedTab = MainTab.TAGS).openNewEvent()

        assertEquals(MainTab.CALENDAR, next.selectedTab)
        assertEquals(EventEditorTarget.New(), next.eventEditor)
    }

    @Test
    fun openEventEditorForcesCalendarAndTargetsEvent() {
        val next = NavigationState(selectedTab = MainTab.SETTINGS).openEventEditor(42L)

        assertEquals(MainTab.CALENDAR, next.selectedTab)
        assertEquals(EventEditorTarget.Edit(42L), next.eventEditor)
        assertTrue(next.canHandleBack)
    }

    @Test
    fun deepLinkReplacesAnExistingEditorAndLandsOnCalendar() {
        val state = NavigationState(
            selectedTab = MainTab.SETTINGS,
            eventEditor = EventEditorTarget.Edit(1L),
        )

        val next = state.openEventEditor(99L)

        assertEquals(MainTab.CALENDAR, next.selectedTab)
        assertEquals(EventEditorTarget.Edit(99L), next.eventEditor)
    }

    @Test
    fun closeEventEditorLeavesTabAndSettingsPageAlone() {
        val next = NavigationState(
            selectedTab = MainTab.SETTINGS,
            settingsPage = SettingsPage.Update,
            eventEditor = EventEditorTarget.Edit(3L),
        ).closeEventEditor()

        assertEquals(MainTab.SETTINGS, next.selectedTab)
        assertEquals(SettingsPage.Update, next.settingsPage)
        assertNull(next.eventEditor)
    }

    @Test
    fun canHandleBackIsTrueForEitherOverlay() {
        assertTrue(NavigationState(eventEditor = EventEditorTarget.New()).canHandleBack)
        assertTrue(NavigationState(settingsPage = SettingsPage.Update).canHandleBack)
        assertFalse(NavigationState().canHandleBack)
    }

    @Test
    fun popClosesEventEditorFirstThenSettingsPageThenReturnsNull() {
        val bothOpen = NavigationState(
            selectedTab = MainTab.SETTINGS,
            settingsPage = SettingsPage.AiSettings,
            eventEditor = EventEditorTarget.Edit(8L),
        )

        val afterFirstBack = bothOpen.pop()
        assertNotNull(afterFirstBack)
        assertNull(afterFirstBack!!.eventEditor)
        assertEquals(SettingsPage.AiSettings, afterFirstBack.settingsPage)

        val afterSecondBack = afterFirstBack.pop()
        assertNotNull(afterSecondBack)
        assertNull(afterSecondBack!!.settingsPage)

        assertNull(afterSecondBack.pop())
    }

    @Test
    fun popOnSettingsSubpageReturnsToSettingsRoot() {
        val next = NavigationState(
            selectedTab = MainTab.SETTINGS,
            settingsPage = SettingsPage.Update,
        ).pop()

        assertEquals(NavigationState(selectedTab = MainTab.SETTINGS), next)
    }

    @Test
    fun popOnEventEditorClosesOnlyTheEditor() {
        val next = NavigationState(
            selectedTab = MainTab.CALENDAR,
            eventEditor = EventEditorTarget.New(60, 120),
        ).pop()

        assertEquals(NavigationState(selectedTab = MainTab.CALENDAR), next)
    }

    @Test
    fun saverRoundTripsRepresentativeStates() {
        val states = listOf(
            NavigationState(
                selectedTab = MainTab.SETTINGS,
                settingsPage = SettingsPage.AiSettings,
            ),
            NavigationState(
                selectedTab = MainTab.SETTINGS,
                settingsPage = SettingsPage.Update,
                eventEditor = EventEditorTarget.New(3600, 7200),
            ),
            NavigationState(
                selectedTab = MainTab.CALENDAR,
                eventEditor = EventEditorTarget.Edit(42L),
            ),
            NavigationState(
                selectedTab = MainTab.AI,
                eventEditor = EventEditorTarget.New(),
            ),
        )

        states.forEach { state ->
            val saved = with(NavigationStateSaver) { acceptsEverything.save(state) }
            assertNotNull("Saver must encode without losing fields: $state", saved)
            assertEquals(state, NavigationStateSaver.restore(saved!!))
        }
    }
}
