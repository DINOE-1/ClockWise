package com.dinoe.clockwise.alarm

import android.view.KeyEvent

/**
 * Which hardware media buttons stop a ringing alarm.
 *
 * A wristband's music screen offers previous, play/pause and next, and the user reads every one of
 * them as "make this stop". Snooze deliberately stays on the notification and the ringing screen: a
 * band key that silently re-armed the alarm ten minutes later would be a trap.
 */
object AlarmMediaButtons {
    private val DISMISS_KEY_CODES = setOf(
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_HEADSETHOOK,
    )

    fun dismissesAlarm(keyCode: Int): Boolean = keyCode in DISMISS_KEY_CODES
}
