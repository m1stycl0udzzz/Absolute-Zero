package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.dictionary.DictionaryEntryResult
import com.example.data.dictionary.DictionaryService
import com.example.data.dictionary.RhymeCandidate
import com.example.data.dictionary.RhymeService
import com.example.data.model.LyricAnalyzer
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongwritingToolsSheet(
    currentLyrics: String,
    canWrite: Boolean,
    onAppendToLyrics: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val imeGuard = rememberWindowImeGuard()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(imeGuard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentGradientIcon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Text("Songwriting Tools", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close songwriting tools")
                }
            }

            SongwritingToolsPanel(
                currentLyrics = currentLyrics,
                canWrite = canWrite,
                onAppendToLyrics = onAppendToLyrics
            )
        }
    }
}

@Composable
fun SongwritingToolsPanel(
    currentLyrics: String,
    canWrite: Boolean,
    onAppendToLyrics: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTool by remember { mutableStateOf("rhymes") } // "rhymes" | "dictionary"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SegmentedRow(
            options = listOf(
                "rhymes" to "Rhymes & Syllables",
                "dictionary" to "Dictionary"
            ),
            selectedKey = activeTool,
            onSelect = { activeTool = it }
        )

        if (activeTool == "dictionary") {
            DictionaryLookupPanel(
                currentLyrics = currentLyrics,
                canWrite = canWrite,
                onAppendToLyrics = onAppendToLyrics
            )
        } else {
            RhymeAndSyllableLab(
                currentLyrics = currentLyrics,
                canWrite = canWrite,
                onAppendToLyrics = onAppendToLyrics
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryLookupPanel(
    currentLyrics: String,
    canWrite: Boolean,
    onAppendToLyrics: (String) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var wordQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var entry by remember { mutableStateOf<DictionaryEntryResult?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(1300)
            feedback = null
        }
    }

    val songEndWords = remember(currentLyrics) {
        LyricAnalyzer.analyze(currentLyrics, 0)
            .lines
            .mapNotNull { it.endWord.trim().takeIf { w -> w.length >= 2 } }
            .distinctBy { it.lowercase() }
            .take(10)
    }

    fun runLookup(target: String = wordQuery) {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) {
            errorMsg = "Enter a word to define."
            return
        }
        wordQuery = cleaned
        scope.launch {
            isLoading = true
            errorMsg = null
            val res = DictionaryService.lookupWord(cleaned)
            isLoading = false
            res.onSuccess {
                entry = it
                errorMsg = null
            }.onFailure { err ->
                entry = null
                errorMsg = err.localizedMessage ?: "Could not find a definition for \"$cleaned\"."
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = wordQuery,
                onValueChange = { if (it.length <= 60) wordQuery = it },
                label = { Text("Word to Define") },
                placeholder = { Text("Enter any English word…") },
                leadingIcon = { AccentGradientIcon(Icons.Rounded.MenuBook, contentDescription = null) },
                trailingIcon = {
                    if (wordQuery.isNotEmpty()) {
                        IconButton(onClick = { wordQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear word")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runLookup() }),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = studioTheme.bgColor,
                    unfocusedContainerColor = studioTheme.bgColor,
                    focusedBorderColor = studioTheme.primaryColor,
                    unfocusedBorderColor = studioTheme.softCardBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dictionary_word_input")
            )
            AccentFilledButton(
                onClick = { runLookup() },
                enabled = !isLoading && wordQuery.trim().isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.testTag("dictionary_lookup_button")
            ) {
                Text("Define")
            }
        }

        if (songEndWords.isNotEmpty()) {
            Text(
                text = "Quick Words From Lyrics",
                style = MaterialTheme.typography.labelMedium,
                color = studioTheme.mutedColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                songEndWords.forEach { w ->
                    Surface(
                        onClick = { runLookup(w) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (entry?.word.equals(w, ignoreCase = true)) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (entry?.word.equals(w, ignoreCase = true)) studioTheme.primaryColor else studioTheme.softCardBorder
                        )
                    ) {
                        Text(
                            text = w,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        feedback?.let { msg ->
            AccentGradientText(text = msg, style = MaterialTheme.typography.labelMedium)
        }

        if (isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = studioTheme.primaryColor,
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("Looking up definitions…", style = MaterialTheme.typography.bodyMedium, color = studioTheme.mutedColor)
            }
        } else if (errorMsg != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else if (entry != null) {
            val res = entry!!
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = res.word.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (res.phonetic.isNotBlank()) {
                                AccentGradientText(
                                    text = res.phonetic,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        if (canWrite) {
                            OutlinedButton(
                                onClick = {
                                    onAppendToLyrics(res.word)
                                    feedback = "Inserted “${res.word}”"
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Insert", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    res.meanings.forEach { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor
                            ) {
                                AccentGradientText(
                                    text = group.partOfSpeech,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            group.definitions.forEachIndexed { idx, def ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${idx + 1}. ${def.definition}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (def.example.isNotBlank()) {
                                        Text(
                                            text = "“${def.example}”",
                                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                            color = studioTheme.mutedColor,
                                            modifier = Modifier.padding(start = 12.dp)
                                        )
                                    }
                                    if (def.synonyms.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(start = 10.dp, top = 2.dp)
                                        ) {
                                            def.synonyms.forEach { syn ->
                                                Surface(
                                                    onClick = {
                                                        if (canWrite) {
                                                            onAppendToLyrics(syn)
                                                            feedback = "Inserted “$syn”"
                                                        } else {
                                                            clipboard.setText(AnnotatedString(syn))
                                                            feedback = "Copied “$syn”"
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = studioTheme.cardColor,
                                                    border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                                ) {
                                                    Text(
                                                        text = syn,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Search any word above or tap a lyric word chip to view every definition, part of speech, usage example, and synonym.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RhymeAndSyllableLab(
    currentLyrics: String,
    canWrite: Boolean,
    onAppendToLyrics: (String) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val clipboard = LocalClipboardManager.current
    var query by remember { mutableStateOf("") }
    var feedbackWord by remember { mutableStateOf<String?>(null) }
    var syllableFilter by remember { mutableStateOf(0) } // 0 = All, 1, 2, 3 (3+)

    LaunchedEffect(feedbackWord) {
        if (feedbackWord != null) {
            delay(1200)
            feedbackWord = null
        }
    }

    val songEndWords = remember(currentLyrics) {
        LyricAnalyzer.analyze(currentLyrics, 0)
            .lines
            .mapNotNull { it.endWord.trim().takeIf { w -> w.length >= 2 } }
            .distinctBy { it.lowercase() }
            .take(10)
    }

    val songVocab = remember(currentLyrics) {
        currentLyrics
            .split(Regex("[^a-zA-Z']+"))
            .map { it.trim('\'').lowercase() }
            .filter { it.length in 2..16 }
            .distinct()
    }
    val songVocabSet = remember(songVocab) { songVocab.toSet() }

    val targetWord = remember(query) {
        LyricAnalyzer.extractEndWord(query).ifBlank { query.trim() }
    }
    val lineSyllables = remember(query) { LyricAnalyzer.countLineSyllables(query) }

    val instantOffline = remember(targetWord, songVocab) {
        val res = OfflineRhymeFinder.findRhymes(targetWord, songVocab)
        Pair(
            res.perfect.map { w ->
                RhymeCandidate(
                    word = w,
                    syllables = LyricAnalyzer.countWordSyllables(w).coerceAtLeast(1),
                    isFromLyrics = w.lowercase() in songVocabSet
                )
            },
            res.slant.map { w ->
                RhymeCandidate(
                    word = w,
                    syllables = LyricAnalyzer.countWordSyllables(w).coerceAtLeast(1),
                    isFromLyrics = w.lowercase() in songVocabSet
                )
            }
        )
    }

    var perfectCandidates by remember(targetWord, songVocab) { mutableStateOf(instantOffline.first) }
    var slantCandidates by remember(targetWord, songVocab) { mutableStateOf(instantOffline.second) }
    var advancedCandidates by remember(targetWord, songVocab) { mutableStateOf<List<RhymeCandidate>>(emptyList()) }
    var usedAdvancedSearch by remember(targetWord) { mutableStateOf(false) }
    var isSearchingNetwork by remember(targetWord) { mutableStateOf(false) }
    var isFromNetwork by remember(targetWord) { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(targetWord, songVocab) {
        val cleaned = RhymeService.normalizeTarget(targetWord)
        if (cleaned.isBlank()) {
            perfectCandidates = emptyList()
            slantCandidates = emptyList()
            advancedCandidates = emptyList()
            usedAdvancedSearch = false
            isSearchingNetwork = false
            isFromNetwork = null
            return@LaunchedEffect
        }
        isSearchingNetwork = true
        delay(180)
        val result = RhymeService.lookupRhymes(cleaned, songVocab)
        perfectCandidates = result.perfect
        slantCandidates = result.slant
        advancedCandidates = result.advanced
        usedAdvancedSearch = result.usedAdvancedSearch
        isFromNetwork = result.isFromNetwork
        isSearchingNetwork = false
    }

    val filteredPerfect = remember(perfectCandidates, syllableFilter) {
        when (syllableFilter) {
            1 -> perfectCandidates.filter { it.syllables == 1 }
            2 -> perfectCandidates.filter { it.syllables == 2 }
            3 -> perfectCandidates.filter { it.syllables >= 3 }
            else -> perfectCandidates
        }
    }
    val filteredSlant = remember(slantCandidates, syllableFilter) {
        when (syllableFilter) {
            1 -> slantCandidates.filter { it.syllables == 1 }
            2 -> slantCandidates.filter { it.syllables == 2 }
            3 -> slantCandidates.filter { it.syllables >= 3 }
            else -> slantCandidates
        }
    }
    val filteredAdvanced = remember(advancedCandidates, syllableFilter) {
        when (syllableFilter) {
            1 -> advancedCandidates.filter { it.syllables == 1 }
            2 -> advancedCandidates.filter { it.syllables == 2 }
            3 -> advancedCandidates.filter { it.syllables >= 3 }
            else -> advancedCandidates
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { if (it.length <= 160) query = it },
            label = { Text("Word or Bar to Check") },
            placeholder = { Text("Type a word for rhymes or a full bar to count syllables…") },
            leadingIcon = { AccentGradientIcon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = studioTheme.bgColor,
                unfocusedContainerColor = studioTheme.bgColor,
                focusedBorderColor = studioTheme.primaryColor,
                unfocusedBorderColor = studioTheme.softCardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rhyme_finder_input")
        )

        if (query.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GenreChip(text = "$lineSyllables syllable${if (lineSyllables == 1) "" else "s"} in bar")
                if (targetWord.isNotBlank()) {
                    GenreChip(text = "End word: $targetWord")
                }
            }
        }

        if (songEndWords.isNotEmpty()) {
            Text("Words From Your Lyrics", style = MaterialTheme.typography.labelMedium, color = studioTheme.mutedColor)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                songEndWords.forEach { w ->
                    Surface(
                        onClick = { query = w },
                        shape = RoundedCornerShape(999.dp),
                        color = if (targetWord.equals(w, ignoreCase = true)) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (targetWord.equals(w, ignoreCase = true)) studioTheme.primaryColor else studioTheme.softCardBorder
                        )
                    ) {
                        Text(
                            text = w,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        feedbackWord?.let { msg ->
            AccentGradientText(
                text = msg,
                style = MaterialTheme.typography.labelMedium
            )
        }

        if (targetWord.isBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Enter any word or tap an end-word chip above to explore all perfect & slant rhymes grouped by syllable count.",
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            if (isSearchingNetwork) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = studioTheme.primaryColor,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Querying RhymeZone database…",
                        style = MaterialTheme.typography.labelMedium,
                        color = studioTheme.mutedColor
                    )
                }
            } else {
                isFromNetwork?.let { online ->
                    AccentGradientText(
                        text = when {
                            online && usedAdvancedSearch -> "RhymeZone Advanced Search (no exact rhymes for \"$targetWord\")"
                            online -> "RhymeZone exact & slant database"
                            else -> "Offline dictionary (connect for full RhymeZone results)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = studioTheme.mutedColor),
                        useAccent = usedAdvancedSearch
                    )
                }
            }

            if (perfectCandidates.isNotEmpty() || slantCandidates.isNotEmpty() || advancedCandidates.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "All",
                        1 to "1 syl",
                        2 to "2 syl",
                        3 to "3+ syl"
                    ).forEach { (key, label) ->
                        val selected = syllableFilter == key
                        Surface(
                            onClick = { syllableFilter = key },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (selected) studioTheme.primaryColor else studioTheme.softCardBorder
                            )
                        ) {
                            AccentGradientText(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                useAccent = selected,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            RhymeGroupSection(
                title = "Perfect Rhymes (${filteredPerfect.size})",
                candidates = filteredPerfect,
                canWrite = canWrite,
                onCopy = { word ->
                    clipboard.setText(AnnotatedString(word))
                    feedbackWord = "Copied “$word”"
                },
                onInsert = { word ->
                    onAppendToLyrics(word)
                    feedbackWord = "Inserted “$word” into lyrics"
                }
            )
            RhymeGroupSection(
                title = "Slant & Near Rhymes (~) (${filteredSlant.size})",
                candidates = filteredSlant,
                canWrite = canWrite,
                onCopy = { word ->
                    clipboard.setText(AnnotatedString(word))
                    feedbackWord = "Copied “$word”"
                },
                onInsert = { word ->
                    onAppendToLyrics(word)
                    feedbackWord = "Inserted “$word” into lyrics"
                }
            )
            if (usedAdvancedSearch || (filteredPerfect.isEmpty() && filteredAdvanced.isNotEmpty())) {
                RhymeGroupSection(
                    title = "RhymeZone Advanced Search (${filteredAdvanced.size})",
                    candidates = filteredAdvanced,
                    canWrite = canWrite,
                    onCopy = { word ->
                        clipboard.setText(AnnotatedString(word))
                        feedbackWord = "Copied “$word”"
                    },
                    onInsert = { word ->
                        onAppendToLyrics(word)
                        feedbackWord = "Inserted “$word” into lyrics"
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RhymeGroupSection(
    title: String,
    candidates: List<RhymeCandidate>,
    canWrite: Boolean,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val initialCap = 120
    var showAll by remember(title, candidates.size) { mutableStateOf(false) }
    val visibleCandidates = remember(candidates, showAll) {
        if (showAll || candidates.size <= initialCap) candidates else candidates.take(initialCap)
    }

    Text(title, style = MaterialTheme.typography.titleSmall)
    if (candidates.isEmpty()) {
        Text("No matches found for this ending.", style = MaterialTheme.typography.bodySmall, color = studioTheme.mutedColor)
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visibleCandidates.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (item.isFromLyrics) studioTheme.softTintColor else studioTheme.bgColor,
                    border = BorderStroke(
                        1.dp,
                        if (item.isFromLyrics) studioTheme.primaryColor.copy(alpha = 0.5f) else studioTheme.softCardBorder
                    ),
                    modifier = Modifier.clickable {
                        if (canWrite) onInsert(item.word) else onCopy(item.word)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(item.word, style = MaterialTheme.typography.labelLarge)
                        Text("${item.syllables}s", style = MaterialTheme.typography.labelSmall, color = studioTheme.mutedColor)
                        AccentGradientIcon(
                            imageVector = if (canWrite) Icons.Rounded.Add else Icons.Rounded.ContentCopy,
                            contentDescription = if (canWrite) "Insert ${item.word}" else "Copy ${item.word}",
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
        if (candidates.size > initialCap) {
            OutlinedButton(
                onClick = { showAll = !showAll },
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = if (showAll) {
                        "Show fewer"
                    } else {
                        "Show all ${candidates.size} rhymes (+${candidates.size - initialCap} more)"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

data class OfflineRhymeResults(
    val perfect: List<String>,
    val slant: List<String>
)

object OfflineRhymeFinder {
    private val songwriterLexicon = listOf(
        // -ight / -ite / -ike / -ype / -ime / -ine / -ind / -ile / -ide / -ice / -ive / -y
        "night", "light", "bright", "sight", "flight", "height", "tight", "might", "right", "white", "midnight", "starlight", "tonight", "ignite", "alright", "spotlight", "moonlight", "bite", "cite", "delight", "despite", "dynamite", "excite", "fight", "fright", "invite", "kite", "knight", "oversight", "plight", "polite", "quite", "recite", "satellite", "site", "slight", "sprite", "unite", "write", "appetite", "flashlight", "headlight",
        "like", "strike", "mic", "bike", "hike", "pike", "spike", "alike", "dislike", "type", "hype", "pipe", "ripe", "snipe", "stripe", "swipe", "wipe", "gripe",
        "time", "rhyme", "climb", "chime", "crime", "dime", "grime", "lime", "mime", "prime", "slime", "sublime", "lifetime", "anytime", "sometime", "nighttime",
        "shine", "mine", "fine", "line", "sign", "wine", "design", "divine", "align", "alpine", "assign", "combine", "decline", "define", "guideline", "headline", "incline", "nine", "outline", "pine", "refine", "shrine", "spine", "sunshine", "timeline", "twine", "vine", "whine", "deadline", "skyline", "valentine",
        "behind", "find", "mind", "kind", "blind", "rewind", "grind", "unwind", "aligned", "bind", "remind", "rind", "mankind", "child", "mild", "wild",
        "smile", "while", "mile", "style", "aisle", "file", "guile", "isle", "pile", "tile", "trial", "meanwhile", "profile", "exile", "versatile",
        "ice", "dice", "mice", "nice", "price", "rice", "slice", "spice", "twice", "advice", "device", "paradise", "sacrifice", "suffice",
        "bride", "chide", "glide", "guide", "hide", "inside", "outside", "pride", "provide", "ride", "side", "slide", "stride", "tide", "wide", "beside", "collide", "decide", "divide", "confide", "reside", "subside",
        "alive", "arrive", "dive", "drive", "five", "hive", "jive", "revive", "strive", "survive", "thrive", "life", "knife", "wife", "strife",
        "sky", "high", "fly", "cry", "try", "sigh", "eye", "eyes", "lies", "skies", "flies", "cries", "tries", "goodbyes", "by", "buy", "bye", "my", "why", "deny", "reply", "goodbye", "lullaby", "alibi", "die", "dry", "fry", "guy", "lie", "pie", "ply", "pry", "shy", "sly", "spy", "supply", "tie", "apply", "comply", "defy", "rely", "butterfly",
        "fire", "desire", "wire", "higher", "tired", "inspired", "choir", "admire", "entire", "hire", "retire", "empire", "wired", "fired",

        // -ay / -ade / -ain / -ate / -ake / -ave / -ace / -ame / -ange
        "day", "way", "stay", "say", "play", "away", "today", "grey", "gray", "they", "hey", "pray", "sway", "display", "delay", "replay", "pay", "may",
        "fade", "shade", "made", "blade", "afraid", "parade", "serenade", "aid", "paid", "laid", "grade", "trade", "spade", "crusade",
        "rain", "pain", "train", "vein", "lane", "pane", "chain", "stain", "remain", "explain", "insane", "refrain", "brain", "drain", "domain", "terrain", "vain", "gain", "main", "plain", "sustain", "obtain", "contain",
        "late", "fate", "gate", "wait", "weight", "great", "eight", "state", "create", "hesitate", "elevate", "resonate", "date", "hate", "mate", "plate", "rate", "skate", "relate", "translate", "celebrate", "meditate",
        "break", "steak", "wake", "make", "take", "shake", "mistake", "ache", "lake", "awake", "fake", "sake", "bake", "brake", "cake", "flake", "forsake", "quake", "rake", "snake", "stake", "earthquake", "heartbreak",
        "wave", "save", "brave", "gave", "crave", "grave", "behave", "engrave", "cave", "pave", "rave", "shave", "slave",
        "space", "place", "face", "trace", "grace", "chase", "embrace", "replace", "erase", "ace", "base", "brace", "case", "disgrace", "lace", "pace", "race", "fireplace", "staircase",
        "flame", "name", "same", "blame", "game", "came", "aim", "claim", "exclaim", "fame", "frame", "lame", "proclaim", "shame", "tame",
        "age", "cage", "engage", "enrage", "gauge", "page", "rage", "sage", "stage", "wage", "outrage", "backstage", "onstage",
        "change", "strange", "range", "arrange", "exchange", "grange", "rearrange", "paint", "faint", "saint",

        // -at / -an / -ap / -ad / -ag / -am / -ack / -ash / -and / -ance / -ast / -ank / -ang
        "cat", "hat", "bat", "mat", "rat", "sat", "fat", "flat", "chat", "that", "pat", "vat", "brat", "splat", "combat", "acrobat",
        "man", "can", "fan", "pan", "plan", "ran", "scan", "span", "tan", "van", "began",
        "cap", "map", "lap", "nap", "rap", "tap", "trap", "snap", "clap", "wrap", "strap", "gap", "flap", "slap",
        "bad", "dad", "glad", "had", "mad", "pad", "sad", "clad", "rad", "fad",
        "bag", "drag", "flag", "lag", "nag", "rag", "sag", "tag", "wag", "brag", "snag", "stag",
        "dam", "ham", "jam", "ram", "slam", "scam", "spam", "swam", "exam", "program", "diagram",
        "black", "back", "track", "crack", "lack", "stack", "attack", "flashback", "playback", "pack", "sack", "snack", "rack", "quack", "smack", "knack", "jack", "hack", "clack", "slack",
        "flash", "crash", "ash", "bash", "cash", "clash", "dash", "gnash", "hash", "lash", "mash", "rash", "slash", "smash", "splash", "trash",
        "hand", "stand", "land", "band", "sand", "understand", "command", "demand", "grand",
        "dance", "chance", "glance", "trance", "romance", "advance", "enhance", "stance", "prance", "lance", "france", "finance",
        "glass", "pass", "fast", "last", "past", "outlast", "contrast", "cast", "ask", "mask", "task", "flask", "bask",
        "bank", "blank", "drank", "frank", "prank", "rank", "sank", "shrank", "stank", "tank", "thank", "yank",
        "bang", "fang", "gang", "hang", "rang", "sang", "slang", "sprang", "tang",

        // -et / -en / -ed / -ell / -ess / -end / -ep / -eck / -edge / -ence / -air / -are
        "bet", "get", "jet", "let", "met", "net", "pet", "set", "wet", "yet", "debt", "fret", "sweat", "threat", "forget", "regret", "reset", "upset", "silhouette", "cigarette", "cassette",
        "again", "ten", "then", "when", "men", "pen", "hen", "den", "yen", "zen", "glen", "amen",
        "head", "dead", "bread", "said", "red", "bed", "ahead", "instead", "thread", "spread", "unsaid", "dread", "shed", "sled", "tread", "wed", "fled", "fed", "sped", "led", "bled",
        "bell", "cell", "dwell", "fell", "hell", "sell", "shell", "smell", "spell", "swell", "tell", "well", "yell", "farewell", "rebel", "hotel", "motel",
        "bless", "chess", "confess", "dress", "express", "guess", "impress", "less", "mess", "obsess", "possess", "press", "stress", "success", "yes", "address",
        "end", "friend", "send", "bend", "spend", "pretend", "defend", "depend", "amend", "transcend", "blend",
        "step", "prep", "rep", "pep", "concept", "check", "deck", "neck", "peck", "spec", "tech", "wreck", "trek",
        "edge", "hedge", "ledge", "pledge", "sledge", "wedge", "allege",
        "sense", "tense", "dense", "fence", "hence", "whence", "defense", "expense", "intense", "suspense", "immense", "pretense",
        "chest", "rest", "best", "test", "west", "left", "breath", "death",
        "air", "hair", "fair", "care", "dare", "share", "stare", "there", "where", "wear", "bear", "tear", "everywhere", "nowhere", "aware", "compare", "despair", "repair", "spare", "scare", "square", "bare", "fare", "mare", "affair", "chair", "pair", "stair", "flare", "glare", "rare", "prayer",

        // -it / -in / -ip / -id / -ill / -iss / -ick / -ing / -ink / -idge / -ince / -inge / -ear / -ere
        "bit", "fit", "hit", "kit", "knit", "lit", "pit", "quit", "sit", "slit", "split", "spit", "wit", "admit", "commit", "emit", "omit", "permit", "submit", "transmit",
        "bin", "chin", "din", "fin", "grin", "in", "inn", "kin", "pin", "shin", "sin", "skin", "spin", "thin", "tin", "twin", "win", "begin", "within",
        "chip", "clip", "dip", "drip", "flip", "grip", "hip", "lip", "nip", "rip", "ship", "sip", "skip", "slip", "snip", "strip", "tip", "trip", "whip", "zip", "equip",
        "bid", "did", "grid", "hid", "kid", "lid", "mid", "rid", "skid", "slid", "squid", "amid", "forbid",
        "still", "will", "chill", "hill", "fill", "thrill", "spill", "standstill", "kill", "bill", "drill", "grill", "ill", "mill", "pill", "quill", "skill", "till", "fulfill", "instill",
        "kiss", "miss", "bliss", "this", "wish", "abyss",
        "brick", "chick", "click", "flick", "kick", "lick", "nick", "pick", "quick", "sick", "slick", "stick", "thick", "tick", "trick", "wick",
        "ring", "sing", "wing", "bring", "king", "thing", "spring", "string", "sting", "everything", "anything", "fling", "cling", "sling", "swing", "wring",
        "blink", "brink", "chink", "clink", "drink", "ink", "link", "mink", "pink", "rink", "shrink", "sink", "stink", "think", "wink", "zinc",
        "bridge", "fridge", "ridge", "since", "prince", "wince", "convince", "rinse", "binge", "cringe", "fringe", "hinge", "singe", "tinge",
        "give", "live", "forgive", "build", "guilt", "gift", "lift", "drift", "shift", "swift", "sift", "big", "dig", "fig", "gig", "jig", "pig", "rig", "twig", "wig",
        "here", "hear", "near", "clear", "fear", "year", "dear", "sincere", "disappear", "atmosphere", "ear", "gear", "spear", "appear", "career", "cheer", "deer", "engineer", "peer", "pioneer", "queer", "sheer", "steer", "volunteer", "frontier", "cashier", "revere", "severe", "sphere", "interfere", "hemisphere",

        // -ee / -ea / -eam / -ean / -eel / -eat / -eep / -eed / -eeve / -eek
        "free", "me", "be", "see", "key", "sea", "tree", "three", "agree", "degree", "bee", "decree", "fee", "flea", "flee", "glee", "he", "knee", "pea", "plea", "she", "ski", "spree", "tea", "we", "debris", "guarantee", "carefree", "referee",
        "dream", "stream", "team", "seem", "scream", "gleam", "theme", "extreme", "beam", "cream", "scheme", "seam", "steam", "supreme",
        "scene", "clean", "mean", "green", "queen", "seen", "between", "screen", "serene", "routine", "lean", "machine", "canteen", "cuisine", "fifteen", "fourteen", "gasoline", "keen", "limousine", "magazine", "marine", "nineteen", "quarantine", "sardine", "seventeen", "sixteen", "teen", "trampoline", "unseen", "submarine", "tangerine", "caffeine", "protein",
        "feel", "real", "heal", "steal", "wheel", "kneel", "steel", "reveal", "appeal",
        "heat", "beat", "street", "sweet", "meet", "feet", "seat", "repeat", "complete", "retreat", "defeat", "heartbeat", "cheat", "conceit", "concrete", "delete", "discrete", "eat", "feat", "fleet", "greet", "meat", "neat", "peat", "receipt", "sheet", "sleet", "suite", "treat", "wheat",
        "sleep", "deep", "keep", "weep", "creep", "steep", "leap", "sweep",
        "need", "seed", "speed", "bleed", "lead", "feed", "read", "mislead",
        "breathe", "leave", "believe", "achieve", "deceive", "relieve", "receive", "sleeve", "grieve", "peace", "piece", "release", "breeze", "freeze", "please", "knees", "seas",
        "speak", "weak", "peak", "unique", "antique", "beak", "bleak", "cheek", "creak", "creek", "freak", "geek", "leak", "meek", "peek", "seek", "sleek", "sneak", "squeak", "streak", "tweak", "week", "wreak", "technique", "boutique", "mystique",
        "beach", "bleach", "breach", "each", "leach", "peach", "preach", "reach", "screech", "speech", "teach",

        // -o / -ow / -one / -ome / -old / -oll / -ost / -ote / -ore / -all / -ar / -ot / -ock / -op / -og
        "home", "alone", "stone", "bone", "phone", "tone", "zone", "unknown", "own", "known", "shown", "blown", "grown", "flown", "thrown", "lone", "moan", "prone", "atone", "clone", "cone", "drone", "groan", "homegrown", "ozone", "throne",
        "foam", "roam", "chrome", "dome", "poem",
        "glow", "slow", "know", "grow", "show", "flow", "snow", "go", "so", "no", "below", "throw", "blow", "crow", "doe", "dough", "foe", "low", "mow", "pro", "row", "stow", "though", "toe", "tow", "woe", "ago", "although", "overflow", "zero", "hero",
        "cold", "gold", "hold", "bold", "told", "sold", "fold", "old", "unfold", "behold", "soul", "control", "whole", "roll", "goal", "stroll", "scroll", "toll", "poll", "knoll", "bowl", "coal", "dole", "hole", "mole", "pole", "role", "stole", "patrol", "console", "bolt", "colt", "jolt", "volt", "revolt",
        "ghost", "most", "coast", "host", "almost", "post", "boast", "roast", "toast", "utmost", "close", "rose", "goes", "knows",
        "boat", "coat", "float", "gloat", "goat", "moat", "note", "quote", "throat", "vote", "wrote", "devote", "promote", "remote", "afloat", "road", "load", "mode", "code", "hope", "rope", "open", "broken", "spoken", "token",
        "door", "floor", "more", "four", "for", "pour", "before", "roar", "shore", "core", "forevermore", "explore", "adore", "ignore", "restore", "chore", "gore", "lore", "oar", "poor", "score", "snore", "sore", "store", "swore", "tore", "wore", "therefore", "anymore", "war", "torn", "born", "worn", "sworn", "corn", "horn", "morn", "scorn", "shorn", "thorn", "warn",
        "fall", "call", "wall", "all", "small", "tall", "hall", "recall", "nightfall", "waterfall", "ball", "crawl", "awe", "claw", "draw", "flaw", "gnaw", "jaw", "law", "paw", "raw", "saw", "straw", "thaw", "withdraw", "chalk", "stalk", "talk", "walk", "sidewalk", "crosswalk",
        "song", "long", "strong", "wrong", "belong", "along", "gong", "prong", "tong", "throng", "lost", "cost", "frost", "crossed", "tossed", "exhaust", "thought", "bought", "fought", "brought", "caught", "taught", "naught", "ought", "sought", "wrought", "gone", "dawn", "drawn", "on", "off", "soft", "cough", "scoff", "loft", "boss", "cross", "floss", "gloss", "loss", "moss", "toss", "across", "cause", "pause", "flaws", "dog", "fog", "frog", "hog", "jog", "log", "blog", "clog", "smog",
        "star", "far", "car", "scar", "guitar", "afar", "radar", "bar", "jar", "mar", "par", "spar", "tar", "are", "bizarre", "cigar",
        "heart", "start", "part", "apart", "art", "chart", "smart", "depart", "restart", "cart", "dart", "mart", "tart",
        "dark", "spark", "mark", "park", "shark", "bark", "clark", "hark", "lark", "stark", "embark", "remark", "arm", "alarm", "charm", "farm", "harm", "disarm", "hard", "card", "guard", "scarred", "bard", "lard", "shard", "yard", "discard", "regard", "backyard", "boulevard",
        "cot", "dot", "got", "hot", "jot", "knot", "lot", "not", "plot", "pot", "rot", "shot", "slot", "spot", "trot", "forgot", "stop", "drop", "top", "chop", "cop", "crop", "flop", "hop", "mop", "pop", "prop", "shop", "slop", "swap", "nonstop",
        "clock", "rock", "lock", "shock", "block", "cock", "dock", "flock", "frock", "knock", "mock", "sock", "stock", "unlock", "ticktock", "box", "fox", "ox", "socks", "rocks", "clocks", "god", "nod", "odd", "pod", "rod", "sod", "trod", "squad", "bob", "cob", "gob", "job", "knob", "mob", "rob", "sob", "throb", "calm", "palm", "psalm", "balm", "mom", "bomb", "prom", "from",

        // -ut / -un / -up / -ug / -um / -uck / -ust / -ove / -ood / -ook / -oo / -ow(AW) / -oy / -ur
        "love", "above", "dove", "glove", "shove", "beloved",
        "come", "some", "drum", "hum", "numb", "become", "overcome", "crumb",
        "run", "sun", "fun", "one", "done", "won", "none", "gun", "spun", "begun", "outdone", "someone", "anyone", "everyone",
        "blood", "flood", "mud", "touch", "much", "such", "crutch", "clutch", "dutch", "hutch", "enough", "rough", "tough", "cuff", "bluff", "fluff", "gruff", "huff", "puff", "scuff", "snuff", "stuff",
        "young", "tongue", "sung", "hung", "clung", "flung", "lung", "rung", "slung", "sprung", "strung", "stung", "swung", "wrung", "lungs",
        "up", "cup", "pup", "sup", "backup", "closeup", "makeup", "pickup", "wakeup", "us", "bus", "cuss", "fuss", "plus", "thus", "discuss",
        "trust", "dust", "must", "rust", "just", "bust", "crust", "gust", "lust", "thrust", "adjust", "disgust", "entrust",
        "but", "cut", "gut", "hut", "jut", "nut", "rut", "shut", "strut", "what", "front", "blunt",
        "bug", "dug", "drug", "hug", "jug", "lug", "mug", "plug", "pug", "rug", "shrug", "slug", "smug", "snug", "thug", "tug", "unplug",
        "club", "cub", "dub", "hub", "pub", "rub", "scrub", "shrub", "snub", "stub", "sub", "tub",
        "buck", "chuck", "cluck", "duck", "luck", "muck", "pluck", "puck", "shuck", "struck", "stuck", "suck", "truck", "tuck",
        "blush", "brush", "crush", "flush", "gush", "hush", "lush", "mush", "plush", "rush", "slush", "thrush",
        "bunk", "chunk", "clunk", "drunk", "dunk", "flunk", "funk", "junk", "punk", "shrunk", "skunk", "slunk", "spunk", "stunk", "sunk", "trunk",
        "budge", "fudge", "grudge", "judge", "nudge", "sludge", "smudge", "trudge", "bunch", "crunch", "hunch", "lunch", "munch", "punch", "lunge", "plunge", "sponge",
        "bump", "chump", "clump", "dump", "grump", "hump", "jump", "lump", "plump", "pump", "rump", "slump", "stump", "thump", "trump",

        "blue", "true", "you", "through", "new", "knew", "flew", "grew", "drew", "view", "do", "too", "two", "who", "clue", "due", "glue", "breakthrough", "shoe", "crew",
        "move", "prove", "groove", "mood", "food", "rude", "attitude", "solitude",
        "moon", "soon", "noon", "spoon", "tune", "june", "dune", "prune", "croon", "swoon", "balloon", "cartoon", "cocoon", "lagoon", "monsoon", "raccoon", "saloon", "tycoon", "afternoon", "immune",
        "room", "bloom", "boom", "broom", "doom", "fume", "gloom", "groom", "loom", "plume", "tomb", "womb", "zoom", "assume", "consume", "costume", "perfume", "resume",
        "cool", "fool", "rule", "drool", "ghoul", "jewel", "mule", "pool", "school", "spool", "stool", "tool", "fuel", "cruel",
        "boot", "chute", "cute", "flute", "fruit", "hoot", "loot", "mute", "root", "scoot", "shoot", "suit", "toot", "salute", "compute", "dispute", "repute", "absolute", "route", "pursuit", "recruit",
        "lose", "choose", "blues", "shoes", "bruise", "clues", "cruise", "fuse", "muse", "news", "ooze", "snooze", "use", "views", "accuse", "amuse", "confuse", "excuse", "refuse",
        "juice", "loose", "moose", "noose", "goose", "truce", "spruce", "deuce", "produce", "reduce", "seduce", "introduce", "soup", "group", "loop", "hoop", "coop", "scoop", "stoop", "swoop", "troop", "droop", "truth", "youth",
        "good", "wood", "stood", "hood", "understood", "childhood", "neighborhood", "brotherhood", "sisterhood", "could", "would", "should",
        "book", "look", "took", "hook", "shook", "cook", "brook", "crook", "forsook", "mistook", "overlook", "rook", "foot", "put", "soot", "wool", "pull", "full", "bull", "pure", "cure", "lure", "sure", "endure", "secure", "mature",

        "down", "town", "crown", "brown", "drown", "clown", "gown", "frown", "downtown", "hometown",
        "around", "sound", "found", "ground", "bound", "wound", "now", "how", "cow", "wow", "vow", "brow", "plow", "chow", "allow", "somehow", "anyhow",
        "loud", "cloud", "crowd", "proud", "out", "shout", "doubt", "without", "about", "drought", "bough", "plough",
        "bounce", "pounce", "ounce", "announce", "denounce", "pronounce", "house", "mouse", "louse", "blouse", "spouse", "couch", "crouch", "grouch", "ouch", "pouch", "slouch", "vouch",
        "hour", "power", "tower", "flower", "shower", "ours",
        "voice", "choice", "rejoice", "noise", "boys", "toys", "boy", "joy", "toy", "destroy", "point", "joint",

        "burn", "turn", "learn", "return", "yearn", "concern", "earn", "churn", "fern", "stern", "urn", "discern",
        "word", "heard", "bird", "third", "blurred", "herd", "absurd", "occurred", "preferred", "referred",
        "world", "girl", "pearl", "curl", "earl", "furl", "hurl", "swirl", "twirl", "whirl",
        "blur", "fur", "her", "sir", "spur", "stir", "were", "confer", "defer", "infer", "occur", "prefer", "refer", "transfer",
        "hurt", "dirt", "shirt", "earth", "worth", "birth", "dearth", "girth", "mirth", "rebirth",
        "verse", "curse", "worse", "nurse", "hearse", "purse", "coerce", "disperse", "diverse", "immerse", "rehearse", "reverse", "universe",
        "first", "thirst", "burst", "worst", "curve", "nerve", "serve", "swerve", "verve", "conserve", "deserve", "observe", "preserve", "reserve",
        "birch", "church", "lurch", "perch", "search", "research",

        // Common 2+ syllable & evocative words
        "shadow", "meadow", "window", "echo", "tomorrow", "sorrow", "borrow", "follow", "hollow", "shallow", "yellow", "fellow", "mellow", "pillow", "arrow", "narrow", "elbow", "rainbow",
        "memory", "melody", "harmony", "gravity", "eternity", "city", "pity", "pretty", "symphony", "rhapsody", "clarity", "sanity", "vanity",
        "neon", "ocean", "motion", "emotion", "devotion", "rhythm", "stereo", "radio", "studio", "horizon", "thunder", "wonder", "under", "asunder",
        "static", "electric", "magnetic", "kinetic", "magic", "tragic", "attic", "dramatic", "automatic", "erratic",
        "happy", "snappy", "water", "daughter", "slaughter", "bottle", "throttle", "table", "cable", "fable", "label", "stable", "capable",
        "paper", "vapor", "caper", "taper", "skyscraper", "apple", "chapel", "grapple", "money", "honey", "funny", "sunny", "bunny",
        "music", "orange", "purple", "silver", "diamond", "rocket", "pocket", "socket", "locket", "planet", "granite",
        "party", "hardy", "tardy", "body", "nobody", "somebody", "everybody", "anybody",
        "mother", "brother", "other", "another", "smother", "father", "bother", "author", "sister", "mister", "winter", "splinter", "printer", "summer", "drummer", "river", "shiver", "deliver", "sliver", "quiver",
        "mountain", "fountain", "angel", "stranger", "danger", "ranger", "forest", "coffee", "toffee",
        "forever", "never", "ever", "together", "weather", "feather", "remember", "december", "september", "november", "ember", "better", "letter",
        "heaven", "seven", "eleven", "heavy", "ready", "steady", "mirror", "spirit", "minute", "horror", "terror", "error", "broken", "spoken", "token", "open", "nothing", "something", "everything", "anything",
        "famous", "nervous", "jealous", "serious", "curious", "glorious", "dangerous", "previous", "obvious", "precious", "furious", "mysterious",
        "vision", "decision", "collision", "division", "illusion", "confusion", "precision", "television", "passion", "fashion", "mission", "session", "expression", "confession", "obsession", "impression", "depression", "compassion",
        "future", "nature", "picture", "capture", "culture", "creature", "feature", "torture", "fracture", "adventure", "departure", "lecture", "texture", "structure",
        "double", "bubble", "rubble", "stubble", "trouble", "couple", "country", "cousin"
    ).map { it.lowercase() }.distinct()

    fun findRhymes(rawTarget: String, extraWords: List<String> = emptyList()): OfflineRhymeResults {
        val cleanedTarget = rawTarget.trim().lowercase().replace(Regex("[^a-z']"), "").trim('\'')
        if (cleanedTarget.isBlank()) return OfflineRhymeResults(emptyList(), emptyList())
        val targetPhonetics = LyricAnalyzer.computeRhymePhonetics(cleanedTarget)
            ?: return OfflineRhymeResults(emptyList(), emptyList())
        val (targetPerfect, _) = targetPhonetics
        val normalizedTargetAlpha = cleanedTarget.replace("'", "")

        val candidates = (extraWords + songwriterLexicon)
            .map { it.trim().lowercase().replace(Regex("[^a-z']"), "").trim('\'') }
            .filter { it.isNotBlank() && it.replace("'", "") != normalizedTargetAlpha }
            .distinct()

        val perfect = mutableListOf<String>()
        val slant = mutableListOf<String>()
        for (word in candidates) {
            val ph = LyricAnalyzer.computeRhymePhonetics(word) ?: continue
            if (ph.first == targetPerfect) {
                perfect.add(word)
            } else if (LyricAnalyzer.arePhoneticsSlantCompatible(targetPhonetics, ph)) {
                slant.add(word)
            }
        }
        return OfflineRhymeResults(
            perfect = perfect.sortedWith(compareBy<String> { LyricAnalyzer.countWordSyllables(it) }.thenBy { it }),
            slant = slant.sortedWith(compareBy<String> { LyricAnalyzer.countWordSyllables(it) }.thenBy { it })
        )
    }
}
