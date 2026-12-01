package com.dinoe.clockwise.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.view.KeyEvent

/**
 * Publishes a ringing alarm as an active media session.
 *
 * This is the only channel a wristband offers without a vendor SDK: Mi Fitness and Honor Health
 * bind the band's music screen to whichever session is playing, and its previous / play-pause /
 * next buttons then arrive here as media keys. Any of them dismisses — see [AlarmMediaButtons].
 *
 * The framework `MediaSession` is used on purpose; nothing here plays or streams media, so media3
 * would only add a dependency. When to publish at all is [com.dinoe.clockwise.ui.Extension]'s
 * DEVICE_SUPPORT decision, owned by the caller.
 */
class AlarmMediaSession(
    context: Context,
    private val onDismiss: () -> Unit,
) {
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val sessionContext = context.applicationContext

    private var session: MediaSession? = null
    private var focusRequest: AudioFocusRequest? = null

    fun start(
        title: String,
        subtitle: String,
        sessionActivity: PendingIntent?,
    ) {
        if (session != null) return

        val created = MediaSession(sessionContext, SESSION_TAG).apply {
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )
            // Media attributes rather than the alarm's own: a band only binds to a session that
            // reads to it as music.
            setPlaybackToLocal(mediaAttributes())
            setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
                    .build(),
            )
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or
                            PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or
                            PlaybackState.ACTION_STOP or
                            // Declared so a band draws previous and next buttons too: it renders
                            // what the state advertises, and every one of them dismisses.
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                            PlaybackState.ACTION_SKIP_TO_NEXT,
                    )
                    .setState(
                        PlaybackState.STATE_PLAYING,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        1f,
                    )
                    .build(),
            )
            if (sessionActivity != null) setSessionActivity(sessionActivity)
            setCallback(MediaButtonCallback())
            isActive = true
        }
        session = created
        requestFocus()
    }

    fun stop() {
        session?.let { active ->
            active.isActive = false
            active.release()
        }
        session = null
        focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    /**
     * Some bands only bind to a session that holds audio focus, so one is taken for the session's
     * lifetime. The listener is empty on purpose: the alarm is already ringing and stops only when
     * the user says so.
     */
    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(mediaAttributes())
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = request
        audioManager?.requestAudioFocus(request)
    }

    private fun mediaAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private inner class MediaButtonCallback : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val event = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }
            if (event != null &&
                event.action == KeyEvent.ACTION_DOWN &&
                AlarmMediaButtons.dismissesAlarm(event.keyCode)
            ) {
                onDismiss()
                return true
            }
            return super.onMediaButtonEvent(mediaButtonIntent)
        }

        // A band that speaks transport commands instead of key events still dismisses.
        override fun onPause() = onDismiss()

        override fun onStop() = onDismiss()

        override fun onSkipToNext() = onDismiss()

        override fun onSkipToPrevious() = onDismiss()
    }

    private companion object {
        const val SESSION_TAG = "ClockwiseAlarm"
    }
}
