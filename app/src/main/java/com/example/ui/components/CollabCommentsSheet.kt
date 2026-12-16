package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.CollabCommentItem
import com.example.data.model.CollabRole
import com.example.data.model.CommentTargetType
import com.example.data.model.MentionParser
import com.example.data.model.PublicProfile
import com.example.ui.theme.LocalStudioTheme
import com.example.ui.viewmodel.SocialSnapshot
import kotlinx.coroutines.launch

data class CommentTargetDraft(
    val targetType: String,
    val titleLabel: String,
    val folderId: String = "",
    val trackId: String = "",
    val structureLabel: String = "",
    val structureIndex: Int = -1,
    val lineStart: Int = 0,
    val lineEnd: Int = 0,
    val quotedText: String = ""
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollabCommentsSheet(
    targetDraft: CommentTargetDraft,
    comments: List<CollabCommentItem>,
    myUid: String,
    myRole: CollabRole,
    socialSnapshot: SocialSnapshot,
    allowedMemberUids: Set<String> = emptySet(),
    onPostComment: (text: String, imageData: String) -> Unit,
    onToggleResolve: (CollabCommentItem) -> Unit,
    onDeleteComment: (CollabCommentItem) -> Unit,
    onInspectAuthor: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var filterType by remember(targetDraft.targetType) { mutableStateOf("all") }
    var draftValue by remember { mutableStateOf(TextFieldValue("")) }
    var pendingImageData by remember { mutableStateOf("") }
    var encodingImage by remember { mutableStateOf(false) }
    var fullscreenImageData by remember { mutableStateOf<String?>(null) }
    var pendingDeleteComment by remember { mutableStateOf<CollabCommentItem?>(null) }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodingImage = true
            coroutineScope.launch {
                val encoded = encodeImageAttachmentData(context, uri)
                encodingImage = false
                if (encoded != null) {
                    pendingImageData = encoded
                } else {
                    Toast.makeText(context, "Could not prepare selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    fullscreenImageData?.let { img ->
        FullScreenImageDialog(imageData = img, onDismiss = { fullscreenImageData = null })
    }

    val memberProfiles = remember(allowedMemberUids, socialSnapshot.profilesByUid) {
        allowedMemberUids
            .asSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { uid -> socialSnapshot.profilesByUid[uid] }
            .filter { it.username.isNotBlank() }
            .distinctBy { it.userId }
            .toList()
    }
    val profilesByUsername = remember(memberProfiles) {
        memberProfiles.associateBy { it.username.trim().lowercase() }
    }
    val mentionSuggestions = rememberMentionSuggestions(
        draft = draftValue,
        candidates = memberProfiles,
        excludeUid = myUid
    )

    pendingDeleteComment?.let { commentToDelete ->
        ConfirmDeleteDialog(
            title = "Delete Comment?",
            message = "This will permanently remove this comment from the collaboration feed.",
            onConfirm = {
                pendingDeleteComment = null
                onDeleteComment(commentToDelete)
            },
            onDismiss = { pendingDeleteComment = null }
        )
    }

    val filteredComments = remember(comments, filterType, targetDraft) {
        when (filterType) {
            CommentTargetType.FOLDER -> comments.filter { it.targetType == CommentTargetType.FOLDER }
            CommentTargetType.TRACK -> comments.filter { it.targetType == CommentTargetType.TRACK }
            CommentTargetType.STRUCTURE -> comments.filter { it.targetType == CommentTargetType.STRUCTURE }
            CommentTargetType.LINES -> comments.filter { it.targetType == CommentTargetType.LINES }
            else -> comments
        }
    }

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
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Feedback & Comments",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    AccentGradientText(
                        text = targetDraft.titleLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CollabRolePill(role = myRole)
            }

            if (targetDraft.quotedText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = studioTheme.softTintColor.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(studioTheme.accentBrush)
                        )
                        Text(
                            text = "“${targetDraft.quotedText}”",
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Filter pills
            val filters = if (targetDraft.trackId.isBlank()) {
                listOf("all" to "All (${comments.size})")
            } else {
                listOf(
                    "all" to "All (${comments.size})",
                    CommentTargetType.TRACK to "Song",
                    CommentTargetType.STRUCTURE to "Structures",
                    CommentTargetType.LINES to "Lines"
                )
            }
            if (filters.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { (key, label) ->
                        val active = filterType == key
                        Surface(
                            onClick = { filterType = key },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            AccentGradientText(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                                useAccent = active,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredComments.isEmpty()) {
                    item(key = "empty_comments") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = studioTheme.bgColor,
                            border = BorderStroke(1.dp, studioTheme.softCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentGradientIcon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "No comments yet",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (myRole.canComment) {
                                        "Share feedback below to collaborate on this section."
                                    } else {
                                        "Collaborators have not added comments here yet."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = studioTheme.mutedColor
                                )
                            }
                        }
                    }
                } else {
                    items(filteredComments, key = { it.id }) { comment ->
                        val authorProfile = socialSnapshot.resolveProfile(
                            comment.authorId,
                            comment.authorDisplayName,
                            comment.authorUsername
                        )
                        val canModerate = myRole.canManageTeam || comment.authorId == myUid
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (comment.resolved) {
                                studioTheme.bgColor.copy(alpha = 0.65f)
                            } else {
                                studioTheme.bgColor
                            },
                            border = BorderStroke(
                                1.dp,
                                if (comment.resolved) studioTheme.softCardBorder
                                else comment.roleEnum().badgeColor.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("comment_card_${comment.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ArtistAvatar(
                                        avatarFile = null,
                                        displayName = authorProfile.effectiveTitle(),
                                        size = 34.dp,
                                        avatarData = authorProfile.avatarData,
                                        statusDotColor = authorProfile.availability().color,
                                        statusIcon = authorProfile.availability().icon,
                                        onClick = { onInspectAuthor(authorProfile) }
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = authorProfile.effectiveTitle(),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .clickable { onInspectAuthor(authorProfile) }
                                            )
                                            if (authorProfile.username.isNotBlank()) {
                                                Text(
                                                    text = "@${authorProfile.username}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            CollabRolePill(role = comment.roleEnum())
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = studioTheme.softTintColor
                                            ) {
                                                AccentGradientText(
                                                    text = comment.scopeBadge(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (comment.resolved) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = studioTheme.softTintColor.copy(alpha = 0.7f),
                                                    border = BorderStroke(1.dp, studioTheme.softCardBorder)
                                                ) {
                                                    Text(
                                                        text = "Resolved",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = studioTheme.primaryColor,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            if (comment.createdAt != null) {
                                                Text(
                                                    text = formatTimestampDate(comment.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = studioTheme.mutedColor
                                                )
                                            }
                                        }
                                    }
                                    if (canModerate) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onToggleResolve(comment) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("resolve_comment_${comment.id}")
                                            ) {
                                                AccentGradientIcon(
                                                    imageVector = if (comment.resolved) Icons.Rounded.CheckCircle
                                                    else Icons.Rounded.RadioButtonUnchecked,
                                                    contentDescription = if (comment.resolved) "Reopen comment" else "Resolve comment",
                                                    useAccent = comment.resolved,
                                                    fallbackTint = studioTheme.mutedColor,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingDeleteComment = comment },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("delete_comment_${comment.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete comment",
                                                    tint = studioTheme.mutedColor,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (comment.quotedText.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = studioTheme.cardColor,
                                        border = BorderStroke(1.dp, studioTheme.softCardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(20.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(studioTheme.primaryColor.copy(alpha = 0.65f))
                                            )
                                            Text(
                                                text = "“${comment.quotedText}”",
                                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                                color = studioTheme.mutedColor,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (comment.text.isNotBlank()) {
                                    MentionText(
                                        text = comment.text,
                                        profilesByUsername = profilesByUsername,
                                        onMentionClick = onInspectAuthor,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (comment.resolved) studioTheme.mutedColor
                                        else MaterialTheme.colorScheme.onSurface,
                                        highlightUnresolved = true
                                    )
                                }
                                if (comment.imageData.isNotBlank()) {
                                    AttachmentImageCard(
                                        imageData = comment.imageData,
                                        contentDescription = "Project comment photo",
                                        onClick = { fullscreenImageData = comment.imageData }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            if (myRole.canComment) {
                val isMentionQueryActive = MentionParser.detectActiveMentionQuery(
                    draftValue.text,
                    draftValue.selection.start
                ) != null
                MentionSuggestionStrip(
                    suggestions = mentionSuggestions,
                    headerLabel = "Mention a collaborator",
                    isMentionActive = isMentionQueryActive,
                    emptyHint = "Only collaborators on this project can be mentioned",
                    onSelect = { profile ->
                        val (newText, newCursor) = MentionParser.insertMention(
                            text = draftValue.text,
                            cursorPosition = draftValue.selection.start,
                            username = profile.username
                        )
                        draftValue = TextFieldValue(
                            text = newText.take(1000),
                            selection = TextRange(newCursor.coerceAtMost(1000))
                        )
                    }
                )
                AttachmentImagePreviewRow(
                    imageData = pendingImageData,
                    encoding = encodingImage,
                    onRemove = { pendingImageData = "" },
                    testTagPrefix = "comment_composer_image"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttachImageIconButton(
                        enabled = !encodingImage,
                        hasImage = pendingImageData.isNotBlank(),
                        onClick = {
                            pickImageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentDescription = "Attach image to comment",
                        testTag = "comment_composer_attach_image"
                    )
                    OutlinedTextField(
                        value = draftValue,
                        onValueChange = { if (it.text.length <= 1000) draftValue = it },
                        placeholder = { Text("Feedback on ${targetDraft.titleLabel} (@username to mention)…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = studioTheme.bgColor,
                            unfocusedContainerColor = studioTheme.bgColor,
                            focusedBorderColor = studioTheme.primaryColor,
                            unfocusedBorderColor = studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_composer_input")
                    )
                    val canPost = !encodingImage &&
                        (draftValue.text.trim().isNotEmpty() || pendingImageData.isNotBlank())
                    Surface(
                        onClick = {
                            val clean = draftValue.text.trim()
                            val img = pendingImageData
                            if (!encodingImage && (clean.isNotEmpty() || img.isNotBlank())) {
                                onPostComment(clean, img)
                                draftValue = TextFieldValue("")
                                pendingImageData = ""
                            }
                        },
                        enabled = canPost,
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("comment_composer_send")
                    ) {
                        Box(
                            modifier = Modifier.background(
                                brush = if (canPost) studioTheme.accentBrush else SolidColor(studioTheme.borderColor),
                                shape = CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Post comment",
                                tint = if (canPost) studioTheme.onAccent else studioTheme.mutedColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("comment_viewer_readonly")
                ) {
                    Text(
                        text = "Viewer mode: Comments are read-only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}
