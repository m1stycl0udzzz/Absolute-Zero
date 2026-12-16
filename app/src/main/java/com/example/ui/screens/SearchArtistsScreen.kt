package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import android.graphics.BitmapFactory
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.LocalMediaStore
import com.example.data.model.PublicProfile
import com.example.data.model.PublicSpotlightFolder
import com.example.data.model.PublicSpotlightTrack
import com.example.data.model.ReleaseTrackEntry
import com.example.data.model.RequestStatus
import com.example.data.model.TrackItem
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.repository.SocialRepository
import com.example.export.ExportShareHelper
import com.example.export.PdfExportEngine
import androidx.compose.ui.graphics.Color
import com.example.ui.components.AccentFilledButton
import com.example.ui.components.AccentGradientIcon
import com.example.ui.components.AccentGradientText
import com.example.ui.components.ArtistAvatar
import com.example.ui.components.AudioPreviewBar
import com.example.ui.components.AvailabilityStatusPill
import com.example.ui.components.BubblyIconButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CoverArtBox
import com.example.ui.components.CustomStatusBadge
import com.example.ui.components.FollowListSheet
import com.example.ui.components.ImeClosingBackHandler
import com.example.ui.components.PdfExportScope
import com.example.ui.components.PdfPreviewSheet
import com.example.ui.components.ProfileBannerBox
import com.example.ui.components.ReadOnlyFolderViewerSheet
import com.example.ui.components.ReadOnlyLyricsSheet
import com.example.ui.components.WindowImeGuardEffect
import com.example.ui.components.rememberWindowImeGuard
import com.example.ui.theme.HslColor
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.theme.ProvideProfileTheme
import com.example.ui.viewmodel.CollabSnapshot
import com.example.ui.viewmodel.SocialSnapshot
import com.example.ui.viewmodel.SocialViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SearchArtistsScreen(
    mySettings: UserSettings,
    socialViewModel: SocialViewModel,
    unreadInboxCount: Int,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    onOpenStudioTrack: (ownerId: String, trackId: String) -> Unit = { _, _ -> },
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    onBackToHub: () -> Unit,
    onOpenInbox: (String?) -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val query by socialViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by socialViewModel.searchState.collectAsStateWithLifecycle()
    val socialSnapshot by socialViewModel.socialState.collectAsStateWithLifecycle()
    val actionBusy by socialViewModel.actionBusy.collectAsStateWithLifecycle()

    var inspectedArtist by remember { mutableStateOf<PublicProfile?>(null) }
    var messageTargetArtist by remember { mutableStateOf<PublicProfile?>(null) }

    ImeClosingBackHandler()

    inspectedArtist?.let { rawArtist ->
        val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
        ArtistProfileBottomSheet(
            artist = artist,
            myUid = mySettings.userId,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            collabSnapshot = collabSnapshot,
            mySettings = mySettings,
            actionBusy = actionBusy,
            loadSpotlightTrack = socialViewModel::loadSpotlightTrack,
            loadSpotlightFolder = socialViewModel::loadSpotlightFolder,
            onOpenStudioTrack = onOpenStudioTrack,
            onOpenFolderScreen = onOpenFolderScreen,
            onSendFriendRequest = { socialViewModel.sendFriendRequest(mySettings, artist) },
            onAcceptFriendRequest = { reqId -> socialViewModel.respondToFriendRequest(reqId, true) },
            onDeclineFriendRequest = { reqId -> socialViewModel.respondToFriendRequest(reqId, false) },
            onRemoveOrCancelFriend = { reqId, wasAccepted ->
                socialViewModel.removeFriendOrCancelRequest(reqId, wasAccepted)
            },
            onOpenMessageComposer = {
                inspectedArtist = null
                val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                if (existingConv != null) {
                    onOpenInbox(existingConv.id)
                } else {
                    messageTargetArtist = artist
                }
            },
            onDismiss = { inspectedArtist = null }
        )
    }

    messageTargetArtist?.let { artist ->
        val isFriend = socialSnapshot.isAcceptedFriend(artist.userId)
        MessageComposerDialog(
            target = artist,
            isFriend = isFriend,
            busy = actionBusy,
            onSend = { text ->
                socialViewModel.sendMessageRequestOrStartChat(
                    mySettings = mySettings,
                    target = artist,
                    messageText = text
                ) { convId ->
                    messageTargetArtist = null
                    onOpenInbox(convId)
                }
            },
            onDismiss = { messageTargetArtist = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onBackToHub,
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("search_back_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            AccentGradientText(
                                text = stringResource(R.string.hub_label),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BubblyIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh directory",
                            onClick = { socialViewModel.searchArtists(query) }
                        )
                        BubblyIconButton(
                            icon = Icons.Rounded.Mail,
                            contentDescription = stringResource(R.string.inbox_title),
                            onClick = { onOpenInbox(null) },
                            badgeCount = unreadInboxCount,
                            highlighted = unreadInboxCount > 0,
                            testTagName = "search_to_inbox_button"
                        )
                    }
                }
            }

            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.search_artists_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Enter an artist’s complete, exact @username to find their profile and connect.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { socialViewModel.updateSearchQuery(it) },
                        placeholder = {
                            Text(
                                text = "Enter exact @username",
                                style = MaterialTheme.typography.bodyMedium,
                                color = studioTheme.mutedColor
                            )
                        },
                        leadingIcon = {
                            AccentGradientIcon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { socialViewModel.updateSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = studioTheme.mutedColor
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = studioTheme.cardColor,
                            unfocusedContainerColor = studioTheme.cardColor,
                            focusedBorderColor = studioTheme.primaryColor,
                            unfocusedBorderColor = studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("artist_search_input")
                    )
                }
            }

            when (val state = searchState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = studioTheme.primaryColor)
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = studioTheme.cardColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(state.message, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(
                                    onClick = { socialViewModel.searchArtists(query) },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val artists = state.data
                    val cleanedQuery = query.trim().removePrefix("@").lowercase()
                    val isExactFormat = SocialRepository.EXACT_USERNAME_REGEX.matches(cleanedQuery)
                    if (artists.isEmpty()) {
                        item(key = "empty") {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = studioTheme.cardColor.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            query.isBlank() -> "Enter an exact @username"
                                            !isExactFormat -> "Type full username to search"
                                            else -> "No artist found with @$cleanedQuery"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = when {
                                            query.isBlank() -> "Profiles stay hidden until you enter an artist’s complete @username."
                                            !isExactFormat -> "Usernames are 3–20 lowercase letters, numbers, or underscores."
                                            else -> "Check the spelling of @$cleanedQuery and make sure the full username matches."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = studioTheme.mutedColor
                                    )
                                }
                            }
                        }
                    } else {
                        items(artists, key = { it.userId }) { rawArtist ->
                            val artist = socialSnapshot.profilesByUid[rawArtist.userId] ?: rawArtist
                            ArtistDirectoryCard(
                                artist = artist,
                                myUid = mySettings.userId,
                                socialSnapshot = socialSnapshot,
                                socialViewModel = socialViewModel,
                                mySettings = mySettings,
                                onOpenProfile = { inspectedArtist = artist },
                                onAddFriend = { socialViewModel.sendFriendRequest(mySettings, artist) },
                                onAcceptFriend = { reqId -> socialViewModel.respondToFriendRequest(reqId, true) },
                                onMessageClick = {
                                    val existingConv = socialSnapshot.findDirectConversation(artist.userId)
                                    if (existingConv != null) {
                                        onOpenInbox(existingConv.id)
                                    } else {
                                        messageTargetArtist = artist
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistDirectoryCard(
    artist: PublicProfile,
    myUid: String,
    socialSnapshot: SocialSnapshot,
    socialViewModel: SocialViewModel? = null,
    mySettings: UserSettings? = null,
    onOpenProfile: () -> Unit,
    onAddFriend: () -> Unit,
    onAcceptFriend: (String) -> Unit,
    onMessageClick: () -> Unit
) {
    ProvideProfileTheme(
        themeMode = artist.profileThemeMode,
        accentA = HslColor(artist.profileThemeAH.toInt(), artist.profileThemeAS.toInt(), artist.profileThemeAL.toInt()),
        accentB = HslColor(artist.profileThemeBH.toInt(), artist.profileThemeBS.toInt(), artist.profileThemeBL.toInt()),
        angleDeg = artist.profileThemeAngleDeg.toInt()
    ) {
    val studioTheme = LocalStudioTheme.current
    val relation = socialSnapshot.friendRelationWith(artist.userId)
    val relStatus = relation?.requestStatus()
    val availability = artist.availability()
    val followerCount = remember(socialSnapshot.follows, artist.userId) { socialSnapshot.followerCount(artist.userId) }
    val isFollowing = remember(socialSnapshot.follows, myUid, artist.userId) { socialSnapshot.isFollowing(myUid, artist.userId) }

    Surface(
        onClick = onOpenProfile,
        shape = RoundedCornerShape(24.dp),
        color = studioTheme.cardColor,
        border = BorderStroke(1.dp, studioTheme.softCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("artist_card_${artist.username}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            ) {
                ProfileBannerBox(
                    settings = artist.toBannerSettings(),
                    bannerFile = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )
                ArtistAvatar(
                    avatarFile = null,
                    displayName = artist.effectiveTitle(),
                    size = 58.dp,
                    avatarData = artist.avatarData,
                    statusDotColor = availability.color,
                    statusIcon = availability.icon,
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp)
                )
                AvailabilityStatusPill(
                    status = availability,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 2.dp)
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = artist.effectiveTitle(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildString {
                            if (artist.username.isNotBlank()) append("@${artist.username}")
                            if (artist.location.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(artist.location)
                            }
                            if (followerCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("$followerCount follower${if (followerCount == 1) "" else "s"}")
                            }
                        }
                        if (sub.isNotBlank()) {
                            AccentGradientText(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (artist.userId != myUid && socialViewModel != null && mySettings != null) {
                        Surface(
                            onClick = { socialViewModel.toggleFollow(mySettings, artist) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isFollowing) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (isFollowing) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("directory_follow_${artist.username}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFollowing) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                    contentDescription = if (isFollowing) "Unfollow artist" else "Follow artist",
                                    tint = if (isFollowing) studioTheme.primaryColor else studioTheme.mutedColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isFollowing) "Following" else "Follow",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFollowing) studioTheme.primaryColor else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                val roles = artist.roleList()
                if (roles.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        roles.take(4).forEach { role ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor
                            ) {
                                Text(
                                    text = role,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (artist.bio.isNotBlank()) {
                    Text(
                        text = artist.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = studioTheme.mutedColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val cardStatus = artist.activeCustomStatus()
                if (cardStatus.isNotBlank()) {
                    CustomStatusBadge(
                        statusText = cardStatus,
                        expiresAtMs = artist.customStatusExpiresAtMs
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        relation != null && relStatus == RequestStatus.ACCEPTED -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AccentGradientIcon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    AccentGradientText(
                                        text = "Friends",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                        relation != null && relStatus == RequestStatus.PENDING && relation.toUserId == myUid -> {
                            AccentFilledButton(
                                onClick = { onAcceptFriend(relation.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Accept Friend", maxLines = 1)
                            }
                        }
                        relation != null && relStatus == RequestStatus.PENDING && relation.fromUserId == myUid -> {
                            OutlinedButton(
                                onClick = onOpenProfile,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HourglassTop,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Requested", maxLines = 1)
                            }
                        }
                        else -> {
                            AccentFilledButton(
                                onClick = onAddFriend,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_friend_${artist.username}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Add Friend", maxLines = 1)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onMessageClick,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_artist_${artist.username}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mail,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (relStatus == RequestStatus.ACCEPTED) "Message" else "Msg Request",
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArtistProfileBottomSheet(
    artist: PublicProfile,
    myUid: String,
    socialSnapshot: SocialSnapshot,
    actionBusy: Boolean,
    socialViewModel: SocialViewModel? = null,
    collabSnapshot: CollabSnapshot = CollabSnapshot(),
    mySettings: UserSettings? = null,
    loadSpotlightTrack: suspend (String) -> PublicSpotlightTrack? = { null },
    loadSpotlightFolder: suspend (String) -> PublicSpotlightFolder? = { null },
    onOpenStudioTrack: (ownerId: String, trackId: String) -> Unit = { _, _ -> },
    onOpenFolderScreen: (ownerId: String, folderId: String) -> Unit = { _, _ -> },
    onSendFriendRequest: () -> Unit,
    onAcceptFriendRequest: (String) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onRemoveOrCancelFriend: (String, Boolean) -> Unit,
    onOpenMessageComposer: () -> Unit,
    onDismiss: () -> Unit
) {
    var currentInspectedArtist by remember(artist.userId) { mutableStateOf(artist) }
    val liveArtist = socialSnapshot.profilesByUid[currentInspectedArtist.userId] ?: currentInspectedArtist
    ProvideProfileTheme(
        themeMode = liveArtist.profileThemeMode,
        accentA = HslColor(liveArtist.profileThemeAH.toInt(), liveArtist.profileThemeAS.toInt(), liveArtist.profileThemeAL.toInt()),
        accentB = HslColor(liveArtist.profileThemeBH.toInt(), liveArtist.profileThemeBS.toInt(), liveArtist.profileThemeBL.toInt()),
        angleDeg = liveArtist.profileThemeAngleDeg.toInt()
    ) {
    val studioTheme = LocalStudioTheme.current
    val uriHandler = LocalUriHandler.current
    val relation = socialSnapshot.friendRelationWith(liveArtist.userId)
    val relStatus = relation?.requestStatus()
    val availability = liveArtist.availability()
    val sheetImeGuard = rememberWindowImeGuard()

    var spotlightTrack by remember(liveArtist.userId, liveArtist.pinnedTrackId) {
        mutableStateOf<PublicSpotlightTrack?>(null)
    }
    var spotlightFolder by remember(liveArtist.userId, liveArtist.pinnedFolderId) {
        mutableStateOf<PublicSpotlightFolder?>(null)
    }

    LaunchedEffect(liveArtist.userId, liveArtist.pinnedTrackId, liveArtist.pinnedFolderId) {
        spotlightTrack = if (liveArtist.pinnedTrackId.isNotBlank()) {
            loadSpotlightTrack(liveArtist.userId)
        } else null
        spotlightFolder = if (liveArtist.pinnedFolderId.isNotBlank()) {
            loadSpotlightFolder(liveArtist.userId)
        } else null
    }

    var viewingSpotlightLyrics by remember { mutableStateOf<PublicSpotlightTrack?>(null) }
    var viewingFolderEntryLyrics by remember { mutableStateOf<Pair<String, ReleaseTrackEntry>?>(null) }
    var viewingSpotlightFolder by remember { mutableStateOf<PublicSpotlightFolder?>(null) }
    var showFollowListSheet by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var showEpkPdfSheet by remember { mutableStateOf(false) }
    var pendingFriendRemoval by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val followerCount = remember(socialSnapshot.follows, liveArtist.userId) {
        socialSnapshot.followerCount(liveArtist.userId)
    }
    val followingCount = remember(socialSnapshot.follows, liveArtist.userId) {
        socialSnapshot.followingCount(liveArtist.userId)
    }
    val followersList = remember(socialSnapshot.follows, liveArtist.userId) {
        socialSnapshot.followersOf(liveArtist.userId)
    }
    val followingList = remember(socialSnapshot.follows, liveArtist.userId) {
        socialSnapshot.followingOf(liveArtist.userId)
    }
    val isFollowingArtist = remember(socialSnapshot.follows, myUid, liveArtist.userId) {
        socialSnapshot.isFollowing(myUid, liveArtist.userId)
    }

    val resolvedMySettings = remember(mySettings, myUid, socialSnapshot.profilesByUid) {
        mySettings ?: socialSnapshot.profilesByUid[myUid]?.let { p ->
            UserSettings(
                userId = myUid,
                displayName = p.displayName,
                username = p.username,
                avatarData = p.avatarData
            )
        } ?: UserSettings(userId = myUid)
    }

    viewingSpotlightLyrics?.let { st ->
        val isTrackCollab = collabSnapshot.effectiveRoleForTrackId(
            liveArtist.userId,
            st.trackId,
            st.folderId,
            myUid
        ) != null
        ReadOnlyLyricsSheet(
            track = TrackItem(
                id = st.trackId,
                userId = liveArtist.userId,
                folderId = st.folderId,
                name = st.name,
                genre = st.genre,
                bpm = st.bpm,
                mood = st.mood,
                status = st.status,
                lyrics = st.lyrics,
                coverData = st.coverData
            ),
            ownerDisplayName = liveArtist.effectiveTitle(),
            ownerUsername = liveArtist.username,
            ownerAvatarData = liveArtist.avatarData,
            folderName = st.folderName,
            isCollaborator = isTrackCollab,
            onOpenInStudio = if (isTrackCollab && st.trackId.isNotBlank()) {
                {
                    onDismiss()
                    onOpenStudioTrack(liveArtist.userId, st.trackId)
                }
            } else null,
            onDismiss = { viewingSpotlightLyrics = null }
        )
    }

    viewingFolderEntryLyrics?.let { (folderTitle, entry) ->
        val isTrackCollab = collabSnapshot.effectiveRoleForTrackId(
            liveArtist.userId,
            entry.trackId,
            entry.folderId,
            myUid
        ) != null
        ReadOnlyLyricsSheet(
            track = entry.toReadOnlyTrackItem(liveArtist.userId),
            ownerDisplayName = liveArtist.effectiveTitle(),
            ownerUsername = liveArtist.username,
            ownerAvatarData = liveArtist.avatarData,
            folderName = folderTitle,
            isCollaborator = isTrackCollab,
            onOpenInStudio = if (isTrackCollab && entry.trackId.isNotBlank()) {
                {
                    viewingFolderEntryLyrics = null
                    viewingSpotlightFolder = null
                    onDismiss()
                    onOpenStudioTrack(liveArtist.userId, entry.trackId)
                }
            } else null,
            onDismiss = { viewingFolderEntryLyrics = null }
        )
    }

    viewingSpotlightFolder?.let { sf ->
        val canOpenFolder = collabSnapshot.effectiveRoleForFolderId(
            liveArtist.userId,
            sf.folderId,
            myUid
        ) != null
        ReadOnlyFolderViewerSheet(
            folderName = sf.name,
            projectType = sf.projectType(),
            status = sf.trackStatus(),
            genre = sf.genre,
            mood = sf.mood,
            notes = sf.notes,
            coverData = sf.coverData,
            tracks = sf.tracks,
            ownerDisplayName = liveArtist.effectiveTitle(),
            ownerUsername = liveArtist.username,
            ownerAvatarData = liveArtist.avatarData,
            subtitleBadge = "Pinned Spotlight Folder",
            canOpenFolderInStudio = canOpenFolder,
            canOpenTrackInStudio = { trackId ->
                val fId = sf.tracks.firstOrNull { it.trackId == trackId }?.folderId?.ifBlank { sf.folderId }
                    ?: sf.folderId
                collabSnapshot.effectiveRoleForTrackId(liveArtist.userId, trackId, fId, myUid) != null
            },
            onOpenFolderInStudio = if (canOpenFolder) {
                {
                    onDismiss()
                    onOpenFolderScreen(liveArtist.userId, sf.folderId)
                }
            } else null,
            onOpenTrackInStudio = { trackId ->
                onDismiss()
                onOpenStudioTrack(liveArtist.userId, trackId)
            },
            onViewTrackLyrics = { entry ->
                viewingFolderEntryLyrics = sf.name to entry
            },
            onDismiss = { viewingSpotlightFolder = null }
        )
    }

    showFollowListSheet?.let { (sheetTitle, isFollowers) ->
        FollowListSheet(
            title = sheetTitle,
            items = if (isFollowers) followersList else followingList,
            isFollowersList = isFollowers,
            myUid = myUid,
            mySettings = resolvedMySettings,
            socialSnapshot = socialSnapshot,
            socialViewModel = socialViewModel,
            onInspectArtist = { profile ->
                showFollowListSheet = null
                currentInspectedArtist = profile
            },
            onDismiss = { showFollowListSheet = null }
        )
    }

    if (showEpkPdfSheet) {
        val epkContext = LocalContext.current
        val safeHandle = ExportShareHelper.sanitizeFileName(
            liveArtist.username.ifBlank { liveArtist.effectiveTitle() },
            "artist"
        )
        PdfPreviewSheet(
            title = "${liveArtist.effectiveTitle()} · EPK",
            subtitle = "Electronic Press Kit PDF",
            suggestedFileName = "${safeHandle}_EPK.pdf",
            exportScope = PdfExportScope.ARTIST_EPK,
            onGeneratePdf = { exportOptions, outFile ->
                val avatarBmp = withContext(Dispatchers.IO) {
                    LocalMediaStore.decodeBase64Bytes(liveArtist.avatarData)?.let { bytes ->
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                }
                PdfExportEngine.generateArtistEpkPdf(
                    context = epkContext,
                    profile = liveArtist,
                    spotlightTrack = spotlightTrack,
                    spotlightFolder = spotlightFolder,
                    followerCount = followerCount,
                    followingCount = followingCount,
                    avatarBitmap = avatarBmp,
                    options = exportOptions,
                    outFile = outFile
                )
            },
            onDismiss = { showEpkPdfSheet = false }
        )
    }

    pendingFriendRemoval?.let { (reqId, wasAccepted) ->
        ConfirmActionDialog(
            title = if (wasAccepted) "Unfriend ${liveArtist.effectiveTitle()}?" else "Cancel Friend Request?",
            message = if (wasAccepted) {
                "They will be removed from your friends list. You can always send a friend request again later."
            } else {
                "Your pending friend request to ${liveArtist.effectiveTitle()} will be withdrawn."
            },
            confirmLabel = if (wasAccepted) "Unfriend" else "Cancel Request",
            isDestructive = true,
            onConfirm = {
                pendingFriendRemoval = null
                onRemoveOrCancelFriend(reqId, wasAccepted)
            },
            onDismiss = { pendingFriendRemoval = null }
        )
    }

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                ProfileBannerBox(
                    settings = liveArtist.toBannerSettings(),
                    bannerFile = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 34.dp)
                        .aspectRatio(2.5f)
                        .clip(RoundedCornerShape(22.dp))
                )
                ArtistAvatar(
                    avatarFile = null,
                    displayName = liveArtist.effectiveTitle(),
                    size = 76.dp,
                    avatarData = liveArtist.avatarData,
                    statusDotColor = availability.color,
                    statusIcon = availability.icon,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp)
                )
                AvailabilityStatusPill(
                    status = availability,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(liveArtist.effectiveTitle(), style = MaterialTheme.typography.headlineMedium)
                    if (liveArtist.username.isNotBlank()) {
                        AccentGradientText(
                            text = "@${liveArtist.username}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                    }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { showFollowListSheet = "Followers" to true },
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("artist_followers_pill")
                ) {
                    Text(
                        text = "$followerCount Follower${if (followerCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    onClick = { showFollowListSheet = "Following" to false },
                    shape = RoundedCornerShape(999.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("artist_following_pill")
                ) {
                    Text(
                        text = "$followingCount Following",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                if (liveArtist.userId != myUid && socialViewModel != null) {
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        onClick = { socialViewModel.toggleFollow(resolvedMySettings, liveArtist) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isFollowingArtist) studioTheme.softTintColor else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (isFollowingArtist) studioTheme.primaryColor else studioTheme.primaryColor.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("artist_follow_toggle_button")
                    ) {
                        Row(
                            modifier = if (isFollowingArtist) {
                                Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(studioTheme.accentBrush)
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isFollowingArtist) Icons.Rounded.Check else Icons.Rounded.PersonAdd,
                                contentDescription = if (isFollowingArtist) "Unfollow artist" else "Follow artist",
                                tint = if (isFollowingArtist) studioTheme.primaryColor else studioTheme.onAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isFollowingArtist) "Following" else "Follow",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isFollowingArtist) studioTheme.primaryColor else studioTheme.onAccent
                            )
                        }
                    }
                }
            }

            val roles = liveArtist.roleList()
            if (roles.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    roles.forEach { role ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor
                        ) {
                            Text(
                                text = role,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            val activeStatus = liveArtist.activeCustomStatus()
            if (activeStatus.isNotBlank()) {
                CustomStatusBadge(
                    statusText = activeStatus,
                    expiresAtMs = liveArtist.customStatusExpiresAtMs
                )
            }

            if (liveArtist.bio.isNotBlank()) {
                Text(liveArtist.bio, style = MaterialTheme.typography.bodyLarge)
            }

            if (liveArtist.showEmailOnProfile &&
                liveArtist.publicEmail.isNotBlank() &&
                !liveArtist.publicEmail.endsWith("@users.absolutezero.app", ignoreCase = true)
            ) {
                ArtistMetaLine(Icons.Rounded.Email, liveArtist.publicEmail)
            }
            if (liveArtist.location.isNotBlank()) {
                ArtistMetaLine(Icons.Rounded.LocationOn, liveArtist.location)
            }
            if (liveArtist.dawSetup.isNotBlank()) {
                ArtistMetaLine(Icons.Rounded.GraphicEq, liveArtist.dawSetup)
            }
            if (liveArtist.socialHandle.isNotBlank()) {
                ArtistMetaLine(Icons.Rounded.AlternateEmail, liveArtist.socialHandle)
            }
            if (liveArtist.websiteUrl.isNotBlank()) {
                val safeUrl = liveArtist.websiteUrl.trim().let {
                    if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
                }
                Box(modifier = Modifier.clickable { runCatching { uriHandler.openUri(safeUrl) } }) {
                    ArtistMetaLine(Icons.Rounded.Language, liveArtist.websiteUrl)
                }
            }

            // Pinned Spotlight Song
            val activeSpotlightTrack = spotlightTrack
            if (activeSpotlightTrack != null) {
                val isTrackCollab = collabSnapshot.effectiveRoleForTrackId(
                    liveArtist.userId,
                    activeSpotlightTrack.trackId,
                    activeSpotlightTrack.folderId,
                    myUid
                ) != null
                Surface(
                    onClick = {
                        if (isTrackCollab && activeSpotlightTrack.trackId.isNotBlank()) {
                            onDismiss()
                            onOpenStudioTrack(liveArtist.userId, activeSpotlightTrack.trackId)
                        } else {
                            viewingSpotlightLyrics = activeSpotlightTrack
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("artist_spotlight_track_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(15.dp))
                            AccentGradientText("Pinned Spotlight Track", style = MaterialTheme.typography.labelLarge)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CoverArtBox(
                                coverFile = null,
                                coverData = activeSpotlightTrack.coverData,
                                size = 50.dp,
                                cornerRadius = 3.5.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeSpotlightTrack.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = listOfNotNull(
                                    activeSpotlightTrack.folderName.takeIf { it.isNotBlank() },
                                    activeSpotlightTrack.trackStatus().label,
                                    activeSpotlightTrack.bpm.takeIf { it > 0L }?.let { "$it BPM" }
                                ).joinToString(" · ")
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = studioTheme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = if (isTrackCollab) Icons.Rounded.Edit else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    AccentGradientText(
                                        text = if (isTrackCollab) "Studio" else "Lyrics",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        if (activeSpotlightTrack.hasAudioPreview()) {
                            AudioPreviewBar(
                                playbackKey = "spotlight_${liveArtist.userId}_${activeSpotlightTrack.trackId}",
                                base64Audio = activeSpotlightTrack.audioPreviewData,
                                title = activeSpotlightTrack.audioPreviewFileName.ifBlank { activeSpotlightTrack.name },
                                declaredDurationMs = activeSpotlightTrack.audioPreviewDurationMs
                            )
                        }
                    }
                }
            } else if (liveArtist.pinnedTrackTitle.isNotBlank()) {
                ArtistMetaLine(Icons.Rounded.PushPin, "Pinned track: ${liveArtist.pinnedTrackTitle}")
            }

            // Pinned Spotlight Folder
            val activeSpotlightFolder = spotlightFolder
            if (activeSpotlightFolder != null) {
                val isFolderCollab = collabSnapshot.effectiveRoleForFolderId(
                    liveArtist.userId,
                    activeSpotlightFolder.folderId,
                    myUid
                ) != null
                Surface(
                    onClick = {
                        if (isFolderCollab && activeSpotlightFolder.folderId.isNotBlank()) {
                            onDismiss()
                            onOpenFolderScreen(liveArtist.userId, activeSpotlightFolder.folderId)
                        } else {
                            viewingSpotlightFolder = activeSpotlightFolder
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("artist_spotlight_folder_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AccentGradientIcon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(15.dp))
                            AccentGradientText("Pinned Spotlight Folder", style = MaterialTheme.typography.labelLarge)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CoverArtBox(
                                coverFile = null,
                                coverData = activeSpotlightFolder.coverData,
                                size = 50.dp,
                                cornerRadius = 3.5.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeSpotlightFolder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val count = activeSpotlightFolder.tracks.size
                                val sub = listOfNotNull(
                                    activeSpotlightFolder.projectType().singularLabel,
                                    "$count track${if (count == 1) "" else "s"}",
                                    activeSpotlightFolder.genre.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = studioTheme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = studioTheme.softTintColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AccentGradientIcon(
                                        imageVector = if (isFolderCollab) Icons.Rounded.FolderOpen else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    AccentGradientText(
                                        text = if (isFolderCollab) "Folder" else "View",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (liveArtist.pinnedFolderName.isNotBlank()) {
                ArtistMetaLine(Icons.Rounded.Album, "Pinned folder: ${liveArtist.pinnedFolderName}")
            }

            OutlinedButton(
                onClick = { showEpkPdfSheet = true },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, studioTheme.softCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("export_artist_epk_button")
            ) {
                AccentGradientIcon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export EPK PDF", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(4.dp))

            when {
                liveArtist.userId == myUid -> {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.softTintColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AccentGradientText(
                            text = "This is your artist profile",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
                relation != null && relStatus == RequestStatus.ACCEPTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pendingFriendRemoval = relation.id to true },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Unfriend")
                        }
                        AccentFilledButton(
                            onClick = onOpenMessageComposer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Message")
                        }
                    }
                }
                relation != null && relStatus == RequestStatus.PENDING && relation.toUserId == myUid -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDeclineFriendRequest(relation.id) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Decline")
                        }
                        AccentFilledButton(
                            onClick = { onAcceptFriendRequest(relation.id) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Accept Friend")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenMessageComposer,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Send Message Request")
                    }
                }
                relation != null && relStatus == RequestStatus.PENDING && relation.fromUserId == myUid -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pendingFriendRemoval = relation.id to false },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel Request")
                        }
                        AccentFilledButton(
                            onClick = onOpenMessageComposer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Message Request")
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentFilledButton(
                            enabled = !actionBusy,
                            onClick = onSendFriendRequest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Add Friend")
                        }
                        OutlinedButton(
                            enabled = !actionBusy,
                            onClick = onOpenMessageComposer,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Message Request")
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ArtistMetaLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AccentGradientIcon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun MessageComposerDialog(
    target: PublicProfile,
    isFriend: Boolean,
    busy: Boolean,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var text by remember { mutableStateOf("") }
    val msgImeGuard = rememberWindowImeGuard()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !msgImeGuard.shouldBlockBackDismiss),
        shape = RoundedCornerShape(26.dp),
        containerColor = studioTheme.cardColor,
        title = {
            WindowImeGuardEffect(msgImeGuard)
            Text(
                text = if (isFriend) "Message ${target.effectiveTitle()}" else "Message request to @${target.username}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFriend) {
                        "Start a direct conversation in your inbox."
                    } else {
                        "Since you aren’t friends yet, this goes to ${target.effectiveTitle()}’s Inbox as a message request."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = studioTheme.mutedColor
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1000) text = it },
                    placeholder = { Text("Say hello or pitch a collab…") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("message_request_input")
                )
            }
        },
        confirmButton = {
            AccentFilledButton(
                enabled = !busy && text.trim().isNotEmpty(),
                onClick = { onSend(text) },
                modifier = Modifier.testTag("send_message_request_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (busy) "Sending…" else "Send")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
