package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ArtistFollowItem
import com.example.data.model.PublicProfile
import com.example.data.model.UserSettings
import com.example.export.AudioSnippetPlayer
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import java.util.Locale
import kotlin.math.roundToLong

fun formatSnippetDuration(ms: Long): String {
    val safeSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = safeSec / 60L
    val secs = safeSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

@Composable
fun AudioPreviewBar(
    playbackKey: String,
    base64Audio: String,
    title: String = "",
    declaredDurationMs: Long = 0L,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val playerState by AudioSnippetPlayer.state.collectAsStateWithLifecycle()

    val isActive = playerState.activeKey == playbackKey
    val isPlaying = isActive && playerState.isPlaying
    val totalMs = if (isActive && playerState.durationMs > 0L) playerState.durationMs else declaredDurationMs.coerceAtLeast(0L)
    val currentMs = if (isActive) playerState.positionMs.coerceAtLeast(0L) else 0L

    var isScrubbing by remember(playbackKey) { mutableStateOf(false) }
    var scrubFraction by remember(playbackKey) { mutableFloatStateOf(0f) }

    val progressFraction = if (isScrubbing) {
        scrubFraction
    } else if (totalMs > 0L) {
        (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) studioTheme.softTintColor else studioTheme.bgColor,
        border = BorderStroke(1.dp, if (isActive) studioTheme.primaryColor.copy(alpha = 0.65f) else studioTheme.softCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("audio_preview_bar_$playbackKey")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    AudioSnippetPlayer.togglePlay(
                        context = context,
                        key = playbackKey,
                        base64Audio = base64Audio,
                        declaredDurationMs = declaredDurationMs
                    )
                },
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("audio_preview_play_$playbackKey")
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(studioTheme.accentBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause audio preview" else "Play audio preview",
                        tint = studioTheme.onAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AccentGradientIcon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = title.ifBlank { "Audio Preview" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = buildString {
                            append(formatSnippetDuration(if (isScrubbing && totalMs > 0L) (scrubFraction * totalMs).roundToLong() else currentMs))
                            if (totalMs > 0L) {
                                append(" / ")
                                append(formatSnippetDuration(totalMs))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = studioTheme.mutedColor
                    )
                }

                Slider(
                    value = progressFraction,
                    enabled = isActive && totalMs > 0L,
                    onValueChange = { fraction ->
                        isScrubbing = true
                        scrubFraction = fraction.coerceIn(0f, 1f)
                    },
                    onValueChangeFinished = {
                        if (isActive && totalMs > 0L) {
                            AudioSnippetPlayer.seekTo(playbackKey, (scrubFraction * totalMs).roundToLong())
                        }
                        isScrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = studioTheme.primaryColor,
                        activeTrackColor = studioTheme.primaryColor,
                        inactiveTrackColor = studioTheme.softCardBorder,
                        disabledThumbColor = studioTheme.mutedColor.copy(alpha = 0.5f),
                        disabledActiveTrackColor = studioTheme.mutedColor.copy(alpha = 0.4f),
                        disabledInactiveTrackColor = studioTheme.softCardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isActive && !playerState.error.isNullOrBlank()) {
                    Text(
                        text = playerState.error.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            trailingAction?.invoke()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListSheet(
    title: String,
    items: List<ArtistFollowItem>,
    isFollowersList: Boolean,
    myUid: String,
    mySettings: UserSettings? = null,
    socialSnapshot: SocialSnapshot,
    socialViewModel: SocialViewModel? = null,
    onInspectArtist: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val sheetImeGuard = rememberWindowImeGuard()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !sheetImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = studioTheme.cardColor
    ) {
        WindowImeGuardEffect(sheetImeGuard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .testTag("follow_list_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$title (${items.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (isFollowersList) "Artists following this profile" else "Artists this profile follows",
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close $title list")
                }
            }

            if (items.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isFollowersList) "No followers yet." else "Not following any artists yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.id }) { follow ->
                        val targetUid = if (isFollowersList) follow.followerUid else follow.targetUid
                        val fallbackDisplay = if (isFollowersList) follow.followerDisplayName else follow.targetDisplayName
                        val fallbackUsername = if (isFollowersList) follow.followerUsername else follow.targetUsername
                        val profile = socialSnapshot.resolveProfile(
                            uid = targetUid,
                            fallbackDisplayName = fallbackDisplay,
                            fallbackUsername = fallbackUsername
                        )
                        val amFollowing = socialSnapshot.isFollowing(myUid, targetUid)

                        Surface(
                            onClick = { onInspectArtist(profile) },
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("follow_item_$targetUid")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ArtistAvatar(
                                    avatarFile = null,
                                    displayName = profile.effectiveTitle(),
                                    size = 42.dp,
                                    avatarData = profile.avatarData,
                                    statusDotColor = profile.availability().color,
                                    statusIcon = profile.availability().icon
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.effectiveTitle(),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildList {
                                        if (profile.username.isNotBlank()) add("@${profile.username}")
                                        if (profile.roles.isNotBlank()) add(profile.roles)
                                    }.joinToString(" · ")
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

                                if (socialViewModel != null && mySettings != null && targetUid.isNotBlank() && targetUid != myUid) {
                                    OutlinedButton(
                                        onClick = { socialViewModel.toggleFollow(mySettings, profile) },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (amFollowing) studioTheme.primaryColor else studioTheme.softCardBorder
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (amFollowing) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                            contentDescription = if (amFollowing) "Unfollow" else "Follow",
                                            tint = if (amFollowing) studioTheme.primaryColor else studioTheme.mutedColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (amFollowing) "Following" else "Follow",
                                            style = MaterialTheme.typography.labelMedium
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
