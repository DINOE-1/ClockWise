package com.dinoe.clockwise.ui.navigation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * The five tabs, in bar order.
 */
enum class MainTab(val order: Int) {
    CALENDAR(0),
    ALARM(1),
    AI(2),
    TAGS(3),
    SETTINGS(4),
}

/**
 * A subpage of the Settings tab. Subpages belong to their tab: switching tabs clears the
 * subpage so returning to Settings always lands on its root.
 */
sealed interface SettingsPage {
    data object AiSettings : SettingsPage
    data object Update : SettingsPage
}

/**
 * Which event the editor overlay shows. [New] carries the draft times the Calendar screen chose
 * for the create button; [Edit] names the event to load, including when a deep link opens it.
 */
sealed interface EventEditorTarget {
    data class New(
        val initialStartSeconds: Int? = null,
        val initialEndSeconds: Int? = null,
    ) : EventEditorTarget

    data class Edit(val eventId: Long) : EventEditorTarget
}

/**
 * The shell's whole navigation state: the selected tab plus the overlays owned by it.
 *
 * Every transition is a pure member function returning a new state; nothing is mutated here.
 *
 * Contract:
 * - [selectTab] switches tabs and clears [settingsPage] and [eventEditor], because a subpage or
 *   an editor belongs to the tab it was opened from.
 * - Deep links and cross-tab requests ([openEventEditor], [openNewEvent], [openAiSettings],
 *   [openUpdatePage]) force the owning tab first, so the overlay always opens over the right page.
 * - [pop] is the hardware-back stack: an open event editor closes first, then a settings subpage.
 *   When neither is open it returns null, meaning the system handles back (which leaves the
 *   current tab or exits the app). [canHandleBack] reports whether [pop] has work to do.
 */
data class NavigationState(
    val selectedTab: MainTab = MainTab.CALENDAR,
    val settingsPage: SettingsPage? = null,
    val eventEditor: EventEditorTarget? = null,
) {
    /** True when back should close an overlay before the system handles it. */
    val canHandleBack: Boolean
        get() = eventEditor != null || settingsPage != null

    /** Switches tab; subpages and editors belong to their tab and are cleared. */
    fun selectTab(tab: MainTab): NavigationState =
        copy(selectedTab = tab, settingsPage = null, eventEditor = null)

    /** Opens the AI settings subpage on the Settings tab. */
    fun openAiSettings(): NavigationState =
        copy(selectedTab = MainTab.SETTINGS, settingsPage = SettingsPage.AiSettings)

    /** Opens the update page subpage on the Settings tab. */
    fun openUpdatePage(): NavigationState =
        copy(selectedTab = MainTab.SETTINGS, settingsPage = SettingsPage.Update)

    /** Returns from a Settings subpage to the Settings root. */
    fun closeSettingsPage(): NavigationState = copy(settingsPage = null)

    /** Opens the create-event editor on the Calendar tab with optional draft times. */
    fun openNewEvent(
        initialStartSeconds: Int? = null,
        initialEndSeconds: Int? = null,
    ): NavigationState = copy(
        selectedTab = MainTab.CALENDAR,
        eventEditor = EventEditorTarget.New(initialStartSeconds, initialEndSeconds),
    )

    /** Opens the edit-event editor for [eventId] on the Calendar tab; also used by deep links. */
    fun openEventEditor(eventId: Long): NavigationState =
        copy(selectedTab = MainTab.CALENDAR, eventEditor = EventEditorTarget.Edit(eventId))

    /** Closes the event editor without touching the rest of the state. */
    fun closeEventEditor(): NavigationState = copy(eventEditor = null)

    /**
     * Consumes one back press. The event editor closes first, then a settings subpage; if neither
     * is open this returns null so the system can handle back (previous tab / exit).
     */
    fun pop(): NavigationState? = when {
        eventEditor != null -> copy(eventEditor = null)
        settingsPage != null -> copy(settingsPage = null)
        else -> null
    }
}

/**
 * Saves the shell's navigation state across process recreation. The selected tab, the settings
 * subpage and the event editor target are encoded as plain saveable values, so the overlays and
 * back order survive the process being rebuilt.
 */
internal val NavigationStateSaver: Saver<NavigationState, Any> = listSaver(
    save = { state ->
        val settingsKey = when (state.settingsPage) {
            null -> "none"
            SettingsPage.AiSettings -> "ai"
            SettingsPage.Update -> "update"
        }
        val (editorKey, editorFirst, editorSecond) = when (val target = state.eventEditor) {
            null -> Triple("none", 0L, 0L)
            is EventEditorTarget.New -> Triple(
                "new",
                (target.initialStartSeconds ?: -1).toLong(),
                (target.initialEndSeconds ?: -1).toLong(),
            )
            is EventEditorTarget.Edit -> Triple("edit", target.eventId, 0L)
        }
        listOf<Any>(
            state.selectedTab.order,
            settingsKey,
            editorKey,
            editorFirst,
            editorSecond,
        )
    },
    restore = { saved ->
        val tab = MainTab.entries.firstOrNull { it.order == saved[0] as Int }
            ?: MainTab.CALENDAR
        val settings = when (saved[1] as String) {
            "ai" -> SettingsPage.AiSettings
            "update" -> SettingsPage.Update
            else -> null
        }
        val first = saved[3] as Long
        val second = saved[4] as Long
        val editor = when (saved[2] as String) {
            "new" -> EventEditorTarget.New(
                initialStartSeconds = first.toInt().takeIf { it >= 0 },
                initialEndSeconds = second.toInt().takeIf { it >= 0 },
            )
            "edit" -> EventEditorTarget.Edit(first)
            else -> null
        }
        NavigationState(selectedTab = tab, settingsPage = settings, eventEditor = editor)
    },
)
