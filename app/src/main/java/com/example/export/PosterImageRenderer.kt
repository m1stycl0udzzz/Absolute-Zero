package com.example.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.data.model.ProjectFolder
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class PosterAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("1:1 Square", 1080, 1080),
    STORY("9:16 Story", 1080, 1920)
}

enum class PosterBackdropStyle(val label: String) {
    COVER_BLEND("Artwork + Theme"),
    GRADIENT("Theme Gradient"),
    COVER_COLOR("Cover Color"),
    SOLID_COLOR("Solid Color"),
    CUSTOM_GRADIENT("Custom Gradient"),
    CUSTOM_IMAGE("Image")
}

data class PosterBackdropConfig(
    val solidColorArgb: Int = Color.rgb(26, 31, 54),
    val gradientStartArgb: Int = Color.rgb(29, 78, 216),
    val gradientEndArgb: Int = Color.rgb(6, 182, 212),
    val gradientAngleDeg: Int = 135,
    val customImageBitmap: Bitmap? = null
)

object PosterImageRenderer {

    suspend fun renderLyricPosterBitmap(
        lines: List<String>,
        trackTitle: String,
        artistHandle: String,
        folderName: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        previewScale: Float = 1f
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        var outBmp: Bitmap? = null
        try {
            val scale = previewScale.coerceIn(0.25f, 1f)
            val w = aspect.width
            val h = aspect.height
            val outW = (w * scale).roundToInt().coerceAtLeast(1)
            val outH = (h * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            if (scale != 1f) {
                canvas.scale(scale, scale)
            }
            drawLyricPosterCanvas(
                canvas = canvas,
                lines = lines,
                trackTitle = trackTitle,
                artistHandle = artistHandle,
                folderName = folderName,
                coverBitmap = coverBitmap,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options
            )
            Result.success(bmp)
        } catch (e: Exception) {
            outBmp?.recycle()
            Result.failure(e)
        }
    }

    suspend fun renderLyricPosterToFile(
        lines: List<String>,
        trackTitle: String,
        artistHandle: String,
        folderName: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        var outBmp: Bitmap? = null
        val tmpFile = File(outFile.parentFile ?: outFile.absoluteFile.parentFile, "${outFile.name}.tmp")
        try {
            val w = aspect.width
            val h = aspect.height
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            drawLyricPosterCanvas(
                canvas = canvas,
                lines = lines,
                trackTitle = trackTitle,
                artistHandle = artistHandle,
                folderName = folderName,
                coverBitmap = coverBitmap,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options
            )
            outFile.parentFile?.mkdirs()
            FileOutputStream(tmpFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            if (outFile.exists()) outFile.delete()
            check(tmpFile.renameTo(outFile)) { "Failed to finalize PNG file." }
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            Result.failure(e)
        } finally {
            outBmp?.recycle()
        }
    }

    private fun drawLyricPosterCanvas(
        canvas: Canvas,
        lines: List<String>,
        trackTitle: String,
        artistHandle: String,
        folderName: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig,
        options: ExportCustomizationOptions
    ) {
        val w = aspect.width
        val h = aspect.height

        drawBackdrop(
            canvas = canvas,
            w = w,
            h = h,
            coverBitmap = coverBitmap,
            primaryArgb = accentPrimaryArgb,
            secondaryArgb = accentSecondaryArgb,
            angleDeg = accentAngleDeg,
            style = backdropStyle,
            backdropConfig = backdropConfig
        )

        // Frosted card container
        val cardPadX = (w * 0.085f)
        val cardTop = if (aspect == PosterAspect.STORY) h * 0.16f else h * 0.10f
        val cardBottom = if (aspect == PosterAspect.STORY) h * 0.84f else h * 0.90f
        val cardRect = RectF(cardPadX, cardTop, w - cardPadX, cardBottom)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top + 14f, cardRect.right, cardRect.bottom + 14f),
            56f, 56f, shadowPaint
        )

            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(208, 13, 16, 24)
            }
            canvas.drawRoundRect(cardRect, 52f, 52f, cardBgPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                shader = angledGradient(cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg)
            }
            canvas.drawRoundRect(cardRect, 52f, 52f, borderPaint)

            // Top row inside card: cover art + song title + folder (with unified 5dp ratio corners)
            val innerPad = 64f
            val headerTop = cardRect.top + innerPad
            val artSize = 112f
            val coverCorner = 4.5f
            if (coverBitmap != null) {
                drawRoundedBitmap(canvas, coverBitmap, RectF(cardRect.left + innerPad, headerTop, cardRect.left + innerPad + artSize, headerTop + artSize), coverCorner)
            } else {
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(
                        cardRect.left + innerPad, headerTop,
                        cardRect.left + innerPad + artSize, headerTop + artSize,
                        accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg
                    )
                }
                canvas.drawRoundRect(RectF(cardRect.left + innerPad, headerTop, cardRect.left + innerPad + artSize, headerTop + artSize), coverCorner, coverCorner, badgeBg)
                val monoTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 42f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val ch = trackTitle.trim().take(1).uppercase().ifEmpty { "♪" }
                canvas.drawText(ch, cardRect.left + innerPad + artSize / 2f, headerTop + 70f, monoTp)
            }

            val metaLeft = cardRect.left + innerPad + artSize + 28f
            val metaWidth = (cardRect.right - innerPad - metaLeft).toInt().coerceAtLeast(180)
            var titleHeight = 0f
            if (options.includeTrackTitle) {
                val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 36f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val safeTitle = trackTitle.ifBlank { "Untitled Track" }
                val titleLayout = StaticLayout.Builder.obtain(safeTitle, 0, safeTitle.length, titleTp, metaWidth)
                    .setMaxLines(2)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(metaLeft, headerTop + 10f)
                titleLayout.draw(canvas)
                canvas.restore()
                titleHeight = titleLayout.height.toFloat()
            }

            val subText = buildList {
                if (options.includeArtistHandle && artistHandle.isNotBlank()) add("@${artistHandle.removePrefix("@")}")
                if (options.includeFolderName && folderName.isNotBlank()) add(folderName)
            }.joinToString(" · ")
            if (subText.isNotBlank()) {
                val subTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(184, 194, 214)
                    textSize = 25f
                }
                val subBaseline = if (titleHeight > 0f) {
                    headerTop + 20f + titleHeight + 24f
                } else {
                    headerTop + artSize / 2f + 8f
                }
                canvas.drawText(subText.take(36), metaLeft, subBaseline, subTp)
            }

            // Quote marks & vertical accent bar
            val quoteTop = headerTop + artSize + 52f
            val footerY = cardRect.bottom - innerPad - 24f
            val maxLyricHeight = (footerY - quoteTop - 44f).coerceAtLeast(180f)
            val lyricText = lines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .ifBlank { "Selected lyric snippet" }

            val lyricAreaLeft = cardRect.left + innerPad + 24f
            val lyricAreaWidth = (cardRect.right - innerPad - lyricAreaLeft).toInt().coerceAtLeast(240)

            var chosenSize = if (aspect == PosterAspect.STORY) 56f else 48f
            var lyricLayout = buildLyricLayout(lyricText, chosenSize, lyricAreaWidth)
            while (lyricLayout.height > maxLyricHeight && chosenSize > 26f) {
                chosenSize -= 4f
                lyricLayout = buildLyricLayout(lyricText, chosenSize, lyricAreaWidth)
            }

            val quoteCenterY = quoteTop + ((maxLyricHeight - lyricLayout.height) / 2f).coerceAtLeast(0f)

            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = angledGradient(
                    cardRect.left + innerPad, quoteCenterY,
                    cardRect.left + innerPad + 8f, quoteCenterY + lyricLayout.height,
                    accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg
                )
            }
            canvas.drawRoundRect(
                RectF(cardRect.left + innerPad, quoteCenterY + 6f, cardRect.left + innerPad + 8f, quoteCenterY + lyricLayout.height - 6f),
                4f, 4f, barPaint
            )

            canvas.save()
            canvas.translate(lyricAreaLeft, quoteCenterY)
            lyricLayout.draw(canvas)
            canvas.restore()

            // Footer watermark
            val divPaint = Paint().apply {
                color = Color.argb(55, 255, 255, 255)
                strokeWidth = 2f
            }
            canvas.drawLine(cardRect.left + innerPad, footerY - 26f, cardRect.right - innerPad, footerY - 26f, divPaint)

            val brandTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(165, 178, 204)
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val leftBrand = if (options.includeArtistHandle && artistHandle.isNotBlank()) {
                "@${artistHandle.removePrefix("@")}"
            } else {
                "Lyric Snippet"
            }
            canvas.drawText(leftBrand, cardRect.left + innerPad, footerY + 12f, brandTp)
            val appMark = "ABSOLUTE ZERO"
            val mw = brandTp.measureText(appMark)
            canvas.drawText(appMark, cardRect.right - innerPad - mw, footerY + 12f, brandTp)
    }

    suspend fun renderProjectCardBitmap(
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        artistHandle: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        trackCoversById: Map<String, Bitmap> = emptyMap(),
        previewScale: Float = 1f
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        var outBmp: Bitmap? = null
        try {
            val scale = previewScale.coerceIn(0.25f, 1f)
            val w = aspect.width
            val h = aspect.height
            val outW = (w * scale).roundToInt().coerceAtLeast(1)
            val outH = (h * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            if (scale != 1f) {
                canvas.scale(scale, scale)
            }
            drawProjectCardCanvas(
                canvas = canvas,
                folder = folder,
                tracks = tracks,
                artistHandle = artistHandle,
                coverBitmap = coverBitmap,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options,
                trackCoversById = trackCoversById
            )
            Result.success(bmp)
        } catch (e: Exception) {
            outBmp?.recycle()
            Result.failure(e)
        }
    }

    suspend fun renderProjectCardToFile(
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        artistHandle: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        trackCoversById: Map<String, Bitmap> = emptyMap(),
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        var outBmp: Bitmap? = null
        val tmpFile = File(outFile.parentFile ?: outFile.absoluteFile.parentFile, "${outFile.name}.tmp")
        try {
            val w = aspect.width
            val h = aspect.height
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            drawProjectCardCanvas(
                canvas = canvas,
                folder = folder,
                tracks = tracks,
                artistHandle = artistHandle,
                coverBitmap = coverBitmap,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options,
                trackCoversById = trackCoversById
            )
            outFile.parentFile?.mkdirs()
            FileOutputStream(tmpFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            if (outFile.exists()) outFile.delete()
            check(tmpFile.renameTo(outFile)) { "Failed to finalize PNG file." }
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            Result.failure(e)
        } finally {
            outBmp?.recycle()
        }
    }

    private fun drawProjectCardCanvas(
        canvas: Canvas,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        artistHandle: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig,
        options: ExportCustomizationOptions,
        trackCoversById: Map<String, Bitmap>
    ) {
        val w = aspect.width
        val h = aspect.height

        drawBackdrop(
            canvas = canvas,
            w = w,
            h = h,
            coverBitmap = coverBitmap,
            primaryArgb = accentPrimaryArgb,
            secondaryArgb = accentSecondaryArgb,
            angleDeg = accentAngleDeg,
            style = backdropStyle,
            backdropConfig = backdropConfig
        )

        val cardPadX = w * 0.075f
        val cardTop = if (aspect == PosterAspect.STORY) h * 0.10f else h * 0.08f
        val cardBottom = if (aspect == PosterAspect.STORY) h * 0.90f else h * 0.92f
        val cardRect = RectF(cardPadX, cardTop, w - cardPadX, cardBottom)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top + 14f, cardRect.right, cardRect.bottom + 14f),
            52f, 52f, shadowPaint
        )

            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(214, 13, 16, 24)
            }
            canvas.drawRoundRect(cardRect, 48f, 48f, cardBgPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                shader = angledGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg
                )
            }
            canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

            val innerPad = 56f
            val contentLeft = cardRect.left + innerPad
            val contentRight = cardRect.right - innerPad
            val contentWidth = (contentRight - contentLeft).toInt()
            var cursorY = cardRect.top + innerPad

            // Top cover + project identity (compact smoothly for tall tracklists so every track stays legible)
            val denseList = options.includeTracklist && tracks.size > 14
            val veryDenseList = options.includeTracklist && tracks.size > 26
            val artSize = when {
                aspect == PosterAspect.STORY && veryDenseList -> 158f
                aspect == PosterAspect.STORY && denseList -> 182f
                aspect == PosterAspect.STORY -> 216f
                veryDenseList -> 124f
                denseList -> 148f
                else -> 188f
            }
            val artCorner = 8f
            val artRect = RectF(contentLeft, cursorY, contentLeft + artSize, cursorY + artSize)
            if (coverBitmap != null) {
                drawRoundedBitmap(canvas, coverBitmap, artRect, artCorner)
            } else {
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(
                        artRect.left, artRect.top, artRect.right, artRect.bottom,
                        accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg
                    )
                }
                canvas.drawRoundRect(artRect, artCorner, artCorner, boxPaint)
                val monoTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = artSize * 0.34f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val mono = folder.name.trim().take(2).uppercase().ifEmpty { "AZ" }
                canvas.drawText(mono, artRect.centerX(), artRect.centerY() + (artSize * 0.12f), monoTp)
            }

            val metaLeft = contentLeft + artSize + 30f
            val metaWidth = (contentRight - metaLeft).toInt().coerceAtLeast(220)
            var metaY = cursorY + 4f

            val eyebrowParts = buildList {
                add(folder.projectType().singularLabel.uppercase())
                if (options.includeStatus) add(folder.trackStatus().label.uppercase())
            }
            val eyeTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(184, 198, 224)
                textSize = 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(eyebrowParts.joinToString("  ·  "), metaLeft, metaY + 18f, eyeTp)
            metaY += 32f

            val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = if (aspect == PosterAspect.STORY) 44f else 40f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val safeTitle = folder.name.ifBlank { "Untitled Project" }
            val titleLayout = StaticLayout.Builder.obtain(safeTitle, 0, safeTitle.length, titleTp, metaWidth)
                .setMaxLines(2)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(metaLeft, metaY)
            titleLayout.draw(canvas)
            canvas.restore()
            metaY += titleLayout.height + 12f

            if (options.includeArtistHandle && artistHandle.isNotBlank()) {
                val handleTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(198, 208, 226)
                    textSize = 25f
                }
                canvas.drawText("@${artistHandle.removePrefix("@")}".take(32), metaLeft, metaY + 20f, handleTp)
                metaY += 34f
            }

            val avgBpm = tracks.mapNotNull { t -> t.bpm.takeIf { it in 20L..300L } }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()

            val detailLine = buildList {
                add("${tracks.size} track${if (tracks.size == 1) "" else "s"}")
                if (options.includeBpm && avgBpm != null) add("Avg $avgBpm BPM")
                if (options.includeGenre && folder.genre.isNotBlank()) add(folder.genre)
                if (options.includeMood && folder.mood.isNotBlank()) add(folder.mood)
                if (options.includeTargetDate && folder.targetDate.isNotBlank()) add("Target ${folder.targetDate}")
            }.joinToString(" · ")

            if (detailLine.isNotBlank()) {
                val detTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(154, 166, 188)
                    textSize = 22f
                }
                val detLayout = StaticLayout.Builder.obtain(detailLine, 0, detailLine.length, detTp, metaWidth)
                    .setMaxLines(2)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(metaLeft, metaY)
                detLayout.draw(canvas)
                canvas.restore()
                metaY += detLayout.height + 8f
            }

            cursorY = maxOf(cursorY + artSize, metaY) + 34f
            val divPaint = Paint().apply {
                color = Color.argb(48, 255, 255, 255)
                strokeWidth = 2f
            }
            canvas.drawLine(contentLeft, cursorY, contentRight, cursorY, divPaint)
            cursorY += 28f

            val footerY = cardRect.bottom - innerPad - 18f
            val bodyLimitY = footerY - 38f

            // Optional Project Notes box
            if (options.includeNotes && folder.notes.isNotBlank() && cursorY + 72f < bodyLimitY) {
                val noteFont = if (veryDenseList) 19f else 23f
                val noteTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(212, 220, 236)
                    textSize = noteFont
                }
                val noteText = folder.notes.trim().take(240)
                val maxNoteLines = when {
                    veryDenseList && aspect == PosterAspect.SQUARE -> 1
                    denseList && aspect == PosterAspect.SQUARE -> 1
                    aspect == PosterAspect.STORY && !veryDenseList -> 4
                    else -> 2
                }
                val noteLayout = StaticLayout.Builder.obtain(noteText, 0, noteText.length, noteTp, contentWidth - 40)
                    .setMaxLines(maxNoteLines)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setLineSpacing(3f, 1.12f)
                    .setIncludePad(false)
                    .build()
                val padV = if (denseList) 11f else 16f
                val boxH = noteLayout.height + padV * 2f
                val reserveForTracks = if (options.includeTracklist && tracks.isNotEmpty()) 140f else 0f
                if (cursorY + boxH + reserveForTracks < bodyLimitY) {
                    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(34, 255, 255, 255)
                    }
                    canvas.drawRoundRect(RectF(contentLeft, cursorY, contentRight, cursorY + boxH), 20f, 20f, boxPaint)
                    canvas.save()
                    canvas.translate(contentLeft + 20f, cursorY + padV)
                    noteLayout.draw(canvas)
                    canvas.restore()
                    cursorY += boxH + if (denseList) 16f else 26f
                }
            }

            // Optional Tracklist Preview — auto-scaled so every single track is shown
            if (options.includeTracklist && tracks.isNotEmpty() && cursorY + 48f < bodyLimitY) {
                val secTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(176, 188, 212)
                    textSize = if (veryDenseList) 19f else 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText("TRACKLIST", contentLeft, cursorY + secTp.textSize * 0.9f, secTp)
                cursorY += if (veryDenseList) 28f else 38f

                val rows = tracks.mapIndexed { idx, t ->
                    val rightStat = buildList {
                        if (options.includeBpm && t.bpm in 20L..300L) add("${t.bpm} BPM")
                        if (options.includeStatus) add(t.trackStatus().label)
                    }.joinToString(" · ")
                    PosterTrackRow(
                        index = idx + 1,
                        title = t.name.ifBlank { "Untitled" },
                        rightMeta = rightStat,
                        coverBitmap = trackCoversById[t.id]
                    )
                }
                drawAutoScaledTracklist(
                    canvas = canvas,
                    items = rows,
                    left = contentLeft,
                    top = cursorY,
                    right = contentRight,
                    bottom = bodyLimitY
                )
            }

            // Footer bar
            canvas.drawLine(contentLeft, footerY - 24f, contentRight, footerY - 24f, divPaint)
            val brandTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(165, 178, 204)
                textSize = 23f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val leftText = if (options.includeArtistHandle && artistHandle.isNotBlank()) {
                "@${artistHandle.removePrefix("@")}"
            } else {
                folder.projectType().singularLabel
            }
            canvas.drawText(leftText, contentLeft, footerY + 12f, brandTp)
            val appMark = "ABSOLUTE ZERO"
            val mw = brandTp.measureText(appMark)
            canvas.drawText(appMark, contentRight - mw, footerY + 12f, brandTp)
    }

    suspend fun renderSetlistCardBitmap(
        setlist: SetlistItem,
        orderedEntries: List<SetlistTrackEntry>,
        artistHandle: String,
        heroCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap> = emptyMap(),
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        previewScale: Float = 1f
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        var outBmp: Bitmap? = null
        try {
            val scale = previewScale.coerceIn(0.25f, 1f)
            val w = aspect.width
            val h = aspect.height
            val outW = (w * scale).roundToInt().coerceAtLeast(1)
            val outH = (h * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            if (scale != 1f) {
                canvas.scale(scale, scale)
            }
            drawSetlistCardCanvas(
                canvas = canvas,
                setlist = setlist,
                orderedEntries = orderedEntries,
                artistHandle = artistHandle,
                heroCoverBitmap = heroCoverBitmap,
                trackCoversById = trackCoversById,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options
            )
            Result.success(bmp)
        } catch (e: Exception) {
            outBmp?.recycle()
            Result.failure(e)
        }
    }

    suspend fun renderSetlistCardToFile(
        setlist: SetlistItem,
        orderedEntries: List<SetlistTrackEntry>,
        artistHandle: String,
        heroCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap> = emptyMap(),
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig(),
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        var outBmp: Bitmap? = null
        val tmpFile = File(outFile.parentFile ?: outFile.absoluteFile.parentFile, "${outFile.name}.tmp")
        try {
            val w = aspect.width
            val h = aspect.height
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBmp = bmp
            val canvas = Canvas(bmp)
            drawSetlistCardCanvas(
                canvas = canvas,
                setlist = setlist,
                orderedEntries = orderedEntries,
                artistHandle = artistHandle,
                heroCoverBitmap = heroCoverBitmap,
                trackCoversById = trackCoversById,
                accentPrimaryArgb = accentPrimaryArgb,
                accentSecondaryArgb = accentSecondaryArgb,
                accentAngleDeg = accentAngleDeg,
                aspect = aspect,
                backdropStyle = backdropStyle,
                backdropConfig = backdropConfig,
                options = options
            )
            outFile.parentFile?.mkdirs()
            FileOutputStream(tmpFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            if (outFile.exists()) outFile.delete()
            check(tmpFile.renameTo(outFile)) { "Failed to finalize PNG file." }
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            Result.failure(e)
        } finally {
            outBmp?.recycle()
        }
    }

    private fun drawSetlistCardCanvas(
        canvas: Canvas,
        setlist: SetlistItem,
        orderedEntries: List<SetlistTrackEntry>,
        artistHandle: String,
        heroCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap>,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        accentAngleDeg: Int,
        aspect: PosterAspect,
        backdropStyle: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig,
        options: ExportCustomizationOptions
    ) {
        val w = aspect.width
        val h = aspect.height

        val uniqueCovers = orderedEntries.mapNotNull { trackCoversById[it.trackId] }.distinct()
        val backdropCover = heroCoverBitmap ?: uniqueCovers.firstOrNull()
        drawBackdrop(
            canvas = canvas,
            w = w,
            h = h,
            coverBitmap = backdropCover,
            primaryArgb = accentPrimaryArgb,
            secondaryArgb = accentSecondaryArgb,
            angleDeg = accentAngleDeg,
            style = backdropStyle,
            backdropConfig = backdropConfig
        )

        val cardPadX = w * 0.075f
        val cardTop = if (aspect == PosterAspect.STORY) h * 0.10f else h * 0.08f
        val cardBottom = if (aspect == PosterAspect.STORY) h * 0.90f else h * 0.92f
        val cardRect = RectF(cardPadX, cardTop, w - cardPadX, cardBottom)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(cardRect.left, cardRect.top + 14f, cardRect.right, cardRect.bottom + 14f),
            52f, 52f, shadowPaint
        )
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(214, 13, 16, 24)
            }
            canvas.drawRoundRect(cardRect, 48f, 48f, cardBgPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                shader = angledGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    accentPrimaryArgb, accentSecondaryArgb, accentAngleDeg
                )
            }
            canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

            val innerPad = 56f
            val contentLeft = cardRect.left + innerPad
            val contentRight = cardRect.right - innerPad
            val contentWidth = (contentRight - contentLeft).toInt()
            var cursorY = cardRect.top + innerPad

            val denseList = options.includeTracklist && orderedEntries.size > 14
            val veryDenseList = options.includeTracklist && orderedEntries.size > 26
            val artSize = when {
                aspect == PosterAspect.STORY && veryDenseList -> 158f
                aspect == PosterAspect.STORY && denseList -> 182f
                aspect == PosterAspect.STORY -> 216f
                veryDenseList -> 124f
                denseList -> 148f
                else -> 188f
            }
            val artRect = RectF(contentLeft, cursorY, contentLeft + artSize, cursorY + artSize)
            drawCoverMosaicOrMonogram(
                canvas = canvas,
                rect = artRect,
                cornerRadius = 8f,
                covers = uniqueCovers,
                fallbackBitmap = heroCoverBitmap,
                monogram = setlist.title.trim().take(2).uppercase().ifEmpty { "SL" },
                primaryArgb = accentPrimaryArgb,
                secondaryArgb = accentSecondaryArgb,
                angleDeg = accentAngleDeg
            )

            val metaLeft = contentLeft + artSize + 30f
            val metaWidth = (contentRight - metaLeft).toInt().coerceAtLeast(220)
            var metaY = cursorY + 4f

            val eyeTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(184, 198, 224)
                textSize = 21f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("LIVE SETLIST  ·  ${setlist.sortModeEnum().label.uppercase()}", metaLeft, metaY + 18f, eyeTp)
            metaY += 32f

            val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = if (aspect == PosterAspect.STORY) 44f else 39f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val safeTitle = setlist.title.ifBlank { "Untitled Setlist" }
            val titleLayout = StaticLayout.Builder.obtain(safeTitle, 0, safeTitle.length, titleTp, metaWidth)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(metaLeft, metaY)
            titleLayout.draw(canvas)
            canvas.restore()
            metaY += titleLayout.height + 12f

            if (options.includeArtistHandle && artistHandle.isNotBlank()) {
                val handleTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(198, 208, 226)
                    textSize = 24f
                }
                canvas.drawText("@${artistHandle.removePrefix("@")}".take(32), metaLeft, metaY + 19f, handleTp)
                metaY += 32f
            }

            val avgBpm = orderedEntries.mapNotNull { e -> e.bpm.takeIf { it in 20L..300L } }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()
            val detailLine = buildList {
                add("${orderedEntries.size} song${if (orderedEntries.size == 1) "" else "s"}")
                if (options.includeTargetDate && setlist.venueOrDate.isNotBlank()) add(setlist.venueOrDate)
                if (options.includeBpm && avgBpm != null) add("Avg $avgBpm BPM")
            }.joinToString(" · ")
            if (detailLine.isNotBlank()) {
                val detTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(154, 166, 188)
                    textSize = 22f
                }
                val detLayout = StaticLayout.Builder.obtain(detailLine, 0, detailLine.length, detTp, metaWidth)
                    .setMaxLines(2)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(metaLeft, metaY)
                detLayout.draw(canvas)
                canvas.restore()
                metaY += detLayout.height + 8f
            }

            cursorY = maxOf(cursorY + artSize, metaY) + if (denseList) 22f else 32f
            val divPaint = Paint().apply {
                color = Color.argb(48, 255, 255, 255)
                strokeWidth = 2f
            }
            canvas.drawLine(contentLeft, cursorY, contentRight, cursorY, divPaint)
            cursorY += if (denseList) 18f else 26f

            val footerY = cardRect.bottom - innerPad - 18f
            val bodyLimitY = footerY - 38f

            if (options.includeNotes && setlist.notes.isNotBlank() && cursorY + 72f < bodyLimitY) {
                val noteTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(212, 220, 236)
                    textSize = if (veryDenseList) 19f else 23f
                }
                val noteText = setlist.notes.trim().take(260)
                val maxNoteLines = when {
                    denseList && aspect == PosterAspect.SQUARE -> 1
                    aspect == PosterAspect.STORY && !veryDenseList -> 4
                    else -> 2
                }
                val noteLayout = StaticLayout.Builder.obtain(noteText, 0, noteText.length, noteTp, contentWidth - 40)
                    .setMaxLines(maxNoteLines)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setLineSpacing(3f, 1.12f)
                    .setIncludePad(false)
                    .build()
                val padV = if (denseList) 11f else 16f
                val boxH = noteLayout.height + padV * 2f
                val reserveForTracks = if (options.includeTracklist && orderedEntries.isNotEmpty()) 140f else 0f
                if (cursorY + boxH + reserveForTracks < bodyLimitY) {
                    val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(34, 255, 255, 255)
                    }
                    canvas.drawRoundRect(RectF(contentLeft, cursorY, contentRight, cursorY + boxH), 20f, 20f, boxPaint)
                    canvas.save()
                    canvas.translate(contentLeft + 20f, cursorY + padV)
                    noteLayout.draw(canvas)
                    canvas.restore()
                    cursorY += boxH + if (denseList) 16f else 24f
                }
            }

            if (options.includeTracklist && orderedEntries.isNotEmpty() && cursorY + 48f < bodyLimitY) {
                val secTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(176, 188, 212)
                    textSize = if (veryDenseList) 19f else 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText("RUNNING ORDER", contentLeft, cursorY + secTp.textSize * 0.9f, secTp)
                cursorY += if (veryDenseList) 28f else 38f

                val rows = orderedEntries.mapIndexed { idx, entry ->
                    val rightStat = buildList {
                        if (options.includeFolderName && entry.folderName.isNotBlank()) add(entry.folderName)
                        if (options.includeBpm && entry.bpm in 20L..300L) add("${entry.bpm} BPM")
                        if (options.includeGenre && entry.genre.isNotBlank()) add(entry.genre)
                    }.joinToString(" · ")
                    PosterTrackRow(
                        index = idx + 1,
                        title = entry.trackName.ifBlank { "Untitled" },
                        rightMeta = rightStat,
                        coverBitmap = trackCoversById[entry.trackId]
                    )
                }
                drawAutoScaledTracklist(
                    canvas = canvas,
                    items = rows,
                    left = contentLeft,
                    top = cursorY,
                    right = contentRight,
                    bottom = bodyLimitY
                )
            }

            canvas.drawLine(contentLeft, footerY - 24f, contentRight, footerY - 24f, divPaint)
            val brandTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(165, 178, 204)
                textSize = 23f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val leftText = if (options.includeArtistHandle && artistHandle.isNotBlank()) {
                "@${artistHandle.removePrefix("@")}"
            } else {
                "Setlist"
            }
            canvas.drawText(leftText, contentLeft, footerY + 12f, brandTp)
            val appMark = "ABSOLUTE ZERO"
            canvas.drawText(appMark, contentRight - brandTp.measureText(appMark), footerY + 12f, brandTp)
    }

    private data class PosterTrackRow(
        val index: Int,
        val title: String,
        val rightMeta: String,
        val coverBitmap: Bitmap? = null
    )

    private fun drawCoverMosaicOrMonogram(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        covers: List<Bitmap>,
        fallbackBitmap: Bitmap?,
        monogram: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        angleDeg: Int
    ) {
        when {
            covers.size >= 2 -> {
                val clipPath = Path().apply {
                    addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
                }
                val seam = 3f
                val halfW = (rect.width() - seam) / 2f
                val halfH = (rect.height() - seam) / 2f
                val tiles = when (covers.size) {
                    2 -> listOf(covers[0], covers[1], covers[1], covers[0])
                    3 -> listOf(covers[0], covers[1], covers[2], covers[0])
                    else -> covers.take(4)
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 22, 32) }
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawRect(rect, bgPaint)
                tiles.forEachIndexed { idx, tile ->
                    val col = idx % 2
                    val row = idx / 2
                    val tLeft = rect.left + col * (halfW + seam)
                    val tTop = rect.top + row * (halfH + seam)
                    drawRoundedBitmap(canvas, tile, RectF(tLeft, tTop, tLeft + halfW, tTop + halfH), 0f)
                }
                canvas.restore()
            }
            covers.size == 1 -> drawRoundedBitmap(canvas, covers.first(), rect, cornerRadius)
            fallbackBitmap != null -> drawRoundedBitmap(canvas, fallbackBitmap, rect, cornerRadius)
            else -> {
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        primaryArgb, secondaryArgb, angleDeg
                    )
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, boxPaint)
                val monoTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = rect.width() * 0.34f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(monogram, rect.centerX(), rect.centerY() + (rect.height() * 0.12f), monoTp)
            }
        }
    }

    /**
     * Dynamically scales row height, typography, thumbnails, and column count so 100%
     * of [items] fit strictly within [left, top, right, bottom] without dropping tracks.
     */
    private fun drawAutoScaledTracklist(
        canvas: Canvas,
        items: List<PosterTrackRow>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        val total = items.size
        if (total == 0) return
        val availW = (right - left).coerceAtLeast(140f)
        val availH = (bottom - top).coerceAtLeast(48f)
        val colGap = 14f

        fun pitchFor(cols: Int): Float {
            val rows = ceil(total.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)
            return availH / rows.toFloat()
        }

        val maxCols = (1..4).lastOrNull { c ->
            (availW - colGap * (c - 1)) / c >= 180f
        } ?: 1

        val cols = when {
            pitchFor(1) >= 34f || maxCols == 1 -> 1
            else -> (2..maxCols).firstOrNull { pitchFor(it) >= 30f } ?: maxCols
        }

        val rowsPerCol = ceil(total.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)
        val colW = (availW - colGap * (cols - 1)) / cols.toFloat()
        val rawPitch = (availH / rowsPerCol.toFloat()).coerceAtMost(56f)
        val rowGap = (rawPitch * 0.17f).coerceIn(1.5f, 10f)
        val pillH = (rawPitch - rowGap).coerceAtLeast(5.5f)
        val corner = (pillH * 0.28f).coerceIn(3f, 14f)
        val padX = (pillH * 0.34f).coerceIn(5f, 18f)

        val titleSize = (pillH * 0.50f).coerceIn(6.5f, 25f)
        val numSize = (pillH * 0.43f).coerceIn(6f, 22f)
        val metaSize = (pillH * 0.38f).coerceIn(5.8f, 19.5f)
        val anyCover = items.any { it.coverBitmap != null }
        val thumbSize = if (anyCover && pillH >= 18f) {
            (pillH - (pillH * 0.22f).coerceIn(3f, 10f)).coerceAtMost(36f)
        } else {
            0f
        }
        val thumbCorner = (thumbSize * 0.14f).coerceIn(1.8f, 4.5f)
        val elemGap = (pillH * 0.22f).coerceIn(4f, 12f)

        val rowBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 255, 255) }
        val numTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(164, 178, 204)
            textSize = numSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(170, 182, 204)
            textSize = metaSize
        }

        val indexDigits = if (total >= 100) 3 else 2
        val sampleIndex = "0".repeat(indexDigits)
        val indexSlotW = numTp.measureText(sampleIndex)

        val numCenterOffset = -(numTp.descent() + numTp.ascent()) / 2f
        val titleCenterOffset = -(titleTp.descent() + titleTp.ascent()) / 2f
        val metaCenterOffset = -(metaTp.descent() + metaTp.ascent()) / 2f

        items.forEachIndexed { idx, row ->
            val col = idx / rowsPerCol
            val rowInCol = idx % rowsPerCol
            val rLeft = left + col * (colW + colGap)
            val rRight = rLeft + colW
            val rTop = top + rowInCol * rawPitch
            val rBot = rTop + pillH
            val cy = (rTop + rBot) / 2f

            canvas.drawRoundRect(RectF(rLeft, rTop, rRight, rBot), corner, corner, rowBg)

            var xCursor = rLeft + padX
            val numStr = String.format(Locale.US, "%0${indexDigits}d", row.index)
            canvas.drawText(numStr, xCursor, cy + numCenterOffset, numTp)
            xCursor += indexSlotW + elemGap

            if (thumbSize > 0f) {
                val bmp = row.coverBitmap
                if (bmp != null) {
                    val tTop = cy - thumbSize / 2f
                    drawRoundedBitmap(canvas, bmp, RectF(xCursor, tTop, xCursor + thumbSize, tTop + thumbSize), thumbCorner)
                }
                xCursor += thumbSize + elemGap
            }

            var rightEdge = rRight - padX
            if (row.rightMeta.isNotBlank() && cols <= 2 && metaSize >= 10f) {
                val maxMetaW = (rightEdge - xCursor) * 0.36f
                if (maxMetaW >= 54f && (rightEdge - xCursor) >= 150f) {
                    val fittedMeta = TextUtils.ellipsize(row.rightMeta, metaTp, maxMetaW, TextUtils.TruncateAt.END).toString()
                    if (fittedMeta.isNotBlank()) {
                        val mw = metaTp.measureText(fittedMeta)
                        canvas.drawText(fittedMeta, rightEdge - mw, cy + metaCenterOffset, metaTp)
                        rightEdge -= mw + elemGap
                    }
                }
            }

            val titleAvailW = (rightEdge - xCursor).coerceAtLeast(16f)
            val fittedTitle = TextUtils.ellipsize(row.title.ifBlank { "Untitled" }, titleTp, titleAvailW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(fittedTitle, xCursor, cy + titleCenterOffset, titleTp)
        }
    }

    private fun buildLyricLayout(text: String, fontSize: Float, widthPx: Int): StaticLayout {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = fontSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1.18f)
            .setIncludePad(false)
            .build()
    }

    fun extractDominantColorFromPixels(pixels: IntArray, fallbackArgb: Int = Color.rgb(34, 46, 78)): Int {
        if (pixels.isEmpty()) return fallbackArgb
        val bucketScore = HashMap<Int, Double>()
        val bucketR = HashMap<Int, Long>()
        val bucketG = HashMap<Int, Long>()
        val bucketB = HashMap<Int, Long>()
        val bucketCount = HashMap<Int, Int>()
        val hsv = FloatArray(3)

        pixels.forEach { px ->
            val a = Color.alpha(px)
            if (a < 80) return@forEach
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valBright = hsv[2]
            // Down-weight near-black or near-white unless no saturated pixels exist
            val weight = when {
                valBright < 0.08f || (valBright > 0.96f && sat < 0.08f) -> 0.15
                else -> 1.0 + sat * 2.8
            }
            val qKey = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
            bucketScore[qKey] = (bucketScore[qKey] ?: 0.0) + weight
            bucketR[qKey] = (bucketR[qKey] ?: 0L) + r.toLong()
            bucketG[qKey] = (bucketG[qKey] ?: 0L) + g.toLong()
            bucketB[qKey] = (bucketB[qKey] ?: 0L) + b.toLong()
            bucketCount[qKey] = (bucketCount[qKey] ?: 0) + 1
        }
        val bestKey = bucketScore.maxByOrNull { it.value }?.key ?: return fallbackArgb
        val cnt = (bucketCount[bestKey] ?: 1).coerceAtLeast(1)
        val avgR = ((bucketR[bestKey] ?: 0L) / cnt).toInt().coerceIn(0, 255)
        val avgG = ((bucketG[bestKey] ?: 0L) / cnt).toInt().coerceIn(0, 255)
        val avgB = ((bucketB[bestKey] ?: 0L) / cnt).toInt().coerceIn(0, 255)
        return Color.rgb(avgR, avgG, avgB)
    }

    fun extractDominantColor(bitmap: Bitmap?, fallbackArgb: Int = Color.rgb(34, 46, 78)): Int {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return fallbackArgb
        val sampleSize = 24
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        return try {
            val pixels = IntArray(sampleSize * sampleSize)
            scaled.getPixels(pixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
            extractDominantColorFromPixels(pixels, fallbackArgb)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun drawBackdrop(
        canvas: Canvas,
        w: Int,
        h: Int,
        coverBitmap: Bitmap?,
        primaryArgb: Int,
        secondaryArgb: Int,
        angleDeg: Int,
        style: PosterBackdropStyle,
        backdropConfig: PosterBackdropConfig = PosterBackdropConfig()
    ) {
        when (style) {
            PosterBackdropStyle.COVER_COLOR -> {
                val dominant = extractDominantColor(coverBitmap, primaryArgb)
                val dr = Color.red(dominant)
                val dg = Color.green(dominant)
                val db = Color.blue(dominant)
                val brightColor = Color.rgb(
                    (dr * 0.88f + 24f).roundToInt().coerceIn(0, 255),
                    (dg * 0.88f + 24f).roundToInt().coerceIn(0, 255),
                    (db * 0.88f + 24f).roundToInt().coerceIn(0, 255)
                )
                val deepColor = Color.rgb(
                    (dr * 0.42f + 10f).roundToInt().coerceIn(0, 255),
                    (dg * 0.42f + 10f).roundToInt().coerceIn(0, 255),
                    (db * 0.42f + 14f).roundToInt().coerceIn(0, 255)
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(0f, 0f, w.toFloat(), h.toFloat(), brightColor, deepColor, angleDeg)
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                canvas.drawColor(Color.argb(46, 8, 10, 16))
            }
            PosterBackdropStyle.GRADIENT -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(0f, 0f, w.toFloat(), h.toFloat(), primaryArgb, secondaryArgb, angleDeg)
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
                canvas.drawColor(Color.argb(72, 8, 10, 16))
            }
            PosterBackdropStyle.COVER_BLEND -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(0f, 0f, w.toFloat(), h.toFloat(), primaryArgb, secondaryArgb, angleDeg)
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

                if (coverBitmap != null) {
                    val tinyW = 28
                    val tinyH = ((h.toFloat() / w.toFloat()) * tinyW).roundToInt().coerceAtLeast(28)
                    val blurredSmall = Bitmap.createScaledBitmap(coverBitmap, tinyW, tinyH, true)
                    val srcRect = Rect(0, 0, blurredSmall.width, blurredSmall.height)
                    val dstRect = RectF(0f, 0f, w.toFloat(), h.toFloat())
                    val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        alpha = 215
                    }
                    canvas.drawBitmap(blurredSmall, srcRect, dstRect, artPaint)
                    blurredSmall.recycle()

                    val tintOverlay = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = angledGradient(
                            0f, 0f, w.toFloat(), h.toFloat(),
                            Color.argb(135, Color.red(primaryArgb), Color.green(primaryArgb), Color.blue(primaryArgb)),
                            Color.argb(145, 10, 12, 18),
                            angleDeg
                        )
                    }
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), tintOverlay)
                } else {
                    canvas.drawColor(Color.argb(70, 8, 10, 16))
                }
            }
            PosterBackdropStyle.SOLID_COLOR -> {
                canvas.drawColor(Color.argb(255, Color.red(backdropConfig.solidColorArgb), Color.green(backdropConfig.solidColorArgb), Color.blue(backdropConfig.solidColorArgb)))
            }
            PosterBackdropStyle.CUSTOM_GRADIENT -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = angledGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        backdropConfig.gradientStartArgb,
                        backdropConfig.gradientEndArgb,
                        backdropConfig.gradientAngleDeg
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            }
            PosterBackdropStyle.CUSTOM_IMAGE -> {
                val img = backdropConfig.customImageBitmap
                if (img != null && !img.isRecycled && img.width > 0 && img.height > 0) {
                    val scale = maxOf(w.toFloat() / img.width.toFloat(), h.toFloat() / img.height.toFloat())
                    val dw = img.width * scale
                    val dh = img.height * scale
                    val left = (w - dw) * 0.5f
                    val top = (h - dh) * 0.5f
                    canvas.drawBitmap(
                        img,
                        Rect(0, 0, img.width, img.height),
                        RectF(left, top, left + dw, top + dh),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    // Subtle dark scrim so the frosted card stands out sharply against bright photos
                    canvas.drawColor(Color.argb(96, 8, 10, 16))
                } else {
                    val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = angledGradient(0f, 0f, w.toFloat(), h.toFloat(), primaryArgb, secondaryArgb, angleDeg)
                    }
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fallbackPaint)
                    canvas.drawColor(Color.argb(90, 8, 10, 16))
                }
            }
        }
    }

    private fun angledGradient(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        c1: Int,
        c2: Int,
        angleDeg: Int
    ): LinearGradient {
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val rad = Math.toRadians((((angleDeg % 360) + 360) % 360).toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val cx = left + w * 0.5f
        val cy = top + h * 0.5f
        val half = ((abs(dx) * w) + (abs(dy) * h)) * 0.5f
        return LinearGradient(
            cx - dx * half, cy - dy * half,
            cx + dx * half, cy + dy * half,
            c1, c2, Shader.TileMode.CLAMP
        )
    }

    private fun drawRoundedBitmap(canvas: Canvas, bitmap: Bitmap, rect: RectF, radius: Float) {
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        val scale = maxOf(rect.width() / bitmap.width, rect.height() / bitmap.height)
        val dw = bitmap.width * scale
        val dh = bitmap.height * scale
        val l = rect.centerX() - dw / 2f
        val t = rect.centerY() - dh / 2f
        canvas.drawBitmap(
            bitmap,
            Rect(0, 0, bitmap.width, bitmap.height),
            RectF(l, t, l + dw, t + dh),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        canvas.restore()
    }
}
