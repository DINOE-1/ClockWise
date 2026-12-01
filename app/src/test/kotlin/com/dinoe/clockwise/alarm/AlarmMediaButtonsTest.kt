package com.dinoe.clockwise.alarm

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The band's music screen only offers previous / play-pause / next, so every one of them has to
 * dismiss. A key that did nothing would leave the wearer pressing a button that looks broken.
 */
class AlarmMediaButtonsTest {
    @Test
    fun `playback buttons dismiss the alarm`() {
        val keys = listOf(
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_HEADSETHOOK,
        )
        keys.forEach { keyCode ->
            assertTrue("keyCode $keyCode should dismiss", AlarmMediaButtons.dismissesAlarm(keyCode))
        }
    }

    @Test
    fun `unrelated keys are left to the system`() {
        val keys = listOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_MEDIA_REWIND,
        )
        keys.forEach { keyCode ->
            assertFalse("keyCode $keyCode should not dismiss", AlarmMediaButtons.dismissesAlarm(keyCode))
        }
    }
}
