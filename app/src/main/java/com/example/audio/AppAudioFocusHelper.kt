package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Coordinates Android Audio Focus across all internal playback and recording engines so
 * external background media (Spotify, Apple Music, etc.) pauses/mutes automatically while
 * the studio produces or records audio, and resumes cleanly as soon as internal audio stops.
 */
class AppAudioFocusHelper(
    context: Context,
    private val contentType: Int = AudioAttributes.CONTENT_TYPE_MUSIC,
    private val onFocusLost: () -> Unit
) {
    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var hasFocus = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                synchronized(lock) {
                    hasFocus = false
                }
                if (change == AudioManager.AUDIOFOCUS_LOSS) {
                    abandonFocus()
                }
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    onFocusLost()
                } else {
                    mainHandler.post { onFocusLost() }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                synchronized(lock) {
                    hasFocus = true
                }
            }
        }
    }

    fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        synchronized(lock) {
            if (hasFocus) return true
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(contentType)
                    .build()
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                    .build()
                    .also { focusRequest = it }
                manager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
            hasFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            return hasFocus
        }
    }

    fun abandonFocus() {
        val manager = audioManager ?: return
        synchronized(lock) {
            val req = focusRequest
            val hadFocus = hasFocus
            hasFocus = false
            if (!hadFocus && req == null) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (req != null) {
                    runCatching { manager.abandonAudioFocusRequest(req) }
                }
            } else {
                @Suppress("DEPRECATION")
                runCatching { manager.abandonAudioFocus(focusChangeListener) }
            }
        }
    }
}
