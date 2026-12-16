package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.data.dictionary.SongReferenceService
import com.example.data.model.SongReference
import com.example.ui.theme.LocalStudioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SongReferenceAlbumArt(
    coverUrl: String,
    title: String,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val shape = RoundedCornerShape(3.5.dp)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(studioTheme.softTintColor),
        contentAlignment = Alignment.Center
    ) {
        if (coverUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = coverUrl,
                contentDescription = if (title.isNotBlank()) "Album cover for $title" else "Reference album cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = studioTheme.mutedColor,
                            modifier = Modifier.size(size * 0.45f)
                        )
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = studioTheme.primaryColor,
                            modifier = Modifier.size(size * 0.45f)
                        )
                    }
                }
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = studioTheme.primaryColor,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

@Composable
fun SongReferencesStudioCard(
    references: List<SongReference>,
    canEdit: Boolean,
    onAddClick: () -> Unit,
    onRemoveReference: (SongReference) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    var expanded by remember { mutableStateOf(true) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_song_references_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Song References",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (references.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor
                    ) {
                        AccentGradientText(
                            text = "${references.size}/${SongReference.MAX_SONG_REFERENCES}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (canEdit) {
                    Surface(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor,
                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_song_reference_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            AccentGradientText(
                                text = "Add Reference",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
                if (references.isNotEmpty()) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse song references" else "Expand song references",
                            tint = studioTheme.mutedColor
                        )
                    }
                }
            }

            if (references.isEmpty()) {
                if (canEdit) {
                    Surface(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(16.dp),
                        color = studioTheme.bgColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("add_song_reference_empty_box")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add Spotify reference song",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Paste a Spotify link to save inspiration tracks & album covers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No song references added for this track.",
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor
                    )
                }
            } else if (expanded) {
                SongReferencesGroupedList(
                    references = references,
                    canRemove = canEdit,
                    onRemoveReference = onRemoveReference
                )
            }
        }
    }
}

@Composable
fun SongReferencesGroupedList(
    references: List<SongReference>,
    canRemove: Boolean = false,
    onRemoveReference: ((SongReference) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current

    val grouped = remember(references) {
        SongReference.groupReferencesByAlbum(references)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        grouped.forEachIndexed { groupIdx, songs ->
            val primary = songs.first()
            val groupKey = primary.groupKey().ifBlank { "group_$groupIdx" }
            val sharedCoverUrl = songs.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()
            val albumTitle = primary.albumName.ifBlank { primary.title }
            val artistLabel = SongReference.pickGroupArtistLabel(songs)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = studioTheme.bgColor,
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("song_reference_album_group_$groupKey")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SongReferenceAlbumArt(
                            coverUrl = sharedCoverUrl,
                            title = albumTitle,
                            size = 50.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = albumTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = listOfNotNull(
                                artistLabel.takeIf { it.isNotBlank() },
                                if (songs.size > 1) "${songs.size} reference tracks"
                                else if (primary.isAlbumVersion) "Album" else "Single"
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = studioTheme.softCardBorder.copy(alpha = 0.7f))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        songs.forEach { ref ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("song_reference_item_${ref.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = studioTheme.primaryColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ref.title.ifBlank { "Untitled Song" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (songs.size > 1 && ref.artist.isNotBlank() && ref.artist != artistLabel) {
                                        Text(
                                            text = ref.artist,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studioTheme.mutedColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (ref.spotifyUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ref.spotifyUrl))
                                                context.startActivity(intent)
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Open ${ref.title} on Spotify",
                                            tint = studioTheme.primaryColor,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (canRemove && onRemoveReference != null) {
                                    IconButton(
                                        onClick = { onRemoveReference(ref) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("remove_song_reference_${ref.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${ref.title}",
                                            tint = studioTheme.mutedColor,
                                            modifier = Modifier.size(17.dp)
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

@Composable
fun AddSpotifyReferenceDialog(
    existingReferences: List<SongReference>,
    onConfirmAddMultiple: (List<SongReference>) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val scope = rememberCoroutineScope()
    val imeGuard = rememberWindowImeGuard()

    var modeKey by remember { mutableStateOf("track") } // "track" | "album"
    var linkInput by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resolvedCandidate by remember { mutableStateOf<SongReference?>(null) }
    var resolvedAlbum by remember { mutableStateOf<SongReferenceService.SpotifyAlbumResolution?>(null) }
    var selectedAlbumTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastAutoLookedUpKey by remember { mutableStateOf("") }

    val existingSpotifyIds = remember(existingReferences) {
        existingReferences.mapNotNull { it.spotifyTrackId.takeIf { id -> id.isNotBlank() } }.toSet()
    }
    val remainingSlots = (SongReference.MAX_SONG_REFERENCES - existingReferences.size).coerceAtLeast(0)

    fun performLookup(targetInput: String = linkInput, targetMode: String = modeKey) {
        val cleaned = targetInput.trim()
        if (cleaned.isEmpty()) {
            errorMessage = if (targetMode == "album") {
                "Paste a Spotify album link first."
            } else {
                "Paste a Spotify song link first."
            }
            return
        }
        val effectiveMode = if (targetMode == "track" && SongReferenceService.looksLikeSpotifyAlbumInput(cleaned)) {
            modeKey = "album"
            "album"
        } else {
            targetMode
        }
        lastAutoLookedUpKey = "$effectiveMode::$cleaned"
        searching = true
        errorMessage = null
        resolvedCandidate = null
        resolvedAlbum = null
        selectedAlbumTrackIds = emptySet()

        scope.launch {
            if (effectiveMode == "album") {
                val res = SongReferenceService.resolveSpotifyAlbum(cleaned)
                searching = false
                res.onSuccess { albumRes ->
                    resolvedAlbum = albumRes
                    val addable = albumRes.tracks
                        .filter { it.spotifyTrackId !in existingSpotifyIds }
                        .take(remainingSlots)
                    selectedAlbumTrackIds = addable.map { it.spotifyTrackId }.toSet()
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Could not load tracks from that Spotify album link."
                }
            } else {
                val res = SongReferenceService.resolveSpotifyTrack(cleaned)
                searching = false
                res.onSuccess { ref ->
                    resolvedCandidate = ref
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "Could not find a song from that Spotify link."
                }
            }
        }
    }

    LaunchedEffect(linkInput, modeKey) {
        val cleaned = linkInput.trim()
        if (cleaned.isNotEmpty() && SongReferenceService.looksLikeSpotifyTrackInput(cleaned)) {
            val autoMode = if (SongReferenceService.looksLikeSpotifyAlbumInput(cleaned)) {
                if (modeKey != "album") modeKey = "album"
                "album"
            } else {
                modeKey
            }
            val key = "$autoMode::$cleaned"
            if (key != lastAutoLookedUpKey) {
                delay(280L)
                if (linkInput.trim() == cleaned && !searching) {
                    performLookup(cleaned, autoMode)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !imeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(imeGuard)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentGradientIcon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text("Add Spotify Reference", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SegmentedRow(
                    options = listOf("track" to "Song Link", "album" to "Album Link"),
                    selectedKey = modeKey,
                    onSelect = { next ->
                        if (modeKey != next) {
                            modeKey = next
                            errorMessage = null
                            resolvedCandidate = null
                            resolvedAlbum = null
                            selectedAlbumTrackIds = emptySet()
                            lastAutoLookedUpKey = ""
                        }
                    },
                    modifier = Modifier.testTag("spotify_reference_mode_tabs")
                )

                Text(
                    text = if (modeKey == "album") {
                        "Paste a Spotify album link to browse and choose which songs from that album to add ($remainingSlots slot${if (remainingSlots == 1) "" else "s"} left)."
                    } else {
                        "Paste a Spotify song link. Songs from the same album automatically combine together."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = studioTheme.mutedColor
                )

                OutlinedTextField(
                    value = linkInput,
                    onValueChange = {
                        linkInput = it
                        errorMessage = null
                        resolvedCandidate = null
                        resolvedAlbum = null
                        selectedAlbumTrackIds = emptySet()
                    },
                    label = { Text(if (modeKey == "album") "Spotify album link" else "Spotify song link") },
                    placeholder = {
                        Text(
                            if (modeKey == "album") "https://open.spotify.com/album/..."
                            else "https://open.spotify.com/track/..."
                        )
                    },
                    leadingIcon = {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (linkInput.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    linkInput = ""
                                    errorMessage = null
                                    resolvedCandidate = null
                                    resolvedAlbum = null
                                    selectedAlbumTrackIds = emptySet()
                                    lastAutoLookedUpKey = ""
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear link")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { performLookup() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = studioTheme.bgColor,
                        unfocusedContainerColor = studioTheme.bgColor,
                        focusedBorderColor = studioTheme.primaryColor,
                        unfocusedBorderColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spotify_reference_link_input")
                )

                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = studioTheme.primaryColor,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (modeKey == "album") "Loading album tracks…" else "Looking up song & album version…",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { performLookup() },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("lookup_spotify_reference_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                modeKey == "album" && resolvedAlbum == null -> "Load Album Tracks"
                                modeKey == "album" -> "Reload Album"
                                resolvedCandidate == null -> "Find Song"
                                else -> "Look Up Link Again"
                            }
                        )
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                resolvedCandidate?.let { candidate ->
                    val isDuplicate = candidate.spotifyTrackId.isNotBlank() && candidate.spotifyTrackId in existingSpotifyIds
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = studioTheme.softTintColor.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spotify_reference_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                AccentGradientText(
                                    text = "Confirm song reference",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SongReferenceAlbumArt(
                                    coverUrl = candidate.coverUrl,
                                    title = candidate.albumName.ifBlank { candidate.title },
                                    size = 56.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = candidate.displaySubtitle()
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f))
                                    ) {
                                        AccentGradientText(
                                            text = if (candidate.isAlbumVersion) "Album Version" else "Single",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (isDuplicate) {
                                Text(
                                    text = "This song is already added to your references.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.warningColor
                                )
                            }
                        }
                    }
                }

                resolvedAlbum?.let { albumRes ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = studioTheme.softTintColor.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spotify_album_picker_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SongReferenceAlbumArt(
                                    coverUrl = albumRes.coverUrl,
                                    title = albumRes.albumName,
                                    size = 52.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = albumRes.albumName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (albumRes.artist.isNotBlank()) {
                                        Text(
                                            text = albumRes.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = studioTheme.mutedColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (albumRes.tracks.isEmpty()) {
                                Text(
                                    text = "No individual tracks found on this album link.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                            } else {
                                val addableIds = albumRes.tracks
                                    .filter { it.spotifyTrackId !in existingSpotifyIds }
                                    .take(remainingSlots)
                                    .map { it.spotifyTrackId }
                                    .toSet()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${selectedAlbumTrackIds.size} selected of ${albumRes.tracks.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = studioTheme.mutedColor
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = { selectedAlbumTrackIds = addableIds }
                                        ) {
                                            Text("Select All", style = MaterialTheme.typography.labelMedium)
                                        }
                                        TextButton(
                                            onClick = { selectedAlbumTrackIds = emptySet() }
                                        ) {
                                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                HorizontalDivider(color = studioTheme.softCardBorder)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    albumRes.tracks.forEach { tr ->
                                        val alreadyAdded = tr.spotifyTrackId in existingSpotifyIds
                                        val checked = tr.spotifyTrackId in selectedAlbumTrackIds
                                        val canCheckMore = checked || selectedAlbumTrackIds.size < remainingSlots
                                        Surface(
                                            onClick = {
                                                if (!alreadyAdded) {
                                                    selectedAlbumTrackIds = if (checked) {
                                                        selectedAlbumTrackIds - tr.spotifyTrackId
                                                    } else if (canCheckMore) {
                                                        selectedAlbumTrackIds + tr.spotifyTrackId
                                                    } else {
                                                        selectedAlbumTrackIds
                                                    }
                                                }
                                            },
                                            enabled = !alreadyAdded,
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (checked) studioTheme.cardColor else Color.Transparent,
                                            border = BorderStroke(
                                                1.dp,
                                                if (checked) studioTheme.primaryColor.copy(alpha = 0.45f)
                                                else studioTheme.softCardBorder.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("album_track_pick_${tr.spotifyTrackId}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Checkbox(
                                                    checked = alreadyAdded || checked,
                                                    enabled = !alreadyAdded && canCheckMore,
                                                    onCheckedChange = null
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${tr.trackNumber}. ${tr.title}",
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (alreadyAdded) {
                                                        Text(
                                                            text = "Already added",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = studioTheme.mutedColor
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
        },
        confirmButton = {
            if (modeKey == "album") {
                val albumRes = resolvedAlbum
                val selectedOptions = albumRes?.tracks?.filter { it.spotifyTrackId in selectedAlbumTrackIds }.orEmpty()
                AccentFilledButton(
                    enabled = selectedOptions.isNotEmpty() && remainingSlots > 0,
                    onClick = {
                        if (albumRes != null && selectedOptions.isNotEmpty()) {
                            onConfirmAddMultiple(albumRes.toSongReferences(selectedOptions))
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_reference_button")
                ) {
                    Text(
                        if (selectedOptions.size > 1) "Add (${selectedOptions.size})" else "Add Reference"
                    )
                }
            } else {
                val candidate = resolvedCandidate
                val isDuplicate = candidate != null && candidate.spotifyTrackId.isNotBlank() && candidate.spotifyTrackId in existingSpotifyIds
                AccentFilledButton(
                    enabled = candidate != null && !isDuplicate && remainingSlots > 0,
                    onClick = {
                        if (candidate != null) {
                            onConfirmAddMultiple(listOf(candidate))
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_reference_button")
                ) {
                    Text("Add Reference")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
