package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AttachmentType
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.SenderType
import com.example.model.SyncStatus
import com.example.model.UserDirectoryEntry
import com.example.ui.theme.LocalYamiThemeExtras
import com.example.ui.theme.YamiAiBubble
import com.example.ui.theme.YamiAiBubbleBorder
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiGoldPrimary
import com.example.ui.theme.YamiIncomingBubble
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

private val QuickReactions = listOf("❤️", "👍", "😂", "😮", "🔥", "🎉")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleRow(
    message: ChatMessage,
    isOutgoing: Boolean,
    showSenderName: Boolean,
    currentUserId: String,
    isVoicePlaying: Boolean,
    isVoicePaused: Boolean = false,
    voicePlaybackPositionMs: Long = 0L,
    voicePlaybackDurationMs: Long = 0L,
    onSwipeToReply: () -> Unit,
    onToggleActionMenu: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onQuoteClicked: (String) -> Unit,
    onImageClicked: (String) -> Unit,
    onVideoClicked: (ChatMessage) -> Unit,
    onToggleVoicePlay: () -> Unit,
    onSeekVoicePlay: (Long) -> Unit = {},
    onSaveSticker: () -> Unit,
    isActionMenuOpen: Boolean,
    onCloseActionMenu: () -> Unit,
    onRetryFailedMessage: (String) -> Unit = {},
    onCancelFailedMessage: (String) -> Unit = {},
    onDeleteSilently: () -> Unit = {},
) {
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta ->
        dragOffsetX = (dragOffsetX + delta).coerceIn(0f, 110f)
    }
    val isAi = message.parsedSenderType == SenderType.AI
    val attType = message.parsedAttachmentType
    val isReadByPeer = remember(message.readByUids, currentUserId) {
        message.readByUids.any { it != currentUserId && it.isNotBlank() }
    }

    val primary = MaterialTheme.colorScheme.primary
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline
    val extras = LocalYamiThemeExtras.current

    Column(
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        AnimatedVisibility(
            visible = isActionMenuOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Surface(
                color = surfaceElevated,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .border(1.dp, divider, RoundedCornerShape(24.dp)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    QuickReactions.forEach { emoji ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onToggleReaction(emoji)
                                    onCloseActionMenu()
                                },
                        ) {
                            Text(text = emoji, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    IconButton(
                        onClick = {
                            onSwipeToReply()
                            onCloseActionMenu()
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = "Répondre",
                            tint = primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (attType == AttachmentType.STICKER && !message.stickerBase64.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                onSaveSticker()
                                onCloseActionMenu()
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Enregistrer le sticker",
                                tint = YamiVioletAi,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (isOutgoing) {
                        IconButton(
                            onClick = {
                                onCloseActionMenu()
                                onDeleteSilently()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("delete_message_silent_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Supprimer silencieusement",
                                tint = YamiErrorRed,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = draggableState,
                    onDragStopped = {
                        if (dragOffsetX > 64f) onSwipeToReply()
                        dragOffsetX = 0f
                    },
                ),
        ) {
            if (attType == AttachmentType.STICKER && !message.stickerBase64.isNullOrBlank() && message.text.isBlank()) {
                Column(horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start) {
                    if (showSenderName) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelSmall.copy(color = primary),
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    Base64ImagePreview(
                        base64 = message.stickerBase64,
                        contentDescription = message.attachmentName ?: "Sticker",
                        contentScale = ContentScale.Fit,
                        clipRounded = false,
                        onClick = onToggleActionMenu,
                        modifier = Modifier.size(136.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isOutgoing) {
                            Surface(
                                color = YamiVioletAi.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable(onClick = onSaveSticker),
                            ) {
                                Text(
                                    text = "+ Stickers",
                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiVioletAi),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = formatMessageTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                        )
                        if (isOutgoing) {
                            when {
                                message.syncStatus == SyncStatus.FAILED -> {
                                    FailedSyncIndicator(onDarkBubble = false)
                                }
                                message.syncStatus == SyncStatus.SENDING || message.isPendingSync -> {
                                    PendingSyncBadge(onDarkBubble = false)
                                }
                                else -> {
                                    ReadReceiptIcon(isRead = isReadByPeer, onDarkBubble = false)
                                }
                            }
                        }
                    }
                    if (isOutgoing && message.syncStatus == SyncStatus.FAILED) {
                        val failedId = message.localId.ifBlank { message.id }
                        FailedOutboxActionsBar(
                            reason = message.failureReason,
                            onRetry = { onRetryFailedMessage(failedId) },
                            onCancel = { onCancelFailedMessage(failedId) },
                        )
                    }
                }
            } else {
                val bubbleShape = if (isOutgoing) {
                    RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
                } else {
                    RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
                }

                val bubbleModifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(bubbleShape)
                    .let { mod ->
                        when {
                            isOutgoing -> mod.background(
                                Brush.linearGradient(listOf(extras.outgoingBubbleStart, extras.outgoingBubbleEnd))
                            )
                            isAi -> mod
                                .background(YamiAiBubble)
                                .border(1.dp, YamiAiBubbleBorder.copy(alpha = 0.65f), bubbleShape)
                            else -> mod.background(YamiIncomingBubble)
                        }
                    }
                    .combinedClickable(
                        onClick = {
                            if (isActionMenuOpen) onCloseActionMenu() else onToggleActionMenu()
                        },
                        onLongClick = onToggleActionMenu,
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp)

                Column(modifier = bubbleModifier) {
                    if (showSenderName || isAi) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isAi) YamiVioletAi else primary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            if (isAi) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = YamiVioletAi,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    if (!message.replyToPreview.isNullOrBlank() || !message.replyToMessageId.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.22f))
                                .let { mod ->
                                    val targetId = message.replyToMessageId
                                    if (!targetId.isNullOrBlank()) {
                                        mod.clickable { onQuoteClicked(targetId) }
                                    } else {
                                        mod
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isOutgoing) Color.White else primary),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.replyToSenderName.orEmpty().ifBlank { "Message" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isOutgoing) Color.White else primary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = message.replyToPreview.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.82f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    when (attType) {
                        AttachmentType.IMAGE -> if (!message.imageBase64.isNullOrBlank()) {
                            Base64ImagePreview(
                                base64 = message.imageBase64,
                                contentDescription = "Photo partagée",
                                onClick = { onImageClicked(message.imageBase64) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp),
                            )
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        AttachmentType.VIDEO -> {
                            VideoAttachmentCard(
                                thumbnailBase64 = message.videoThumbnailBase64,
                                fileName = message.attachmentName,
                                sizeBytes = message.attachmentSizeBytes,
                                showFilenameBadge = false,
                                onClick = { onVideoClicked(message) },
                            )
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        AttachmentType.AUDIO -> {
                            VoiceNoteBubbleContent(
                                durationMs = message.audioDurationMs ?: 0L,
                                fileName = message.attachmentName,
                                sizeBytes = message.attachmentSizeBytes,
                                isActive = isVoicePlaying,
                                isPaused = isVoicePaused,
                                playbackPositionMs = voicePlaybackPositionMs,
                                playbackDurationMs = voicePlaybackDurationMs,
                                isOutgoing = isOutgoing,
                                onTogglePlay = onToggleVoicePlay,
                                onSeek = onSeekVoicePlay,
                            )
                        }

                        AttachmentType.STICKER -> if (!message.stickerBase64.isNullOrBlank()) {
                            Base64ImagePreview(
                                base64 = message.stickerBase64,
                                contentDescription = message.attachmentName ?: "Sticker",
                                contentScale = ContentScale.Fit,
                                clipRounded = false,
                                modifier = Modifier.size(120.dp),
                            )
                        }

                        AttachmentType.NONE -> Unit
                    }

                    if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(
                            text = formatMessageTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isOutgoing) Color.White.copy(alpha = 0.78f) else YamiTextSecondary,
                            ),
                        )
                        if (isOutgoing) {
                            when {
                                message.syncStatus == SyncStatus.FAILED -> {
                                    FailedSyncIndicator(onDarkBubble = true)
                                }
                                message.syncStatus == SyncStatus.SENDING || message.isPendingSync -> {
                                    PendingSyncBadge(onDarkBubble = true)
                                }
                                else -> {
                                    ReadReceiptIcon(isRead = isReadByPeer, onDarkBubble = true)
                                }
                            }
                        }
                    }
                }
                if (isOutgoing && message.syncStatus == SyncStatus.FAILED) {
                    val failedId = message.localId.ifBlank { message.id }
                    FailedOutboxActionsBar(
                        reason = message.failureReason,
                        onRetry = { onRetryFailedMessage(failedId) },
                        onCancel = { onCancelFailedMessage(failedId) },
                    )
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                message.reactions.forEach { (emoji, users) ->
                    if (users.isNotEmpty()) {
                        val reactedByMe = currentUserId in users
                        Surface(
                            color = if (reactedByMe) primary.copy(alpha = 0.24f) else surfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (reactedByMe) primary else divider,
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { onToggleReaction(emoji) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(text = emoji, style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = users.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (reactedByMe) primary else YamiTextSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadReceiptIcon(
    isRead: Boolean,
    onDarkBubble: Boolean,
) {
    Icon(
        imageVector = if (isRead) Icons.Rounded.DoneAll else Icons.Rounded.Done,
        contentDescription = if (isRead) "Lu" else "Envoyé",
        tint = when {
            isRead && onDarkBubble -> Color(0xFFD8B4FE)
            isRead -> Color(0xFFA855F7)
            onDarkBubble -> Color.White.copy(alpha = 0.72f)
            else -> YamiTextSecondary
        },
        modifier = Modifier.size(15.dp),
    )
}

@Composable
private fun PendingSyncBadge(onDarkBubble: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (onDarkBubble) Color.Black.copy(alpha = 0.22f)
                else Color(0xFFF59E0B).copy(alpha = 0.16f)
            )
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = "En attente de connexion",
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "En attente",
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color(0xFFFDE68A),
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun FailedSyncIndicator(onDarkBubble: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (onDarkBubble) YamiErrorRed.copy(alpha = 0.28f) else YamiErrorRed.copy(alpha = 0.16f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = "Échec d'envoi",
            tint = Color(0xFFFCA5A5),
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "Échec",
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color(0xFFFEE2E2),
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun FailedOutboxActionsBar(
    reason: String?,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        if (!reason.isNullOrBlank()) {
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFCA5A5)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        Surface(
            color = YamiErrorRed.copy(alpha = 0.22f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onRetry)
                .testTag("retry_failed_message_button"),
        ) {
            Text(
                text = "Réessayer",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCancel)
                .testTag("cancel_failed_message_button"),
        ) {
            Text(
                text = "Supprimer",
                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
fun StreamingAiBubble(
    senderName: String,
    partialText: String,
    onStopAi: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(shape)
                .background(YamiAiBubble)
                .border(1.dp, YamiAiBubbleBorder.copy(alpha = 0.7f), shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = YamiVioletAi,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = YamiVioletAi,
                        modifier = Modifier.size(12.dp),
                    )
                }
                if (onStopAi != null) {
                    Surface(
                        color = YamiErrorRed.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onStopAi)
                            .testTag("stop_ai_generation_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Arrêter la génération",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Arrêter",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFFCA5A5),
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (partialText.isBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = YamiVioletAi,
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rédaction...",
                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                    )
                }
            } else {
                Text(
                    text = partialText,
                    style = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoSheet(
    conversation: Conversation,
    currentUserId: String,
    directoryUsers: List<UserDirectoryEntry>,
    onDismiss: () -> Unit,
    onAddMembers: (List<UserDirectoryEntry>) -> Unit,
    onUpdateGroupDetails: (title: String, description: String, pickedPhotoUri: Uri?) -> Unit,
    onToggleAdmin: (targetUid: String, makeAdmin: Boolean) -> Unit,
    onRemoveMember: (targetUid: String) -> Unit,
    onRegenerateInviteCode: () -> Unit,
    onLeaveGroup: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    val isOwner = conversation.createdBy == currentUserId
    val isAdmin = conversation.isAdmin(currentUserId)

    var showEditForm by remember { mutableStateOf(false) }
    var editTitle by remember(conversation.id, conversation.title) { mutableStateOf(conversation.title) }
    var editDescription by remember(conversation.id, conversation.description) {
        mutableStateOf(conversation.description.orEmpty())
    }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showGroupPhotoCropper by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val selectedToAdd = remember { mutableStateListOf<UserDirectoryEntry>() }
    val nonMembers = remember(directoryUsers, conversation.memberUids) {
        directoryUsers.filter { it.uid !in conversation.memberUids }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = surface,
        contentColor = YamiTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                YamiAvatar(
                    title = conversation.title,
                    photoBase64 = conversation.groupPhotoBase64,
                    size = 64.dp,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = conversation.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${conversation.memberUids.size} participants",
                        style = MaterialTheme.typography.bodySmall.copy(color = primary),
                    )
                    if (!conversation.description.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = conversation.description.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            maxLines = 3,
                        )
                    }
                }
                if (isAdmin) {
                    IconButton(
                        onClick = { showEditForm = !showEditForm },
                        modifier = Modifier.testTag("edit_group_toggle_button"),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Modifier le groupe", tint = primary)
                    }
                }
            }

            AnimatedVisibility(visible = showEditForm && isAdmin) {
                Surface(
                    color = surfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showGroupPhotoCropper = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("group_edit_photo_button"),
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pickedPhotoUri != null) "Photo recadrée prête" else "Changer / recadrer la photo",
                                color = primary,
                            )
                        }
                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it.take(80) },
                            label = { Text("Nom du groupe") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = editDescription,
                            onValueChange = { editDescription = it.take(240) },
                            label = { Text("Description") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                onUpdateGroupDetails(editTitle, editDescription, pickedPhotoUri)
                                showEditForm = false
                            },
                            enabled = editTitle.trim().isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp).testTag("save_group_details_button"),
                        ) {
                            Text("Enregistrer", color = Color.White)
                        }
                    }
                }
            }

            if (!conversation.inviteCode.isNullOrBlank()) {
                val inviteCode = conversation.inviteCode.orEmpty()
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Code d'invitation",
                            style = MaterialTheme.typography.labelMedium.copy(color = primary),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = inviteCode,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(inviteCode))
                                        copiedFeedback = true
                                    },
                                    modifier = Modifier.testTag("copy_group_invite_button"),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copier le code", tint = primary)
                                }
                                IconButton(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Rejoins le groupe « ${conversation.title} » sur Yami avec le code : $inviteCode"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Partager le groupe"))
                                    },
                                    modifier = Modifier.testTag("share_group_invite_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Partager le groupe", tint = primary)
                                }
                                if (isAdmin) {
                                    IconButton(
                                        onClick = onRegenerateInviteCode,
                                        modifier = Modifier.testTag("regen_group_invite_button"),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Nouveau code", tint = YamiTextSecondary)
                                    }
                                }
                            }
                        }
                        if (copiedFeedback) {
                            Text(
                                text = "Code copié dans le presse-papiers",
                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = divider)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Membres (${conversation.memberUids.size})",
                style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
            )
            Spacer(modifier = Modifier.height(8.dp))

            conversation.memberUids.forEach { uid ->
                val name = conversation.memberNames[uid] ?: "Membre"
                val dir = directoryUsers.firstOrNull { it.uid == uid }
                val memberIsOwner = uid == conversation.createdBy
                val memberIsAdmin = conversation.isAdmin(uid)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                ) {
                    YamiAvatar(
                        title = name,
                        photoUrl = dir?.photoUrl ?: conversation.memberPhotos[uid],
                        photoBase64 = dir?.photoBase64,
                        showOnlineDot = dir?.isEffectivelyOnline() == true,
                        size = 38.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = name, style = MaterialTheme.typography.bodyMedium)
                        if (memberIsOwner || memberIsAdmin) {
                            Text(
                                text = if (memberIsOwner) "Créateur" else "Admin",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (memberIsOwner) YamiGoldPrimary else primary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                    if (isAdmin && !memberIsOwner && uid != currentUserId) {
                        IconButton(
                            onClick = { onToggleAdmin(uid, !memberIsAdmin) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = if (memberIsAdmin) "Retirer admin" else "Nommer admin",
                                tint = if (memberIsAdmin) primary else YamiTextSecondary,
                            )
                        }
                        IconButton(
                            onClick = { onRemoveMember(uid) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonRemove,
                                contentDescription = "Retirer du groupe",
                                tint = YamiErrorRed,
                            )
                        }
                    }
                }
            }

            if (nonMembers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ajouter des contacts",
                        style = MaterialTheme.typography.labelMedium.copy(color = primary),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                nonMembers.take(8).forEach { user ->
                    val isSelected = selectedToAdd.any { it.uid == user.uid }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (isSelected) selectedToAdd.removeAll { it.uid == user.uid }
                                else selectedToAdd.add(user)
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    ) {
                        YamiAvatar(
                            title = user.displayName,
                            photoUrl = user.photoUrl,
                            photoBase64 = user.photoBase64,
                            size = 34.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Sélectionné",
                                tint = primary,
                            )
                        }
                    }
                }
                if (selectedToAdd.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onAddMembers(selectedToAdd.toList()) },
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Ajouter (${selectedToAdd.size})", color = Color.White)
                    }
                }
            }

            if (!isOwner) {
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = onLeaveGroup,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("leave_group_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = YamiErrorRed)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quitter le groupe", color = YamiErrorRed)
                }
            }
        }
    }

    if (showGroupPhotoCropper) {
        PhotoPickerAndCropDialog(
            initialImageBase64 = conversation.groupPhotoBase64,
            isCircularCrop = true,
            title = "Photo du groupe",
            onDismiss = { showGroupPhotoCropper = false },
            onConfirmCroppedUri = { cropped ->
                pickedPhotoUri = cropped
                showGroupPhotoCropper = false
            },
        )
    }
}

private fun formatMessageTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "..."
    return SimpleDateFormat("HH:mm", Locale.FRANCE).format(date)
}
