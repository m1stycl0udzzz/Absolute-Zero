package com.example.export

import android.content.Context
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
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.data.model.LyricAnalyzer
import com.example.data.model.ProjectFolder
import com.example.data.model.PublicProfile
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.SongReference
import com.example.data.model.TrackItem
import com.example.ui.theme.HslColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

object PdfExportEngine {
    private const val PAGE_W = 612
    private const val PAGE_H = 792
    private const val MARGIN_X = 42f
    private const val CONTENT_W = PAGE_W - MARGIN_X * 2f
    private const val TOP_START_Y = 52f
    private const val FOOTER_LIMIT_Y = PAGE_H - 48f

    private fun hslToArgb(h: Int, s: Int, l: Int): Int {
        val color = HslColor(h, s, l).toComposeColor()
        return Color.argb(
            255,
            (color.red * 255f).roundToInt().coerceIn(0, 255),
            (color.green * 255f).roundToInt().coerceIn(0, 255),
            (color.blue * 255f).roundToInt().coerceIn(0, 255)
        )
    }

    private class PagedPdfSession(
        private val headerTitle: String,
        private val accentPrimary: Int,
        private val accentSecondary: Int
    ) {
        val document = PdfDocument()
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        var canvas: Canvas = Canvas()
            private set
        var cursorY: Float = TOP_START_Y

        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 128, 145)
            textSize = 9f
        }
        private val topHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 118, 134)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        fun startPage(drawTopHeader: Boolean = true) {
            finishCurrentPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            val page = document.startPage(info)
            currentPage = page
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Top accent strip
            val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, PAGE_W.toFloat(), 0f,
                    accentPrimary, accentSecondary, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 6f, stripPaint)

            if (drawTopHeader && pageNumber > 1 && headerTitle.isNotBlank()) {
                canvas.drawText(headerTitle.take(64), MARGIN_X, 26f, topHeaderPaint)
                val lineP = Paint().apply {
                    color = Color.rgb(228, 232, 240)
                    strokeWidth = 0.8f
                }
                canvas.drawLine(MARGIN_X, 32f, PAGE_W - MARGIN_X, 32f, lineP)
                cursorY = 48f
            } else {
                cursorY = 34f
            }
        }

        fun ensureSpace(neededHeight: Float) {
            if (currentPage == null) {
                startPage(drawTopHeader = true)
                return
            }
            if (cursorY + neededHeight > FOOTER_LIMIT_Y) {
                startPage(drawTopHeader = true)
            }
        }

        private fun finishCurrentPage() {
            val page = currentPage ?: return
            val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())
            val rulePaint = Paint().apply {
                color = Color.rgb(228, 232, 240)
                strokeWidth = 0.8f
            }
            canvas.drawLine(MARGIN_X, PAGE_H - 36f, PAGE_W - MARGIN_X, PAGE_H - 36f, rulePaint)
            canvas.drawText("Absolute Zero · $dateStr", MARGIN_X, PAGE_H - 20f, footerPaint)
            val pageText = "Page $pageNumber"
            val tw = footerPaint.measureText(pageText)
            canvas.drawText(pageText, PAGE_W - MARGIN_X - tw, PAGE_H - 20f, footerPaint)
            document.finishPage(page)
            currentPage = null
        }

        fun writeToFile(outFile: File) {
            finishCurrentPage()
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                document.writeTo(fos)
            }
            document.close()
        }

        fun closeQuietly() {
            runCatching { finishCurrentPage() }
            runCatching { document.close() }
        }
    }

    private fun buildLayout(text: CharSequence, paint: TextPaint, widthPx: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(40))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2.5f, 1.15f)
            .setIncludePad(false)
            .build()

    private fun drawRoundedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        rect: RectF,
        cornerRadius: Float
    ) {
        val path = android.graphics.Path().apply {
            addRoundRect(rect, cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        val scale = maxOf(rect.width() / bitmap.width, rect.height() / bitmap.height)
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = rect.centerX() - drawW / 2f
        val top = rect.centerY() - drawH / 2f
        val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
        val dstRect = RectF(left, top, left + drawW, top + drawH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
        canvas.restore()
    }

    private fun drawPill(
        canvas: Canvas,
        x: Float,
        y: Float,
        label: String,
        bgColor: Int,
        textColor: Int
    ): Float {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tw = tp.measureText(label)
        val w = tw + 16f
        val h = 18f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), 9f, 9f, bgPaint)
        canvas.drawText(label, x + 8f, y + 12.5f, tp)
        return x + w + 6f
    }

    private fun measurePillWidth(label: String): Float {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        return tp.measureText(label) + 16f
    }

    suspend fun generateTrackPdf(
        context: Context,
        track: TrackItem,
        folderName: String,
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        ownerHandle: String,
        coverBitmap: Bitmap?,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val session = PagedPdfSession(
            headerTitle = track.name.ifBlank { "Untitled Track" },
            accentPrimary = accentPrimaryArgb,
            accentSecondary = accentSecondaryArgb
        )
        try {
            session.startPage(drawTopHeader = false)
            renderTrackIntoSession(
                session = session,
                track = track,
                trackIndexLabel = null,
                folderName = folderName,
                options = options,
                ownerHandle = ownerHandle,
                coverBitmap = coverBitmap,
                accentPrimary = accentPrimaryArgb,
                accentSecondary = accentSecondaryArgb
            )
            session.writeToFile(outFile)
            Result.success(outFile)
        } catch (e: Exception) {
            session.closeQuietly()
            Result.failure(e)
        }
    }

    suspend fun generateFolderBookletPdf(
        context: Context,
        folder: ProjectFolder,
        tracks: List<TrackItem>,
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        ownerHandle: String,
        folderCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap>,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val session = PagedPdfSession(
            headerTitle = "${folder.name.ifBlank { "Untitled Project" }} · Lyric Booklet",
            accentPrimary = accentPrimaryArgb,
            accentSecondary = accentSecondaryArgb
        )
        try {
            // Cover Page
            session.startPage(drawTopHeader = false)
            val canvas = session.canvas
            var y = if (options.includeTracklist && tracks.size > 20) 32f else 46f
            val compactCover = options.includeTracklist && tracks.size > 16
            val veryCompactCover = options.includeTracklist && tracks.size > 28

            if (folderCoverBitmap != null) {
                val artSize = when {
                    veryCompactCover -> 96f
                    compactCover -> 132f
                    else -> 180f
                }
                val artLeft = (PAGE_W - artSize) / 2f
                drawRoundedBitmap(canvas, folderCoverBitmap, RectF(artLeft, y, artLeft + artSize, y + artSize), 4.5f)
                y += artSize + if (compactCover) 14f else 24f
            } else {
                val boxSize = when {
                    veryCompactCover -> 86f
                    compactCover -> 112f
                    else -> 140f
                }
                val boxLeft = (PAGE_W - boxSize) / 2f
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxLeft, y, boxLeft + boxSize, y + boxSize,
                        accentPrimaryArgb, accentSecondaryArgb, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(RectF(boxLeft, y, boxLeft + boxSize, y + boxSize), 4.5f, 4.5f, boxPaint)
                val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = boxSize * 0.33f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val mono = folder.name.trim().take(2).uppercase().ifEmpty { "AZ" }
                canvas.drawText(mono, PAGE_W / 2f, y + boxSize * 0.61f, monoPaint)
                y += boxSize + if (compactCover) 14f else 24f
            }

            val badgeTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentPrimaryArgb
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val badgeText = buildList {
                add(folder.projectType().singularLabel.uppercase())
                if (options.includeStatus) add(folder.trackStatus().label.uppercase())
            }.joinToString(" · ")
            canvas.drawText(badgeText, PAGE_W / 2f, y, badgeTp)
            y += 20f

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 22, 32)
                textSize = 28f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val safeFolderName = folder.name.ifBlank { "Untitled Project" }
            val titleLayout = StaticLayout.Builder.obtain(
                safeFolderName,
                0,
                safeFolderName.length,
                titlePaint,
                CONTENT_W.toInt()
            ).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
            canvas.save()
            canvas.translate(MARGIN_X, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 10f

            val avgBpm = tracks.mapNotNull { t -> t.bpm.takeIf { it in 20L..300L } }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()

            val metaParts = buildList {
                if (options.includeArtistHandle && ownerHandle.isNotBlank()) add("@${ownerHandle.removePrefix("@")}")
                if (options.includeGenre && folder.genre.isNotBlank()) add(folder.genre)
                if (options.includeMood && folder.mood.isNotBlank()) add(folder.mood)
                if (options.includeTargetDate && folder.targetDate.isNotBlank()) add("Target: ${folder.targetDate}")
                if (options.includeBpm && avgBpm != null) add("Avg $avgBpm BPM")
                add("${tracks.size} track${if (tracks.size == 1) "" else "s"}")
            }
            if (metaParts.isNotEmpty()) {
                val subText = metaParts.joinToString("  ·  ")
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(92, 102, 120)
                    textSize = 11.5f
                }
                val subLayout = StaticLayout.Builder.obtain(
                    subText,
                    0,
                    subText.length,
                    subPaint,
                    CONTENT_W.toInt()
                ).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
                canvas.save()
                canvas.translate(MARGIN_X, y)
                subLayout.draw(canvas)
                canvas.restore()
                y += subLayout.height + 22f
            } else {
                y += 12f
            }

            if (options.includeNotes && folder.notes.isNotBlank()) {
                val noteBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 248, 252) }
                val noteTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(55, 64, 80)
                    textSize = 10.5f
                }
                val noteLayout = buildLayout(folder.notes.trim().take(700), noteTp, (CONTENT_W - 24f).toInt())
                val boxH = noteLayout.height + 20f
                canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + boxH), 10f, 10f, noteBoxPaint)
                canvas.save()
                canvas.translate(MARGIN_X + 12f, y + 10f)
                noteLayout.draw(canvas)
                canvas.restore()
                y += boxH + 18f
            }

            session.cursorY = y

            if (options.includeTracklist && tracks.isNotEmpty()) {
                val sectionHeaderTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(24, 30, 42)
                    textSize = if (veryCompactCover) 11.5f else 13f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                if (session.cursorY + 90f > FOOTER_LIMIT_Y) {
                    session.startPage(drawTopHeader = true)
                }
                session.canvas.drawText("Tracklist", MARGIN_X, session.cursorY + 11f, sectionHeaderTp)
                session.cursorY += if (veryCompactCover) 18f else 22f

                val rows = tracks.mapIndexed { idx, t ->
                    val statsRight = buildList {
                        if (options.includeBpm && t.bpm in 20L..300L) add("${t.bpm} BPM")
                        if (options.includeLyrics) {
                            val wc = LyricAnalyzer.analyze(t.lyrics, 0).wordCount
                            if (wc > 0) add("$wc words")
                        }
                        if (options.includeStatus) add(t.trackStatus().label)
                    }.joinToString(" · ")
                    PdfTrackRow(
                        index = idx + 1,
                        title = t.name.ifBlank { "Untitled" },
                        rightMeta = statsRight,
                        coverBitmap = trackCoversById[t.id]
                    )
                }
                drawAutoScaledPdfTracklist(
                    canvas = session.canvas,
                    items = rows,
                    left = MARGIN_X,
                    top = session.cursorY,
                    right = PAGE_W - MARGIN_X,
                    bottom = FOOTER_LIMIT_Y
                )
            }

            // Individual track pages
            tracks.forEachIndexed { idx, track ->
                session.startPage(drawTopHeader = true)
                renderTrackIntoSession(
                    session = session,
                    track = track,
                    trackIndexLabel = String.format(Locale.US, "TRACK %02d OF %02d", idx + 1, tracks.size),
                    folderName = folder.name,
                    options = options,
                    ownerHandle = ownerHandle,
                    coverBitmap = trackCoversById[track.id] ?: folderCoverBitmap,
                    accentPrimary = accentPrimaryArgb,
                    accentSecondary = accentSecondaryArgb
                )
            }

            session.writeToFile(outFile)
            Result.success(outFile)
        } catch (e: Exception) {
            session.closeQuietly()
            Result.failure(e)
        }
    }

    suspend fun generateSetlistPdf(
        context: Context,
        setlist: SetlistItem,
        orderedEntries: List<SetlistTrackEntry>,
        tracksById: Map<String, TrackItem>,
        foldersById: Map<String, ProjectFolder>,
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        ownerHandle: String,
        heroCoverBitmap: Bitmap?,
        trackCoversById: Map<String, Bitmap>,
        accentPrimaryArgb: Int,
        accentSecondaryArgb: Int,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeTitle = setlist.title.ifBlank { "Untitled Setlist" }
        val session = PagedPdfSession(
            headerTitle = "$safeTitle · Live Setlist",
            accentPrimary = accentPrimaryArgb,
            accentSecondary = accentSecondaryArgb
        )
        try {
            session.startPage(drawTopHeader = false)
            val canvas = session.canvas
            val uniqueCovers = orderedEntries.mapNotNull { trackCoversById[it.trackId] }.distinct()
            val compactCover = options.includeTracklist && orderedEntries.size > 16
            val veryCompactCover = options.includeTracklist && orderedEntries.size > 28
            var y = if (veryCompactCover) 30f else 44f

            val artSize = when {
                veryCompactCover -> 92f
                compactCover -> 124f
                else -> 160f
            }
            val artLeft = (PAGE_W - artSize) / 2f
            drawPdfCoverMosaicOrMonogram(
                canvas = canvas,
                rect = RectF(artLeft, y, artLeft + artSize, y + artSize),
                cornerRadius = 4.5f,
                covers = uniqueCovers,
                fallbackBitmap = heroCoverBitmap,
                monogram = safeTitle.take(2).uppercase().ifEmpty { "SL" },
                accentPrimary = accentPrimaryArgb,
                accentSecondary = accentSecondaryArgb
            )
            y += artSize + if (compactCover) 14f else 22f

            val badgeTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentPrimaryArgb
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "LIVE SETLIST · ${setlist.sortModeEnum().label.uppercase()}",
                PAGE_W / 2f,
                y,
                badgeTp
            )
            y += 19f

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 22, 32)
                textSize = if (veryCompactCover) 23f else 27f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                safeTitle, 0, safeTitle.length, titlePaint, CONTENT_W.toInt()
            ).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
            canvas.save()
            canvas.translate(MARGIN_X, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 9f

            val avgBpm = orderedEntries.mapNotNull { e -> e.bpm.takeIf { it in 20L..300L } }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.roundToInt()
            val metaParts = buildList {
                if (options.includeArtistHandle && ownerHandle.isNotBlank()) add("@${ownerHandle.removePrefix("@")}")
                if (options.includeTargetDate && setlist.venueOrDate.isNotBlank()) add(setlist.venueOrDate)
                if (options.includeBpm && avgBpm != null) add("Avg $avgBpm BPM")
                add("${orderedEntries.size} song${if (orderedEntries.size == 1) "" else "s"}")
            }
            if (metaParts.isNotEmpty()) {
                val subText = metaParts.joinToString("  ·  ")
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(92, 102, 120)
                    textSize = 11f
                }
                val subLayout = StaticLayout.Builder.obtain(
                    subText, 0, subText.length, subPaint, CONTENT_W.toInt()
                ).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
                canvas.save()
                canvas.translate(MARGIN_X, y)
                subLayout.draw(canvas)
                canvas.restore()
                y += subLayout.height + if (compactCover) 12f else 18f
            } else {
                y += 10f
            }

            if (options.includeNotes && setlist.notes.isNotBlank()) {
                val noteBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 248, 252) }
                val noteTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(55, 64, 80)
                    textSize = if (veryCompactCover) 9.5f else 10.5f
                }
                val noteLayout = StaticLayout.Builder.obtain(
                    setlist.notes.trim().take(600),
                    0,
                    setlist.notes.trim().take(600).length,
                    noteTp,
                    (CONTENT_W - 24f).toInt()
                )
                    .setMaxLines(if (veryCompactCover) 3 else 7)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build()
                val boxH = noteLayout.height + 16f
                canvas.drawRoundRect(RectF(MARGIN_X, y, PAGE_W - MARGIN_X, y + boxH), 10f, 10f, noteBoxPaint)
                canvas.save()
                canvas.translate(MARGIN_X + 12f, y + 8f)
                noteLayout.draw(canvas)
                canvas.restore()
                y += boxH + if (compactCover) 12f else 16f
            }

            session.cursorY = y
            if (options.includeTracklist && orderedEntries.isNotEmpty()) {
                val sectionHeaderTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(24, 30, 42)
                    textSize = if (veryCompactCover) 11.5f else 13f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                if (session.cursorY + 90f > FOOTER_LIMIT_Y) {
                    session.startPage(drawTopHeader = true)
                }
                session.canvas.drawText("Running Order", MARGIN_X, session.cursorY + 11f, sectionHeaderTp)
                session.cursorY += if (veryCompactCover) 18f else 22f

                val rows = orderedEntries.mapIndexed { idx, entry ->
                    val statsRight = buildList {
                        if (options.includeFolderName && entry.folderName.isNotBlank()) add(entry.folderName)
                        if (options.includeBpm && entry.bpm in 20L..300L) add("${entry.bpm} BPM")
                        if (options.includeGenre && entry.genre.isNotBlank()) add(entry.genre)
                    }.joinToString(" · ")
                    PdfTrackRow(
                        index = idx + 1,
                        title = entry.trackName.ifBlank { "Untitled" },
                        rightMeta = statsRight,
                        coverBitmap = trackCoversById[entry.trackId]
                    )
                }
                drawAutoScaledPdfTracklist(
                    canvas = session.canvas,
                    items = rows,
                    left = MARGIN_X,
                    top = session.cursorY,
                    right = PAGE_W - MARGIN_X,
                    bottom = FOOTER_LIMIT_Y
                )
            }

            if (options.includeLyrics) {
                orderedEntries.forEachIndexed { idx, entry ->
                    val track = tracksById[entry.trackId] ?: return@forEachIndexed
                    val folderName = foldersById[track.folderId]?.name?.ifBlank { entry.folderName }
                        ?: entry.folderName
                    session.startPage(drawTopHeader = true)
                    renderTrackIntoSession(
                        session = session,
                        track = track,
                        trackIndexLabel = String.format(Locale.US, "SONG %02d OF %02d", idx + 1, orderedEntries.size),
                        folderName = folderName,
                        options = options,
                        ownerHandle = ownerHandle,
                        coverBitmap = trackCoversById[track.id] ?: heroCoverBitmap,
                        accentPrimary = accentPrimaryArgb,
                        accentSecondary = accentSecondaryArgb
                    )
                }
            }

            session.writeToFile(outFile)
            Result.success(outFile)
        } catch (e: Exception) {
            session.closeQuietly()
            Result.failure(e)
        }
    }

    private data class PdfTrackRow(
        val index: Int,
        val title: String,
        val rightMeta: String,
        val coverBitmap: Bitmap? = null
    )

    private fun drawPdfCoverMosaicOrMonogram(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        covers: List<Bitmap>,
        fallbackBitmap: Bitmap?,
        monogram: String,
        accentPrimary: Int,
        accentSecondary: Int
    ) {
        when {
            covers.size >= 2 -> {
                val clipPath = Path().apply {
                    addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
                }
                val seam = 2f
                val halfW = (rect.width() - seam) / 2f
                val halfH = (rect.height() - seam) / 2f
                val tiles = when (covers.size) {
                    2 -> listOf(covers[0], covers[1], covers[1], covers[0])
                    3 -> listOf(covers[0], covers[1], covers[2], covers[0])
                    else -> covers.take(4)
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 240, 248) }
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawRect(rect, bg)
                tiles.forEachIndexed { idx, bmp ->
                    val c = idx % 2
                    val r = idx / 2
                    val l = rect.left + c * (halfW + seam)
                    val t = rect.top + r * (halfH + seam)
                    drawRoundedBitmap(canvas, bmp, RectF(l, t, l + halfW, t + halfH), 0f)
                }
                canvas.restore()
            }
            covers.size == 1 -> drawRoundedBitmap(canvas, covers.first(), rect, cornerRadius)
            fallbackBitmap != null -> drawRoundedBitmap(canvas, fallbackBitmap, rect, cornerRadius)
            else -> {
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        accentPrimary, accentSecondary, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, boxPaint)
                val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = rect.width() * 0.33f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(monogram, rect.centerX(), rect.top + rect.height() * 0.61f, monoPaint)
            }
        }
    }

    /**
     * Auto-scales row height, font sizes, album thumbnails, and column count so every
     * track in [items] fits onto the PDF cover/summary page cleanly.
     */
    private fun drawAutoScaledPdfTracklist(
        canvas: Canvas,
        items: List<PdfTrackRow>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        val total = items.size
        if (total == 0) return
        val availW = (right - left).coerceAtLeast(120f)
        val availH = (bottom - top).coerceAtLeast(48f)
        val colGap = 14f

        fun pitchFor(cols: Int): Float {
            val rows = ceil(total.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)
            return availH / rows.toFloat()
        }

        val maxCols = (1..4).lastOrNull { c ->
            (availW - colGap * (c - 1)) / c >= 112f
        } ?: 1

        val cols = when {
            pitchFor(1) >= 15.5f || maxCols == 1 -> 1
            else -> (2..maxCols).firstOrNull { pitchFor(it) >= 13.5f } ?: maxCols
        }

        val rowsPerCol = ceil(total.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)
        val colW = (availW - colGap * (cols - 1)) / cols.toFloat()
        val rawPitch = (availH / rowsPerCol.toFloat()).coerceAtMost(24f)
        val rowGap = (rawPitch * 0.14f).coerceIn(0.8f, 3.5f)
        val rowH = (rawPitch - rowGap).coerceAtLeast(4.5f)
        val padX = (rowH * 0.28f).coerceIn(2.5f, 7f)
        val elemGap = (rowH * 0.24f).coerceIn(2.5f, 6.5f)

        val titleSize = (rowH * 0.50f).coerceIn(4.8f, 10.5f)
        val numSize = (rowH * 0.44f).coerceIn(4.4f, 9.2f)
        val metaSize = (rowH * 0.41f).coerceIn(4.4f, 8.8f)

        val anyCover = items.any { it.coverBitmap != null }
        val thumbSize = if (anyCover && rowH >= 10f) {
            (rowH - 2.6f).coerceIn(7f, 16.5f)
        } else {
            0f
        }
        val thumbCorner = (thumbSize * 0.16f).coerceIn(1.2f, 2.8f)

        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 248, 252) }
        val numTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 120, 138)
            textSize = numSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 36, 48)
            textSize = titleSize
        }
        val metaTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 120, 138)
            textSize = metaSize
        }

        val digits = if (total >= 100) 3 else 2
        val numSlotW = numTp.measureText("${"0".repeat(digits)}.")
        val numOffset = -(numTp.descent() + numTp.ascent()) / 2f
        val titleOffset = -(titleTp.descent() + titleTp.ascent()) / 2f
        val metaOffset = -(metaTp.descent() + metaTp.ascent()) / 2f

        items.forEachIndexed { idx, row ->
            val col = idx / rowsPerCol
            val rowInCol = idx % rowsPerCol
            val rLeft = left + col * (colW + colGap)
            val rRight = rLeft + colW
            val rTop = top + rowInCol * rawPitch
            val rBot = rTop + rowH
            val cy = (rTop + rBot) / 2f

            if (rowInCol % 2 == 0) {
                canvas.drawRoundRect(RectF(rLeft, rTop, rRight, rBot), 3.5f, 3.5f, stripePaint)
            }

            var x = rLeft + padX
            val numText = String.format(Locale.US, "%0${digits}d.", row.index)
            canvas.drawText(numText, x, cy + numOffset, numTp)
            x += numSlotW + elemGap

            if (thumbSize > 0f) {
                row.coverBitmap?.let { bmp ->
                    val tTop = cy - thumbSize / 2f
                    drawRoundedBitmap(canvas, bmp, RectF(x, tTop, x + thumbSize, tTop + thumbSize), thumbCorner)
                }
                x += thumbSize + elemGap
            }

            var rightEdge = rRight - padX
            if (row.rightMeta.isNotBlank() && cols <= 2 && metaSize >= 6f) {
                val maxMetaW = (rightEdge - x) * 0.40f
                if (maxMetaW >= 38f && (rightEdge - x) >= 105f) {
                    val fittedMeta = TextUtils.ellipsize(row.rightMeta, metaTp, maxMetaW, TextUtils.TruncateAt.END).toString()
                    if (fittedMeta.isNotBlank()) {
                        val mw = metaTp.measureText(fittedMeta)
                        canvas.drawText(fittedMeta, rightEdge - mw, cy + metaOffset, metaTp)
                        rightEdge -= mw + elemGap
                    }
                }
            }

            val titleAvailW = (rightEdge - x).coerceAtLeast(16f)
            val fittedTitle = TextUtils.ellipsize(row.title.ifBlank { "Untitled" }, titleTp, titleAvailW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(fittedTitle, x, cy + titleOffset, titleTp)
        }
    }

    private fun renderTrackIntoSession(
        session: PagedPdfSession,
        track: TrackItem,
        trackIndexLabel: String?,
        folderName: String,
        options: ExportCustomizationOptions,
        ownerHandle: String,
        coverBitmap: Bitmap?,
        accentPrimary: Int,
        accentSecondary: Int
    ) {
        val canvas = session.canvas
        var y = session.cursorY

        val artSize = if (coverBitmap != null) 72f else 0f
        if (coverBitmap != null) {
            drawRoundedBitmap(canvas, coverBitmap, RectF(MARGIN_X, y, MARGIN_X + artSize, y + artSize), 3.5f)
        }
        val textLeft = if (coverBitmap != null) MARGIN_X + artSize + 14f else MARGIN_X
        val textWidth = (PAGE_W - MARGIN_X - textLeft).toInt()

        var headY = y
        val eyebrowParts = listOfNotNull(
            trackIndexLabel?.takeIf { it.isNotBlank() },
            if (options.includeFolderName) folderName.takeIf { it.isNotBlank() }?.uppercase() else null
        )
        if (eyebrowParts.isNotEmpty()) {
            val eyebrow = eyebrowParts.joinToString("  ·  ")
            val eyeTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentPrimary
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(eyebrow.take(64), textLeft, headY + 10f, eyeTp)
            headY += 16f
        }

        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 20, 30)
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleStr = track.name.ifBlank { "Untitled Track" }
        val titleLayout = buildLayout(titleStr, titleTp, textWidth)
        canvas.save()
        canvas.translate(textLeft, headY)
        titleLayout.draw(canvas)
        canvas.restore()
        headY += titleLayout.height + 6f

        val pills = buildList {
            if (options.includeArtistHandle && ownerHandle.isNotBlank()) {
                add(Triple("@${ownerHandle.removePrefix("@")}", Color.rgb(238, 242, 250), Color.rgb(34, 42, 60)))
            }
            if (options.includeStatus) {
                add(Triple(track.trackStatus().label, Color.rgb(232, 240, 255), accentPrimary))
            }
            if (options.includeBpm && track.bpm in 20L..300L) {
                add(Triple("${track.bpm} BPM", Color.rgb(242, 244, 248), Color.rgb(60, 70, 88)))
            }
            if (options.includeGenre && track.genre.isNotBlank()) {
                add(Triple(track.genre.take(24), Color.rgb(242, 244, 248), Color.rgb(60, 70, 88)))
            }
            if (options.includeMood && track.mood.isNotBlank()) {
                add(Triple(track.mood.take(24), Color.rgb(242, 244, 248), Color.rgb(60, 70, 88)))
            }
        }
        if (pills.isNotEmpty()) {
            var pillX = textLeft
            val maxRight = PAGE_W - MARGIN_X
            pills.forEach { (label, bg, fg) ->
                val pw = measurePillWidth(label)
                if (pillX > textLeft && pillX + pw > maxRight) {
                    pillX = textLeft
                    headY += 22f
                }
                pillX = drawPill(canvas, pillX, headY, label, bg, fg)
            }
            headY += 24f
        }

        y = maxOf(y + artSize, headY) + 10f
        val divider = Paint().apply {
            color = Color.rgb(225, 230, 238)
            strokeWidth = 1f
        }
        canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, divider)
        y += 14f
        session.cursorY = y

        if (options.includeLyrics) {
            val analysis = LyricAnalyzer.analyze(track.lyrics, 0)
            val sectionTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentPrimary
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val lyricTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(26, 31, 44)
                textSize = 11.5f
            }
            val marginStatTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(112, 122, 140)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val lyricWidth = if (options.includeRhymeAndSyllables) (CONTENT_W - 64f).toInt() else CONTENT_W.toInt()

            if (analysis.lines.isEmpty()) {
                session.ensureSpace(24f)
                val emptyTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(130, 140, 158)
                    textSize = 11f
                }
                session.canvas.drawText("No lyrics written yet.", MARGIN_X, session.cursorY + 14f, emptyTp)
                session.cursorY += 24f
            } else {
                analysis.lines.forEach { line ->
                    if (line.isHeader) {
                        val label = line.headerLabel ?: line.text.trim()
                        val attr = track.sectionAttributions[label]?.takeIf { it.isNotBlank() }
                        val displayLabel = if (attr != null) "[$label]  ·  $attr" else "[$label]"
                        session.ensureSpace(28f)
                        session.cursorY += 8f
                        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = LinearGradient(
                                MARGIN_X, session.cursorY, MARGIN_X + 4f, session.cursorY + 14f,
                                accentPrimary, accentSecondary, Shader.TileMode.CLAMP
                            )
                        }
                        session.canvas.drawRoundRect(
                            RectF(MARGIN_X, session.cursorY, MARGIN_X + 3.5f, session.cursorY + 14f),
                            2f, 2f, barPaint
                        )
                        session.canvas.drawText(displayLabel, MARGIN_X + 10f, session.cursorY + 11.5f, sectionTp)
                        session.cursorY += 21f
                    } else if (line.text.isBlank()) {
                        session.cursorY += 9f
                    } else {
                        val lineLayout = buildLayout(line.text, lyricTp, lyricWidth)
                        val h = lineLayout.height + 5f
                        session.ensureSpace(h)
                        session.canvas.save()
                        session.canvas.translate(MARGIN_X, session.cursorY)
                        lineLayout.draw(session.canvas)
                        session.canvas.restore()

                        if (options.includeRhymeAndSyllables) {
                            val badgeParts = buildList {
                                if (line.syllables > 0) add("${line.syllables}s")
                                line.rhymeLetter?.let { letter ->
                                    add(if (line.isSlantRhyme) "~$letter" else letter)
                                }
                            }.joinToString(" ")
                            if (badgeParts.isNotBlank()) {
                                val bw = marginStatTp.measureText(badgeParts)
                                session.canvas.drawText(
                                    badgeParts,
                                    PAGE_W - MARGIN_X - bw,
                                    session.cursorY + 11f,
                                    marginStatTp
                                )
                            }
                        }
                        session.cursorY += h
                    }
                }
            }
        }

        if (options.includeReferences && track.references.isNotEmpty()) {
            session.ensureSpace(46f)
            session.cursorY += 12f
            val refTitleTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(65, 74, 92)
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            session.canvas.drawText("SONG REFERENCES", MARGIN_X, session.cursorY + 10f, refTitleTp)
            session.cursorY += 16f

            val refTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(55, 64, 80)
                textSize = 10f
            }
            val groupedText = buildString {
                val grouped = SongReference.groupReferencesByAlbum(track.references)
                grouped.forEachIndexed { idx, refs ->
                    if (idx > 0) append("\n")
                    val lead = refs.first()
                    if (refs.size == 1) {
                        append("• ${lead.title} — ${lead.artist}")
                        if (lead.albumName.isNotBlank()) append(" (${lead.albumName})")
                    } else {
                        val headerAlbum = lead.albumName.ifBlank { "Shared Album" }
                        val headerArtist = SongReference.pickGroupArtistLabel(refs).ifBlank { lead.artist }
                        append("• $headerAlbum — $headerArtist: ")
                        append(refs.joinToString(", ") { it.title })
                    }
                }
            }
            val refLayout = buildLayout(groupedText, refTp, (CONTENT_W - 20f).toInt())
            session.ensureSpace(refLayout.height + 16f)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 248, 252) }
            session.canvas.drawRoundRect(
                RectF(MARGIN_X, session.cursorY, PAGE_W - MARGIN_X, session.cursorY + refLayout.height + 16f),
                8f, 8f, boxPaint
            )
            session.canvas.save()
            session.canvas.translate(MARGIN_X + 10f, session.cursorY + 8f)
            refLayout.draw(session.canvas)
            session.canvas.restore()
            session.cursorY += refLayout.height + 22f
        }

        if (options.includeNotes && track.notes.isNotBlank()) {
            session.ensureSpace(48f)
            session.cursorY += 12f
            val notesTitleTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(65, 74, 92)
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            session.canvas.drawText("STUDIO NOTES", MARGIN_X, session.cursorY + 10f, notesTitleTp)
            session.cursorY += 16f
            val notesTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(72, 82, 98)
                textSize = 10f
            }
            val nLayout = buildLayout(track.notes.trim().take(1500), notesTp, (CONTENT_W - 20f).toInt())
            session.ensureSpace(nLayout.height + 16f)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 248, 252) }
            session.canvas.drawRoundRect(
                RectF(MARGIN_X, session.cursorY, PAGE_W - MARGIN_X, session.cursorY + nLayout.height + 16f),
                8f, 8f, boxPaint
            )
            session.canvas.save()
            session.canvas.translate(MARGIN_X + 10f, session.cursorY + 8f)
            nLayout.draw(session.canvas)
            session.canvas.restore()
            session.cursorY += nLayout.height + 24f
        }
    }

    suspend fun generateArtistEpkPdf(
        context: Context,
        profile: PublicProfile,
        spotlightTrack: PublicSpotlightTrack?,
        spotlightFolder: PublicSpotlightFolder?,
        followerCount: Int,
        followingCount: Int,
        avatarBitmap: Bitmap?,
        options: ExportCustomizationOptions = ExportCustomizationOptions(),
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val primaryArgb = if (profile.hasCustomProfileTheme()) {
            hslToArgb(profile.profileThemeAH.toInt(), profile.profileThemeAS.toInt(), profile.profileThemeAL.toInt())
        } else {
            hslToArgb(222, 88, 38)
        }
        val secondaryArgb = if (profile.profileThemeMode == "grad") {
            hslToArgb(profile.profileThemeBH.toInt(), profile.profileThemeBS.toInt(), profile.profileThemeBL.toInt())
        } else {
            primaryArgb
        }

        val session = PagedPdfSession(
            headerTitle = "${profile.effectiveTitle()} · Electronic Press Kit",
            accentPrimary = primaryArgb,
            accentSecondary = secondaryArgb
        )
        try {
            session.startPage(drawTopHeader = false)
            val canvas = session.canvas

            // Hero Header Banner
            val bannerH = 128f
            val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 6f, PAGE_W.toFloat(), bannerH,
                    primaryArgb, secondaryArgb, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 6f, PAGE_W.toFloat(), bannerH, bannerPaint)

            if (avatarBitmap != null) {
                drawRoundedBitmap(canvas, avatarBitmap, RectF(MARGIN_X, 32f, MARGIN_X + 76f, 108f), 38f)
            } else {
                val avPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
                canvas.drawCircle(MARGIN_X + 38f, 70f, 38f, avPaint)
                val initTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 24f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val ch = profile.effectiveTitle().take(1).uppercase()
                canvas.drawText(ch, MARGIN_X + 38f, 78f, initTp)
            }

            val nameLeft = MARGIN_X + 94f
            val epkLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, 255, 255, 255)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("ELECTRONIC PRESS KIT", nameLeft, 44f, epkLabel)

            val artistNameTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(profile.effectiveTitle().take(28), nameLeft, 72f, artistNameTp)

            val subHeroTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 255, 255)
                textSize = 11.5f
            }
            val heroMeta = buildList {
                if (options.includeArtistHandle && profile.username.isNotBlank()) add("@${profile.username}")
                if (profile.location.isNotBlank()) add(profile.location)
                if (options.includeStatus) add(profile.availability().label)
            }.joinToString("  ·  ")
            if (heroMeta.isNotBlank()) {
                canvas.drawText(heroMeta.take(64), nameLeft, 92f, subHeroTp)
            }

            val customStatus = profile.activeCustomStatus()
            if (options.includeStatus && customStatus.isNotBlank()) {
                canvas.drawText("Status: ${customStatus.take(58)}", nameLeft, 110f, subHeroTp)
            }

            session.cursorY = bannerH + 18f

            // Metrics strip
            val statsPairs = listOf(
                "$followerCount" to "Followers",
                "$followingCount" to "Following"
            )
            val cardW = (CONTENT_W - 24f) / statsPairs.size
            val boxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 247, 252) }
            val numTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 24, 34)
                textSize = 15f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val lblTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 110, 128)
                textSize = 8.5f
            }
            statsPairs.forEachIndexed { idx, (value, label) ->
                val bx = MARGIN_X + idx * (cardW + 6f)
                canvas.drawRoundRect(RectF(bx, session.cursorY, bx + cardW, session.cursorY + 46f), 8f, 8f, boxBg)
                canvas.drawText(value, bx + 10f, session.cursorY + 22f, numTp)
                canvas.drawText(label, bx + 10f, session.cursorY + 37f, lblTp)
            }
            session.cursorY += 62f

            // Bio & Creative Profile
            val secTp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryArgb
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(34, 40, 54)
                textSize = 11f
            }

            if (options.includeNotes && profile.bio.isNotBlank()) {
                session.ensureSpace(44f)
                session.canvas.drawText("ARTIST BIO", MARGIN_X, session.cursorY + 10f, secTp)
                session.cursorY += 16f
                val bioLayout = buildLayout(profile.bio.trim(), bodyTp, CONTENT_W.toInt())
                session.ensureSpace(bioLayout.height + 12f)
                session.canvas.save()
                session.canvas.translate(MARGIN_X, session.cursorY)
                bioLayout.draw(session.canvas)
                session.canvas.restore()
                session.cursorY += bioLayout.height + 16f
            }

            val roles = profile.roleList()
            val details = buildList {
                if (roles.isNotEmpty()) add("Roles: ${roles.joinToString(", ")}")
                if (options.includeNotes && profile.dawSetup.isNotBlank()) add("Studio & DAW: ${profile.dawSetup}")
                if (options.includeArtistHandle && profile.socialHandle.isNotBlank()) add("Social: ${profile.socialHandle}")
                if (profile.websiteUrl.isNotBlank()) add("Website: ${profile.websiteUrl}")
                if (profile.showEmailOnProfile && profile.publicEmail.isNotBlank()) add("Contact: ${profile.publicEmail}")
            }
            if (details.isNotEmpty()) {
                session.ensureSpace(40f)
                session.canvas.drawText("CREDITS & CONTACT", MARGIN_X, session.cursorY + 10f, secTp)
                session.cursorY += 18f
                details.forEach { line ->
                    val dl = buildLayout(line, bodyTp, CONTENT_W.toInt())
                    session.ensureSpace(dl.height + 6f)
                    session.canvas.save()
                    session.canvas.translate(MARGIN_X, session.cursorY)
                    dl.draw(session.canvas)
                    session.canvas.restore()
                    session.cursorY += dl.height + 5f
                }
                session.cursorY += 10f
            }

            if (spotlightTrack != null || spotlightFolder != null) {
                session.ensureSpace(72f)
                session.canvas.drawText("PINNED SPOTLIGHTS", MARGIN_X, session.cursorY + 10f, secTp)
                session.cursorY += 18f
                spotlightTrack?.let { st ->
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 247, 252) }
                    val meta = listOfNotNull(
                        if (options.includeGenre) st.genre.takeIf { it.isNotBlank() } else null,
                        if (options.includeBpm) st.bpm.takeIf { it > 0L }?.let { "$it BPM" } else null,
                        if (options.includeStatus) st.status.takeIf { it.isNotBlank() } else null
                    ).joinToString(" · ")
                    session.ensureSpace(50f)
                    session.canvas.drawRoundRect(
                        RectF(MARGIN_X, session.cursorY, PAGE_W - MARGIN_X, session.cursorY + 42f),
                        8f, 8f, cardPaint
                    )
                    session.canvas.drawText("Spotlight Track: ${st.name.ifBlank { "Untitled" }}", MARGIN_X + 12f, session.cursorY + 17f, numTp.apply { textSize = 11.5f })
                    session.canvas.drawText(meta.ifBlank { "Featured studio recording" }, MARGIN_X + 12f, session.cursorY + 32f, lblTp.apply { textSize = 9.5f })
                    session.cursorY += 50f
                }
                spotlightFolder?.let { sf ->
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 247, 252) }
                    session.ensureSpace(50f)
                    session.canvas.drawRoundRect(
                        RectF(MARGIN_X, session.cursorY, PAGE_W - MARGIN_X, session.cursorY + 42f),
                        8f, 8f, cardPaint
                    )
                    session.canvas.drawText(
                        "Spotlight ${sf.projectType().singularLabel}: ${sf.name.ifBlank { "Untitled" }} (${sf.tracks.size} tracks)",
                        MARGIN_X + 12f,
                        session.cursorY + 17f,
                        numTp.apply { textSize = 11.5f }
                    )
                    val meta = listOfNotNull(
                        if (options.includeGenre) sf.genre.takeIf { it.isNotBlank() } else null,
                        if (options.includeStatus) sf.status.takeIf { it.isNotBlank() } else null
                    ).joinToString(" · ")
                    session.canvas.drawText(meta.ifBlank { "Featured project" }, MARGIN_X + 12f, session.cursorY + 32f, lblTp.apply { textSize = 9.5f })
                    session.cursorY += 50f
                }
            }

            session.writeToFile(outFile)
            Result.success(outFile)
        } catch (e: Exception) {
            session.closeQuietly()
            Result.failure(e)
        }
    }

    suspend fun countPdfPages(pdfFile: File): Int = withContext(Dispatchers.IO) {
        if (!pdfFile.exists()) return@withContext 0
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPdfPageBitmap(
        pdfFile: File,
        pageIndex: Int = 0,
        maxWidthPx: Int = 920
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!pdfFile.exists()) return@withContext null
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@withContext null
                    val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIdx).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetW = maxWidthPx.coerceIn(300, 1400)
                        val targetH = (targetW * ratio).roundToInt().coerceAtLeast(300)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }
}
