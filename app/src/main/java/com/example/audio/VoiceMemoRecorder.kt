package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class RecordingState(
    val isRecording: Boolean = false,
    val trackId: String? = null,
    val elapsedMs: Long = 0L
)

data class PlaybackState(
    val playingMemoId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class VoiceMemoAudioController(private val context: Context) {
    private val appContext = context.applicationContext
    private val focusHelper = AppAudioFocusHelper(
        context = appContext,
        contentType = AudioAttributes.CONTENT_TYPE_MUSIC
    ) {
        pausePlaybackForFocusLoss()
    }
    private var recorder: MediaRecorder? = null
    private var recordingFileName: String? = null
    private var recordingStartMs: Long = 0L
    private var recordTimerJob: Job? = null

    private var player: MediaPlayer? = null
    private var playbackTimerJob: Job? = null

    private val _recordingState = MutableStateFlow(RecordingState())
    val recordingState = _recordingState.asStateFlow()

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState = _playbackState.asStateFlow()

    private fun pausePlaybackForFocusLoss() {
        val current = _playbackState.value
        if (current.isPlaying && player != null) {
            runCatching { player?.pause() }
            playbackTimerJob?.cancel()
            playbackTimerJob = null
            _playbackState.value = current.copy(isPlaying = false)
        }
        focusHelper.abandonFocus()
    }

    fun startRecording(
        scope: CoroutineScope,
        trackId: String,
        outputFileName: String,
        outputFile: File
    ): Result<Unit> {
        stopPlayback()
        if (_recordingState.value.isRecording) return Result.success(Unit)
        focusHelper.requestFocus()
        return try {
            outputFile.parentFile?.mkdirs()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioEncodingBitRate(24_000)
            mr.setAudioSamplingRate(22_050)
            mr.setMaxDuration(150_000)
            mr.setOutputFile(outputFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingFileName = outputFileName
            recordingStartMs = System.currentTimeMillis()
            _recordingState.value = RecordingState(isRecording = true, trackId = trackId, elapsedMs = 0L)

            recordTimerJob?.cancel()
            recordTimerJob = scope.launch {
                while (isActive && _recordingState.value.isRecording) {
                    val elapsed = System.currentTimeMillis() - recordingStartMs
                    _recordingState.value = _recordingState.value.copy(elapsedMs = elapsed)
                    if (elapsed >= 150_000L) {
                        break
                    }
                    delay(200)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            cleanupRecorder()
            Result.failure(e)
        }
    }

    data class RecordedResult(
        val trackId: String,
        val audioFileName: String,
        val durationMs: Long
    )

    fun stopRecording(): RecordedResult? {
        val state = _recordingState.value
        if (!state.isRecording) return null
        val trackId = state.trackId ?: return null
        val fileName = recordingFileName ?: return null
        val durationMs = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(300L)
        runCatching { recorder?.stop() }
        cleanupRecorder()
        return RecordedResult(trackId = trackId, audioFileName = fileName, durationMs = durationMs)
    }

    private fun cleanupRecorder() {
        recordTimerJob?.cancel()
        recordTimerJob = null
        runCatching { recorder?.release() }
        recorder = null
        recordingFileName = null
        _recordingState.value = RecordingState()
        if (!_playbackState.value.isPlaying) {
            focusHelper.abandonFocus()
        }
    }

    fun togglePlay(scope: CoroutineScope, memoId: String, audioFile: File) {
        val current = _playbackState.value
        if (current.playingMemoId == memoId && player != null) {
            if (current.isPlaying) {
                runCatching { player?.pause() }
                playbackTimerJob?.cancel()
                _playbackState.value = current.copy(isPlaying = false)
                focusHelper.abandonFocus()
            } else {
                focusHelper.requestFocus()
                runCatching { player?.start() }
                startPlaybackTimer(scope)
                _playbackState.value = current.copy(isPlaying = true)
            }
            return
        }

        stopPlayback()
        if (!audioFile.exists()) return
        try {
            focusHelper.requestFocus()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(audioFile.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopPlayback()
                }
                start()
            }
            player = mp
            _playbackState.value = PlaybackState(
                playingMemoId = memoId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(1L)
            )
            startPlaybackTimer(scope)
        } catch (_: Exception) {
            stopPlayback()
        }
    }

    private fun startPlaybackTimer(scope: CoroutineScope) {
        playbackTimerJob?.cancel()
        playbackTimerJob = scope.launch {
            while (isActive && _playbackState.value.isPlaying) {
                val mp = player ?: break
                runCatching {
                    _playbackState.value = _playbackState.value.copy(
                        positionMs = mp.currentPosition.toLong(),
                        durationMs = mp.duration.toLong().coerceAtLeast(1L)
                    )
                }
                delay(150)
            }
        }
    }

    fun stopPlayback() {
        playbackTimerJob?.cancel()
        playbackTimerJob = null
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _playbackState.value = PlaybackState()
        if (!_recordingState.value.isRecording) {
            focusHelper.abandonFocus()
        }
    }

    fun release() {
        if (_recordingState.value.isRecording) {
            runCatching { recorder?.stop() }
        }
        cleanupRecorder()
        stopPlayback()
        focusHelper.abandonFocus()
    }
}
