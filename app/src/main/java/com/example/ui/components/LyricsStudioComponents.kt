package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.dictionary.RhymeService
import com.example.data.model.LyricAnalyzer
import com.example.data.model.LyricStructureBlock
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.LoraFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val RhymePalette = listOf(
    Color(0xFF06B6D4),
    Color(0xFFEC4899),
    Color(0xFF10B981),
    Color(0xFFF59E0B),
    Color(0xFF8B5CF6),
    Color(0xFF3B82F6),
    Color(0xFFF43F5E)
)

fun rhymeGroupColor(groupIndex: Int, fallbackPrimary: Color): Color {
    if (groupIndex < 0) return fallbackPrimary
    return if (groupIndex == 0) fallbackPrimary else RhymePalette[groupIndex % RhymePalette.size]
}

class TextUndoRedoController(
    private val maxEntries: Int = 60,
    private val coalesceMs: Long = 700L
) {
    private data class Snapshot(val text: String, val selectionStart: Int, val selectionEnd: Int) {
        fun toTextFieldValue(): TextFieldValue = TextFieldValue(
            text = text,
            selection = TextRange(
                selectionStart.coerceIn(0, text.length),
                selectionEnd.coerceIn(0, text.length)
            )
        )
    }

    private val undoStack = mutableStateListOf<Snapshot>()
    private val redoStack = mutableStateListOf<Snapshot>()
    private var lastPushMs: Long = 0L
    private var lastWasDeleting: Boolean? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun onUserEdit(previous: TextFieldValue, next: TextFieldValue, forceCheckpoint: Boolean = false) {
        if (previous.text == next.text) return
        val now = System.currentTimeMillis()
        val isDeleting = next.text.length < previous.text.length
        val isNewlineInsert = !isDeleting && next.text.endsWith("\n") && !previous.text.endsWith("\n")
        val directionChanged = lastWasDeleting != null && lastWasDeleting != isDeleting
        val bigJump = kotlin.math.abs(next.text.length - previous.text.length) > 1
        val shouldPush = forceCheckpoint ||
            undoStack.isEmpty() ||
            now - lastPushMs > coalesceMs ||
            directionChanged ||
            isNewlineInsert ||
            bigJump
        if (shouldPush) {
            undoStack.add(Snapshot(previous.text, previous.selection.start, previous.selection.end))
            if (undoStack.size > maxEntries) {
                undoStack.removeAt(0)
            }
        }
        lastPushMs = now
        lastWasDeleting = isDeleting
        redoStack.clear()
    }

    fun undo(current: TextFieldValue): TextFieldValue? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeAt(undoStack.lastIndex)
        redoStack.add(Snapshot(current.text, current.selection.start, current.selection.end))
        lastPushMs = 0L
        lastWasDeleting = null
        return prev.toTextFieldValue()
    }

    fun redo(current: TextFieldValue): TextFieldValue? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeAt(redoStack.lastIndex)
        undoStack.add(Snapshot(current.text, current.selection.start, current.selection.end))
        lastPushMs = 0L
        lastWasDeleting = null
        return next.toTextFieldValue()
    }

    fun reset() {
        undoStack.clear()
        redoStack.clear()
        lastPushMs = 0L
        lastWasDeleting = null
    }
}

@Composable
fun AnnotatedLyricsEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    stats: LyricAnalyzer.Stats,
    placeholderText: String,
    readOnly: Boolean = false,
    minHeight: Dp = 240.dp,
    focusRequester: FocusRequester? = null,
    testTagName: String? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val density = LocalDensity.current
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minHeight)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            if (value.text.isEmpty()) {
                Text(
                    text = placeholderText,
                    fontFamily = LoraFontFamily,
                    fontSize = 17.sp,
                    lineHeight = 28.sp,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(end = 88.dp)
                )
            }

            BasicTextField(
                value = value,
                onValueChange = { next ->
                    if (readOnly) {
                        onValueChange(value.copy(selection = next.selection))
                    } else {
                        onValueChange(next)
                    }
                },
                readOnly = readOnly,
                onTextLayout = { textLayout = it },
                textStyle = TextStyle(
                    fontFamily = LoraFontFamily,
                    fontSize = 17.sp,
                    lineHeight = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(studioTheme.primaryColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minHeight - 28.dp)
                    .padding(end = 88.dp)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            )

            // Live per-line syllable count + rhyme badge gutter aligned to each logical line
            val layout = textLayout
            if (layout != null && value.text.isNotEmpty() && layout.layoutInput.text.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .width(82.dp)
                ) {
                    val maxLayoutOffset = layout.layoutInput.text.length
                    stats.lines.forEach { line ->
                        if (line.isHeader || line.text.isNotBlank()) {
                            val safeOffset = line.charStartOffset.coerceIn(0, maxLayoutOffset)
                            val visualLine = layout.getLineForOffset(safeOffset)
                            val topPx = layout.getLineTop(visualLine)
                            val bottomPx = layout.getLineBottom(visualLine)
                            val rowHeightDp = with(density) { (bottomPx - topPx).coerceAtLeast(20f).toDp() }

                            Row(
                                modifier = Modifier
                                    .offset { IntOffset(0, topPx.roundToInt()) }
                                    .height(rowHeightDp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (line.isHeader) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = studioTheme.softTintColor,
                                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f))
                                    ) {
                                        AccentGradientText(
                                            text = "SEC",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = studioTheme.bgColor,
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                    ) {
                                        Text(
                                            text = "${line.syllables}s",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = studioTheme.mutedColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    val letter = line.rhymeLetter
                                    if (letter != null) {
                                        val color = rhymeGroupColor(line.rhymeGroupIndex, studioTheme.primaryColor)
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = color.copy(alpha = if (line.isSlantRhyme) 0.10f else 0.18f),
                                            border = BorderStroke(1.dp, color.copy(alpha = if (line.isSlantRhyme) 0.5f else 0.7f))
                                        ) {
                                            Text(
                                                text = letter,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = color,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StructureOptionsBar(
    allStructures: List<String>,
    onSelectStructure: (String) -> Unit,
    onOpenCustomDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Structures",
                style = MaterialTheme.typography.labelLarge,
                color = studioTheme.mutedColor
            )
            Surface(
                onClick = onOpenCustomDialog,
                shape = RoundedCornerShape(999.dp),
                color = studioTheme.softTintColor,
                border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f)),
                modifier = Modifier.testTag("add_custom_structure_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    AccentGradientText(
                        text = "Add structure kind",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            allStructures.forEach { section ->
                OutlinedButton(
                    onClick = { onSelectStructure(section) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("+ $section", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomStructureDialog(
    customStructures: List<String>,
    onAddCustom: (String) -> Unit,
    onRemoveCustom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()
    var draft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Text("Structure options", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add custom song structures (like Rap Verse, Chant, Beat Switch, or Coda) to your quick-insert bar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 32) draft = it },
                    label = { Text("New structure kind") },
                    placeholder = { Text("e.g. Rap Verse, Chant, Coda") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_structure_input")
                )

                val quickIdeas = listOf("Verse 1", "Verse 2", "Rap Verse", "Beat Switch", "Chant", "Coda")
                    .filter { idea -> customStructures.none { it.equals(idea, ignoreCase = true) } }
                if (quickIdeas.isNotEmpty()) {
                    Text(
                        text = "Quick suggestions",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickIdeas.forEach { idea ->
                            OutlinedButton(
                                onClick = { onAddCustom(idea) },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("+ $idea", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (customStructures.isNotEmpty()) {
                    Text(
                        text = "Your added kinds",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        customStructures.forEach { kind ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor,
                                border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = kind,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove $kind",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .clickable { onRemoveCustom(kind) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AccentFilledButton(
                onClick = {
                    val cleaned = draft.trim()
                    if (cleaned.isNotEmpty()) {
                        onAddCustom(cleaned)
                        draft = ""
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(if (draft.isNotBlank()) "Add" else stringResource(R.string.done))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun StructuredLyricsSectionList(
    lyricsText: String,
    allStructures: List<String>,
    readOnly: Boolean = false,
    structureCommentCounts: Map<Int, Int> = emptyMap(),
    structureSuggestionCounts: Map<Int, Int> = emptyMap(),
    sectionAttributions: Map<String, String> = emptyMap(),
    contributorOptions: List<String> = emptyList(),
    onAssignSectionAttribution: ((String, String) -> Unit)? = null,
    onCommentStructure: ((Int, String) -> Unit)? = null,
    onSuggestStructure: ((Int, String, String) -> Unit)? = null,
    onBodySelectionChanged: ((Int, String, TextFieldValue) -> Unit)? = null,
    onLyricsUpdated: (String) -> Unit,
    onAddStructureKind: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val blocks = remember(lyricsText) { LyricAnalyzer.parseStructures(lyricsText) }

    fun commitBlocks(next: List<LyricStructureBlock>) {
        if (!readOnly) {
            val renumbered = LyricAnalyzer.renumberDuplicateStructureLabels(next)
            onLyricsUpdated(LyricAnalyzer.serializeStructures(renumbered))
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (blocks.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = studioTheme.cardColor.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No separated structures yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (readOnly) "No structure sections have been added to this track yet."
                        else "Tap any structure chip above (like + Verse or + Chorus) to create separated cards with per-section rhyme schemes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                }
            }
        } else {
            blocks.forEachIndexed { idx, block ->
                val secLabel = block.label ?: "Structure ${idx + 1}"
                val attrKey = "${secLabel.lowercase()}#${idx}"
                val assignedContributor = sectionAttributions[attrKey]
                    ?: sectionAttributions[secLabel.lowercase()]
                    ?: ""
                StructureSectionCard(
                    index = idx,
                    block = block,
                    readOnly = readOnly,
                    commentCount = structureCommentCounts[idx] ?: 0,
                    suggestionCount = structureSuggestionCounts[idx] ?: 0,
                    assignedContributor = assignedContributor,
                    contributorOptions = contributorOptions,
                    onAssignContributor = onAssignSectionAttribution?.let { cb ->
                        { name -> cb(attrKey, name) }
                    },
                    onCommentClick = onCommentStructure?.let { cb -> { cb(idx, secLabel) } },
                    onSuggestClick = onSuggestStructure?.let { cb -> { cb(idx, secLabel, block.body) } },
                    onBodySelectionChange = onBodySelectionChanged?.let { cb -> { tfv -> cb(idx, secLabel, tfv) } },
                    canMoveUp = !readOnly && idx > 0,
                    canMoveDown = !readOnly && idx < blocks.lastIndex,
                    allStructures = allStructures,
                    onLabelChange = { newLabel ->
                        val updated = blocks.toMutableList()
                        updated[idx] = block.copy(label = newLabel)
                        commitBlocks(updated)
                    },
                    onBodyChange = { newBody ->
                        val updated = blocks.toMutableList()
                        updated[idx] = block.copy(body = newBody)
                        commitBlocks(updated)
                    },
                    onMoveUp = {
                        if (idx > 0) {
                            val updated = blocks.toMutableList()
                            val item = updated.removeAt(idx)
                            updated.add(idx - 1, item)
                            commitBlocks(updated)
                        }
                    },
                    onMoveDown = {
                        if (idx < blocks.lastIndex) {
                            val updated = blocks.toMutableList()
                            val item = updated.removeAt(idx)
                            updated.add(idx + 1, item)
                            commitBlocks(updated)
                        }
                    },
                    onDelete = {
                        val updated = blocks.toMutableList()
                        updated.removeAt(idx)
                        commitBlocks(updated)
                    },
                    onAddCustomKind = onAddStructureKind
                )
            }
        }
    }
}

@Composable
private fun StructureSectionCard(
    index: Int,
    block: LyricStructureBlock,
    readOnly: Boolean,
    commentCount: Int,
    suggestionCount: Int,
    assignedContributor: String,
    contributorOptions: List<String>,
    onAssignContributor: ((String) -> Unit)?,
    onCommentClick: (() -> Unit)?,
    onSuggestClick: (() -> Unit)?,
    onBodySelectionChange: ((TextFieldValue) -> Unit)?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    allStructures: List<String>,
    onLabelChange: (String?) -> Unit,
    onBodyChange: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onAddCustomKind: (String) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val undoController = remember(block.id) { TextUndoRedoController() }
    var bodyField by remember(block.id) { mutableStateOf(TextFieldValue(block.body)) }
    if (bodyField.text != block.body) {
        val clampedStart = bodyField.selection.start.coerceIn(0, block.body.length)
        val clampedEnd = bodyField.selection.end.coerceIn(0, block.body.length)
        bodyField = TextFieldValue(block.body, TextRange(clampedStart, clampedEnd))
    }

    val rhymeZoneVersion by LyricAnalyzer.rhymeZoneVersion.collectAsStateWithLifecycle()
    LaunchedEffect(block.body) {
        delay(350)
        RhymeService.syncLyricsWithRhymeZone(block.body)
    }

    val secStats = remember(block.body, bodyField.selection.start, rhymeZoneVersion) {
        LyricAnalyzer.analyze(block.body, bodyField.selection.start)
    }
    var showKindMenu by remember { mutableStateOf(false) }
    var showCustomRename by remember { mutableStateOf(false) }
    var showAttributionMenu by remember { mutableStateOf(false) }
    var showCustomAttrDialog by remember { mutableStateOf(false) }

    if (showCustomAttrDialog && onAssignContributor != null && !readOnly) {
        val attrImeGuard = rememberWindowImeGuard()
        var customAttr by remember(assignedContributor) { mutableStateOf(assignedContributor) }
        AlertDialog(
            onDismissRequest = { showCustomAttrDialog = false },
            properties = DialogProperties(dismissOnBackPress = !attrImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(attrImeGuard)
                Text("Credit ${block.label ?: "Section"}", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                OutlinedTextField(
                    value = customAttr,
                    onValueChange = { if (it.length <= 36) customAttr = it },
                    label = { Text("Writer / Contributor") },
                    placeholder = { Text("e.g. Alex or @handle") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AccentFilledButton(
                    onClick = {
                        onAssignContributor(customAttr.trim())
                        showCustomAttrDialog = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomAttrDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showCustomRename && !readOnly) {
        val renameImeGuard = rememberWindowImeGuard()
        var customLabel by remember(block.label) { mutableStateOf(block.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showCustomRename = false },
            properties = DialogProperties(dismissOnBackPress = !renameImeGuard.shouldBlockBackDismiss),
            shape = RoundedCornerShape(26.dp),
            containerColor = studioTheme.cardColor,
            title = {
                WindowImeGuardEffect(renameImeGuard)
                Text("Rename structure", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { if (it.length <= 32) customLabel = it },
                    label = { Text("Structure label") },
                    placeholder = { Text("e.g. Verse 2, Bridge") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AccentFilledButton(
                    onClick = {
                        val clean = customLabel.trim().replace("[", "").replace("]", "")
                        if (clean.isNotEmpty()) {
                            onLabelChange(clean)
                            if (allStructures.none { it.equals(clean, ignoreCase = true) }) {
                                onAddCustomKind(clean)
                            }
                        }
                        showCustomRename = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRename = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Structure picker pill + Section Rhyme Scheme + Comment + Remove
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        Surface(
                            onClick = { if (!readOnly) showKindMenu = true },
                            enabled = !readOnly,
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor,
                            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    end = if (readOnly) 12.dp else 6.dp,
                                    top = 5.dp,
                                    bottom = 5.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                AccentGradientText(
                                    text = block.label ?: "Unlabeled",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!readOnly) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Change structure kind",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showKindMenu,
                            onDismissRequest = { showKindMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Custom label…") },
                                onClick = {
                                    showKindMenu = false
                                    showCustomRename = true
                                }
                            )
                            allStructures.forEach { kind ->
                                DropdownMenuItem(
                                    text = { Text(kind) },
                                    onClick = {
                                        showKindMenu = false
                                        onLabelChange(kind)
                                    }
                                )
                            }
                        }
                    }

                    if (secStats.overallSchemePattern != "—") {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder)
                        ) {
                            Text(
                                text = "${secStats.overallSchemePattern} · ${secStats.totalSyllables}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = studioTheme.mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (assignedContributor.isNotBlank() || (!readOnly && onAssignContributor != null)) {
                        Box {
                            Surface(
                                onClick = { if (!readOnly && onAssignContributor != null) showAttributionMenu = true },
                                enabled = !readOnly && onAssignContributor != null,
                                shape = RoundedCornerShape(999.dp),
                                color = if (assignedContributor.isNotBlank()) studioTheme.softTintColor else studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonOutline,
                                        contentDescription = "Section credit",
                                        tint = if (assignedContributor.isNotBlank()) studioTheme.primaryColor else studioTheme.mutedColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = assignedContributor.ifBlank { "Credit" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (assignedContributor.isNotBlank()) studioTheme.primaryColor else studioTheme.mutedColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showAttributionMenu,
                                onDismissRequest = { showAttributionMenu = false }
                            ) {
                                if (assignedContributor.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Clear attribution") },
                                        onClick = {
                                            showAttributionMenu = false
                                            onAssignContributor?.invoke("")
                                        }
                                    )
                                }
                                contributorOptions.distinct().forEach { contributor ->
                                    DropdownMenuItem(
                                        text = { Text(contributor) },
                                        onClick = {
                                            showAttributionMenu = false
                                            onAssignContributor?.invoke(contributor)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Custom contributor…") },
                                    onClick = {
                                        showAttributionMenu = false
                                        showCustomAttrDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onCommentClick != null || onSuggestClick != null) {
                        var showCollabMenu by remember { mutableStateOf(false) }
                        val combinedCount = commentCount + suggestionCount
                        Box {
                            Surface(
                                onClick = {
                                    when {
                                        onCommentClick != null && onSuggestClick != null -> showCollabMenu = true
                                        onCommentClick != null -> onCommentClick()
                                        else -> onSuggestClick?.invoke()
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (combinedCount > 0) studioTheme.softTintColor else studioTheme.bgColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (combinedCount > 0) studioTheme.primaryColor.copy(alpha = 0.45f)
                                    else studioTheme.softCardBorder
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("comment_suggest_structure_btn_$index")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "Comment or suggest on ${block.label ?: "structure"}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    if (combinedCount > 0) {
                                        AccentGradientText(
                                            text = "$combinedCount",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                            if (onCommentClick != null && onSuggestClick != null) {
                                DropdownMenu(
                                    expanded = showCollabMenu,
                                    onDismissRequest = { showCollabMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (commentCount > 0) "Add Comment ($commentCount)"
                                                else "Add Comment"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showCollabMenu = false
                                            onCommentClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (suggestionCount > 0) "Propose Edit ($suggestionCount)"
                                                else "Propose Edit"
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.RateReview,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showCollabMenu = false
                                            onSuggestClick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (!readOnly) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove structure",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (!readOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val restored = undoController.undo(bodyField)
                                if (restored != null) {
                                    bodyField = restored
                                    onBodyChange(restored.text)
                                    onBodySelectionChange?.invoke(restored)
                                }
                            },
                            enabled = undoController.canUndo,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("section_undo_$index")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo section edits",
                                tint = if (undoController.canUndo) studioTheme.primaryColor
                                else studioTheme.mutedColor.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val restored = undoController.redo(bodyField)
                                if (restored != null) {
                                    bodyField = restored
                                    onBodyChange(restored.text)
                                    onBodySelectionChange?.invoke(restored)
                                }
                            },
                            enabled = undoController.canRedo,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("section_redo_$index")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = "Redo section edits",
                                tint = if (undoController.canRedo) studioTheme.primaryColor
                                else studioTheme.mutedColor.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canMoveUp) {
                            IconButton(
                                onClick = onMoveUp,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move structure up",
                                    tint = studioTheme.mutedColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (canMoveDown) {
                            IconButton(
                                onClick = onMoveDown,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move structure down",
                                    tint = studioTheme.mutedColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnnotatedLyricsEditor(
                value = bodyField,
                onValueChange = { next ->
                    if (!readOnly) {
                        undoController.onUserEdit(bodyField, next)
                        bodyField = next
                        onBodyChange(next.text)
                    } else {
                        bodyField = bodyField.copy(selection = next.selection)
                    }
                    onBodySelectionChange?.invoke(next)
                },
                readOnly = readOnly,
                stats = secStats,
                placeholderText = "Write lines for ${block.label ?: "this structure"}…",
                minHeight = 96.dp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RhymeAndSchemeCard(
    stats: LyricAnalyzer.Stats,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    if (stats.lyricLineCount == 0 && stats.sectionSchemes.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("rhyme_scheme_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Rhyme & Scheme Detector",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Powered by RhymeZone",
                            style = MaterialTheme.typography.labelSmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.softTintColor,
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.35f))
                ) {
                    AccentGradientText(
                        text = "${stats.overallSchemePattern} · ${stats.overallSchemeLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Per-structure scheme pills
            if (stats.sectionSchemes.size > 1 || (stats.sectionSchemes.size == 1 && stats.sections.isNotEmpty())) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    stats.sectionSchemes.forEach { sec ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder)
                        ) {
                            Text(
                                text = "${sec.sectionLabel}: ${sec.pattern} (${sec.classification} · ${sec.totalSyllables}s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // End rhyme families
            if (stats.rhymeGroups.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Detected end rhymes",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        stats.rhymeGroups.forEach { group ->
                            val color = rhymeGroupColor(group.groupIndex, studioTheme.primaryColor)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = color.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Text(
                                        text = buildString {
                                            append(group.letter)
                                            if (group.isSlantGroup) append(" (slant)")
                                            append(": ")
                                            append(group.words.joinToString(" · "))
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Internal rhymes
            if (stats.internalRhymes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Internal rhymes",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        stats.internalRhymes.forEach { hit ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder)
                            ) {
                                Text(
                                    text = "L${hit.lineNumber}: ${hit.words.joinToString(" ↔ ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Slant / near rhymes
            if (stats.slantPairs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Near / slant rhymes",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        stats.slantPairs.forEach { pair ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.bgColor,
                                border = BorderStroke(1.dp, studioTheme.softCardBorder)
                            ) {
                                Text(
                                    text = "~ ${pair.wordA} (L${pair.lineA}) / ${pair.wordB} (L${pair.lineB})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.mutedColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
