package dev.tsdroid.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons
import dev.tslib.User
import kotlin.math.absoluteValue

import androidx.compose.foundation.clickable
import androidx.compose.material3.IconButton

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserItem(
    user: User,
    avatar: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onToggleWhisper: (() -> Unit)? = null,
    isLocallyMuted: Boolean = false,
    /** This member is on the whisper (密聊) target list. */
    isWhisperTarget: Boolean = false,
    /** This member's current talk burst arrived as a whisper packet. */
    isWhisperTalking: Boolean = false,
    /** The local microphone is on a whisper target set right now. */
    isWhisperModeActive: Boolean = false,
    isSelf: Boolean = false,
) {
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { onClick?.invoke() },
                    onLongClick = { onLongClick?.invoke() },
                )
                .padding(vertical = 3.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarWithRing(
                avatar = avatar,
                nickname = user.nickname,
                isTalking = user.isTalking,
                // Own row: the server never echoes our talk status back, so the
                // ring runs on local VAD — mark it amber while密聊 is on, which
                // is exactly when the microphone is going somewhere else.
                isWhisperTalking = isWhisperTalking || (isSelf && isWhisperModeActive),
                isRecording = user.isRecording,
                isInputMuted = user.isInputMuted || !user.hasInputHardware,
                isOutputMuted = user.isOutputMuted,
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = user.nickname,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                color = when {
                    user.isTalking -> MaterialTheme.colorScheme.primary
                    user.isAway -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )

            if (user.isTalking) {
                Text(stringResource(R.string.state_live), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
            // Detail status icons on the right
            if (user.isRecording) {
                Icon(
                    Icons.Default.RadioButtonChecked,
                    contentDescription = stringResource(R.string.status_recording),
                    modifier = Modifier.size(14.dp),
                    tint = Color(0xFFF44336),
                )
                Spacer(Modifier.width(2.dp))
            }
            if (user.isAway) {
                Icon(
                    Icons.Default.NightsStay,
                    contentDescription = stringResource(R.string.status_away),
                    modifier = Modifier.size(14.dp),
                    tint = Color(0xFFFF9800),
                )
                Spacer(Modifier.width(2.dp))
            }
            
            // Inline whisper toggle. Whispering to yourself is meaningless, so
            // the own row never shows it.
            if (onToggleWhisper != null && !isSelf) {
                IconButton(
                    onClick = onToggleWhisper,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        if (isWhisperTarget) AppIcons.SelectedPerson else AppIcons.AddPerson,
                        contentDescription = stringResource(
                            if (isWhisperTarget) R.string.whisper_remove_target else R.string.whisper_add_target,
                        ),
                        modifier = Modifier.size(20.dp),
                        tint = if (isWhisperTarget) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            }

            // Inline mute toggle button instead of long press menu
            if (onToggleMute != null && !isSelf) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        AppIcons.SpeakerOff,
                        contentDescription = stringResource(if (isLocallyMuted) R.string.unmute_user else R.string.mute_user),
                        modifier = Modifier.size(16.dp),
                        tint = if (isLocallyMuted) Color(0xFFFF9800) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            } else if (isLocallyMuted) {
                Icon(
                    AppIcons.SpeakerOff,
                    contentDescription = stringResource(R.string.user_muted),
                    modifier = Modifier.size(14.dp),
                    tint = Color(0xFFFF9800),
                )
                Spacer(Modifier.width(2.dp))
            }
        }
    }
}

private val defaultAvatarColors = listOf(
    Color(0xFF5C6BC0), // indigo
    Color(0xFF26A69A), // teal
    Color(0xFFEF5350), // red
    Color(0xFFAB47BC), // purple
    Color(0xFF42A5F5), // blue
    Color(0xFFFF7043), // deep orange
    Color(0xFF66BB6A), // green
    Color(0xFFEC407A), // pink
)

@Composable
private fun AvatarWithRing(
    avatar: ImageBitmap?,
    nickname: String,
    isTalking: Boolean,
    isRecording: Boolean,
    isInputMuted: Boolean = false,
    isOutputMuted: Boolean = false,
    isWhisperTalking: Boolean = false,
) {
    val ringActive = isTalking || isRecording
    // Amber marks a whisper talker, matching the floating bubble's ring, so a
    // private voice is never read as plain channel talk.
    val ringColor = when {
        isRecording -> Color(0xFFF44336)
        isTalking && isWhisperTalking -> Color(0xFFFFB300)
        isTalking -> Color(0xFF2196F3)
        else -> Color.Transparent
    }

    val ringModifier = if (ringActive) Modifier.border(
        width = 2.dp,
        color = ringColor,
        shape = CircleShape,
    ) else Modifier

    Box(
        modifier = Modifier.size(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (avatar != null) {
            Image(
                bitmap = avatar,
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .then(ringModifier),
                contentScale = ContentScale.Crop,
            )
        } else {
            val bgColor = defaultAvatarColors[
                nickname.hashCode().absoluteValue % defaultAvatarColors.size
            ]
            val letter = nickname.firstOrNull()?.uppercase() ?: "?"
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(bgColor)
                    .then(ringModifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (isInputMuted) {
            Icon(
                AppIcons.MicOff,
                contentDescription = null,
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(1.dp),
                tint = Color(0xFFF44336),
            )
        }
        if (isOutputMuted) {
            Icon(
                AppIcons.SpeakerOff,
                contentDescription = null,
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-2).dp, y = 2.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(1.dp),
                tint = Color(0xFFFF9800),
            )
        }
    }
}
