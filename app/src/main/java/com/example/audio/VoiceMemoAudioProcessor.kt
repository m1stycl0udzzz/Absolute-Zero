package com.example.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class MemoEditSettings(
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val gainFactor: Float = 1.0f, // 0.5x .. 2.0x
    val speedFactor: Float = 1.0f // 0.75x .. 1.5x
)

data class RenderedMemoAudio(
    val file: File,
    val durationMs: Long
)

object VoiceMemoAudioProcessor {

    suspend fun extractWaveformPeaks(
        file: File,
        barCount: Int = 56
    ): List<Float> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext List(barCount) { 0.15f }
        }
        runCatching {
            val decoded = decodeFileToMonoPcm(file)
                ?: return@withContext List(barCount) { 0.15f }
            val samples = decoded.samples
            if (samples.isEmpty()) return@withContext List(barCount) { 0.15f }
            val step = (samples.size.toFloat() / barCount.coerceAtLeast(1)).coerceAtLeast(1f)
            val rawPeaks = List(barCount) { idx ->
                val start = (idx * step).toInt().coerceIn(0, samples.lastIndex)
                val end = (((idx + 1) * step).toInt()).coerceIn(start + 1, samples.size)
                var maxAbs = 0
                val stride = ((end - start) / 24).coerceAtLeast(1)
                var p = start
                while (p < end) {
                    val v = abs(samples[p].toInt())
                    if (v > maxAbs) maxAbs = v
                    p += stride
                }
                (maxAbs / 32768f).coerceIn(0.06f, 1f)
            }
            val peakMax = (rawPeaks.maxOrNull() ?: 1f).coerceAtLeast(0.15f)
            rawPeaks.map { (it / peakMax).coerceIn(0.08f, 1f) }
        }.getOrDefault(List(barCount) { 0.25f })
    }

    suspend fun readDurationMs(file: File): Long = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext 0L
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }.getOrDefault(0L).also {
            runCatching { retriever.release() }
        }
    }

    suspend fun renderEditedMemo(
        sourceFile: File,
        outFile: File,
        edit: MemoEditSettings
    ): Result<RenderedMemoAudio> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Voice memo audio file could not be found."
            }
            val decoded = decodeFileToMonoPcm(sourceFile)
                ?: throw IllegalStateException("Could not decode audio format for editing.")
            val srcSamples = decoded.samples
            val sampleRate = decoded.sampleRate.coerceIn(8000, 48000)
            require(srcSamples.isNotEmpty()) { "Audio contains no playable samples." }

            val totalMs = ((srcSamples.size.toLong() * 1000L) / sampleRate).coerceAtLeast(1L)
            val safeStartMs = edit.trimStartMs.coerceIn(0L, (totalMs - 250L).coerceAtLeast(0L))
            val safeEndMs = (if (edit.trimEndMs <= 0L) totalMs else edit.trimEndMs)
                .coerceIn((safeStartMs + 250L).coerceAtMost(totalMs), totalMs)

            val startIdx = ((safeStartMs * sampleRate) / 1000L).toInt().coerceIn(0, srcSamples.lastIndex)
            val endIdx = ((safeEndMs * sampleRate) / 1000L).toInt().coerceIn(startIdx + 1, srcSamples.size)
            val trimmedLen = (endIdx - startIdx).coerceAtLeast(1)

            val safeSpeed = edit.speedFactor.coerceIn(0.75f, 1.5f)
            val safeGain = edit.gainFactor.coerceIn(0.4f, 2.2f)
            val outCount = (trimmedLen / safeSpeed).roundToInt().coerceAtLeast(1)
            val processed = ShortArray(outCount)

            val fadeInSamples = (((edit.fadeInMs.coerceAtLeast(0L) / 1000f) * sampleRate).roundToInt())
                .coerceIn(0, outCount / 2)
            val fadeOutSamples = (((edit.fadeOutMs.coerceAtLeast(0L) / 1000f) * sampleRate).roundToInt())
                .coerceIn(0, outCount / 2)

            for (i in 0 until outCount) {
                val srcPos = (i * safeSpeed).coerceIn(0f, (trimmedLen - 1).toFloat())
                val i0 = srcPos.toInt()
                val i1 = min(i0 + 1, trimmedLen - 1)
                val frac = srcPos - i0
                val raw0 = srcSamples[startIdx + i0].toFloat()
                val raw1 = srcSamples[startIdx + i1].toFloat()
                var sampleVal = (raw0 + (raw1 - raw0) * frac) * safeGain

                if (fadeInSamples > 0 && i < fadeInSamples) {
                    sampleVal *= (i.toFloat() / fadeInSamples.toFloat()).coerceIn(0f, 1f)
                }
                val distFromEnd = outCount - 1 - i
                if (fadeOutSamples > 0 && distFromEnd < fadeOutSamples) {
                    sampleVal *= (distFromEnd.toFloat() / fadeOutSamples.toFloat()).coerceIn(0f, 1f)
                }

                processed[i] = sampleVal.roundToInt().coerceIn(-32768, 32767).toShort()
            }

            encodeMonoPcmToM4a(processed, sampleRate, outFile)
            val finalDurationMs = ((outCount.toLong() * 1000L) / sampleRate).coerceAtLeast(1L)
            RenderedMemoAudio(file = outFile, durationMs = finalDurationMs)
        }
    }

    private data class DecodedPcm(
        val samples: ShortArray,
        val sampleRate: Int
    )

    private fun decodeFileToMonoPcm(file: File): DecodedPcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIdx = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || inputFormat == null) return null
            extractor.selectTrack(audioTrackIdx)

            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val pcmBytes = ByteArrayOutputStream()
            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val maxBytes = 40 * 1024 * 1024 // guard ~40MB PCM

            while (!outputDone && pcmBytes.size() < maxBytes) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val read = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufInfo.size > 0) {
                            outBuf.position(bufInfo.offset)
                            outBuf.limit(bufInfo.offset + bufInfo.size)
                            val chunk = ByteArray(bufInfo.size)
                            outBuf.get(chunk)
                            pcmBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawBytes = pcmBytes.toByteArray()
            val totalShorts = rawBytes.size / 2
            val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            if (channels <= 1) {
                val mono = ShortArray(totalShorts)
                for (i in 0 until totalShorts) mono[i] = bb.short
                return DecodedPcm(mono, sampleRate)
            } else {
                val frameCount = totalShorts / channels
                val mono = ShortArray(frameCount)
                for (f in 0 until frameCount) {
                    var sum = 0L
                    for (c in 0 until channels) {
                        sum += bb.short.toLong()
                    }
                    mono[f] = (sum / channels).toInt().coerceIn(-32768, 32767).toShort()
                }
                return DecodedPcm(mono, sampleRate)
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun encodeMonoPcmToM4a(samples: ShortArray, sampleRate: Int, outFile: File) {
        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val encoder = MediaCodec.createEncoderByType(mime)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val bufInfo = MediaCodec.BufferInfo()
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            val maxSamplesPerChunk = 1024

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx) ?: continue
                        inBuf.clear()
                        if (sampleOffset >= samples.size) {
                            val ptsUs = (sampleOffset.toLong() * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val count = min(maxSamplesPerChunk, samples.size - sampleOffset)
                            val byteBuf = inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) {
                                byteBuf.putShort(samples[sampleOffset + i])
                            }
                            val ptsUs = (sampleOffset.toLong() * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            sampleOffset += count
                        }
                    }
                }
                val outIdx = encoder.dequeueOutputBuffer(bufInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            bufInfo.size > 0 && muxerStarted && outBuf != null
                        ) {
                            outBuf.position(bufInfo.offset)
                            outBuf.limit(bufInfo.offset + bufInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }
}
