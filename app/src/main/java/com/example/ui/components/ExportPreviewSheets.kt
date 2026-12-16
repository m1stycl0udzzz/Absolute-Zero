package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProjectFolder
import com.example.data.model.SetlistItem
import com.example.data.model.SetlistTrackEntry
import com.example.data.model.TrackItem
import com.example.export.ExportCustomizationOptions
import com.example.export.ExportShareHelper
import com.example.export.PdfExportEngine
import com.example.export.PosterAspect
import com.example.export.PosterBackdropConfig
import com.example.export.PosterBackdropStyle
import com.example.export.PosterImageRenderer
import com.example.ui.theme.HslColor
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.parseHexToHsl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

enum class PdfExportScope {
    TRACK,
    FOLDER_BOOKLET,
    SETLIST,
    ARTIST_EPK
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PdfPreviewSheet(
    title: String,
    subtitle: String,
    suggestedFileName: String,
    exportScope: PdfExportScope = PdfExportScope.TRACK,
    hasReferences: Boolean = false,
    initialOptions: ExportCustomizationOptions = ExportCustomizationOptions(),
    onGeneratePdf: suspend (options: ExportCustomizationOptions, outFile: File) -> Result<File>,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var options by remember(exportScope) { mutableStateOf(initialOptions) }
    var showCustomize by remember { mutableStateOf(false) }
    var generatedFile by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(options) {
        loading = true
        errorMessage = null
        val targetFile = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = suggestedFileName.let {
                if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
            }
        )
        val res = onGeneratePdf(options, targetFile)
        res.onSuccess { file ->
            generatedFile = file
            val total = PdfExportEngine.countPdfPages(file)
            pageCount = total
            currentPage = 0
            pageBitmap = PdfExportEngine.renderPdfPageBitmap(file, 0, maxWidthPx = 920)
        }.onFailure { err ->
            errorMessage = err.localizedMessage ?: "Could not generate PDF."
        }
        loading = false
    }

    LaunchedEffect(generatedFile, currentPage) {
        val f = generatedFile ?: return@LaunchedEffect
        pageBitmap = PdfExportEngine.renderPdfPageBitmap(f, currentPage, maxWidthPx = 920)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = generatedFile
        if (uri != null && file != null && file.exists()) {
            scope.launch {
                val res = ExportShareHelper.copyFileToContentUri(context, file, uri)
                Toast.makeText(
                    context,
                    if (res.isSuccess) "PDF saved" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save PDF"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("pdf_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = studioTheme.mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (pageCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor
                    ) {
                        AccentGradientText(
                            text = "$pageCount pg${if (pageCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = { showCustomize = !showCustomize },
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, if (showCustomize) studioTheme.primaryColor.copy(alpha = 0.45f) else studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_customize_toggle_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Customize Included Features",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        AccentGradientText(
                            text = if (showCustomize) "Hide" else "Edit",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    if (showCustomize) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FeatureToggleChip(
                                label = "Status",
                                checked = options.includeStatus,
                                onToggle = { options = options.copy(includeStatus = !options.includeStatus) },
                                tag = "pdf_opt_status"
                            )
                            FeatureToggleChip(
                                label = "Tempo / BPM",
                                checked = options.includeBpm,
                                onToggle = { options = options.copy(includeBpm = !options.includeBpm) },
                                tag = "pdf_opt_bpm"
                            )
                            FeatureToggleChip(
                                label = "Genre",
                                checked = options.includeGenre,
                                onToggle = { options = options.copy(includeGenre = !options.includeGenre) },
                                tag = "pdf_opt_genre"
                            )
                            if (exportScope != PdfExportScope.ARTIST_EPK) {
                                FeatureToggleChip(
                                    label = "Mood",
                                    checked = options.includeMood,
                                    onToggle = { options = options.copy(includeMood = !options.includeMood) },
                                    tag = "pdf_opt_mood"
                                )
                            }
                            if (exportScope == PdfExportScope.FOLDER_BOOKLET || exportScope == PdfExportScope.SETLIST) {
                                FeatureToggleChip(
                                    label = if (exportScope == PdfExportScope.SETLIST) "Venue / Date" else "Target Date",
                                    checked = options.includeTargetDate,
                                    onToggle = { options = options.copy(includeTargetDate = !options.includeTargetDate) },
                                    tag = "pdf_opt_target_date"
                                )
                                FeatureToggleChip(
                                    label = if (exportScope == PdfExportScope.SETLIST) "Running Order" else "Tracklist",
                                    checked = options.includeTracklist,
                                    onToggle = { options = options.copy(includeTracklist = !options.includeTracklist) },
                                    tag = "pdf_opt_tracklist"
                                )
                            } else if (exportScope == PdfExportScope.ARTIST_EPK) {
                                FeatureToggleChip(
                                    label = "Discography",
                                    checked = options.includeTracklist,
                                    onToggle = { options = options.copy(includeTracklist = !options.includeTracklist) },
                                    tag = "pdf_opt_tracklist"
                                )
                            }
                            FeatureToggleChip(
                                label = if (exportScope == PdfExportScope.ARTIST_EPK) "Bio & Studio" else "Notes",
                                checked = options.includeNotes,
                                onToggle = { options = options.copy(includeNotes = !options.includeNotes) },
                                tag = "pdf_opt_notes"
                            )
                            FeatureToggleChip(
                                label = "Artist Handle",
                                checked = options.includeArtistHandle,
                                onToggle = { options = options.copy(includeArtistHandle = !options.includeArtistHandle) },
                                tag = "pdf_opt_handle"
                            )
                            if (exportScope == PdfExportScope.TRACK || exportScope == PdfExportScope.SETLIST) {
                                FeatureToggleChip(
                                    label = "Folder Name",
                                    checked = options.includeFolderName,
                                    onToggle = { options = options.copy(includeFolderName = !options.includeFolderName) },
                                    tag = "pdf_opt_folder"
                                )
                            }
                            if (exportScope != PdfExportScope.ARTIST_EPK) {
                                if (hasReferences) {
                                    FeatureToggleChip(
                                        label = "Song References",
                                        checked = options.includeReferences,
                                        onToggle = { options = options.copy(includeReferences = !options.includeReferences) },
                                        tag = "pdf_opt_references"
                                    )
                                }
                                FeatureToggleChip(
                                    label = "Lyrics",
                                    checked = options.includeLyrics,
                                    onToggle = { options = options.copy(includeLyrics = !options.includeLyrics) },
                                    tag = "pdf_opt_lyrics"
                                )
                                if (options.includeLyrics) {
                                    FeatureToggleChip(
                                        label = "Rhyme & Syllables",
                                        checked = options.includeRhymeAndSyllables,
                                        onToggle = {
                                            options = options.copy(includeRhymeAndSyllables = !options.includeRhymeAndSyllables)
                                        },
                                        tag = "pdf_rhyme_toggle"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF3F5FA),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loading -> CircularProgressIndicator(color = studioTheme.primaryColor)
                        errorMessage != null -> Text(
                            text = errorMessage ?: "Failed to render PDF",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        pageBitmap != null -> {
                            pageBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF preview page ${currentPage + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                }
            }

            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = currentPage > 0,
                        onClick = { if (currentPage > 0) currentPage-- },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.NavigateBefore,
                            contentDescription = "Previous page"
                        )
                    }
                    Text(
                        text = "Page ${currentPage + 1} of $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    IconButton(
                        enabled = currentPage < pageCount - 1,
                        onClick = { if (currentPage < pageCount - 1) currentPage++ },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.NavigateNext,
                            contentDescription = "Next page"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !loading && generatedFile != null,
                    onClick = {
                        val safe = ExportShareHelper.sanitizeFileName(suggestedFileName, "export")
                        savePdfLauncher.launch(if (safe.endsWith(".pdf", true)) safe else "$safe.pdf")
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PDF")
                }

                AccentFilledButton(
                    enabled = !loading && generatedFile != null,
                    onClick = {
                        generatedFile?.let { file ->
                            ExportShareHelper.shareFile(
                                context = context,
                                file = file,
                                mimeType = "application/pdf",
                                chooserTitle = "Share $title",
                                subject = title
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share PDF")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricPosterCreatorDialog(
    lines: List<String>,
    trackTitle: String,
    artistHandle: String,
    folderName: String,
    loadCoverBitmap: suspend () -> Bitmap?,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val primaryArgb = studioTheme.primaryColor.toArgb()
    val secondaryArgb = studioTheme.secondaryColor.toArgb()

    var aspect by remember { mutableStateOf(PosterAspect.SQUARE) }
    var backdropStyle by remember { mutableStateOf(PosterBackdropStyle.COVER_BLEND) }
    var backdropConfig by remember {
        mutableStateOf(
            PosterBackdropConfig(
                solidColorArgb = primaryArgb,
                gradientStartArgb = primaryArgb,
                gradientEndArgb = secondaryArgb,
                gradientAngleDeg = studioTheme.accentAngleDeg
            )
        )
    }
    var customImageVersion by remember { mutableIntStateOf(0) }
    var customImageSourceUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBackdropCropUri by remember { mutableStateOf<Uri?>(null) }
    var options by remember { mutableStateOf(ExportCustomizationOptions()) }
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var coverLoaded by remember { mutableStateOf(false) }
    var renderedFile by remember { mutableStateOf<File?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rendering by remember { mutableStateOf(true) }

    val pickBackdropImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingBackdropCropUri = uri
        }
    }

    pendingBackdropCropUri?.let { cropUri ->
        CropCoverDialog(
            imageUri = cropUri,
            aspectRatio = aspect.width.toFloat() / aspect.height.toFloat(),
            isCircular = false,
            title = "Crop ${aspect.label} Background",
            outputWidthPx = aspect.width,
            outputHeightPx = aspect.height,
            onCropped = { cropped ->
                pendingBackdropCropUri = null
                customImageSourceUri = cropUri
                backdropConfig = backdropConfig.copy(customImageBitmap = cropped)
                backdropStyle = PosterBackdropStyle.CUSTOM_IMAGE
                customImageVersion++
            },
            onDismiss = { pendingBackdropCropUri = null }
        )
    }

    LaunchedEffect(Unit) {
        coverBitmap = loadCoverBitmap()
        coverLoaded = true
    }

    LaunchedEffect(
        coverLoaded,
        aspect,
        backdropStyle,
        backdropConfig.solidColorArgb,
        backdropConfig.gradientStartArgb,
        backdropConfig.gradientEndArgb,
        backdropConfig.gradientAngleDeg,
        customImageVersion,
        options,
        lines
    ) {
        if (!coverLoaded) return@LaunchedEffect
        rendering = true
        val previewRes = PosterImageRenderer.renderLyricPosterBitmap(
            lines = lines.take(6),
            trackTitle = trackTitle,
            artistHandle = artistHandle,
            folderName = folderName,
            coverBitmap = coverBitmap,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            previewScale = 0.5f
        )
        previewRes.onSuccess { bmp ->
            previewBitmap = bmp
        }
        delay(120L)
        val safeTitle = ExportShareHelper.sanitizeFileName(trackTitle, "Lyric")
        val outFile = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = "${safeTitle}_${aspect.name.lowercase()}_poster.png"
        )
        val fileRes = PosterImageRenderer.renderLyricPosterToFile(
            lines = lines.take(6),
            trackTitle = trackTitle,
            artistHandle = artistHandle,
            folderName = folderName,
            coverBitmap = coverBitmap,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            outFile = outFile
        )
        fileRes.onSuccess { file ->
            renderedFile = file
        }
        rendering = false
    }

    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val file = renderedFile
        if (uri != null && file != null && file.exists()) {
            scope.launch {
                val res = ExportShareHelper.copyFileToContentUri(context, file, uri)
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Poster image saved" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save image"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("lyric_poster_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shareable Lyric Card",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${lines.size} selected line${if (lines.size == 1) "" else "s"} · ${trackTitle.ifBlank { "Track" }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PosterStyleControls(
                aspect = aspect,
                onAspectChange = { nextAspect ->
                    if (nextAspect != aspect) {
                        aspect = nextAspect
                        if (backdropStyle == PosterBackdropStyle.CUSTOM_IMAGE && customImageSourceUri != null) {
                            pendingBackdropCropUri = customImageSourceUri
                        }
                    }
                },
                backdropStyle = backdropStyle,
                onBackdropChange = { backdropStyle = it },
                backdropConfig = backdropConfig,
                onBackdropConfigChange = { backdropConfig = it },
                canRecropBackgroundImage = customImageSourceUri != null,
                onPickBackgroundImage = {
                    pickBackdropImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRecropBackgroundImage = {
                    customImageSourceUri?.let { pendingBackdropCropUri = it }
                },
                onClearBackgroundImage = {
                    customImageSourceUri = null
                    pendingBackdropCropUri = null
                    backdropConfig = backdropConfig.copy(customImageBitmap = null)
                    customImageVersion++
                }
            )

            Text(
                text = "Included Details",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureToggleChip(
                    label = "Song Title",
                    checked = options.includeTrackTitle,
                    onToggle = { options = options.copy(includeTrackTitle = !options.includeTrackTitle) },
                    tag = "lyric_card_opt_title"
                )
                if (folderName.isNotBlank()) {
                    FeatureToggleChip(
                        label = "Folder Name",
                        checked = options.includeFolderName,
                        onToggle = { options = options.copy(includeFolderName = !options.includeFolderName) },
                        tag = "lyric_card_opt_folder"
                    )
                }
                if (artistHandle.isNotBlank()) {
                    FeatureToggleChip(
                        label = "Artist Handle",
                        checked = options.includeArtistHandle,
                        onToggle = { options = options.copy(includeArtistHandle = !options.includeArtistHandle) },
                        tag = "lyric_card_opt_handle"
                    )
                }
            }

            PosterPreviewBox(
                aspect = aspect,
                rendering = rendering,
                previewBitmap = previewBitmap,
                contentDescription = "Generated lyric poster preview"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        val safe = ExportShareHelper.sanitizeFileName(trackTitle, "Lyric")
                        savePngLauncher.launch("${safe}_${aspect.name.lowercase()}.png")
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_poster_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PNG")
                }

                AccentFilledButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        renderedFile?.let { file ->
                            ExportShareHelper.shareFile(
                                context = context,
                                file = file,
                                mimeType = "image/png",
                                chooserTitle = "Share Lyric Card",
                                subject = trackTitle
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_poster_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Image")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectCardCreatorDialog(
    folder: ProjectFolder,
    tracks: List<TrackItem>,
    artistHandle: String,
    loadCoverBitmap: suspend () -> Bitmap?,
    loadTrackCovers: (suspend () -> Map<String, Bitmap>)? = null,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val primaryArgb = studioTheme.primaryColor.toArgb()
    val secondaryArgb = studioTheme.secondaryColor.toArgb()

    var aspect by remember { mutableStateOf(PosterAspect.SQUARE) }
    var backdropStyle by remember { mutableStateOf(PosterBackdropStyle.COVER_BLEND) }
    var backdropConfig by remember {
        mutableStateOf(
            PosterBackdropConfig(
                solidColorArgb = primaryArgb,
                gradientStartArgb = primaryArgb,
                gradientEndArgb = secondaryArgb,
                gradientAngleDeg = studioTheme.accentAngleDeg
            )
        )
    }
    var customImageVersion by remember { mutableIntStateOf(0) }
    var customImageSourceUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBackdropCropUri by remember { mutableStateOf<Uri?>(null) }
    var options by remember { mutableStateOf(ExportCustomizationOptions()) }
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var trackCoversById by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var coverLoaded by remember { mutableStateOf(false) }
    var renderedFile by remember { mutableStateOf<File?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rendering by remember { mutableStateOf(true) }

    val pickBackdropImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingBackdropCropUri = uri
        }
    }

    pendingBackdropCropUri?.let { cropUri ->
        CropCoverDialog(
            imageUri = cropUri,
            aspectRatio = aspect.width.toFloat() / aspect.height.toFloat(),
            isCircular = false,
            title = "Crop ${aspect.label} Background",
            outputWidthPx = aspect.width,
            outputHeightPx = aspect.height,
            onCropped = { cropped ->
                pendingBackdropCropUri = null
                customImageSourceUri = cropUri
                backdropConfig = backdropConfig.copy(customImageBitmap = cropped)
                backdropStyle = PosterBackdropStyle.CUSTOM_IMAGE
                customImageVersion++
            },
            onDismiss = { pendingBackdropCropUri = null }
        )
    }

    LaunchedEffect(folder.id, folder.coverFileName, folder.coverData, tracks) {
        coverLoaded = false
        coverBitmap = loadCoverBitmap()
        trackCoversById = loadTrackCovers?.invoke().orEmpty()
        coverLoaded = true
    }

    LaunchedEffect(
        coverLoaded,
        aspect,
        backdropStyle,
        backdropConfig.solidColorArgb,
        backdropConfig.gradientStartArgb,
        backdropConfig.gradientEndArgb,
        backdropConfig.gradientAngleDeg,
        customImageVersion,
        options,
        folder,
        tracks
    ) {
        if (!coverLoaded) return@LaunchedEffect
        rendering = true
        val previewRes = PosterImageRenderer.renderProjectCardBitmap(
            folder = folder,
            tracks = tracks,
            artistHandle = artistHandle,
            coverBitmap = coverBitmap,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            trackCoversById = trackCoversById,
            previewScale = 0.5f
        )
        previewRes.onSuccess { bmp ->
            previewBitmap = bmp
        }
        delay(120L)
        val safeTitle = ExportShareHelper.sanitizeFileName(folder.name, "Project")
        val outFile = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = "${safeTitle}_${aspect.name.lowercase()}_card.png"
        )
        val fileRes = PosterImageRenderer.renderProjectCardToFile(
            folder = folder,
            tracks = tracks,
            artistHandle = artistHandle,
            coverBitmap = coverBitmap,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            trackCoversById = trackCoversById,
            outFile = outFile
        )
        fileRes.onSuccess { file ->
            renderedFile = file
        }
        rendering = false
    }

    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val file = renderedFile
        if (uri != null && file != null && file.exists()) {
            scope.launch {
                val res = ExportShareHelper.copyFileToContentUri(context, file, uri)
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Project card saved as PNG" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save image"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("project_card_export_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export Project Card (.png)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${folder.name.ifBlank { "Untitled Project" }} · ${folder.projectType().singularLabel} · ${tracks.size} tracks",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PosterStyleControls(
                aspect = aspect,
                onAspectChange = { nextAspect ->
                    if (nextAspect != aspect) {
                        aspect = nextAspect
                        if (backdropStyle == PosterBackdropStyle.CUSTOM_IMAGE && customImageSourceUri != null) {
                            pendingBackdropCropUri = customImageSourceUri
                        }
                    }
                },
                backdropStyle = backdropStyle,
                onBackdropChange = { backdropStyle = it },
                backdropConfig = backdropConfig,
                onBackdropConfigChange = { backdropConfig = it },
                canRecropBackgroundImage = customImageSourceUri != null,
                onPickBackgroundImage = {
                    pickBackdropImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRecropBackgroundImage = {
                    customImageSourceUri?.let { pendingBackdropCropUri = it }
                },
                onClearBackgroundImage = {
                    customImageSourceUri = null
                    pendingBackdropCropUri = null
                    backdropConfig = backdropConfig.copy(customImageBitmap = null)
                    customImageVersion++
                }
            )

            Text(
                text = "Included Details",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureToggleChip(
                    label = "Status",
                    checked = options.includeStatus,
                    onToggle = { options = options.copy(includeStatus = !options.includeStatus) },
                    tag = "project_card_opt_status"
                )
                FeatureToggleChip(
                    label = "Tempo / BPM",
                    checked = options.includeBpm,
                    onToggle = { options = options.copy(includeBpm = !options.includeBpm) },
                    tag = "project_card_opt_bpm"
                )
                FeatureToggleChip(
                    label = "Genre",
                    checked = options.includeGenre,
                    onToggle = { options = options.copy(includeGenre = !options.includeGenre) },
                    tag = "project_card_opt_genre"
                )
                FeatureToggleChip(
                    label = "Mood",
                    checked = options.includeMood,
                    onToggle = { options = options.copy(includeMood = !options.includeMood) },
                    tag = "project_card_opt_mood"
                )
                FeatureToggleChip(
                    label = "Target Date",
                    checked = options.includeTargetDate,
                    onToggle = { options = options.copy(includeTargetDate = !options.includeTargetDate) },
                    tag = "project_card_opt_target_date"
                )
                FeatureToggleChip(
                    label = "Notes",
                    checked = options.includeNotes,
                    onToggle = { options = options.copy(includeNotes = !options.includeNotes) },
                    tag = "project_card_opt_notes"
                )
                FeatureToggleChip(
                    label = "Tracklist",
                    checked = options.includeTracklist,
                    onToggle = { options = options.copy(includeTracklist = !options.includeTracklist) },
                    tag = "project_card_opt_tracklist"
                )
                FeatureToggleChip(
                    label = "Artist Handle",
                    checked = options.includeArtistHandle,
                    onToggle = { options = options.copy(includeArtistHandle = !options.includeArtistHandle) },
                    tag = "project_card_opt_handle"
                )
            }

            PosterPreviewBox(
                aspect = aspect,
                rendering = rendering,
                previewBitmap = previewBitmap,
                contentDescription = "Generated project card preview"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        val safe = ExportShareHelper.sanitizeFileName(folder.name, "Project")
                        savePngLauncher.launch("${safe}_${aspect.name.lowercase()}_card.png")
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_project_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PNG")
                }

                AccentFilledButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        renderedFile?.let { file ->
                            ExportShareHelper.shareFile(
                                context = context,
                                file = file,
                                mimeType = "image/png",
                                chooserTitle = "Share Project Card",
                                subject = folder.name
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_project_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Image")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetlistCardCreatorDialog(
    setlist: SetlistItem,
    orderedEntries: List<SetlistTrackEntry>,
    artistHandle: String,
    loadTrackCovers: suspend () -> Map<String, Bitmap>,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val primaryArgb = studioTheme.primaryColor.toArgb()
    val secondaryArgb = studioTheme.secondaryColor.toArgb()

    var aspect by remember { mutableStateOf(PosterAspect.SQUARE) }
    var backdropStyle by remember { mutableStateOf(PosterBackdropStyle.COVER_BLEND) }
    var backdropConfig by remember {
        mutableStateOf(
            PosterBackdropConfig(
                solidColorArgb = primaryArgb,
                gradientStartArgb = primaryArgb,
                gradientEndArgb = secondaryArgb,
                gradientAngleDeg = studioTheme.accentAngleDeg
            )
        )
    }
    var customImageVersion by remember { mutableIntStateOf(0) }
    var customImageSourceUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBackdropCropUri by remember { mutableStateOf<Uri?>(null) }
    var options by remember { mutableStateOf(ExportCustomizationOptions(includeFolderName = false)) }
    var trackCoversById by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var coversLoaded by remember { mutableStateOf(false) }
    var renderedFile by remember { mutableStateOf<File?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rendering by remember { mutableStateOf(true) }

    val pickBackdropImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingBackdropCropUri = uri
        }
    }

    pendingBackdropCropUri?.let { cropUri ->
        CropCoverDialog(
            imageUri = cropUri,
            aspectRatio = aspect.width.toFloat() / aspect.height.toFloat(),
            isCircular = false,
            title = "Crop ${aspect.label} Background",
            outputWidthPx = aspect.width,
            outputHeightPx = aspect.height,
            onCropped = { cropped ->
                pendingBackdropCropUri = null
                customImageSourceUri = cropUri
                backdropConfig = backdropConfig.copy(customImageBitmap = cropped)
                backdropStyle = PosterBackdropStyle.CUSTOM_IMAGE
                customImageVersion++
            },
            onDismiss = { pendingBackdropCropUri = null }
        )
    }

    LaunchedEffect(setlist.id, orderedEntries) {
        coversLoaded = false
        trackCoversById = loadTrackCovers()
        coversLoaded = true
    }

    LaunchedEffect(
        coversLoaded,
        aspect,
        backdropStyle,
        backdropConfig.solidColorArgb,
        backdropConfig.gradientStartArgb,
        backdropConfig.gradientEndArgb,
        backdropConfig.gradientAngleDeg,
        customImageVersion,
        options,
        setlist,
        orderedEntries
    ) {
        if (!coversLoaded) return@LaunchedEffect
        rendering = true
        val heroCover = orderedEntries.firstNotNullOfOrNull { trackCoversById[it.trackId] }
        val previewRes = PosterImageRenderer.renderSetlistCardBitmap(
            setlist = setlist,
            orderedEntries = orderedEntries,
            artistHandle = artistHandle,
            heroCoverBitmap = heroCover,
            trackCoversById = trackCoversById,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            previewScale = 0.5f
        )
        previewRes.onSuccess { bmp ->
            previewBitmap = bmp
        }
        delay(120L)
        val safeTitle = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
        val outFile = ExportShareHelper.createTempExportFile(
            context = context,
            fileName = "${safeTitle}_${aspect.name.lowercase()}_setlist_card.png"
        )
        val fileRes = PosterImageRenderer.renderSetlistCardToFile(
            setlist = setlist,
            orderedEntries = orderedEntries,
            artistHandle = artistHandle,
            heroCoverBitmap = heroCover,
            trackCoversById = trackCoversById,
            accentPrimaryArgb = primaryArgb,
            accentSecondaryArgb = secondaryArgb,
            accentAngleDeg = studioTheme.accentAngleDeg,
            aspect = aspect,
            backdropStyle = backdropStyle,
            backdropConfig = backdropConfig,
            options = options,
            outFile = outFile
        )
        fileRes.onSuccess { file ->
            renderedFile = file
        }
        rendering = false
    }

    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val file = renderedFile
        if (uri != null && file != null && file.exists()) {
            scope.launch {
                val res = ExportShareHelper.copyFileToContentUri(context, file, uri)
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Setlist card saved as PNG" else (res.exceptionOrNull()?.localizedMessage ?: "Failed to save image"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .testTag("setlist_card_export_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export Setlist Card (.png)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${setlist.title.ifBlank { "Untitled Setlist" }} · ${orderedEntries.size} song${if (orderedEntries.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PosterStyleControls(
                aspect = aspect,
                onAspectChange = { nextAspect ->
                    if (nextAspect != aspect) {
                        aspect = nextAspect
                        if (backdropStyle == PosterBackdropStyle.CUSTOM_IMAGE && customImageSourceUri != null) {
                            pendingBackdropCropUri = customImageSourceUri
                        }
                    }
                },
                backdropStyle = backdropStyle,
                onBackdropChange = { backdropStyle = it },
                backdropConfig = backdropConfig,
                onBackdropConfigChange = { backdropConfig = it },
                canRecropBackgroundImage = customImageSourceUri != null,
                onPickBackgroundImage = {
                    pickBackdropImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRecropBackgroundImage = {
                    customImageSourceUri?.let { pendingBackdropCropUri = it }
                },
                onClearBackgroundImage = {
                    customImageSourceUri = null
                    pendingBackdropCropUri = null
                    backdropConfig = backdropConfig.copy(customImageBitmap = null)
                    customImageVersion++
                }
            )

            Text(
                text = "Included Details",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureToggleChip(
                    label = "Venue / Date",
                    checked = options.includeTargetDate,
                    onToggle = { options = options.copy(includeTargetDate = !options.includeTargetDate) },
                    tag = "setlist_card_opt_venue"
                )
                FeatureToggleChip(
                    label = "Tempo / BPM",
                    checked = options.includeBpm,
                    onToggle = { options = options.copy(includeBpm = !options.includeBpm) },
                    tag = "setlist_card_opt_bpm"
                )
                FeatureToggleChip(
                    label = "Album / Folder",
                    checked = options.includeFolderName,
                    onToggle = { options = options.copy(includeFolderName = !options.includeFolderName) },
                    tag = "setlist_card_opt_folder"
                )
                FeatureToggleChip(
                    label = "Genre",
                    checked = options.includeGenre,
                    onToggle = { options = options.copy(includeGenre = !options.includeGenre) },
                    tag = "setlist_card_opt_genre"
                )
                FeatureToggleChip(
                    label = "Notes",
                    checked = options.includeNotes,
                    onToggle = { options = options.copy(includeNotes = !options.includeNotes) },
                    tag = "setlist_card_opt_notes"
                )
                FeatureToggleChip(
                    label = "Running Order",
                    checked = options.includeTracklist,
                    onToggle = { options = options.copy(includeTracklist = !options.includeTracklist) },
                    tag = "setlist_card_opt_tracklist"
                )
                FeatureToggleChip(
                    label = "Artist Handle",
                    checked = options.includeArtistHandle,
                    onToggle = { options = options.copy(includeArtistHandle = !options.includeArtistHandle) },
                    tag = "setlist_card_opt_handle"
                )
            }

            PosterPreviewBox(
                aspect = aspect,
                rendering = rendering,
                previewBitmap = previewBitmap,
                contentDescription = "Generated setlist card preview"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        val safe = ExportShareHelper.sanitizeFileName(setlist.title, "Setlist")
                        savePngLauncher.launch("${safe}_${aspect.name.lowercase()}_setlist.png")
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_setlist_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PNG")
                }

                AccentFilledButton(
                    enabled = !rendering && renderedFile != null,
                    onClick = {
                        renderedFile?.let { file ->
                            ExportShareHelper.shareFile(
                                context = context,
                                file = file,
                                mimeType = "image/png",
                                chooserTitle = "Share Setlist Card",
                                subject = setlist.title
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_setlist_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Image")
                }
            }
        }
    }
}

@Composable
private fun FeatureToggleChip(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    tag: String
) {
    val studioTheme = LocalStudioTheme.current
    FilterChip(
        selected = checked,
        onClick = onToggle,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = studioTheme.softTintColor,
            selectedLabelColor = studioTheme.primaryColor,
            selectedLeadingIconColor = studioTheme.primaryColor,
            containerColor = studioTheme.bgColor,
            labelColor = studioTheme.mutedColor
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = checked,
            selectedBorderColor = studioTheme.primaryColor.copy(alpha = 0.6f),
            borderColor = studioTheme.softCardBorder
        ),
        modifier = Modifier.testTag(tag)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PosterStyleControls(
    aspect: PosterAspect,
    onAspectChange: (PosterAspect) -> Unit,
    backdropStyle: PosterBackdropStyle,
    onBackdropChange: (PosterBackdropStyle) -> Unit,
    backdropConfig: PosterBackdropConfig,
    onBackdropConfigChange: (PosterBackdropConfig) -> Unit,
    canRecropBackgroundImage: Boolean = false,
    onPickBackgroundImage: () -> Unit,
    onRecropBackgroundImage: () -> Unit = {},
    onClearBackgroundImage: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var pickerTarget by remember { mutableStateOf<String?>(null) } // "solid" | "grad_start" | "grad_end"

    pickerTarget?.let { target ->
        val (title, initialArgb) = when (target) {
            "solid" -> "Solid Background Color" to backdropConfig.solidColorArgb
            "grad_start" -> "Gradient Start Color" to backdropConfig.gradientStartArgb
            else -> "Gradient End Color" to backdropConfig.gradientEndArgb
        }
        ExportColorPickerDialog(
            title = title,
            initialArgb = initialArgb,
            onConfirm = { pickedArgb ->
                val updated = when (target) {
                    "solid" -> backdropConfig.copy(solidColorArgb = pickedArgb)
                    "grad_start" -> backdropConfig.copy(gradientStartArgb = pickedArgb)
                    else -> backdropConfig.copy(gradientEndArgb = pickedArgb)
                }
                onBackdropConfigChange(updated)
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PosterAspect.entries.forEach { option ->
                val active = aspect == option
                Surface(
                    onClick = { onAspectChange(option) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                    border = BorderStroke(
                        1.dp,
                        if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("poster_aspect_${option.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AccentGradientText(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                            useAccent = active
                        )
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PosterBackdropStyle.entries.forEach { style ->
                val active = backdropStyle == style
                val styleIcon = when (style) {
                    PosterBackdropStyle.SOLID_COLOR -> Icons.Rounded.Palette
                    PosterBackdropStyle.CUSTOM_GRADIENT -> Icons.Rounded.Gradient
                    PosterBackdropStyle.CUSTOM_IMAGE -> Icons.Rounded.Image
                    else -> Icons.Rounded.AutoAwesome
                }
                Surface(
                    onClick = { onBackdropChange(style) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                    border = BorderStroke(
                        1.dp,
                        if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("poster_backdrop_${style.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        AccentGradientIcon(
                            imageVector = styleIcon,
                            contentDescription = null,
                            useAccent = active,
                            fallbackTint = studioTheme.mutedColor,
                            modifier = Modifier.size(14.dp)
                        )
                        AccentGradientText(
                            text = style.label,
                            style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                            useAccent = active
                        )
                    }
                }
            }
        }

        when (backdropStyle) {
            PosterBackdropStyle.SOLID_COLOR -> {
                ColorSwatchPickerRow(
                    label = "Background Color",
                    argb = backdropConfig.solidColorArgb,
                    onClick = { pickerTarget = "solid" },
                    testTag = "poster_solid_color_button"
                )
            }
            PosterBackdropStyle.CUSTOM_GRADIENT -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ColorSwatchChip(
                                label = "Start",
                                argb = backdropConfig.gradientStartArgb,
                                onClick = { pickerTarget = "grad_start" },
                                testTag = "poster_gradient_start_button",
                                modifier = Modifier.weight(1f)
                            )
                            ColorSwatchChip(
                                label = "End",
                                argb = backdropConfig.gradientEndArgb,
                                onClick = { pickerTarget = "grad_end" },
                                testTag = "poster_gradient_end_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Gradient Angle",
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor
                            )
                            Text(
                                text = "${backdropConfig.gradientAngleDeg}°",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = studioTheme.primaryColor
                            )
                        }
                        Slider(
                            value = backdropConfig.gradientAngleDeg.toFloat(),
                            onValueChange = { deg ->
                                onBackdropConfigChange(
                                    backdropConfig.copy(gradientAngleDeg = deg.roundToInt().coerceIn(0, 360))
                                )
                            },
                            valueRange = 0f..360f,
                            colors = SliderDefaults.colors(
                                thumbColor = studioTheme.primaryColor,
                                activeTrackColor = studioTheme.primaryColor
                            ),
                            modifier = Modifier.testTag("poster_gradient_angle_slider")
                        )
                    }
                }
            }
            PosterBackdropStyle.CUSTOM_IMAGE -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val hasImg = backdropConfig.customImageBitmap != null
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (hasImg) {
                                Image(
                                    bitmap = backdropConfig.customImageBitmap!!.asImageBitmap(),
                                    contentDescription = "Selected card background",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(
                                            width = if (aspect == PosterAspect.STORY) 30.dp else 44.dp,
                                            height = if (aspect == PosterAspect.STORY) 52.dp else 44.dp
                                        )
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, studioTheme.softCardBorder, RoundedCornerShape(8.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(studioTheme.softTintColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasImg) "Custom image selected" else "Background image",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (hasImg) {
                                        "Cropped to ${aspect.label} · dimmed for legibility"
                                    } else {
                                        "Choose a photo to crop to ${aspect.label}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                            if (!hasImg) {
                                OutlinedButton(
                                    onClick = onPickBackgroundImage,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("poster_pick_image_button")
                                ) {
                                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Upload", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                IconButton(
                                    onClick = onClearBackgroundImage,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("poster_clear_image_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove background image",
                                        tint = studioTheme.mutedColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (hasImg) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (canRecropBackgroundImage) {
                                    OutlinedButton(
                                        onClick = onRecropBackgroundImage,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("poster_recrop_image_button")
                                    ) {
                                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Crop", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onPickBackgroundImage,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("poster_pick_image_button")
                                ) {
                                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Change", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
            else -> Unit
        }
    }
}

private fun argbToHex(argb: Int): String =
    String.format(Locale.US, "#%06X", argb and 0xFFFFFF)

@Composable
private fun ColorSwatchPickerRow(
    label: String,
    argb: Int,
    onClick: () -> Unit,
    testTag: String
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(argbToHex(argb), style = MaterialTheme.typography.labelSmall, color = studioTheme.mutedColor)
            }
            AccentGradientText(
                text = "Wheel / Hex",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun ColorSwatchChip(
    label: String,
    argb: Int,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(argbToHex(argb), style = MaterialTheme.typography.labelSmall, color = studioTheme.mutedColor)
            }
        }
    }
}

@Composable
private fun ExportColorPickerDialog(
    title: String,
    initialArgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val initialHsl = remember(initialArgb) {
        parseHexToHsl(argbToHex(initialArgb)) ?: HslColor(220, 70, 35)
    }
    var hue by remember(initialArgb) { mutableIntStateOf(initialHsl.h) }
    var saturation by remember(initialArgb) { mutableIntStateOf(initialHsl.s) }
    var lightness by remember(initialArgb) { mutableIntStateOf(initialHsl.l) }
    val previewColor = remember(hue, saturation, lightness) {
        HslColor(hue, saturation, lightness).toComposeColor()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(previewColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
                )
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HslColorWheel(
                    hue = hue,
                    saturation = saturation,
                    lightness = lightness,
                    onHueSatChange = { h, s ->
                        hue = h
                        saturation = s
                    },
                    wheelSize = 188.dp
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Brightness", style = MaterialTheme.typography.labelMedium, color = studioTheme.mutedColor)
                        Text("$lightness%", style = MaterialTheme.typography.labelMedium, color = studioTheme.primaryColor)
                    }
                    Slider(
                        value = lightness.toFloat(),
                        onValueChange = { lightness = it.roundToInt().coerceIn(0, 100) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = studioTheme.primaryColor,
                            activeTrackColor = studioTheme.primaryColor
                        ),
                        modifier = Modifier.testTag("export_color_lightness_slider")
                    )
                }
                HexColorInputRow(
                    hue = hue,
                    saturation = saturation,
                    lightness = lightness,
                    minLightness = 0,
                    maxLightness = 100,
                    label = "Hex Color",
                    testTagName = "export_color_hex_input",
                    onColorParsed = { h, s, l ->
                        hue = h
                        saturation = s
                        lightness = l
                    }
                )
            }
        },
        confirmButton = {
            AccentFilledButton(
                onClick = { onConfirm(previewColor.toArgb()) },
                modifier = Modifier.testTag("export_color_apply_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private suspend fun decodeSampledBackdropBitmap(
    context: Context,
    uri: Uri,
    maxDimPx: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        }
    }.getOrNull()
}

@Composable
private fun PosterPreviewBox(
    aspect: PosterAspect,
    rendering: Boolean,
    previewBitmap: Bitmap?,
    contentDescription: String
) {
    val studioTheme = LocalStudioTheme.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val ratio = if (aspect == PosterAspect.SQUARE) 1f else 9f / 16f
            val previewMod = Modifier
                .heightIn(max = 360.dp)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(16.dp))
            when {
                previewBitmap != null -> {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        modifier = previewMod
                    )
                }
                rendering -> {
                    Box(modifier = previewMod.background(studioTheme.cardColor), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = studioTheme.primaryColor)
                    }
                }
            }
        }
    }
}
