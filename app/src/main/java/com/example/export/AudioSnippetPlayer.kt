package com.example.export

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Base64
import com.example.audio.AppAudioFocusHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class AudioSnippetPlaybackState(
    val activeKey: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

/**
 * Shared single-stream MediaPlayer helper for Showcase & Spotlight audio preview snippets.
 * Decodes compact Base64 audio previews into cacheDir/previews and notifies Compose observers.
 */
object AudioSnippetPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AudioSnippetPlaybackState())
    val state: StateFlow<AudioSnippetPlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var focusHelper: AppAudioFocusHelper? = null

    private fun ensureFocusHelper(context: Context): AppAudioFocusHelper {
        return focusHelper ?: AppAudioFocusHelper(
            context = context.applicationContext,
            contentType = AudioAttributes.CONTENT_TYPE_MUSIC
        ) {
            pauseFromFocusLoss()
        }.also { focusHelper = it }
    }

    private fun pauseFromFocusLoss() {
        val activePlayer = player
        val current = _state.value
        if (activePlayer != null && current.isPlaying) {
            runCatching { activePlayer.pause() }
            progressJob?.cancel()
            progressJob = null
            _state.value = current.copy(
                isPlaying = false,
                positionMs = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(current.positionMs)
            )
        }
        focusHelper?.abandonFocus()
    }

    fun togglePlay(
        context: Context,
        key: String,
        base64Audio: String,
        declaredDurationMs: Long = 0L
    ) {
        val helper = ensureFocusHelper(context)
        val current = _state.value
        val activePlayer = player
        if (current.activeKey == key && activePlayer != null) {
            if (current.isPlaying) {
                runCatching { activePlayer.pause() }
                progressJob?.cancel()
                _state.value = current.copy(
                    isPlaying = false,
                    positionMs = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(current.positionMs)
                )
                helper.abandonFocus()
            } else {
                helper.requestFocus()
                runCatching { activePlayer.start() }
                startProgressLoop()
                _state.value = current.copy(isPlaying = true, error = null)
            }
            return
        }

        stop()
        if (base64Audio.isBlank()) {
            _state.value = AudioSnippetPlaybackState(activeKey = key, error = "Audio preview unavailable.")
            return
        }

        _state.value = AudioSnippetPlaybackState(
            activeKey = key,
            isPlaying = false,
            positionMs = 0L,
            durationMs = declaredDurationMs.coerceAtLeast(0L)
        )

        scope.launch {
            val file = decodePreviewToCacheFile(context.applicationContext, key, base64Audio)
            if (file == null || !file.exists() || file.length() == 0L) {
                _state.value = AudioSnippetPlaybackState(
                    activeKey = key,
                    error = "Could not decode audio preview."
                )
                return@launch
            }
            if (_state.value.activeKey != key) return@launch

            runCatching {
                helper.requestFocus()
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    prepare()
                    setOnCompletionListener {
                        progressJob?.cancel()
                        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                        runCatching { seekTo(0) }
                        helper.abandonFocus()
                    }
                    start()
                }
                player = mp
                val resolvedDuration = mp.duration.toLong().takeIf { it > 0L } ?: declaredDurationMs
                _state.value = AudioSnippetPlaybackState(
                    activeKey = key,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = resolvedDuration.coerceAtLeast(0L),
                    error = null
                )
                startProgressLoop()
            }.onFailure { err ->
                stop()
                _state.value = AudioSnippetPlaybackState(
                    activeKey = key,
                    error = err.localizedMessage ?: "Audio playback failed."
                )
            }
        }
    }

    fun seekTo(key: String, positionMs: Long) {
        val mp = player ?: return
        if (_state.value.activeKey != key) return
        val duration = _state.value.durationMs.takeIf { it > 0L } ?: mp.duration.toLong().coerceAtLeast(0L)
        val clamped = positionMs.coerceIn(0L, duration.coerceAtLeast(0L))
        runCatching { mp.seekTo(clamped.toInt()) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        player?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        player = null
        focusHelper?.abandonFocus()
        _state.value = AudioSnippetPlaybackState()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = player ?: break
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                    .takeIf { it > 0L } ?: _state.value.durationMs
                _state.value = _state.value.copy(
                    isPlaying = playing,
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur.coerceAtLeast(0L)
                )
                if (!playing) break
                delay(180L)
            }
        }
    }

    private suspend fun decodePreviewToCacheFile(
        context: Context,
        key: String,
        base64Audio: String
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = base64Audio.trim().let { raw ->
                if (raw.startsWith("data:", ignoreCase = true)) {
                    val idx = raw.indexOf(',')
                    if (idx in 0 until raw.length - 1) raw.substring(idx + 1) else raw
                } else raw
            }
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null
            val dir = File(context.cacheDir, "previews").apply { mkdirs() }
            val safeName = key.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { "clip" }
            val ext = if (bytes.size >= 3 && bytes[0] == 'I'.toByte() && bytes[1] == 'D'.toByte() && bytes[2] == '3'.toByte()) {
                "mp3"
            } else {
                "m4a"
            }
            val target = File(dir, "preview_${safeName}_${bytes.size}.$ext")
            if (!target.exists() || target.length() != bytes.size.toLong()) {
                FileOutputStream(target).use { out ->
                    out.write(bytes)
                    out.flush()
                }
            }
            target
        }.getOrNull()
    }
}
