package com.example.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.AttachmentHelper
import com.example.model.ChatMessage
import com.example.model.CommandKind
import com.example.model.MessageAttachment
import com.example.model.MessageSender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessageBubbleItem(
    message: ChatMessage,
    isSpeakingThis: Boolean,
    ttsReady: Boolean,
    onSpeakToggle: () -> Unit,
    onCopy: () -> Unit,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val isUser = message.sender == MessageSender.USER
    val timeLabel = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestampMs))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            UserBubble(text = message.text, attachment = message.attachment, timeLabel = timeLabel)
        } else {
            AssistantBubble(
                message = message,
                timeLabel = timeLabel,
                isSpeakingThis = isSpeakingThis,
                ttsReady = ttsReady,
                onSpeakToggle = onSpeakToggle,
                onCopy = onCopy,
                onRetry = onRetry
            )
        }
    }
}

@Composable
private fun UserBubble(
    text: String,
    attachment: MessageAttachment?,
    timeLabel: String
) {
    Column(horizontalAlignment = Alignment.End) {
        Surface(
            modifier = Modifier.widthIn(max = 292.dp),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (attachment != null) {
                    val bitmap = attachment.previewBitmap
                    if (attachment.isImage && bitmap != null) {
                        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = attachment.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 210.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = attachment.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (attachment.sizeBytes > 0L) {
                                        Text(
                                            text = AttachmentHelper.formatFileSize(attachment.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(end = 6.dp)
        )
    }
}

@Composable
private fun AssistantBubble(
    message: ChatMessage,
    timeLabel: String,
    isSpeakingThis: Boolean,
    ttsReady: Boolean,
    onSpeakToggle: () -> Unit,
    onCopy: () -> Unit,
    onRetry: (() -> Unit)?
) {
    val iconAndTint = resolveCommandVisual(message.kind, message.isError)
    val borderColor = when {
        message.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        isSpeakingThis -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
    }
    val containerColor = if (message.isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .animateContentSize()
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        iconAndTint.second.copy(alpha = 0.24f),
                                        iconAndTint.second.copy(alpha = 0.10f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = iconAndTint.first,
                            contentDescription = null,
                            tint = iconAndTint.second,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = message.sourceBadge ?: stringResource(R.string.assistant_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = iconAndTint.second,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (isSpeakingThis) {
                        Spacer(modifier = Modifier.width(2.dp))
                        AnimatedVoiceBars(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(width = 18.dp, height = 12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (message.text.isEmpty() && message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        AnimatedVoiceBars(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(width = 22.dp, height = 14.dp)
                        )
                        Text(
                            text = stringResource(R.string.status_thinking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = message.text,
                        style = if (message.kind == CommandKind.CALC) {
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        color = if (message.isError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                if (!message.isStreaming && message.text.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onRetry != null && message.isError) {
                                TextButton(
                                    onClick = onRetry,
                                    modifier = Modifier.testTag("retry_message_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.action_retry),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            if (!message.isError) {
                                IconButton(
                                    onClick = onSpeakToggle,
                                    modifier = Modifier.testTag("speak_message_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSpeakingThis) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = stringResource(
                                            if (isSpeakingThis) R.string.cd_stop_tts else R.string.cd_speak_message
                                        ),
                                        tint = if (isSpeakingThis) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onCopy,
                                modifier = Modifier.testTag("copy_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_message),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun resolveCommandVisual(
    kind: CommandKind,
    isError: Boolean
): Pair<ImageVector, androidx.compose.ui.graphics.Color> {
    if (isError || kind == CommandKind.ERROR) {
        return Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
    }
    return when (kind) {
        CommandKind.AI -> Icons.Rounded.AutoAwesome to MaterialTheme.colorScheme.primary
        CommandKind.VISION -> Icons.Rounded.PhotoCamera to MaterialTheme.colorScheme.primary
        CommandKind.FILE -> Icons.Rounded.Description to MaterialTheme.colorScheme.secondary
        CommandKind.TIME -> Icons.Rounded.AccessTime to MaterialTheme.colorScheme.tertiary
        CommandKind.DATE -> Icons.Rounded.CalendarToday to MaterialTheme.colorScheme.secondary
        CommandKind.WEATHER -> Icons.Rounded.Public to MaterialTheme.colorScheme.primary
        CommandKind.NOTE_SAVED, CommandKind.NOTE_LIST -> Icons.Rounded.EditNote to MaterialTheme.colorScheme.primary
        CommandKind.CALC -> Icons.Rounded.Calculate to MaterialTheme.colorScheme.tertiary
        CommandKind.SEARCH -> Icons.Rounded.Search to MaterialTheme.colorScheme.secondary
        CommandKind.APP_OPEN -> Icons.AutoMirrored.Rounded.OpenInNew to MaterialTheme.colorScheme.primary
        CommandKind.URL_OPEN -> Icons.Rounded.Public to MaterialTheme.colorScheme.tertiary
        CommandKind.GENERAL -> Icons.Rounded.GraphicEq to MaterialTheme.colorScheme.primary
    }
}
