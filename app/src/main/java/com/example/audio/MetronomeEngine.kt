package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

class MetronomeEngine(context: Context? = null) {
    private val sampleRate = SAMPLE_RATE_HZ
    private val accentClick = generateClickPcm(freqHz = ACCENT_FREQ_HZ, durationMs = CLICK_DURATION_MS, sampleRate = sampleRate)
    private val normalClick = generateClickPcm(freqHz = NORMAL_FREQ_HZ, durationMs = CLICK_DURATION_MS, sampleRate = sampleRate)

    private val focusHelper = context?.let {
        AppAudioFocusHelper(
            context = it.applicationContext,
            contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION
        ) {
            stop()
        }
    }

    private var job: Job? = null
    private var audioTrack: AudioTrack? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _beatPulse = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val beatPulse = _beatPulse.asSharedFlow()

    @Volatile
    private var currentBpm: Int = 120

    fun setBpm(bpm: Int) {
        currentBpm = bpm.coerceIn(20, 300)
    }

    fun start(scope: CoroutineScope, initialBpm: Int) {
        stop()
        currentBpm = initialBpm.coerceIn(20, 300)
        focusHelper?.requestFocus()
        _isPlaying.value = true

        val chunkFrames = 1024
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkFrames * 2)
        val bufferBytes = maxOf(minBuf, chunkFrames * 4 * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()
        audioTrack = track
        track.play()

        job = scope.launch(Dispatchers.Default) {
            val pcmChunk = ShortArray(chunkFrames)
            var beat = 0
            var samplesUntilNextBeat = 0.0
            var activeClick: ShortArray? = null
            var activeClickOffset = 0

            while (isActive && _isPlaying.value) {
                for (i in 0 until chunkFrames) {
                    if (!isActive || !_isPlaying.value) break

                    val intervalSamples = exactSamplesPerBeat(currentBpm, sampleRate)
                    if (samplesUntilNextBeat > intervalSamples) {
                        samplesUntilNextBeat = intervalSamples
                    }

                    if (samplesUntilNextBeat <= 0.0) {
                        activeClick = if (beat % 4 == 0) accentClick else normalClick
                        activeClickOffset = 0
                        _beatPulse.tryEmit(beat)
                        beat++
                        samplesUntilNextBeat += intervalSamples
                    }

                    val clickBuf = activeClick
                    pcmChunk[i] = if (clickBuf != null && activeClickOffset < clickBuf.size) {
                        clickBuf[activeClickOffset++]
                    } else {
                        activeClick = null
                        0
                    }
                    samplesUntilNextBeat -= 1.0
                }

                if (!isActive || !_isPlaying.value) break
                val written = runCatching {
                    track.write(pcmChunk, 0, chunkFrames, AudioTrack.WRITE_BLOCKING)
                }.getOrDefault(-1)
                if (written < 0) break
            }
        }
    }

    fun stop() {
        _isPlaying.value = false
        job?.cancel()
        job = null
        audioTrack?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
        }
        audioTrack = null
        focusHelper?.abandonFocus()
    }

    companion object {
        const val SAMPLE_RATE_HZ = 44_100
        const val CLICK_DURATION_MS = 55

        // Concert A4 = 440.0 Hz tuned intervals: A5 (880.0 Hz) downbeat, E5 (659.255 Hz) beat
        const val ACCENT_FREQ_HZ = 880.0
        val NORMAL_FREQ_HZ = 440.0 * 2.0.pow(7.0 / 12.0)

        fun exactSamplesPerBeat(bpm: Int, sampleRate: Int = SAMPLE_RATE_HZ): Double {
            val safeBpm = bpm.coerceIn(20, 300)
            return (sampleRate.toDouble() * 60.0) / safeBpm.toDouble()
        }

        fun generateClickPcm(
            freqHz: Double,
            durationMs: Int = CLICK_DURATION_MS,
            sampleRate: Int = SAMPLE_RATE_HZ
        ): ShortArray {
            val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
            val samples = ShortArray(count)
            val attackSamples = (sampleRate * 0.0015).coerceAtLeast(1.0)
            val releaseStart = (count - (sampleRate * 0.004).toInt()).coerceAtLeast(0)
            val releaseSpan = (count - releaseStart).coerceAtLeast(1).toDouble()
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val attack = if (i < attackSamples) {
                    0.5 * (1.0 - cos(PI * i.toDouble() / attackSamples))
                } else {
                    1.0
                }
                val decay = exp(-t * 68.0)
                val tail = if (i >= releaseStart) {
                    ((count - 1 - i).coerceAtLeast(0) / releaseSpan)
                } else {
                    1.0
                }
                val wave = sin(2.0 * PI * freqHz * t)
                val value = wave * attack * decay * tail * 0.78
                samples[i] = (value * Short.MAX_VALUE)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return samples
        }
    }
}

