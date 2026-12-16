package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.audio.MemoEditSettings
import com.example.audio.PlaybackState
import com.example.audio.VoiceMemoAudioController
import com.example.audio.VoiceMemoAudioProcessor
import com.example.data.model.VoiceMemoItem
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object VoiceMemoTrimMath {
    const val MIN_SPAN_MS = 300L

    fun formatSecondsHundredths(ms: Long): String =
        String.format(Locale.US, "%.2f", ms.coerceAtLeast(0L) / 1000.0)

    fun parseSecondsToMs(input: String): Long? {
        val normalized = input.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        val sec = normalized.toDoubleOrNull() ?: return null
        if (sec.isNaN() || sec.isInfinite() || sec < 0.0) return null
        return (sec * 1000.0).roundToLong()
    }

    fun clampStartMs(candidateMs: Long, currentEndMs: Long, totalDurationMs: Long): Pair<Long, Long> {
        val safeTotal = totalDurationMs.coerceAtLeast(MIN_SPAN_MS)
        val maxStart = (safeTotal - MIN_SPAN_MS).coerceAtLeast(0L)
        val newStart = candidateMs.coerceIn(0L, maxStart)
        val newEnd = currentEndMs.coerceIn((newStart + MIN_SPAN_MS).coerceAtMost(safeTotal), safeTotal)
        return newStart to newEnd
    }

    fun clampEndMs(candidateMs: Long, currentStartMs: Long, totalDurationMs: Long): Pair<Long, Long> {
        val safeTotal = totalDurationMs.coerceAtLeast(MIN_SPAN_MS)
        val minEnd = MIN_SPAN_MS.coerceAtMost(safeTotal)
        val newEnd = candidateMs.coerceIn(minEnd, safeTotal)
        val maxStart = (newEnd - MIN_SPAN_MS).coerceAtLeast(0L)
        val newStart = currentStartMs.coerceIn(0L, maxStart)
        return newStart to newEnd
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceMemoEditorDialog(
    memo: VoiceMemoItem,
    sourceFile: File?,
    availableSections: List<String>,
    memoAudio: VoiceMemoAudioController,
    playbackState: PlaybackState,
    onCreateTempOutputFile: () -> Pair<String, File>,
    onDiscardTempFile: (String) -> Unit,
    onConfirmSave: (
        renderedFileName: String,
        renderedDurationMs: Long,
        title: String,
        structureLabel: String,
        overwriteExisting: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    val imeGuard = rememberWindowImeGuard()

    var waveformPeaks by remember(sourceFile?.absolutePath) {
        mutableStateOf(List(56) { 0.22f })
    }
    var totalDurationMs by remember(memo.id, sourceFile?.absolutePath) {
        mutableLongStateOf(memo.durationMs.coerceAtLeast(500L))
    }
    var trimStartMs by remember(memo.id) { mutableLongStateOf(0L) }
    var trimEndMs by remember(memo.id) { mutableLongStateOf(memo.durationMs.coerceAtLeast(500L)) }
    var trimStartInput by remember(memo.id) {
        mutableStateOf(VoiceMemoTrimMath.formatSecondsHundredths(0L))
    }
    var trimEndInput by remember(memo.id) {
        mutableStateOf(VoiceMemoTrimMath.formatSecondsHundredths(memo.durationMs.coerceAtLeast(500L)))
    }
    var fadeInMs by remember(memo.id) { mutableLongStateOf(0L) }
    var fadeOutMs by remember(memo.id) { mutableLongStateOf(0L) }
    var gainFactor by remember(memo.id) { mutableFloatStateOf(1.0f) }
    var speedFactor by remember(memo.id) { mutableFloatStateOf(1.0f) }

    val focusManager = LocalFocusManager.current

    fun syncInputsToRange(startMs: Long, endMs: Long) {
        trimStartMs = startMs
        trimEndMs = endMs
        trimStartInput = VoiceMemoTrimMath.formatSecondsHundredths(startMs)
        trimEndInput = VoiceMemoTrimMath.formatSecondsHundredths(endMs)
    }

    var saveMode by remember(memo.id) { mutableStateOf("overwrite") }
    var titleInput by remember(memo.id) { mutableStateOf(memo.name) }
    var selectedSection by remember(memo.id) { mutableStateOf(memo.structureLabel) }

    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var previewFileName by remember { mutableStateOf<String?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var previewSignature by remember { mutableStateOf<MemoEditSettings?>(null) }
    var previewDurationMs by remember { mutableLongStateOf(0L) }
    var handedOffFileName by remember { mutableStateOf<String?>(null) }

    val previewPlaybackId = remember(memo.id) { "memo_editor_preview_${memo.id}" }
    val isPreviewPlaying = playbackState.playingMemoId == previewPlaybackId && playbackState.isPlaying

    val orderedSections = remember(availableSections) {
        availableSections.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    }
    val effectiveSection = remember(selectedSection, orderedSections) {
        orderedSections.firstOrNull { it.equals(selectedSection.trim(), ignoreCase = true) } ?: ""
    }

    LaunchedEffect(sourceFile?.absolutePath) {
        if (sourceFile != null && sourceFile.exists()) {
            val realDuration = VoiceMemoAudioProcessor.readDurationMs(sourceFile)
                .coerceAtLeast(memo.durationMs)
                .coerceAtLeast(400L)
            totalDurationMs = realDuration
            syncInputsToRange(0L, realDuration)
            waveformPeaks = VoiceMemoAudioProcessor.extractWaveformPeaks(sourceFile, 56)
        }
    }

    DisposableEffect(memo.id) {
        onDispose {
            if (playbackState.playingMemoId == previewPlaybackId) {
                memoAudio.stopPlayback()
            }
            val leftover = previewFileName
            if (!leftover.isNullOrBlank() && leftover != handedOffFileName) {
                onDiscardTempFile(leftover)
            }
        }
    }

    fun buildCurrentSettings(): MemoEditSettings {
        val safeStart = trimStartMs.coerceIn(0L, (totalDurationMs - 300L).coerceAtLeast(0L))
        val safeEnd = trimEndMs.coerceIn((safeStart + 300L).coerceAtMost(totalDurationMs), totalDurationMs)
        return MemoEditSettings(
            trimStartMs = safeStart,
            trimEndMs = safeEnd,
            fadeInMs = fadeInMs.coerceIn(0L, 2000L),
            fadeOutMs = fadeOutMs.coerceIn(0L, 2000L),
            gainFactor = gainFactor.coerceIn(0.4f, 2.2f),
            speedFactor = speedFactor.coerceIn(0.75f, 1.5f)
        )
    }

    suspend fun ensureRendered(settings: MemoEditSettings): Pair<String, Long>? {
        val existingName = previewFileName
        val existingFile = previewFile
        if (previewSignature == settings && existingName != null && existingFile != null && existingFile.exists()) {
            return existingName to previewDurationMs
        }
        val src = sourceFile
        if (src == null || !src.exists()) {
            errorMsg = "Audio file is not downloaded yet. Play the memo once first."
            return null
        }
        if (playbackState.playingMemoId == previewPlaybackId) {
            memoAudio.stopPlayback()
        }
        existingName?.let { onDiscardTempFile(it) }
        previewFileName = null
        previewFile = null
        previewSignature = null

        val (outName, outFile) = onCreateTempOutputFile()
        val res = VoiceMemoAudioProcessor.renderEditedMemo(src, outFile, settings)
        return res.fold(
            onSuccess = { rendered ->
                previewFileName = outName
                previewFile = rendered.file
                previewSignature = settings
                previewDurationMs = rendered.durationMs
                outName to rendered.durationMs
            },
            onFailure = { err ->
                onDiscardTempFile(outName)
                errorMsg = err.localizedMessage ?: "Failed to process audio."
                null
            }
        )
    }

    val estimatedOutMs = remember(trimStartMs, trimEndMs, speedFactor, totalDurationMs) {
        val span = (trimEndMs - trimStartMs).coerceAtLeast(300L)
        (span / speedFactor.coerceIn(0.75f, 1.5f)).roundToLong().coerceAtLeast(250L)
    }

    AlertDialog(
        onDismissRequest = {
            if (!busy) {
                if (playbackState.playingMemoId == previewPlaybackId) memoAudio.stopPlayback()
                onDismiss()
            }
        },
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss && !busy),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text("Edit Voice Memo Audio", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selected: ${formatDurationMs(trimStartMs)} – ${formatDurationMs(trimEndMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = studioTheme.mutedColor
                            )
                            AccentGradientText(
                                text = "Output ~${formatDurationMs(estimatedOutMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val activeBarColor = studioTheme.primaryColor
                        val inactiveBarColor = studioTheme.mutedColor.copy(alpha = 0.28f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            val bars = waveformPeaks
                            if (bars.isNotEmpty() && size.width > 0f && size.height > 0f) {
                                val slotW = size.width / bars.size
                                val barW = (slotW * 0.62f).coerceAtLeast(2f)
                                val startFrac = (trimStartMs.toFloat() / totalDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                                val endFrac = (trimEndMs.toFloat() / totalDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                                bars.forEachIndexed { idx, amp ->
                                    val barFrac = (idx + 0.5f) / bars.size
                                    val inRange = barFrac in startFrac..endFrac
                                    val h = (size.height * amp.coerceIn(0.1f, 1f)).coerceAtLeast(4f)
                                    val x = idx * slotW + (slotW - barW) / 2f
                                    val y = (size.height - h) / 2f
                                    drawRoundRect(
                                        color = if (inRange) activeBarColor else inactiveBarColor,
                                        topLeft = Offset(x, y),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                    )
                                }
                            }
                        }

                        val sliderUpper = totalDurationMs.coerceAtLeast(VoiceMemoTrimMath.MIN_SPAN_MS + 50L).toFloat()
                        val safeStartF = trimStartMs.toFloat().coerceIn(0f, sliderUpper)
                        val safeEndF = trimEndMs.toFloat().coerceIn(safeStartF, sliderUpper)
                        RangeSlider(
                            value = safeStartF..safeEndF,
                            onValueChange = { range ->
                                val rawStart = range.start.roundToLong()
                                val rawEnd = range.endInclusive.roundToLong()
                                val (clampedStart, clampedEnd) = if (rawStart != trimStartMs) {
                                    VoiceMemoTrimMath.clampStartMs(rawStart, rawEnd, totalDurationMs)
                                } else {
                                    VoiceMemoTrimMath.clampEndMs(rawEnd, rawStart, totalDurationMs)
                                }
                                syncInputsToRange(clampedStart, clampedEnd)
                            },
                            valueRange = 0f..sliderUpper,
                            colors = SliderDefaults.colors(
                                thumbColor = studioTheme.primaryColor,
                                activeTrackColor = studioTheme.primaryColor,
                                inactiveTrackColor = studioTheme.mutedColor.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memo_editor_main_trim_range_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = !busy && sourceFile != null,
                                onClick = {
                                    if (isPreviewPlaying) {
                                        memoAudio.stopPlayback()
                                    } else {
                                        errorMsg = null
                                        busy = true
                                        val settings = buildCurrentSettings()
                                        scope.launch {
                                            val rendered = ensureRendered(settings)
                                            busy = false
                                            val f = previewFile
                                            if (rendered != null && f != null) {
                                                memoAudio.togglePlay(scope, previewPlaybackId, f)
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("memo_editor_audition_button")
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPreviewPlaying) "Pause Preview" else "Audition Edit")
                            }

                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    syncInputsToRange(0L, totalDurationMs)
                                    fadeInMs = 0L
                                    fadeOutMs = 0L
                                    gainFactor = 1.0f
                                    speedFactor = 1.0f
                                    errorMsg = null
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }

                // Precision numeric inputs + granular step buttons
                TrimEndpointPrecisionPanel(
                    label = "Trim Start",
                    valueText = trimStartInput,
                    maxSecondsText = VoiceMemoTrimMath.formatSecondsHundredths(totalDurationMs),
                    testTagPrefix = "memo_editor_trim_start",
                    onTextChange = { raw ->
                        trimStartInput = raw
                        VoiceMemoTrimMath.parseSecondsToMs(raw)?.let { parsedMs ->
                            val (s, e) = VoiceMemoTrimMath.clampStartMs(parsedMs, trimEndMs, totalDurationMs)
                            trimStartMs = s
                            trimEndMs = e
                        }
                    },
                    onFocusLost = {
                        val parsedMs = VoiceMemoTrimMath.parseSecondsToMs(trimStartInput)
                        if (parsedMs != null) {
                            val (s, e) = VoiceMemoTrimMath.clampStartMs(parsedMs, trimEndMs, totalDurationMs)
                            syncInputsToRange(s, e)
                        } else {
                            syncInputsToRange(trimStartMs, trimEndMs)
                        }
                    },
                    onStepMs = { deltaMs ->
                        focusManager.clearFocus(force = true)
                        val (s, e) = VoiceMemoTrimMath.clampStartMs(trimStartMs + deltaMs, trimEndMs, totalDurationMs)
                        syncInputsToRange(s, e)
                    }
                )

                TrimEndpointPrecisionPanel(
                    label = "Trim End",
                    valueText = trimEndInput,
                    maxSecondsText = VoiceMemoTrimMath.formatSecondsHundredths(totalDurationMs),
                    testTagPrefix = "memo_editor_trim_end",
                    onTextChange = { raw ->
                        trimEndInput = raw
                        VoiceMemoTrimMath.parseSecondsToMs(raw)?.let { parsedMs ->
                            val (s, e) = VoiceMemoTrimMath.clampEndMs(parsedMs, trimStartMs, totalDurationMs)
                            trimStartMs = s
                            trimEndMs = e
                        }
                    },
                    onFocusLost = {
                        val parsedMs = VoiceMemoTrimMath.parseSecondsToMs(trimEndInput)
                        if (parsedMs != null) {
                            val (s, e) = VoiceMemoTrimMath.clampEndMs(parsedMs, trimStartMs, totalDurationMs)
                            syncInputsToRange(s, e)
                        } else {
                            syncInputsToRange(trimStartMs, trimEndMs)
                        }
                    },
                    onStepMs = { deltaMs ->
                        focusManager.clearFocus(force = true)
                        val (s, e) = VoiceMemoTrimMath.clampEndMs(trimEndMs + deltaMs, trimStartMs, totalDurationMs)
                        syncInputsToRange(s, e)
                    }
                )

                // Fade In / Out
                Text(
                    text = "Fade In (${fadeInMs}ms) · Fade Out (${fadeOutMs}ms)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Slider(
                        value = fadeInMs.toFloat(),
                        onValueChange = { fadeInMs = ((it / 100f).roundToInt() * 100L).coerceIn(0L, 2000L) },
                        valueRange = 0f..2000f,
                        colors = SliderDefaults.colors(
                            thumbColor = studioTheme.primaryColor,
                            activeTrackColor = studioTheme.primaryColor
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = fadeOutMs.toFloat(),
                        onValueChange = { fadeOutMs = ((it / 100f).roundToInt() * 100L).coerceIn(0L, 2000L) },
                        valueRange = 0f..2000f,
                        colors = SliderDefaults.colors(
                            thumbColor = studioTheme.primaryColor,
                            activeTrackColor = studioTheme.primaryColor
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Gain & Speed
                val gainPct = (gainFactor * 100).roundToInt()
                Text(
                    text = "Volume Gain ($gainPct%)",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = gainFactor,
                    onValueChange = { gainFactor = ((it * 20f).roundToInt() / 20f).coerceIn(0.4f, 2.2f) },
                    valueRange = 0.4f..2.2f,
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor
                    )
                )

                val speedLabel = String.format("%.2fx", speedFactor)
                Text(
                    text = "Playback Speed ($speedLabel)",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = speedFactor,
                    onValueChange = { speedFactor = ((it * 20f).roundToInt() / 20f).coerceIn(0.75f, 1.5f) },
                    valueRange = 0.75f..1.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor
                    )
                )

                SegmentedRow(
                    options = listOf("overwrite" to "Overwrite Memo", "new" to "Save as New"),
                    selectedKey = saveMode,
                    onSelect = { key ->
                        saveMode = key
                        if (key == "new" && titleInput.trim() == memo.name.trim()) {
                            titleInput = "${memo.name.trim()} (Edited)".take(80)
                        } else if (key == "overwrite" && titleInput.trim() == "${memo.name.trim()} (Edited)".take(80)) {
                            titleInput = memo.name
                        }
                    },
                    modifier = Modifier.testTag("memo_editor_save_mode")
                )

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { if (it.length <= 80) titleInput = it },
                    label = { Text("Memo title") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memo_editor_title_input")
                )

                Text(
                    text = "Section assignment",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isEntire = effectiveSection.isBlank()
                    Surface(
                        onClick = { selectedSection = "" },
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (isEntire) studioTheme.primaryColor else studioTheme.softCardBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier.background(
                                brush = if (isEntire) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                                shape = RoundedCornerShape(999.dp)
                            )
                        ) {
                            Text(
                                text = "Entire Song",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isEntire) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    orderedSections.forEach { sec ->
                        val active = effectiveSection.equals(sec, ignoreCase = true)
                        Surface(
                            onClick = { selectedSection = sec },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            )
                        ) {
                            Box(
                                modifier = Modifier.background(
                                    brush = if (active) studioTheme.accentBrush else SolidColor(studioTheme.bgColor),
                                    shape = RoundedCornerShape(999.dp)
                                )
                            ) {
                                Text(
                                    text = sec,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) studioTheme.onAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !busy && sourceFile != null,
                onClick = {
                    if (busy) return@AccentFilledButton
                    errorMsg = null
                    busy = true
                    val settings = buildCurrentSettings()
                    scope.launch {
                        val rendered = ensureRendered(settings)
                        busy = false
                        if (rendered != null) {
                            val (renderedName, renderedDuration) = rendered
                            handedOffFileName = renderedName
                            if (playbackState.playingMemoId == previewPlaybackId) {
                                memoAudio.stopPlayback()
                            }
                            onConfirmSave(
                                renderedName,
                                renderedDuration,
                                titleInput.trim().ifEmpty { memo.name.ifBlank { "Voice Memo" } },
                                effectiveSection,
                                saveMode == "overwrite"
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("memo_editor_save_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        color = studioTheme.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rendering…")
                } else {
                    Text(if (saveMode == "overwrite") "Overwrite" else "Save New")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    if (playbackState.playingMemoId == previewPlaybackId) memoAudio.stopPlayback()
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun TrimEndpointPrecisionPanel(
    label: String,
    valueText: String,
    maxSecondsText: String,
    testTagPrefix: String,
    onTextChange: (String) -> Unit,
    onFocusLost: () -> Unit,
    onStepMs: (Long) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var hadFocus by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = studioTheme.bgColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Range 0.00 – ${maxSecondsText}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = studioTheme.mutedColor
                    )
                }
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { next ->
                        if (next.length <= 10 && next.all { it.isDigit() || it == '.' || it == ',' }) {
                            onTextChange(next)
                        }
                    },
                    singleLine = true,
                    suffix = { Text("s", style = MaterialTheme.typography.labelMedium) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onFocusLost() }
                    ),
                    textStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.cardColor,
                        unfocusedContainerColor = studioTheme.cardColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .width(124.dp)
                        .onFocusChanged { focusState ->
                            if (hadFocus && !focusState.isFocused) {
                                onFocusLost()
                            }
                            hadFocus = focusState.isFocused
                        }
                        .testTag("${testTagPrefix}_input")
                )
            }

            val negativeSteps = listOf(
                "-1s" to -1000L,
                "-0.1s" to -100L,
                "-0.01s" to -10L
            )
            val positiveSteps = listOf(
                "+0.01s" to 10L,
                "+0.1s" to 100L,
                "+1s" to 1000L
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                negativeSteps.forEach { (stepLabel, deltaMs) ->
                    OutlinedButton(
                        onClick = { onStepMs(deltaMs) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_step_$stepLabel")
                    ) {
                        Text(
                            text = stepLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                positiveSteps.forEach { (stepLabel, deltaMs) ->
                    OutlinedButton(
                        onClick = { onStepMs(deltaMs) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_step_$stepLabel")
                    ) {
                        Text(
                            text = stepLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

