package com.dinoe.clockwise.ui

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.dinoe.clockwise.R
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EventEditorDialogUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun enteringTitleEnablesSaveAndDeliversTheEventDraft() {
        var savedTitle: String? = null
        var savedNote: String? = null
        var savedStart: LocalTime? = null
        var savedEnd: LocalTime? = null
        var savedEndDayOffset: Int? = null
        var dismissed = false

        composeTestRule.setContent {
            ClockwiseTheme(themeMode = ThemeMode.LIGHT) {
                AddEventDialog(
                    date = LocalDate.of(2026, 1, 15),
                    allTags = emptyList(),
                    timePickerStyle = TimePickerStyle.WHEEL,
                    snapMinutes = 15,
                    dayEvents = emptyList(),
                    eventTags = emptyMap(),
                    initialStartSeconds = 9 * 3600,
                    initialEndSeconds = 10 * 3600,
                    onDismiss = { dismissed = true },
                    onSave = { title, note, start, end, endDayOffset, _, _, _, _, _ ->
                        savedTitle = title
                        savedNote = note
                        savedStart = start
                        savedEnd = end
                        savedEndDayOffset = endDayOffset
                    },
                )
            }
        }
        composeTestRule.waitForIdle()

        val addLabel = context.getString(R.string.add_event)
        val saveButton = composeTestRule.onNode(hasText(addLabel) and hasClickAction())
        saveButton.assertIsNotEnabled()

        composeTestRule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Dentist")
        composeTestRule.waitForIdle()

        saveButton.assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Dentist", savedTitle)
        assertEquals("", savedNote)
        assertEquals(LocalTime.of(9, 0), savedStart)
        assertEquals(LocalTime.of(10, 0), savedEnd)
        assertEquals(0, savedEndDayOffset)
        assertFalse(dismissed)
    }

    @Test
    fun cancelDismissesWithoutSaving() {
        var dismissed = false
        var saved = false

        composeTestRule.setContent {
            ClockwiseTheme(themeMode = ThemeMode.LIGHT) {
                AddEventDialog(
                    date = LocalDate.of(2026, 1, 15),
                    allTags = emptyList(),
                    timePickerStyle = TimePickerStyle.WHEEL,
                    snapMinutes = 15,
                    dayEvents = emptyList(),
                    eventTags = emptyMap(),
                    initialStartSeconds = 9 * 3600,
                    initialEndSeconds = 10 * 3600,
                    onDismiss = { dismissed = true },
                    onSave = { _, _, _, _, _, _, _, _, _, _ -> saved = true },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Draft")
        composeTestRule.waitForIdle()
        val cancelLabel = context.getString(R.string.cancel)
        composeTestRule.onNode(hasText(cancelLabel) and hasClickAction()).performClick()
        composeTestRule.waitForIdle()

        assertTrue(dismissed)
        assertFalse(saved)
    }
}
