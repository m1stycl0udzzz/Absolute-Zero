package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

data class ImportedMemoAudio(
    val fileName: String,
    val durationMs: Long
)

object Mp3AudioConverter {

    private const val MAX_MEMO_RAW_BYTES = 515_000L
    private const val MAX_IMPORT_BYTES = 25L * 1024L * 1024L
    private const val CODEC_TIMEOUT_US = 10_000L

    private fun createWiredLame(): Lame {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val mpg = MPGLib()
        val intf = Interface()
        val common = Common()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)
        return lame
    }

    private fun isRawMp3File(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val hdr = ByteArray(4)
                val read = fis.read(hdr)
                if (read < 3) return@use false
                val b0 = hdr[0].toInt() and 0xFF
                val b1 = hdr[1].toInt() and 0xFF
                val b2 = hdr[2].toInt() and 0xFF
                val isId3 = b0 == 0x49 && b1 == 0x44 && b2 == 0x33
                val isFrameSync = b0 == 0xFF && (b1 and 0xE0) == 0xE0
                isId3 || isFrameSync
            }
        }.getOrDefault(false)
    }

    suspend fun exportFileAsMp3(
        sourceFile: File,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Voice memo audio file is missing."
            }

            // If the memo is already an MP3, stream copy losslessly
            if (isRawMp3File(sourceFile)) {
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(outputStream)
                }
                outputStream.flush()
                return@runCatching
            }

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            var lame: Lame? = null
            var gfp: LameGlobalFlags? = null
            try {
                extractor.setDataSource(sourceFile.absolutePath)
                var audioTrackIndex = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        inputFormat = fmt
                        break
                    }
                }
                require(audioTrackIndex >= 0 && inputFormat != null) {
                    "No audio track found in voice memo."
                }
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
                var sampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
                var channels = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)

                extractor.selectTrack(audioTrackIndex)
                decoder = MediaCodec.createDecoderByType(mime).apply {
                    configure(inputFormat, null, null, 0)
                    start()
                }

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var lameInitialized = false
                val mp3Buf = ByteArray(16384)

                fun ensureLameInit() {
                    if (lameInitialized) return
                    val instance = createWiredLame()
                    val flags = instance.lame_init().apply {
                        num_channels = channels.coerceIn(1, 2)
                        in_samplerate = sampleRate.coerceIn(8000, 48000)
                        out_samplerate = sampleRate.coerceIn(8000, 48000)
                        mode = if (num_channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
                        brate = 128
                        quality = 5
                        VBR = VbrMode.vbr_off
                        bWriteVbrTag = false
                        write_id3tag_automatic = false
                    }
                    check(instance.lame_init_params(flags) >= 0) {
                        "Failed to initialize MP3 encoder."
                    }
                    lame = instance
                    gfp = flags
                    lameInitialized = true
                }

                while (!sawOutputEos) {
                    if (!sawInputEos) {
                        val inIdx = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    sawInputEos = true
                                } else {
                                    decoder.queueInputBuffer(
                                        inIdx,
                                        0,
                                        sampleSize,
                                        extractor.sampleTime,
                                        0
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = decoder.outputFormat
                            sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                            channels = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                ensureLameInit()
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val pcmBytes = ByteArray(bufferInfo.size)
                                outBuf.get(pcmBytes)
                                val shortCount = pcmBytes.size / 2
                                val chCount = channels.coerceAtLeast(1)
                                val frames = shortCount / chCount
                                if (frames > 0) {
                                    val sb = ByteBuffer.wrap(pcmBytes)
                                        .order(ByteOrder.LITTLE_ENDIAN)
                                        .asShortBuffer()
                                    val left = IntArray(frames)
                                    val right = if (chCount >= 2) IntArray(frames) else left
                                    for (f in 0 until frames) {
                                        val base = f * chCount
                                        left[f] = sb.get(base).toInt() shl 16
                                        if (chCount >= 2) {
                                            right[f] = sb.get(base + 1).toInt() shl 16
                                        }
                                    }
                                    // Encode in manageable chunks <= 4096 frames
                                    var offset = 0
                                    val activeLame = lame!!
                                    val activeGfp = gfp!!
                                    while (offset < frames) {
                                        val chunkFrames = minOf(4096, frames - offset)
                                        val lSlice = if (offset == 0 && chunkFrames == frames) left else left.copyOfRange(offset, offset + chunkFrames)
                                        val rSlice = if (chCount < 2) {
                                            lSlice
                                        } else if (offset == 0 && chunkFrames == frames) {
                                            right
                                        } else {
                                            right.copyOfRange(offset, offset + chunkFrames)
                                        }
                                        val encoded = activeLame.lame_encode_buffer_int(
                                            activeGfp,
                                            lSlice,
                                            rSlice,
                                            chunkFrames,
                                            mp3Buf,
                                            0,
                                            mp3Buf.size
                                        )
                                        if (encoded > 0) {
                                            outputStream.write(mp3Buf, 0, encoded)
                                        }
                                        offset += chunkFrames
                                    }
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }

                val activeLame = lame
                val activeGfp = gfp
                if (activeLame != null && activeGfp != null) {
                    val flushed = activeLame.lame_encode_flush(activeGfp, mp3Buf, 0, mp3Buf.size)
                    if (flushed > 0) {
                        outputStream.write(mp3Buf, 0, flushed)
                    }
                }
                outputStream.flush()
            } finally {
                runCatching {
                    val activeLame = lame
                    val activeGfp = gfp
                    if (activeLame != null && activeGfp != null) {
                        activeLame.lame_close(activeGfp)
                    }
                }
                runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                runCatching { extractor.release() }
            }
        }
    }

    suspend fun importUriToMemo(
        context: Context,
        uri: Uri,
        memosDir: File
    ): Result<ImportedMemoAudio> = withContext(Dispatchers.IO) {
        val tempFile = File(memosDir, "tmp_import_${UUID.randomUUID()}.bin")
        var destFile: File? = null
        try {
            memosDir.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) {
                            throw IllegalArgumentException("Audio file is larger than 25 MB.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Could not open selected audio file.")

            val hintMime = context.contentResolver.getType(uri).orEmpty()
            val imported = convertTempFileToMemo(tempFile, memosDir, hintMime)
            destFile = File(memosDir, imported.fileName)
            Result.success(imported)
        } catch (e: Exception) {
            destFile?.let { runCatching { it.delete() } }
            Result.failure(e)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun importAudioUrlToMemo(
        urlStr: String,
        memosDir: File
    ): Result<ImportedMemoAudio> = withContext(Dispatchers.IO) {
        val tempFile = File(memosDir, "tmp_url_import_${UUID.randomUUID()}.bin")
        var destFile: File? = null
        try {
            val trimmed = urlStr.trim()
            require(trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                "Invalid audio preview URL."
            }
            memosDir.mkdirs()

            var currentUrl = trimmed
            var contentType = ""
            var downloaded = false
            var redirects = 0
            while (redirects < 5 && !downloaded) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("User-Agent", "AbsoluteZeroStudio/1.0")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val next = conn.getHeaderField("Location").orEmpty().trim()
                        if (next.isBlank()) {
                            throw IllegalStateException("Redirect missing location.")
                        }
                        currentUrl = next
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Audio download failed (HTTP $code).")
                    }
                    contentType = conn.contentType.orEmpty()
                    conn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_IMPORT_BYTES) {
                                    throw IllegalArgumentException("Audio preview exceeds 25 MB limit.")
                                }
                                output.write(buf, 0, read)
                            }
                        }
                    }
                    downloaded = true
                } finally {
                    conn.disconnect()
                }
            }
            check(downloaded) { "Too many redirects while downloading audio preview." }

            val imported = convertTempFileToMemo(tempFile, memosDir, contentType)
            destFile = File(memosDir, imported.fileName)
            Result.success(imported)
        } catch (e: Exception) {
            destFile?.let { runCatching { it.delete() } }
            Result.failure(e)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun convertTempFileToMemo(
        tempFile: File,
        memosDir: File,
        hintMime: String = ""
    ): ImportedMemoAudio {
        require(tempFile.length() > 0L) { "Selected audio file is empty." }

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var retrievedMime = ""
        try {
            retriever.setDataSource(tempFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            retrievedMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
        } finally {
            runCatching { retriever.release() }
        }

        require(durationMs > 0L) {
            "Could not read audio duration from this file."
        }

        val looksMp3 = isRawMp3File(tempFile) ||
            retrievedMime.contains("mpeg", ignoreCase = true) ||
            hintMime.contains("mpeg", ignoreCase = true)

        // Fast path: MP3 already small enough for Firestore memo cap
        if (looksMp3 && tempFile.length() <= MAX_MEMO_RAW_BYTES) {
            val outName = "memo_${UUID.randomUUID()}.mp3"
            val out = File(memosDir, outName)
            check(tempFile.renameTo(out)) { "Could not save imported MP3 file." }
            return ImportedMemoAudio(fileName = outName, durationMs = durationMs)
        }

        // Otherwise re-encode cleanly to compact 24kbps mono AAC .m4a so up to ~2.5 min fits in Firestore
        val outName = "memo_${UUID.randomUUID()}.m4a"
        val out = File(memosDir, outName)
        try {
            transcodeToCompactM4a(tempFile, out)
            if (!out.exists() || out.length() <= 0L) {
                out.delete()
                throw IllegalStateException("Could not process imported audio file.")
            }
            if (out.length() > MAX_MEMO_RAW_BYTES) {
                out.delete()
                throw IllegalArgumentException("Imported audio is too long to sync (max ~2.5 minutes).")
            }
            return ImportedMemoAudio(fileName = outName, durationMs = durationMs)
        } catch (e: Exception) {
            runCatching { out.delete() }
            throw e
        }
    }

    private fun transcodeToCompactM4a(sourceFile: File, destFile: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxTrackIndex = -1

        try {
            extractor.setDataSource(sourceFile.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && inputFormat != null) { "No audio track found." }
            extractor.selectTrack(audioTrackIndex)

            val inMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var decSampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var decChannels = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)

            decoder = MediaCodec.createDecoderByType(inMime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            fun buildAndStartEncoder(srcRate: Int): Pair<MediaCodec, Int> {
                val targetRate = if (srcRate >= 32000) srcRate / 2 else srcRate.coerceIn(16000, 24000)
                val encFmt = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    targetRate,
                    1
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 24_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
                }
                val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                return enc to targetRate
            }

            muxer = MediaMuxer(destFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var decInputEos = false
            var decOutputEos = false
            var encOutputEos = false
            var encInputEosSent = false
            var totalOutFrames = 0L
            var targetSampleRate = decSampleRate

            fun drainEncoder(endOfStream: Boolean) {
                val enc = encoder ?: return
                if (endOfStream && !encInputEosSent) {
                    val idx = enc.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (idx >= 0) {
                        enc.queueInputBuffer(
                            idx,
                            0,
                            0,
                            (totalOutFrames * 1_000_000L) / targetSampleRate.coerceAtLeast(1),
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        encInputEosSent = true
                    }
                }
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(encInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!muxerStarted)
                            muxTrackIndex = muxer.addTrack(enc.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && encInfo.size > 0 &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxTrackIndex, outBuf, encInfo)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encOutputEos = true
                                break
                            }
                        }
                    }
                }
            }

            fun feedMonoPcmToEncoder(monoShorts: ShortArray) {
                if (encoder == null) {
                    val (enc, rate) = buildAndStartEncoder(decSampleRate)
                    encoder = enc
                    targetSampleRate = rate
                }
                val enc = encoder!!
                var pos = 0
                while (pos < monoShorts.size) {
                    val inIdx = enc.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx < 0) {
                        drainEncoder(false)
                        continue
                    }
                    val inBuf = enc.getInputBuffer(inIdx) ?: continue
                    inBuf.clear()
                    val maxSamples = minOf(inBuf.remaining() / 2, monoShorts.size - pos)
                    val bb = ByteBuffer.allocate(maxSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until maxSamples) {
                        bb.putShort(monoShorts[pos + i])
                    }
                    inBuf.put(bb.array())
                    val ptsUs = (totalOutFrames * 1_000_000L) / targetSampleRate.coerceAtLeast(1)
                    enc.queueInputBuffer(inIdx, 0, maxSamples * 2, ptsUs, 0)
                    totalOutFrames += maxSamples
                    pos += maxSamples
                    drainEncoder(false)
                }
            }

            while (!encOutputEos) {
                if (!decInputEos) {
                    val inIdx = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sz = extractor.readSampleData(inBuf, 0)
                            if (sz < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                decInputEos = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                if (!decOutputEos) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = decoder.outputFormat
                            decSampleRate = fmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, decSampleRate)
                            decChannels = fmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, decChannels)
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && decInfo.size > 0) {
                                outBuf.position(decInfo.offset)
                                outBuf.limit(decInfo.offset + decInfo.size)
                                val pcmBytes = ByteArray(decInfo.size)
                                outBuf.get(pcmBytes)
                                val sb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val ch = decChannels.coerceAtLeast(1)
                                val srcFrames = (pcmBytes.size / 2) / ch
                                if (srcFrames > 0) {
                                    val stride = if (decSampleRate >= 32000) 2 else 1
                                    val dstFrames = (srcFrames + stride - 1) / stride
                                    val mono = ShortArray(dstFrames)
                                    var outPos = 0
                                    var f = 0
                                    while (f < srcFrames && outPos < dstFrames) {
                                        var sum = 0
                                        for (c in 0 until ch) {
                                            sum += sb.get(f * ch + c).toInt()
                                        }
                                        mono[outPos++] = (sum / ch).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                                        f += stride
                                    }
                                    feedMonoPcmToEncoder(if (outPos == mono.size) mono else mono.copyOf(outPos))
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                decOutputEos = true
                            }
                        }
                    }
                } else {
                    if (encoder == null) {
                        break
                    }
                    drainEncoder(true)
                }
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default
}
