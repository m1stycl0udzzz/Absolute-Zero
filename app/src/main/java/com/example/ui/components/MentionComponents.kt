package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.model.MentionParser
import com.example.data.model.PublicProfile
import com.example.ui.theme.LocalStudioTheme

@Composable
fun rememberMentionSuggestions(
    draft: TextFieldValue,
    candidates: Collection<PublicProfile>,
    excludeUid: String
): List<PublicProfile> {
    val activeQuery = remember(draft.text, draft.selection) {
        MentionParser.detectActiveMentionQuery(draft.text, draft.selection.start)
    }
    return remember(activeQuery, candidates, excludeUid) {
        if (activeQuery == null) emptyList()
        else MentionParser.suggestArtistsForQuery(
            query = activeQuery,
            candidates = candidates,
            excludeUid = excludeUid,
            maxResults = 8
        )
    }
}

@Composable
fun MentionSuggestionStrip(
    suggestions: List<PublicProfile>,
    onSelect: (PublicProfile) -> Unit,
    modifier: Modifier = Modifier,
    headerLabel: String = "Mention an artist",
    isMentionActive: Boolean = false,
    emptyHint: String? = null
) {
    val studioTheme = LocalStudioTheme.current
    val showEmptyHint = suggestions.isEmpty() && isMentionActive && !emptyHint.isNullOrBlank()
    AnimatedVisibility(
        visible = suggestions.isNotEmpty() || showEmptyHint,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = studioTheme.cardColor,
            border = BorderStroke(1.dp, studioTheme.softCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mention_suggestion_strip")
        ) {
            if (showEmptyHint) {
                Text(
                    text = emptyHint.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            } else {
            Column(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = studioTheme.mutedColor,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions, key = { it.userId }) { profile ->
                        Surface(
                            onClick = { onSelect(profile) },
                            shape = RoundedCornerShape(999.dp),
                            color = studioTheme.softTintColor,
                            border = BorderStroke(1.dp, studioTheme.primaryColor.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mention_suggestion_${profile.username}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
                            ) {
                                ArtistAvatar(
                                    avatarFile = null,
                                    displayName = profile.effectiveTitle(),
                                    size = 24.dp,
                                    avatarData = profile.avatarData
                                )
                                Text(
                                    text = profile.effectiveTitle(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "@${profile.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studioTheme.primaryColor,
                                    maxLines = 1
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

@Composable
fun MentionText(
    text: String,
    profilesByUsername: Map<String, PublicProfile>,
    onMentionClick: (PublicProfile) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    mentionColor: Color = LocalStudioTheme.current.primaryColor,
    mentionBackground: Color = mentionColor.copy(alpha = 0.18f),
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    highlightUnresolved: Boolean = true
) {
    val matches = remember(text) { MentionParser.findMentionMatches(text) }
    val annotated = remember(text, matches, profilesByUsername, mentionColor, mentionBackground, highlightUnresolved) {
        if (matches.isEmpty()) null
        else buildAnnotatedString {
            var cursor = 0
            for (m in matches) {
                if (m.range.first > cursor) {
                    append(text.substring(cursor, m.range.first))
                }
                val profile = profilesByUsername[m.normalizedUsername]
                if (profile != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "mention_${m.normalizedUsername}",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = mentionColor,
                                    background = mentionBackground,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                                )
                            ),
                            linkInteractionListener = {
                                onMentionClick(profile)
                            }
                        )
                    ) {
                        append(m.rawHandle)
                    }
                } else if (highlightUnresolved) {
                    withStyle(
                        SpanStyle(
                            color = mentionColor,
                            background = mentionBackground.copy(alpha = (mentionBackground.alpha * 0.85f).coerceIn(0.08f, 0.4f)),
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append(m.rawHandle)
                    }
                } else {
                    append(m.rawHandle)
                }
                cursor = m.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }

    if (annotated != null) {
        Text(
            text = annotated,
            style = style.copy(color = color),
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier
        )
    } else {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier
        )
    }
}
