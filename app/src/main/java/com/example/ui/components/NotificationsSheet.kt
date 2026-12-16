package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MentionAlertItem
import com.example.data.model.MentionSourceType
import com.example.ui.theme.LocalStudioTheme

private enum class NotificationFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    MENTIONS("Mentions"),
    FRIENDS("Friends"),
    COLLABS("Collabs")
}

@Composable
fun NotificationBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    testTag: String = "notifications_bell_button",
    modifier: Modifier = Modifier
) {
    BubblyIconButton(
        icon = if (unreadCount > 0) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone,
        contentDescription = if (unreadCount > 0) "Notifications ($unreadCount unread)" else "Notifications",
        onClick = onClick,
        badgeCount = unreadCount,
        highlighted = unreadCount > 0,
        testTagName = testTag,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsBottomSheet(
    alerts: List<MentionAlertItem>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenAlert: (MentionAlertItem) -> Unit,
    onDismiss: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    var selectedFilter by remember { mutableStateOf(NotificationFilter.ALL) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val unreadCount = remember(alerts) { alerts.count { !it.read } }
    val filtered = remember(alerts, selectedFilter) {
        when (selectedFilter) {
            NotificationFilter.ALL -> alerts
            NotificationFilter.UNREAD -> alerts.filter { !it.read }
            NotificationFilter.MENTIONS -> alerts.filter { it.type().isMentionCategory() }
            NotificationFilter.FRIENDS -> alerts.filter { it.type().isFriendCategory() }
            NotificationFilter.COLLABS -> alerts.filter { it.type().isCollabCategory() }
        }
    }

    if (confirmClearAll) {
        ConfirmActionDialog(
            title = "Clear all notifications?",
            message = "This removes all ${alerts.size} notifications from your list.",
            confirmLabel = "Clear All",
            isDestructive = true,
            onConfirm = {
                confirmClearAll = false
                onClearAll()
            },
            onDismiss = { confirmClearAll = false }
        )
    }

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
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("notifications_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccentGradientIcon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (unreadCount > 0) "$unreadCount unread · ${alerts.size} total"
                            else "${alerts.size} notification${if (alerts.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = studioTheme.mutedColor
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (unreadCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notifications_mark_all_read")
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Read all", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (alerts.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClearAll = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notifications_clear_all")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear all notifications",
                                tint = studioTheme.mutedColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationFilter.entries.forEach { filter ->
                    val active = selectedFilter == filter
                    val count = when (filter) {
                        NotificationFilter.ALL -> alerts.size
                        NotificationFilter.UNREAD -> unreadCount
                        NotificationFilter.MENTIONS -> alerts.count { it.type().isMentionCategory() }
                        NotificationFilter.FRIENDS -> alerts.count { it.type().isFriendCategory() }
                        NotificationFilter.POSTS -> alerts.count { it.type().isPostCategory() }
                        NotificationFilter.COLLABS -> alerts.count { it.type().isCollabCategory() }
                    }
                    Surface(
                        onClick = { selectedFilter = filter },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) studioTheme.softTintColor else studioTheme.bgColor,
                        border = BorderStroke(
                            1.dp,
                            if (active) studioTheme.primaryColor else studioTheme.softCardBorder
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("notif_filter_${filter.name.lowercase()}")
                    ) {
                        AccentGradientText(
                            text = if (count > 0 && filter != NotificationFilter.ALL) "${filter.label} ($count)" else filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(color = studioTheme.mutedColor),
                            useAccent = active,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = studioTheme.softCardBorder)

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = studioTheme.bgColor,
                    border = BorderStroke(1.dp, studioTheme.softCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 30.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsNone,
                            contentDescription = null,
                            tint = studioTheme.mutedColor,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (selectedFilter == NotificationFilter.ALL) "You're all caught up"
                            else "No ${selectedFilter.label.lowercase()} notifications",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Mentions, friend requests, and collab invites show up here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { alert ->
                        NotificationRowCard(
                            alert = alert,
                            onClick = {
                                if (!alert.read) onMarkRead(alert.id)
                                onDismiss()
                                onOpenAlert(alert)
                            },
                            onDelete = { onDelete(alert.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRowCard(
    alert: MentionAlertItem,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val studioTheme = LocalStudioTheme.current
    val sourceType = alert.type()
    val icon = notificationIconFor(sourceType)
    val headline = notificationHeadline(alert, sourceType)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (!alert.read) studioTheme.softTintColor.copy(alpha = 0.52f) else studioTheme.bgColor,
        border = BorderStroke(
            1.dp,
            if (!alert.read) studioTheme.primaryColor.copy(alpha = 0.55f) else studioTheme.softCardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_item_${alert.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(studioTheme.cardColor),
                contentAlignment = Alignment.Center
            ) {
                AccentGradientIcon(
                    imageVector = icon,
                    contentDescription = sourceType.badgeLabel,
                    useAccent = !alert.read,
                    fallbackTint = studioTheme.mutedColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!alert.read) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(studioTheme.accentBrush)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studioTheme.cardColor,
                        border = BorderStroke(1.dp, studioTheme.softCardBorder)
                    ) {
                        Text(
                            text = sourceType.badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!alert.read) studioTheme.primaryColor else studioTheme.mutedColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (alert.createdAt != null) {
                        Text(
                            text = formatTimestampDate(alert.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = studioTheme.mutedColor
                        )
                    }
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (!alert.read) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (alert.previewText.isNotBlank()) {
                    Text(
                        text = alert.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = studioTheme.mutedColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("delete_notification_${alert.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete notification",
                    tint = studioTheme.mutedColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun notificationIconFor(type: MentionSourceType): ImageVector = when (type) {
    MentionSourceType.DM,
    MentionSourceType.GROUP_CHAT -> Icons.Rounded.AlternateEmail
    MentionSourceType.COLLAB_COMMENT -> Icons.Rounded.ChatBubbleOutline
    MentionSourceType.COLLAB_CHAT -> Icons.Rounded.Group
    MentionSourceType.COLLAB_INVITE -> Icons.Rounded.GroupAdd
    MentionSourceType.COLLAB_ACCEPTED -> Icons.Rounded.HowToReg
    MentionSourceType.FRIEND_REQUEST -> Icons.Rounded.PersonAdd
    MentionSourceType.FRIEND_ACCEPTED -> Icons.Rounded.HowToReg
}

private fun notificationHeadline(alert: MentionAlertItem, type: MentionSourceType): String {
    val actor = alert.senderLabel()
    val title = alert.sourceTitle.trim()
    return when (type) {
        MentionSourceType.DM -> "$actor mentioned you in a DM"
        MentionSourceType.GROUP_CHAT -> if (title.isNotBlank()) "$actor mentioned you in $title" else "$actor mentioned you in a group chat"
        MentionSourceType.COLLAB_COMMENT -> if (title.isNotBlank()) "$actor mentioned you on $title" else "$actor mentioned you in a collab comment"
        MentionSourceType.COLLAB_CHAT -> if (title.isNotBlank()) "$actor mentioned you in $title team chat" else "$actor mentioned you in team chat"
        MentionSourceType.COLLAB_INVITE -> if (title.isNotBlank()) "$actor invited you to collaborate on “$title”" else "$actor sent you a collab invite"
        MentionSourceType.COLLAB_ACCEPTED -> if (title.isNotBlank()) "$actor joined “$title”" else "$actor accepted your collab invite"
        MentionSourceType.FRIEND_REQUEST -> "$actor sent you a friend request"
        MentionSourceType.FRIEND_ACCEPTED -> "$actor accepted your friend request"
    }
}
